package ctoapi;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * ctoapi data: form submissions in any of the formats the API offers.
 *
 *   json         v2 POST/GET /api/v2/forms/data/wide/json/{formID}  (date, r, private_key)
 *   widecsv      v1 GET /api/v1/forms/data/wide/csv/{formID}        (r)
 *   longcsv      v1 GET /api/v1/forms/data/csv/{formID}[/{repeat}]  (r)
 *   submissions  v2 GET /api/v2/forms/{formID}/submissions, POST .../submissions/search,
 *                or multipart POST .../submissions for encrypted forms (paged)
 */
final class CmdData {

    private CmdData() {}

    static void data(Args a) throws ApiException {
        String form = a.need("form", "a form ID");
        String format = a.get("format", "json").toLowerCase();
        StataData.Options opt = new StataData.Options();
        opt.allString = a.flag("allstring");
        opt.dates = !a.flag("nodates");
        if (a.has("nameform")) {   // the form decides which columns are repeat copies, options, GPS parts
            try {
                opt.form = FormDef.read(a.get("nameform"), "", CmdForm.kinds("skip repeat"), 1);
            } catch (ApiException e) {
                Out.note("the form definition could not be read for naming (" + e.getMessage() + "); names are chosen without it");
            }
        }
        if (a.has("names")) opt.preset = Names.readMap(Main.path(a.get("names")));

        Table t;
        switch (format) {
            case "json": t = wideJson(a, form); break;
            case "v1json": t = v1Json(a, form); break;
            case "widecsv": t = csv(a, Api.V1_WIDE_CSV + Http.seg(form)); break;
            case "longcsv": t = longCsv(a, form); break;
            case "submissions": t = submissions(a, form); break;
            default: throw new ApiException("format() must be json, widecsv, longcsv, submissions or v1json");
        }

        Out.local("_ctoapi_server", Session.server);
        if (a.flag("rawonly")) {      // export(): the server's file is saved; nothing is loaded
            Out.local("_ctoapi_n", t.nrow());
            return;
        }
        long n = StataData.write(t, opt);
        Out.local("_ctoapi_n", n);
        if (!StataData.lastRenamed.isEmpty()) {
            Out.local("_ctoapi_renamed", String.join(" ", StataData.lastRenamed));
            Out.local("_ctoapi_k_renamed", StataData.lastRenamed.size());
        }
        Out.local("_ctoapi_k", t.ncol());
        String last = lastSubmission(t);
        if (last != null) Out.local("_ctoapi_last", last);
    }

    // ------------------------------------------------------------ wide JSON

    private static Table wideJson(Args a, String form) throws ApiException {
        String since = a.get("since", "0");
        String review = reviewParam(a);
        Http.Response resp;
        if (a.has("key")) {
            Http.Multipart m = new Http.Multipart().file("private_key", "private_key.pem",
                    "application/x-pem-file", readKey(a.get("key")));
            resp = Http.send(Http.post(Api.WIDE_JSON + Http.seg(form))
                    .q("date", since).q("r", review).multipart(m).safeToRetry().streamed());
        } else {
            try {
                resp = Http.send(Http.get(Api.WIDE_JSON + Http.seg(form))
                        .q("date", since).q("r", review).streamed());
            } catch (ApiException e) {
                if (e.status != 405) throw e;
                // servers that only accept POST on the v2 path
                resp = Http.send(Http.post(Api.WIDE_JSON + Http.seg(form))
                        .q("date", since).q("r", review).safeToRetry().streamed());
            }
        }
        saveRaw(a, resp);
        return jsonTable(resp);
    }

    /** Legacy GET /api/v1/forms/data/wide/json/{formID} (r, date; no encrypted forms). */
    private static Table v1Json(Args a, String form) throws ApiException {
        if (a.has("key")) throw new ApiException("format(v1json) cannot decrypt; use format(json) with key()");
        Http.Response resp = Http.send(Http.get(Api.V1_WIDE_JSON + Http.seg(form))
                .q("date", a.get("since", "0")).q("r", reviewParam(a)).streamed());
        saveRaw(a, resp);
        return jsonTable(resp);
    }

    // ------------------------------------------------------------ CSV

