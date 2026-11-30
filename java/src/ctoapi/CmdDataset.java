package ctoapi;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** ctoapi dataset ... and ctoapi record ... (server datasets: cases, enumerators, general data) */
final class CmdDataset {

    private CmdDataset() {}

    static final String DS = Api.DATASETS;

    // =================================================================== dataset

    static void dataset(Args a) throws ApiException {
        String sub = a.need("sub", "a subcommand").toLowerCase();
        String id = a.get("id");
        if (!sub.equals("create") && id == null) throw new ApiException("a dataset ID is required");
        switch (sub) {
            case "info": info(id); break;
            case "get": get(a, id); break;
            case "create": create(a); break;
            case "update": update(a, id); break;
            case "upload": upload(a, id); break;
            case "purge": purge(id); break;
            case "delete": delete(id); break;
            default: throw new ApiException("unknown dataset subcommand " + sub);
        }
    }

    private static void info(String id) throws ApiException {
        Object o = Http.send(Http.get(DS + "/" + Http.seg(id))).json();
        Map<String, Object> m = Json.asObject(o);
        if (m == null) throw new ApiException("unexpected reply from the server");
        Out.line("{txt}Dataset {res}" + Out.smclSafe(id));
        String[][] show = {
            {"title", "Title"}, {"discriminator", "Type"}, {"status", "Status"},
            {"totalRecords", "Records"}, {"uniqueRecordField", "Unique field"}, {"fieldNames", "Fields"},
            {"groupId", "Group"}, {"allowOfflineUpdates", "Offline updates"}, {"version", "Version"},
            {"createdOn", "Created"}, {"modifiedOn", "Modified"}, {"lastIncomingDataDate", "Last data"}};
        for (String[] s : show) {
            Object v = m.get(s[0]);
            if (v == null && s[0].equals("totalRecords")) v = m.get("rows");
            String txt = v == null || v == Json.NULL ? "" : Json.scalarText(v);
            if (v instanceof Boolean) txt = ((Boolean) v) ? "yes" : "no";
            Out.local("_ctoapi_" + s[0].toLowerCase(), txt);
            if (txt == null || txt.isEmpty()) continue;            // nothing to show: left out
            String shown = txt;
            if (s[0].endsWith("On") || s[0].endsWith("Date")) shown = Out.when(txt);
            if (s[0].equals("fieldNames")) shown = txt.replace(",", ", ");
            Out.line(String.format("{txt}  %-16s {res}%s", s[1] + ":", Out.smclSafe(shown)));
        }
        Out.local("_ctoapi_json", Json.write(o));
    }

    private static void get(Args a, String id) throws ApiException {
        Http.Response resp = Http.send(Http.get(DS + "/data/csv/" + Http.seg(id)).streamed());
        CmdData.saveRaw(a, resp);
        Table t = CmdData.csvTable(resp);
        StataData.Options opt = new StataData.Options();
        opt.allString = a.flag("allstring");
        opt.dates = !a.flag("nodates");
        long n = StataData.write(t, opt);
        Out.local("_ctoapi_n", n);
        Out.local("_ctoapi_k", t.ncol());
    }

    /** POST /api/v2/datasets with a DatasetInput body. */
    private static void create(Args a) throws ApiException {
        LinkedHashMap<String, Object> body = baseConfig(a);
        body.put("id", a.need("id", "a dataset ID"));
        applyOptions(a, body);
        if (!body.containsKey("discriminator")) throw new ApiException("type() is required: cases, enumerators or data");
        if (!body.containsKey("title")) body.put("title", body.get("id"));
        if (!body.containsKey("locationContext")) {
            // SurveyCTO needs a group for every new dataset; with no group() given, use the
            // top-level group when there is exactly one
            long g = topGroup();
            body.put("locationContext", Json.obj("parentGroupId", new Json.Num(Long.toString(g))));
        }
        Object o;
        try {
            o = Http.send(Http.post(DS).json(body)).json();
        } catch (ApiException e) {
            // SurveyCTO accepts a unique field only once the dataset has that column (seen 28 Nov 2026):
            // create without it, and set it right after the first upload
            Object uf = body.get("uniqueRecordField");
            if (e.status != 400 || uf == null || !String.valueOf(e.getMessage()).contains("doesn't exist")) throw e;
            body.remove("uniqueRecordField");
            o = Http.send(Http.post(DS).json(body)).json();
            pendingUnique.put(a.get("id"), String.valueOf(uf));
            Out.line("{txt}note: SurveyCTO accepts a unique field (the column that tells rows apart) only once the dataset has that column; {res}"
                    + Out.smclSafe(String.valueOf(uf)) + "{txt} will be set after the first {cmd:ctoapi dataset upload}");
        }
        Out.line("{txt}Created dataset {res}" + Out.smclSafe(a.get("id")));
        Out.local("_ctoapi_json", Json.write(o));
    }

