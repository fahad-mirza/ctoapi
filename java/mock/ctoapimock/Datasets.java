package ctoapimock;

import ctoapimock.lib.Json;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static ctoapimock.MockServer.LOCK;
import static ctoapimock.MockServer.datasets;
import static ctoapimock.MockServer.err;
import static ctoapimock.MockServer.ok;
import static ctoapimock.MockServer.recordTimes;
import static ctoapimock.MockServer.records;

/** /api/v2/datasets... in the mock server. */
final class Datasets {

    private Datasets() {}

    static MockServer.Reply route(String method, List<String> s, Map<String, String> q, byte[] body, Multipart mp) {
        synchronized (LOCK) {
            // /api/v2/datasets
            if (s.size() == 1) {
                if (method.equals("GET")) {
                    int limit = MockServer.limitOf(q);
                    if (limit < 1 || limit > MockServer.maxLimit) return err(400, "Invalid limit value. Must be between 1 and 1000.");
                    List<Object> all = new ArrayList<>();
                    for (Map<String, Object> d : datasets.values()) all.add(withCounts(d));
                    return MockServer.page(all, q, limit, o -> Json.scalarText(Json.asObject(o).get("id")));
                }
                if (method.equals("POST")) {
                    Map<String, Object> in = Json.asObject(Json.parse(utf8(body)));
                    if (in == null || in.get("discriminator") == null) return err(400, "discriminator is required");
                    String d = Json.scalarText(in.get("discriminator"));
                    if (!List.of("CASES", "ENUMERATORS", "DATA").contains(d)) return err(400, "Invalid discriminator " + d);
                    String id = Json.scalarText(in.get("id"));
                    if (id.isEmpty()) return err(400, "Dataset ID is required");
                    if (datasets.containsKey(id)) return err(400, "A dataset with ID '" + id + "' already exists");
                    LinkedHashMap<String, Object> m = new LinkedHashMap<>(in);
                    Object lc = Json.get(in, "locationContext.parentGroupId");
                    // as on real servers (seen 28 Nov 2026): a new dataset must name its group
                    if (lc == null) return err(400, "Please specify which group the new dataset should be placed in.");
                    // also as on real servers: a unique field must be a column the dataset already has
                    String uf0 = in.get("uniqueRecordField") == null ? "" : Json.scalarText(in.get("uniqueRecordField"));
                    if (!uf0.isEmpty()) return err(400, "Sorry, the field \"" + uf0 + "\" doesn't exist in the dataset");
                    m.remove("locationContext");
                    m.put("groupId", lc == null ? new Json.Num("1") : lc);
                    m.put("createdOn", Instant.now().toString());
                    m.put("modifiedOn", Instant.now().toString());
                    m.put("status", "READY");
                    m.put("version", new Json.Num("1"));
                    datasets.put(id, m);
                    records.put(id, new LinkedHashMap<>()); seenFields.remove(id);
                    recordTimes.put(id, new LinkedHashMap<>());
                    return ok(withCounts(m));
                }
                return err(405, "Method not allowed");
            }
            // /api/v2/datasets/data/csv/{id}
            if (s.size() == 4 && s.get(1).equals("data") && s.get(2).equals("csv")) {
                String id = s.get(3);
                if (!datasets.containsKey(id)) return err(404, "Not found - Dataset does not exist");
                List<String> cols = fields(id);
                StringBuilder b = new StringBuilder(ctoapimock.lib.Csv.line(cols));
                for (Map<String, String> r : records.get(id).values()) {
                    List<String> vals = new ArrayList<>();
                    for (String c : cols) vals.add(r.getOrDefault(c, ""));
                    b.append(ctoapimock.lib.Csv.line(vals));
                }
                return MockServer.text(b.toString(), "text/csv");
            }
            String id = s.get(1);
            Map<String, Object> ds = datasets.get(id);
            if (ds == null) return err(404, "Dataset with specified ID does not exist.");
            if (s.size() == 2) {
                switch (method) {
                    case "GET": return ok(withCounts(ds));
                    case "PUT": {
                        Map<String, Object> in = Json.asObject(Json.parse(utf8(body)));
                        if (in.get("discriminator") != null && !Json.scalarText(in.get("discriminator")).equals(Json.scalarText(ds.get("discriminator")))) {
                            return err(400, "The dataset type cannot be changed after creation.");
                        }
                        String nuf = in.get("uniqueRecordField") == null ? null : Json.scalarText(in.get("uniqueRecordField"));
                        String ouf = ds.get("uniqueRecordField") == null ? null : Json.scalarText(ds.get("uniqueRecordField"));
                        if (nuf != null && !nuf.equals(ouf)) {
                            if (!fields(id).contains(nuf)) return err(400, "Sorry, the field \"" + nuf + "\" doesn't exist in the dataset");
                            // re-key the records by the new unique field
                            LinkedHashMap<String, Map<String, String>> rk = new LinkedHashMap<>();
                            LinkedHashMap<String, String> tk = new LinkedHashMap<>();
                            for (Map.Entry<String, ? extends Map<String, String>> r : records.get(id).entrySet()) {
                                String k = r.getValue().getOrDefault(nuf, r.getKey());
                                rk.put(k, r.getValue());
                                tk.put(k, recordTimes.get(id).get(r.getKey()));
                            }
                            records.get(id).clear(); records.get(id).putAll((Map) rk);
                            recordTimes.get(id).clear(); recordTimes.get(id).putAll(tk);
                        }
                        for (Map.Entry<String, Object> e : in.entrySet()) {
                            if (e.getKey().equals("locationContext")) ds.put("groupId", Json.get(in, "locationContext.parentGroupId"));
                            else ds.put(e.getKey(), e.getValue());
                        }
                        ds.put("modifiedOn", Instant.now().toString());
                        ds.put("version", new Json.Num(Integer.toString(Integer.parseInt(Json.scalarText(ds.get("version"))) + 1)));
                        return ok(withCounts(ds));
                    }
                    case "DELETE":
                        datasets.remove(id); records.remove(id); recordTimes.remove(id); seenFields.remove(id);
                        return ok(Json.obj("success", true));
                    default: return err(405, "Method not allowed");
                }
            }
            String sub = s.get(2);
            if (sub.equals("purge") && method.equals("POST")) {
                records.get(id).clear(); recordTimes.get(id).clear();
                return ok(Json.obj("success", true));
            }
            String uniq = ds.get("uniqueRecordField") == null ? "id" : Json.scalarText(ds.get("uniqueRecordField"));
            if (sub.equals("record")) {
                String rid = q.get("recordId");
                if (rid == null || rid.isEmpty()) return err(400, "Record ID cannot be null or empty");
                Map<String, String> rec = records.get(id).get(rid);
                switch (method) {
                    case "GET":
                        if (rec == null) return err(404, "Record does not exist");
                        return ok(recordJson(id, rid));
                    case "DELETE":
                        if (rec == null) return err(404, "Record does not exist");
                        records.get(id).remove(rid); recordTimes.get(id).remove(rid);
                        return ok(Json.obj("success", true));
                    case "PUT":
                    case "PATCH": {
                        if (rec == null && method.equals("PUT")) return err(404, "Record does not exist");
                        Map<String, Object> in = Json.asObject(Json.parse(utf8(body)));
                        LinkedHashMap<String, String> nr = rec == null ? new LinkedHashMap<>() : new LinkedHashMap<>(rec);
                        for (Map.Entry<String, Object> e : in.entrySet()) nr.put(e.getKey(), Json.scalarText(e.getValue()));
                        nr.put(uniq, rid);
                        records.get(id).put(rid, nr);
                        recordTimes.get(id).put(rid, Instant.now().toString());
                        return ok(recordJson(id, rid));
                    }
                    default: return err(405, "Method not allowed");
                }
            }
            if (sub.equals("records") && s.size() == 3) {
                if (method.equals("POST")) {
                    Map<String, Object> in = Json.asObject(Json.parse(utf8(body)));
                    String rid = in == null ? "" : Json.scalarText(in.get(uniq));
                    if (rid.isEmpty()) return err(400, "Missing unique record field '" + uniq + "'");
                    if (records.get(id).containsKey(rid)) return err(400, "A record with ID '" + rid + "' already exists");
                    LinkedHashMap<String, String> nr = new LinkedHashMap<>();
                    for (Map.Entry<String, Object> e : in.entrySet()) nr.put(e.getKey(), Json.scalarText(e.getValue()));
                    records.get(id).put(rid, nr);
                    recordTimes.get(id).put(rid, Instant.now().toString());
                    return ok(recordJson(id, rid));
                }
                if (method.equals("GET")) {
                    if (q.containsKey("modifiedAt.gt") && q.containsKey("modifiedAt.gte"))
                        return err(400, "Conflicting modifiedAt filters: cannot use both gt and gte together.");
                    List<Object> all = new ArrayList<>();
                    for (String rid : records.get(id).keySet()) {
                        String t = recordTimes.get(id).get(rid);
                        if (q.containsKey("modifiedAt.gt") && t.compareTo(q.get("modifiedAt.gt")) <= 0) continue;
                        if (q.containsKey("modifiedAt.gte") && t.compareTo(q.get("modifiedAt.gte")) < 0) continue;
                        if (q.containsKey("modifiedAt.lt") && t.compareTo(q.get("modifiedAt.lt")) >= 0) continue;
                        if (q.containsKey("modifiedAt.lte") && t.compareTo(q.get("modifiedAt.lte")) > 0) continue;
                        all.add(recordJson(id, rid));
                    }
                    int limit = MockServer.limitOf(q);
                    if (limit < 1 || limit > MockServer.maxLimit) return err(400, "Invalid limit value. Must be between 1 and 1000.");
                    return MockServer.page(all, q, limit, o -> Json.scalarText(Json.asObject(o).get("recordId")));
                }
            }
            if (sub.equals("records") && s.size() == 4 && s.get(3).equals("search") && method.equals("POST")) {
                Map<String, Object> in = body.length == 0 ? Json.obj() : Json.asObject(Json.parse(utf8(body)));
                List<Object> all = new ArrayList<>();
                for (String rid : records.get(id).keySet()) {
                    Map<String, String> r = records.get(id).get(rid);
                    boolean keep = true;
                    List<Object> fl = Json.asArray(in.get("filters"));
                    if (fl != null) for (Object fo : fl) {
                        Map<String, Object> f = Json.asObject(fo);
                        String field = Json.scalarText(f.get("field")), op = Json.scalarText(f.get("operator")), val = Json.scalarText(f.get("value"));
                        String v = field.equals("modifiedAt") ? recordTimes.get(id).get(rid) : r.getOrDefault(field, "");
                        if (!field.equals("modifiedAt") && !(op.equals("eq") || op.equals("contains"))) {
                            return MockServer.err(400, "Column filters support eq and contains only");
                        }
                        if (!MockServer.matches(v, op, val)) keep = false;
                    }
                    if (!keep) continue;
                    Map<String, Object> rj = recordJson(id, rid);
                    List<Object> fields = Json.asArray(in.get("fields"));
                    if (fields != null) {
                        LinkedHashMap<String, Object> vals = new LinkedHashMap<>();
                        for (Object k : fields) vals.put(k.toString(), r.getOrDefault(k.toString(), ""));
                        rj.put("values", vals);
                    }
                    all.add(rj);
                }
                int limit = MockServer.limitOf(q);
                if (limit < 1 || limit > MockServer.maxLimit) return err(400, "Invalid limit value. Must be between 1 and 1000.");
                return MockServer.page(all, q, limit, o -> Json.scalarText(Json.asObject(o).get("recordId")));
            }
            if (sub.equals("records") && s.size() == 4 && s.get(3).equals("upload") && method.equals("POST")) {
                if (mp == null || mp.file("file") == null) return err(400, "Invalid file type or data");
                String mode = "append", join = null;
                String meta = mp.text("metadata");
                if (meta != null) {
                    Map<String, Object> mo = Json.asObject(Json.parse(meta));
                    if (mo.get("uploadMode") != null) mode = Json.scalarText(mo.get("uploadMode"));
                    if (mo.get("joiningField") != null) join = Json.scalarText(mo.get("joiningField"));
                }
                if (!List.of("append", "merge", "clear").contains(mode)) return err(500, "Invalid uploadMode: " + mode);
                if (mode.equals("merge") && join == null) return err(400, "Please specify the unique field to use for merging.");
                ctoapimock.lib.Table t = ctoapimock.lib.Csv.parse(utf8(mp.file("file")));
                if (mode.equals("clear")) { records.get(id).clear(); recordTimes.get(id).clear(); }
                List<String> before = fields(id);
                int added = 0, updated = 0, trunc = 0;
                String key = mode.equals("merge") ? join : uniq;
                int ki = t.indexOf(key);
                for (int r = 0; r < t.nrow(); r++) {
                    LinkedHashMap<String, String> rec = new LinkedHashMap<>();
                    for (int c = 0; c < t.ncol(); c++) {
                        String v = t.get(r, c);
                        if (v.length() > 255) { v = v.substring(0, 255); trunc++; }
                        rec.put(t.columns.get(c), v);
                    }
                    String rid = ki >= 0 ? t.get(r, ki) : "row" + (records.get(id).size() + 1);
                    if (records.get(id).containsKey(rid) && !mode.equals("append")) {
                        records.get(id).get(rid).putAll(rec);
                        updated++;
                    } else if (records.get(id).containsKey(rid)) {
                        continue;   // append skips existing IDs
                    } else {
                        records.get(id).put(rid, rec);
                        added++;
                    }
                    recordTimes.get(id).put(rid, Instant.now().toString());
                }
                int newCols = 0;
                for (String c : t.columns) if (!before.contains(c)) newCols++;
                return ok(Json.obj("rowsAdded", num(added), "rowsUpdated", num(updated), "columnsAdded", num(newCols),
                        "valuesTruncated", num(trunc), "errorMessages", new ArrayList<Object>()));
            }
            return err(404, "Not found");
        }
    }