    private static Table csv(Args a, String path) throws ApiException {
        Http.Response resp = Http.send(Http.get(path).q("r", reviewParam(a)).streamed());
        saveRaw(a, resp);
        return csvTable(resp);
    }

    private static Table longCsv(Args a, String form) throws ApiException {
        String repeat = a.get("repeat");
        if (repeat != null) {
            return csv(a, Api.V1_LONG_CSV + Http.seg(form) + "/" + Http.seg(repeat));
        }
        Table main = csv(a, Api.V1_LONG_CSV + Http.seg(form));
        if (a.flag("findrepeats")) {
            List<String> reps = discoverRepeats(form);
            Out.local("_ctoapi_repeats", String.join(" ", reps));
        }
        return main;
    }

    /** Repeat-group names from the list of CSV export file URLs (one URL per file). */
    static List<String> discoverRepeats(String form) throws ApiException {
        String txt = Http.send(Http.get(Api.V1_CSV_FILES + Http.seg(form))).text();
        return discoverRepeatsFromText(txt, form);
    }

    static List<String> discoverRepeatsFromText(String txt, String form) {
        LinkedHashSet<String> out = new LinkedHashSet<>();
        String marker = "/" + form + "/";
        for (String line : txt.split("\\r?\\n")) {
            String u = line.trim();
            if (u.isEmpty()) continue;
            int q = u.indexOf('?');
            if (q >= 0) u = u.substring(0, q);
            int i = u.lastIndexOf(marker);
            if (i < 0) continue;
            String rest = u.substring(i + marker.length());
            if (rest.isEmpty() || rest.contains("/")) continue;
            out.add(java.net.URLDecoder.decode(rest, StandardCharsets.UTF_8));
        }
        return new ArrayList<>(out);
    }

    // ------------------------------------------------------------ v2 submissions (paged)

    private static Table submissions(Args a, String form) throws ApiException {
        List<Object> filters = new ArrayList<>();
        for (String f : a.all("filter")) filters.add(parseFilter(f));
        String since = a.get("since", "0");
        if (!"0".equals(since)) {
            long sec;
            try { sec = Long.parseLong(since.trim()); }
            catch (NumberFormatException e) { throw new ApiException("since() was not understood as a date and time"); }
            filters.add(Json.obj("field", "submissionDate", "operator", "gt", "value", Instant.ofEpochSecond(sec).toString()));
        }
        List<String> rv = a.words("review");
        if (!rv.isEmpty()) {
            List<String> up = new ArrayList<>();
            for (String s : rv) up.add(s.toUpperCase());
            filters.add(Json.obj("field", "reviewStatus", "operator", "in", "value", String.join(",", up)));
        }
        List<String> fields = a.words("fields");
        LinkedHashMap<String, Object> search = new LinkedHashMap<>();
        if (!filters.isEmpty()) search.put("filters", filters);
        if (!fields.isEmpty()) search.put("fields", new ArrayList<Object>(fields));

        String base = Api.FORMS + Http.seg(form) + "/submissions";
        Http.Req r;
        if (a.has("key")) {
            Http.Multipart m = new Http.Multipart().file("private_key", "private_key.pem",
                    "application/x-pem-file", readKey(a.get("key")));
            if (!search.isEmpty()) m.text("search", Json.write(search));
            r = Http.post(base).multipart(m);
        } else if (search.isEmpty()) {
            r = Http.get(base);
        } else {
            r = Http.post(base + "/search").json(search);
        }
        r.q("orderBy", a.get("orderby", "completionDate"));
        r.q("orderByDirection", a.get("direction", "ASC").toUpperCase());

        List<Object> rows = pagesWithFallback(r, new Out.Progress("submissions"));
        if (a.has("raw")) saveRaw(a, Json.write(rows).getBytes(StandardCharsets.UTF_8));
        return Table.fromObjects(rows);
    }

    /** Page size: try the documented maximum; fall back if this licence allows fewer. */
    static List<Object> pagesWithFallback(Http.Req r, Out.Progress p) throws ApiException {
        try {
            return Http.allPages(r, 1000, p);
        } catch (ApiException e) {
            if (e.status != 400 || !String.valueOf(e.getMessage()).toLowerCase().contains("limit")) throw e;
            Out.note("the server allows fewer than 1000 rows per page; using 100");
            return Http.allPages(r, 100, p);
        }
    }