    /** Unique fields to set after the first upload, by dataset ID (kept for this Stata session). */
    static final Map<String, String> pendingUnique = new java.util.HashMap<>();

    /** The id of the server's top-level group (the one without a parent), when there is exactly one. */
    static long topGroup() throws ApiException {
        java.util.List<Object> gs = Http.allPages(Http.get(Api.GROUPS), 1000, null);
        java.util.List<String> all = new java.util.ArrayList<>();
        java.util.List<Long> tops = new java.util.ArrayList<>();
        for (Object x : gs) {
            Map<String, Object> g = Json.asObject(x);
            if (g == null || g.get("id") == null) continue;
            long id;
            try { id = Long.parseLong(String.valueOf(g.get("id")).trim()); } catch (NumberFormatException e) { continue; }
            Object p = g.get("parentGroupId");
            String ps = (p == null || p == Json.NULL) ? "" : String.valueOf(p).trim();
            if (ps.isEmpty() || ps.equals(Long.toString(id))) tops.add(id);
            all.add(id + " (" + Out.smclSafe(String.valueOf(g.get("title"))) + ")");
        }
        if (tops.size() == 1) {
            Out.line("{txt}note: no group() given; the dataset goes in group " + tops.get(0) + ", the server's top-level group (folder)");
            return tops.get(0);
        }
        throw new ApiException("SurveyCTO needs to know which group the new dataset goes in: add group(id). Groups you can use: "
                + (all.isEmpty() ? "none found (see ctoapi list groups)" : String.join(", ", all)));
    }

    /** PUT /api/v2/datasets/{id}: start from the current settings so unspecified ones are kept. */
    private static void update(Args a, String id) throws ApiException {
        Map<String, Object> cur = Json.asObject(Http.send(Http.get(DS + "/" + Http.seg(id))).json());
        LinkedHashMap<String, Object> body = new LinkedHashMap<>();
        if (cur != null) {
            for (String k : new String[] {"id", "title", "discriminator", "uniqueRecordField",
                    "allowOfflineUpdates", "idFormatOptions", "casesManagementOptions"}) {
                Object v = cur.get(k);
                if (v == null || v == Json.NULL) continue;
                if (k.equals("casesManagementOptions") && v instanceof String) {
                    // some servers return this as a JSON string
                    try { v = Json.parse((String) v); } catch (IllegalArgumentException e) { continue; }
                }
                body.put(k, v);
            }
            Object g = cur.get("groupId");
            if (g != null && g != Json.NULL) body.put("locationContext", Json.obj("parentGroupId", g));
        }
        body.putAll(baseConfig(a));
        body.put("id", id);
        applyOptions(a, body);
        if (a.has("type") && cur != null && cur.get("discriminator") != null
                && !Json.scalarText(cur.get("discriminator")).equalsIgnoreCase(Json.scalarText(body.get("discriminator")))) {
            throw new ApiException("a dataset's type cannot be changed after it is created");
        }
        Object o = Http.send(Http.put(DS + "/" + Http.seg(id)).json(body)).json();
        Out.line("{txt}Updated dataset {res}" + Out.smclSafe(id));
        Out.local("_ctoapi_json", Json.write(o));
    }

    /** Settings from a JSON file given with config(), if any. */
    private static LinkedHashMap<String, Object> baseConfig(Args a) throws ApiException {
        LinkedHashMap<String, Object> m = new LinkedHashMap<>();
        if (!a.has("config")) return m;
        Map<String, Object> o = Json.asObject(readJsonFile(a.get("config")));
        if (o == null) throw new ApiException("config() must be a file holding a JSON object");
        m.putAll(o);
        return m;
    }

    private static void applyOptions(Args a, Map<String, Object> body) throws ApiException {
        if (a.has("type")) {
            String t = a.get("type").toUpperCase();
            if (t.equals("ENUMERATOR")) t = "ENUMERATORS";
            if (t.equals("CASE")) t = "CASES";
            if (!(t.equals("CASES") || t.equals("ENUMERATORS") || t.equals("DATA"))) {
                throw new ApiException("type() must be cases, enumerators or data");
            }
            body.put("discriminator", t);
        }
        if (a.has("title")) body.put("title", a.get("title"));
        if (a.has("uniquefield")) body.put("uniqueRecordField", a.get("uniquefield"));
        if (a.has("offline")) body.put("allowOfflineUpdates", a.flag("offline"));
        if (a.has("group")) body.put("locationContext", Json.obj("parentGroupId", Args.wholeNumber(a.get("group"), "group()")));
    }