    static Json.Num num(int i) { return new Json.Num(Integer.toString(i)); }

    /** Columns a dataset has had; a real server keeps them after purge (seen 28 Nov 2026). */
    static final Map<String, List<String>> seenFields = new java.util.HashMap<>();

    static List<String> fields(String id) {
        List<String> cols = seenFields.computeIfAbsent(id, k -> new ArrayList<>());
        for (Map<String, String> r : records.get(id).values()) for (String k : r.keySet()) if (!cols.contains(k)) cols.add(k);
        if (cols.isEmpty()) return new ArrayList<>(List.of("id"));
        return new ArrayList<>(cols);
    }

    static Map<String, Object> withCounts(Map<String, Object> d) {
        LinkedHashMap<String, Object> m = new LinkedHashMap<>(d);
        String id = Json.scalarText(d.get("id"));
        m.put("totalRecords", num(records.containsKey(id) ? records.get(id).size() : 0));
        m.put("fieldNames", String.join(",", fields(id)));
        return m;
    }

    static Map<String, Object> recordJson(String id, String rid) {
        LinkedHashMap<String, Object> v = new LinkedHashMap<>(records.get(id).get(rid));
        return Json.obj("recordId", rid, "values", v, "modifiedAt", recordTimes.get(id).get(rid));
    }

    static String utf8(byte[] b) { return new String(b, StandardCharsets.UTF_8); }
}