    /** "field operator value" -> {"field":..,"operator":..,"value":..} */
    static Map<String, Object> parseFilter(String f) throws ApiException {
        String s = f.trim();
        String[] p = s.split("\\s+", 3);
        if (p.length < 3) throw new ApiException("filter(\"" + f + "\") must look like \"field operator value\", e.g. \"reviewStatus eq APPROVED\"");
        String op = p[1].toLowerCase();
        switch (op) {
            case "=": case "==": op = "eq"; break;
            case ">": op = "gt"; break;
            case ">=": op = "gte"; break;
            case "<": op = "lt"; break;
            case "<=": op = "lte"; break;
            default: break;
        }
        String v = p[2];
        if (v.length() >= 2 && v.startsWith("\"") && v.endsWith("\"")) v = v.substring(1, v.length() - 1);
        return Json.obj("field", p[0], "operator", op, "value", v);
    }

    // ------------------------------------------------------------ helpers

    static String reviewParam(Args a) {
        List<String> w = a.words("review");
        if (w.isEmpty()) return null;
        List<String> low = new ArrayList<>();
        for (String s : w) low.add(s.toLowerCase());
        return String.join(",", low);
    }

    static byte[] readKey(String file) throws ApiException {
        try {
            byte[] b = Files.readAllBytes(Main.path(file));
            if (b.length > 50 * 1024) throw new ApiException("the private key file is larger than 50KB, the server's limit");
            if (b.length == 0) throw new ApiException("the private key file is empty");
            return b;
        } catch (IOException e) {
            throw new ApiException(0, "could not read the private key file " + file, 601);
        }
    }

    /** The JSON reply as a table, parsed as it is read; the temporary file is removed. */
    static Table jsonTable(Http.Response resp) throws ApiException {
        Table.Builder b = new Table.Builder();
        try {
            JsonStream.eachElement(resp.reader(), b::add);
        } finally {
            resp.discard();
        }
        return b.build();
    }

    /** The CSV reply as a table; the temporary file is removed. */
    static Table csvTable(Http.Response resp) throws ApiException {
        try {
            return Csv.parse(resp.reader());
        } catch (java.io.InterruptedIOException e) {
            throw new ApiException.Break();
        } catch (IOException e) {
            throw new ApiException(0, "could not read the server's reply: " + e.getMessage(), 692);
        } finally {
            resp.discard();
        }
    }

    /** raw(): keep a copy of the reply exactly as the server sent it (decompressed). */
    static void saveRaw(Args a, Http.Response resp) throws ApiException {
        if (!a.has("raw")) return;
        if (resp.file == null) { saveRaw(a, resp.body); return; }
        Path p = Main.path(a.get("raw"));
        Safety.noteSynced(p, "downloaded submissions");
        try {
            Files.copy(resp.file, p, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new ApiException(0, "could not write " + p, 603);
        }
    }

    static void saveRaw(Args a, byte[] body) throws ApiException {
        if (!a.has("raw") || body == null) return;
        Path p = Main.path(a.get("raw"));
        Safety.noteSynced(p, "downloaded submissions");
        try {
            Files.write(p, body);
        } catch (IOException e) {
            throw new ApiException(0, "could not write " + p, 603);
        }
    }

    /** Latest SubmissionDate as Unix seconds, ready for the next since(). */
    static String lastSubmission(Table t) {
        int c = t.indexOf("SubmissionDate");
        if (c < 0) c = t.indexOf("submissionDate");
        if (c < 0) return null;
        double best = Double.NaN;
        for (int r = 0; r < t.nrow(); r++) {
            String v = t.get(r, c);
            if (v.isEmpty()) continue;
            double tc = StataData.parseDate(v, StataData.Kind.DATETIME);
            if (!Double.isNaN(tc) && (Double.isNaN(best) || tc > best)) best = tc;
        }
        if (Double.isNaN(best)) return null;
        return Long.toString((long) ((best - StataData.TC_OFFSET_MS) / 1000));
    }
}