    /**
     * POST /api/v2/datasets/{id}/records/upload (multipart): part "file" = the CSV, part
     * "metadata" = {"uploadMode": append|merge|clear, "joiningField": ...}. The mode must go in
     * the metadata part; sent any other way the server silently appends.
     */
    private static void upload(Args a, String id) throws ApiException {
        String mode = a.get("mode", "append").toLowerCase();
        String typed = mode;                       // shown as the user wrote it
        if (mode.equals("replace")) mode = "clear";
        if (!(mode.equals("append") || mode.equals("merge") || mode.equals("clear"))) {
            throw new ApiException("mode() must be append, merge or replace");
        }
        String join = a.get("joinfield");
        if (mode.equals("merge") && join == null) throw new ApiException("mode(merge) needs joinfield(), the column used to match rows");
        Path f = Main.path(a.need("file", "a CSV file"));
        byte[] csv;
        try { csv = Files.readAllBytes(f); }
        catch (IOException e) { throw new ApiException(0, "could not read " + f, 601); }

        LinkedHashMap<String, Object> meta = Json.obj("uploadMode", mode);
        if (mode.equals("merge")) meta.put("joiningField", join);
        Http.Multipart m = new Http.Multipart().file("file", f.getFileName().toString(), "text/csv", csv).json("metadata", meta);
        Object o = Http.send(Http.post(DS + "/" + Http.seg(id) + "/records/upload").multipart(m)).json();

        String added = Out.smclSafe(num(o, "rowsAdded")), updated = Out.smclSafe(num(o, "rowsUpdated")),
               cols = Out.smclSafe(num(o, "columnsAdded")), trunc = Out.smclSafe(num(o, "valuesTruncated"));
        Out.line("{txt}Uploaded to {res}" + Out.smclSafe(id) + "{txt} (" + typed + "): {res}" + added
                + "{txt} " + word(added, "row", "rows") + " added, {res}" + updated + "{txt} updated, {res}" + cols
                + "{txt} new " + word(cols, "column", "columns"));
        if (!"0".equals(trunc)) {
            Out.note(trunc + " " + word(trunc, "value was", "values were")
                    + " longer than 255 characters and cut short by the server");
        }
        List<Object> errs = Json.asArray(Json.get(o, "errorMessages"));
        if (errs != null) for (Object e : errs) Out.line("{err}  " + Out.smclSafe(Json.scalarText(e)));
        String linked = Json.getString(o, "enumeratorDatasetLinkedMessage");
        if (linked != null && !linked.isEmpty()) Out.note(Out.smclSafe(linked));
        String uf = pendingUnique.remove(id);
        if (uf != null) {
            Out.line("{txt}Setting {res}" + Out.smclSafe(uf) + "{txt} as the unique field (the column that tells rows apart) of {res}" + Out.smclSafe(id));
            update(new Args(new String[] {"uniquefield=" + uf}), id);
        }
        Out.local("_ctoapi_rows_added", added);
        Out.local("_ctoapi_rows_updated", updated);
        Out.local("_ctoapi_columns_added", cols);
        Out.local("_ctoapi_values_truncated", trunc);
        Out.local("_ctoapi_json", Json.write(o));
    }

    private static void purge(String id) throws ApiException {
        Http.send(Http.post(DS + "/" + Http.seg(id) + "/purge"));
        Out.line("{txt}Removed all records from dataset {res}" + Out.smclSafe(id) + "{txt} (its columns and settings are kept)");
    }

    private static void delete(String id) throws ApiException {
        Http.send(Http.delete(DS + "/" + Http.seg(id)));
        Out.line("{txt}Deleted dataset {res}" + Out.smclSafe(id));
    }

    // =================================================================== record

