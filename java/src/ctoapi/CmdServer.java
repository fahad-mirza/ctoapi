package ctoapi;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** ctoapi server ... (v1 server settings and export file list) and ctoapi request (any endpoint). */
final class CmdServer {

    private CmdServer() {}

    static void server(Args a) throws ApiException {
        String sub = a.need("sub", "a subcommand").toLowerCase();
        switch (sub) {
            case "linebreak": {
                // POST sets the replacement (v=...), DELETE removes it and clears cached exports
                if (a.flag("clear")) {
                    Http.send(Http.delete(Api.V1_LINEBREAK));
                    Out.line("{txt}Line breaks inside answers are kept again in CSV downloads");
                } else {
                    String v = a.get("value", "");
                    Http.Req r = Http.post(Api.V1_LINEBREAK);
                    r.query.put("v", v);   // an empty value is allowed: line breaks are removed
                    Http.send(r);
                    Out.line("{txt}Line breaks inside answers will be replaced with {res}\"" + Out.smclSafe(v) + "\""
                            + "{txt} in CSV downloads (for data that arrives from now on)");
                }
                break;
            }
            case "exports": {
                String form = a.need("form", "a form ID");
                String txt = Http.send(Http.get(Api.V1_CSV_FILES + Http.seg(form))).text();
                int n = 0;
                StringBuilder all = new StringBuilder();
                for (String line : txt.split("\\r?\\n")) {
                    if (line.trim().isEmpty()) continue;
                    n++;
                    Out.line("{txt}  " + Out.smclSafe(line.trim()));
                    if (all.length() > 0) all.append(' ');
                    all.append(line.trim());
                }
                Out.local("_ctoapi_urls", all.toString());
                Out.local("_ctoapi_n", n);
                List<String> reps = CmdData.discoverRepeatsFromText(txt, form);
                Out.local("_ctoapi_repeats", String.join(" ", reps));
                break;
            }
            default: throw new ApiException("unknown server subcommand " + sub);
        }
    }

    /**
     * ctoapi request METHOD path: call any endpoint directly, for anything the other
     * commands do not cover (or that SurveyCTO adds later). Query values are given as
     * query("k=v"), a JSON body as body(file) or json(text), and the reply can be saved.
     */
    static void request(Args a) throws ApiException {
        String method = a.need("method", "a method").toUpperCase();
        String path = a.need("path", "a path");
        // the path only: requests always go to the connected server, never to an address given here
        if (path.contains("://") || path.startsWith("//")) throw new ApiException("give the path only, e.g. /api/v2/forms/ids");
        if (!path.startsWith("/")) path = "/" + path;
        Http.Req r = new Http.Req(method, path);
        for (String kv : a.all("query")) {
            int e = kv.indexOf('=');
            if (e <= 0) throw new ApiException("query() entries must look like \"name=value\"");
            r.query.put(kv.substring(0, e), kv.substring(e + 1));
        }
        for (String kv : a.all("header")) {
            int e = kv.indexOf('=');
            if (e > 0) r.headers.put(kv.substring(0, e), kv.substring(e + 1));
        }
        if (a.has("body")) r.json(CmdDataset.readJsonFile(a.get("body")));
        else if (a.has("json")) {
            try { r.json(Json.parse(a.get("json"))); }
            catch (IllegalArgumentException e) { throw new ApiException("json() is not valid JSON: " + Out.smclSafe(e.getMessage())); }
        }
        if (a.has("file")) {
            Path f = Main.path(a.get("file"));
            try {
                Http.Multipart m = new Http.Multipart().file(a.get("filepart", "file"), f.getFileName().toString(),
                        "application/octet-stream", Files.readAllBytes(f));
                r.multipart(m);
            } catch (IOException e) {
                throw new ApiException(0, "could not read " + f, 601);
            }
        }
        Path save = a.has("saving") ? Main.path(a.get("saving")) : null;
        if (save != null) { r.save(save); Safety.noteSynced(save, "server replies"); }
        Http.Response resp = Http.send(r);
        Out.local("_ctoapi_http", resp.status);
        if (save != null) {
            Out.line("{txt}HTTP {res}" + resp.status + "{txt}; reply saved to {res}" + Out.smclSafe(save.toAbsolutePath().toString().replace('\\', '/')));
            return;
        }
        String txt = resp.text();
        Out.local("_ctoapi_body", txt.length() > 1_000_000 ? txt.substring(0, 1_000_000) : txt);
        Out.line("{txt}HTTP {res}" + resp.status + "{txt}, " + resp.body.length + " bytes"
                + (resp.contentType.isEmpty() ? "" : " (" + Out.smclSafe(resp.contentType) + ")"));
        if (!a.flag("noshow") && txt.length() > 0) {
            String show = txt.length() > 3000 ? txt.substring(0, 3000) + "\n... (" + txt.length() + " characters in r(body))" : txt;
            for (String line : show.split("\\r?\\n")) Out.line("{res}" + Out.smclSafe(line));
        }
        if (a.flag("load")) {
            // put a JSON list (or a paged {"data":[...]} reply) or CSV text into memory
            Table t;
            String trimmed = txt.trim();
            if (trimmed.startsWith("[") || trimmed.startsWith("{")) {
                Object o;
                try { o = Json.parse(trimmed); }
                catch (IllegalArgumentException e) { throw new ApiException(0, "the reply is not valid JSON, so it cannot be loaded: " + Out.smclSafe(e.getMessage()), 692); }
                List<Object> arr = Json.asArray(o);
                if (arr == null) arr = Json.asArray(Json.get(o, "data"));
                if (arr == null) arr = java.util.Collections.singletonList(o);
                t = Table.fromObjects(arr);
            } else {
                t = Csv.parse(txt);
            }
            long n = StataData.write(t, new StataData.Options());
            Out.local("_ctoapi_n", n);
        }
    }
}