    static void record(Args a) throws ApiException {
        String sub = a.need("sub", "a subcommand").toLowerCase();
        String ds = a.need("id", "a dataset ID");
        String base = DS + "/" + Http.seg(ds);
        switch (sub) {
            case "get": {
                String rid = a.need("recordid", "recordid()");
                Object o = Http.send(Http.get(base + "/record").q("recordId", rid)).json();
                showRecord(o);
                Out.local("_ctoapi_json", Json.write(o));
                break;
            }
            case "add": {
                Object o = Http.send(Http.post(base + "/records").json(values(a))).json();
                Out.line("{txt}Added a record to {res}" + Out.smclSafe(ds));
                Out.local("_ctoapi_json", Json.write(o));
                break;
            }
            case "update":
            case "upsert": {
                String rid = a.need("recordid", "recordid()");
                Http.Req r = sub.equals("update") ? Http.put(base + "/record") : Http.patch(base + "/record");
                Object o = Http.send(r.q("recordId", rid).json(values(a))).json();
                Out.line("{txt}" + (sub.equals("update") ? "Updated" : "Saved") + " record {res}"
                        + Out.smclSafe(rid) + "{txt} in {res}" + Out.smclSafe(ds));
                Out.local("_ctoapi_json", Json.write(o));
                break;
            }
            case "delete": {
                String rid = a.need("recordid", "recordid()");
                Http.send(Http.delete(base + "/record").q("recordId", rid));
                Out.line("{txt}Deleted record {res}" + Out.smclSafe(rid) + "{txt} from {res}" + Out.smclSafe(ds));
                break;
            }
            case "list":
            case "search": {
                Http.Req r;
                if (sub.equals("list")) {
                    r = Http.get(base + "/records");
                    r.q("modifiedAt.gt", a.get("modgt")).q("modifiedAt.gte", a.get("modgte"))
                     .q("modifiedAt.lt", a.get("modlt")).q("modifiedAt.lte", a.get("modlte"));
                } else {
                    List<Object> filters = new ArrayList<>();
                    for (String f : a.all("filter")) filters.add(CmdData.parseFilter(f));
                    LinkedHashMap<String, Object> body = new LinkedHashMap<>();
                    if (!filters.isEmpty()) body.put("filters", filters);
                    List<String> fields = a.words("fields");
                    if (!fields.isEmpty()) body.put("fields", new ArrayList<Object>(fields));
                    r = Http.post(base + "/records/search").json(body);
                }
                r.q("orderBy", a.get("orderby")).q("orderByDirection", a.has("direction") ? a.get("direction").toUpperCase() : null);
                List<Object> rows = CmdData.pagesWithFallback(r, new Out.Progress("records"));
                Table t = recordsTable(rows);
                StataData.Options opt = new StataData.Options();
                opt.allString = a.flag("allstring");
                opt.dates = !a.flag("nodates");
                long n = StataData.write(t, opt);
                Out.local("_ctoapi_n", n);
                Out.local("_ctoapi_k", t.ncol());
                break;
            }
            default: throw new ApiException("unknown record subcommand " + sub);
        }
    }

    /** Records come as {recordId, values:{...}, modifiedAt}: lift the values to columns. */
    static Table recordsTable(List<Object> rows) {
        Table t = Table.fromObjects(rows);
        t.stripPrefix("values_");
        t.renameColumn("recordId", "_recordid");
        t.renameColumn("modifiedAt", "_modifiedat");
        // put the dataset's own columns first
        List<String> order = new ArrayList<>();
        for (String c : t.columns) if (!c.startsWith("_")) order.add(c);
        for (String c : t.columns) if (c.startsWith("_")) order.add(c);
        return t.select(order);
    }

    private static void showRecord(Object o) {
        Map<String, Object> m = Json.asObject(o);
        if (m == null) { Out.line("{res}" + Out.smclSafe(Json.write(o))); return; }
        Map<String, Object> vals = Json.asObject(m.get("values"));
        if (vals == null) vals = m;
        Out.line("{txt}Record {res}" + Out.smclSafe(Json.scalarText(m.getOrDefault("recordId", ""))));
        for (Map.Entry<String, Object> e : vals.entrySet()) {
            String t = e.getValue() == null || e.getValue() == Json.NULL ? "" : Json.scalarText(e.getValue());
            Out.line(String.format("{txt}  %-20s ", Out.smclSafe(e.getKey()))
                    + (t == null || t.isEmpty() ? "{txt}(empty)" : "{res}" + Out.smclSafe(t)));
        }
    }

    /** values("field=value" ...) -> {"field":"value"}; dataset values are text. */
    private static LinkedHashMap<String, Object> values(Args a) throws ApiException {
        LinkedHashMap<String, Object> m = new LinkedHashMap<>();
        for (String kv : a.all("value")) {
            int e = kv.indexOf('=');
            if (e <= 0) throw new ApiException("values() entries must look like \"field=value\"");
            m.put(kv.substring(0, e).trim(), kv.substring(e + 1));
        }
        if (m.isEmpty()) throw new ApiException("values() is required, e.g. values(\"id=H001\" \"label=Household 1\")");
        return m;
    }

    // =================================================================== helpers

    static Object readJsonFile(String file) throws ApiException {
        try {
            String s = new String(Files.readAllBytes(Main.path(file)), java.nio.charset.StandardCharsets.UTF_8);
            return Json.parse(s);
        } catch (IOException e) {
            throw new ApiException(0, "could not read " + file, 601);
        } catch (IllegalArgumentException e) {
            throw new ApiException(0, file + " is not valid JSON: " + Out.smclSafe(e.getMessage()), 198);
        }
    }

    static String word(String count, String one, String many) {
        return "1".equals(count) ? one : many;
    }

    static String num(Object o, String key) {
        String v = Json.getString(o, key);
        return v == null || v.isEmpty() ? "0" : v;
    }
}
