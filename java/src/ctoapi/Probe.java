package ctoapi;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Test-kit probe (not a documented command): can a script fetch a form's definition?
 * The REST API has no endpoint for form definitions; two other routes exist on SurveyCTO servers:
 *
 *   OpenRosa    GET /formList and /forms/{id}/xml      (the blank-form download SurveyCTO Collect uses)
 *   console     GET /index.html for a security token, POST /login, then with the session cookie
 *               GET /forms/{id}/files (lists the deployed .xlsx and earlier versions) and its download link
 *
 * Each route is tried and reported (worked / refused with the HTTP status); nothing is kept.
 * Used by realserver/ctoapi_realserver_test.do to decide whether ctoapi can read form definitions
 * from the server.
 */
final class Probe {

    private Probe() {}

    static final class R {
        int status; byte[] body; Map<String, List<String>> headers;
        String text() { return new String(body, StandardCharsets.UTF_8); }
        String header(String n) {
            for (Map.Entry<String, List<String>> e : headers.entrySet())
                if (e.getKey() != null && e.getKey().equalsIgnoreCase(n) && !e.getValue().isEmpty()) return e.getValue().get(0);
            return null;
        }
        List<String> all(String n) {
            List<String> l = new ArrayList<>();
            for (Map.Entry<String, List<String>> e : headers.entrySet())
                if (e.getKey() != null && e.getKey().equalsIgnoreCase(n)) l.addAll(e.getValue());
            return l;
        }
    }

    static HttpClient client;
    static final Map<String, String> cookies = new LinkedHashMap<>();
    static String user, pass, digest;
    static int nc;

    /** Wipe the probe's copy of the login (at connect and disconnect). */
    static synchronized void forget() {
        user = null; pass = null; digest = null; nc = 0;
        cookies.clear();
        client = null;
    }

    static void run(Args a) throws ApiException {
        if (!Session.isConnected()) throw new ApiException(0, "not connected; run ctoapi connect first", 198);
        if (!Session.authValue.startsWith("Basic ")) throw new ApiException("the probe needs a username and password login");
        String up = new String(Base64.getDecoder().decode(Session.authValue.substring(6)), StandardCharsets.UTF_8);
        user = up.substring(0, up.indexOf(':'));
        pass = up.substring(up.indexOf(':') + 1);
        String form = a.need("form", "a form ID");
        String base = Session.baseUrl;
        Tls.guard();
        client = Http.newClient();
        cookies.clear();
        digest = null;
        Map<String, String[]> res = new LinkedHashMap<>();   // route -> {result, detail}

        // ---------------------------------------------------------------- OpenRosa (password only)
        try {
            R r = openRosa(base + "/formList");
            String t = r.text();
            if (r.status == 200 && t.contains("<xforms")) {
                int n = t.split("<formID>", -1).length - 1;
                boolean has = t.contains("<formID>" + form + "</formID>");
                res.put("formlist", new String[] {"ok", n + " forms listed" + (has ? "" : "; " + form + " not among them")
                        + " (" + (digest != null ? "digest" : "basic") + " login)"});
            } else res.put("formlist", fail(r));
        } catch (IOException e) { res.put("formlist", new String[] {"error", e.getMessage()}); }

        try {
            R r = openRosa(base + "/forms/" + seg(form) + "/xml");
            String t = r.text();
            if (r.status == 200 && (t.contains("<h:html") || t.contains("xforms"))) {
                Matcher v = Pattern.compile("<instance>\\s*<[^>]*\\sversion=\"([^\"]*)\"").matcher(t);
                res.put("xml", new String[] {"ok", Out.num(r.body.length) + " bytes" + (v.find() ? ", version " + v.group(1) : "")});
            } else res.put("xml", fail(r));
        } catch (IOException e) { res.put("xml", new String[] {"error", e.getMessage()}); }

        // ---------------------------------------------------------------- console: password only, no session
        try {
            R r = get(base + "/forms/" + seg(form) + "/files?t=" + System.currentTimeMillis(), null, true);
            res.put("nosession", r.status == 200 && r.text().contains("deployedGroupFiles")
                    ? new String[] {"ok", "works without a console login"} : fail(r));
        } catch (IOException e) { res.put("nosession", new String[] {"error", e.getMessage()}); }

        // ---------------------------------------------------------------- console login
        String token = null;
        try {
            R r = get(base + "/index.html", null, false);
            token = r.header("X-csrf-token");
            if (token == null) { r = get(base + "/", null, false); token = r.header("X-csrf-token"); }
            if (token == null) res.put("token", new String[] {"refused", "no security token in the reply (HTTP " + r.status + ")"});
            else res.put("token", new String[] {"ok", "security token received"});
        } catch (IOException e) { res.put("token", new String[] {"error", e.getMessage()}); }

        boolean session = false;
        if (token != null) {
            try {
                String body = "username=" + enc(user) + "&password=" + enc(pass) + "&csrf_token=" + enc(token);
                HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(base + "/login?spring-security-redirect=%2F"))
                        .timeout(Duration.ofSeconds(60))
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .header("X-csrf-token", token)
                        .POST(HttpRequest.BodyPublishers.ofString(body));
                R r = send(b);
                String loc = r.header("Location");
                String nt = r.header("X-csrf-token");
                if (nt != null) token = nt;
                boolean bad = loc != null && (loc.contains("error") || loc.contains("login"));
                if ((r.status == 302 || r.status == 303 || r.status == 200) && !bad && cookies.containsKey("JSESSIONID")) {
                    session = true;
                    res.put("login", new String[] {"ok", "HTTP " + r.status + (loc == null ? "" : ", sent on to " + shortLoc(loc))});
                } else {
                    res.put("login", new String[] {"refused", "HTTP " + r.status + (loc == null ? "" : ", sent on to " + shortLoc(loc))
                            + (cookies.containsKey("JSESSIONID") ? "" : ", no session cookie")});
                }
            } catch (IOException e) { res.put("login", new String[] {"error", e.getMessage()}); }
        }

        String link = null;
        if (session) {
            try {
                R r = get(base + "/forms/" + seg(form) + "/files?t=" + System.currentTimeMillis(), token, false);
                if (r.status == 200 && r.text().contains("deployedGroupFiles")) {
                    Object j = Json.parse(r.text());
                    link = Json.getString(j, "deployedGroupFiles.definitionFile.downloadLink");
                    String ver = Json.getString(j, "deployedGroupFiles.definitionFile.formVersion");
                    List<Object> prev = Json.asArray(Json.get(j, "previousDefinitionFiles"));
                    String xmlLink = Json.getString(j, "deployedGroupFiles.xmlDefinitionFile.downloadLink");
                    res.put("files", new String[] {"ok", "version in use " + ver + ", "
                            + Out.n(prev == null ? 0 : prev.size(), "earlier version", "earlier versions")
                            + (xmlLink != null ? ", XML link given" : "")});
                } else res.put("files", fail(r));
            } catch (Exception e) { res.put("files", new String[] {"error", String.valueOf(e.getMessage())}); }

            if (link != null) {
                try {
                    R r = get(ServerForm.abs(link), token, false);
                    if (r.status == 200 && r.body.length > 4 && r.body[0] == 'P' && r.body[1] == 'K') {
                        // read in memory: nothing is written to disk
                        FormDef f = FormDef.read(Xlsx.read(r.body, "the form file"), "the form file", "", CmdForm.kinds("skip repeat"), 1);
                        int fields = 0;
                        for (FormDef.Item it : f.items) if (!it.isContainer()) fields++;
                        res.put("xlsx", new String[] {"ok", Out.num(r.body.length) + " bytes; read as a form: "
                                + fields + " fields, version " + f.version});
                    } else res.put("xlsx", r.status == 200 ? new String[] {"refused", "HTTP 200 but not an .xlsx file"} : fail(r));
                } catch (Exception e) {
                    res.put("xlsx", new String[] {"error", String.valueOf(e.getMessage())});
                }
            }

            try {
                R r = get(base + "/forms/" + seg(form) + "/design", token, false);
                res.put("design", r.status == 200 && r.text().contains("RowsAndColumns")
                        ? new String[] {"ok", "form as JSON (" + Out.num(r.body.length) + " bytes)"} : fail(r));
            } catch (IOException e) { res.put("design", new String[] {"error", e.getMessage()}); }
        }

        // ---------------------------------------------------------------- report
        String[][] rows = {
            {"formlist", "OpenRosa form list", "/formList"},
            {"xml", "OpenRosa form XML", "/forms/" + form + "/xml"},
            {"nosession", "File list, password only", "/forms/" + form + "/files"},
            {"token", "Console security token", "/index.html"},
            {"login", "Console login", "/login"},
            {"files", "File list, logged in", "/forms/" + form + "/files"},
            {"xlsx", "Form .xlsx download", "downloadLink"},
            {"design", "Form as JSON", "/forms/" + form + "/design"},
        };
        Out.title("ctoapi probe", "form definitions on " + Session.server, form);
        for (String[] row : rows) {
            String[] v = res.get(row[0]);
            String result = v == null ? "not tried" : v[0];
            String detail = v == null ? "an earlier step did not work" : v[1];
            detail = detail.replace('"', '\'').replace('`', '\'').replace('$', ' ').replace('\\', '/');
            String col = result.equals("ok") ? "{res}" : "{err}";
            if (v == null) col = "{txt}";
            List<String> parts = wrap(detail, 38);
            Out.line("{txt} " + Out.smclSafe(row[1]) + "{col 30}" + col + Out.smclSafe(result)
                    + "{txt}{col 41}" + Out.smclSafe(parts.get(0)));
            for (int i = 1; i < parts.size() && i < 3; i++) Out.line("{txt}{col 41}" + Out.smclSafe(parts.get(i)));
            Out.local("_ctoapi_probe_" + row[0], result);
            Out.local("_ctoapi_probe_" + row[0] + "_detail", detail);
        }
        Out.rule();
        forget();       // the probe's copy of the login and its console session are not kept
    }

    // ------------------------------------------------------------------ requests

    /** Split text into lines of at most w characters, at spaces where possible. */
    static List<String> wrap(String t, int w) {
        List<String> out = new ArrayList<>();
        String rest = t.trim();
        while (rest.length() > w) {
            int cut = rest.lastIndexOf(' ', w);
            if (cut < w / 2) cut = w;
            out.add(rest.substring(0, cut).trim());
            rest = rest.substring(cut).trim();
        }
        out.add(rest);
        return out;
    }

    static String seg(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20"); }
    static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }

    static String shortLoc(String loc) {
        try { URI u = URI.create(loc); return u.getRawPath() + (u.getRawQuery() == null ? "" : "?" + u.getRawQuery()); }
        catch (Exception e) { return loc; }
    }

    static String[] fail(R r) {
        String loc = r.header("Location");
        if ((r.status == 302 || r.status == 303) && loc != null) return new String[] {"refused", "HTTP " + r.status + ", sent to " + shortLoc(loc)};
        String t = r.text().trim();
        if (t.startsWith("{")) {
            try { String m = Json.getString(Json.parse(t), "error.message"); t = m == null ? "" : m; } catch (Exception e) { t = ""; }
        }
        java.util.regex.Matcher ti = Pattern.compile("(?is)<title>(.*?)</title>").matcher(t);
        if (ti.find()) t = ti.group(1);
        else t = t.replaceAll("(?is)<(style|script)[^>]*>.*?</\\1>", " ");
        t = t.replaceAll("<[^>]*>", " ").replaceAll("\\s+", " ").trim();
        // error pages titled "HTTP Status 402 – Payment Required": keep only the words after the number
        t = t.replaceFirst("(?i)^HTTP Status\\s*" + r.status + "\\s*[-\u2013\u2014:]?\\s*", "");
        return new String[] {"refused", "HTTP " + r.status + (t.isEmpty() ? "" : " (" + (t.length() > 60 ? t.substring(0, 60) : t) + ")")};
    }

    static R send(HttpRequest.Builder b) throws IOException {
        b.header("User-Agent", "ctoapi/" + Version.VERSION + " (probe)");
        if (!Session.sameServer(b.build().uri()))
            throw new IOException("not sent: " + b.build().uri().getHost() + " is not the connected server");
        if (!cookies.isEmpty()) {
            StringBuilder c = new StringBuilder();
            for (Map.Entry<String, String> e : cookies.entrySet()) { if (c.length() > 0) c.append("; "); c.append(e.getKey()).append('=').append(e.getValue()); }
            b.header("Cookie", c.toString());
        }
        HttpResponse<byte[]> h;
        try {
            h = client.send(b.build(), HttpResponse.BodyHandlers.ofByteArray());
        } catch (InterruptedException e) {
            throw new IOException("interrupted");
        }
        R r = new R();
        r.status = h.statusCode();
        r.body = h.body() == null ? new byte[0] : h.body();
        r.headers = h.headers().map();
        for (String sc : r.all("Set-Cookie")) {
            String nv = sc.split(";", 2)[0];
            int eq = nv.indexOf('=');
            if (eq > 0) cookies.put(nv.substring(0, eq).trim(), nv.substring(eq + 1).trim());
        }
        return r;
    }

    /** Console request: session cookie, plus the security token when given, plus basic login when asked. */
    static R get(String url, String token, boolean basic) throws IOException {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(60)).GET();
        if (token != null) b.header("X-csrf-token", token);
        if (basic) b.header("Authorization", Session.authValue);
        return send(b);
    }

    /** OpenRosa request: answers a Digest or Basic login challenge. */
    static R openRosa(String url) throws IOException {
        boolean basic = false;
        R r = null;
        for (int attempt = 0; attempt < 3; attempt++) {
            HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(60)).GET()
                    .header("X-OpenRosa-Version", "1.0");
            String auth = digest != null ? digestHeader("GET", URI.create(url)) : basic ? Session.authValue : null;
            if (auth != null) b.header("Authorization", auth);
            r = send(b);
            if (r.status != 401) return r;
            String ch = null;
            for (String h : r.all("WWW-Authenticate")) if (h.regionMatches(true, 0, "Digest", 0, 6)) ch = h;
            if (ch != null && (digest == null || ch.toLowerCase().contains("stale=true"))) { digest = ch; nc = 0; continue; }
            if (ch == null && !basic) { basic = true; continue; }
            return r;
        }
        return r;
    }

    static String digestHeader(String method, URI u) {
        Map<String, String> p = new HashMap<>();
        Matcher x = Pattern.compile("(\\w+)\\s*=\\s*(?:\"([^\"]*)\"|([^,\\s]+))").matcher(digest.substring(6));
        while (x.find()) p.put(x.group(1).toLowerCase(), x.group(2) != null ? x.group(2) : x.group(3));
        String realm = p.getOrDefault("realm", ""), nonce = p.getOrDefault("nonce", ""), qop = p.get("qop");
        String uri = u.getRawPath() + (u.getRawQuery() == null ? "" : "?" + u.getRawQuery());
        String ha1 = md5(user + ":" + realm + ":" + pass), ha2 = md5(method + ":" + uri);
        StringBuilder h = new StringBuilder("Digest username=\"" + user + "\", realm=\"" + realm + "\", nonce=\"" + nonce + "\", uri=\"" + uri + "\"");
        if (qop != null) {
            String ncs = String.format("%08x", ++nc), cn = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
            h.append(", qop=auth, nc=").append(ncs).append(", cnonce=\"").append(cn).append('"')
             .append(", response=\"").append(md5(ha1 + ":" + nonce + ":" + ncs + ":" + cn + ":auth:" + ha2)).append('"');
        } else h.append(", response=\"").append(md5(ha1 + ":" + nonce + ":" + ha2)).append('"');
        if (p.containsKey("opaque")) h.append(", opaque=\"").append(p.get("opaque")).append('"');
        if (p.containsKey("algorithm")) h.append(", algorithm=").append(p.get("algorithm"));
        return h.toString();
    }

    static String md5(String s) {
        try {
            StringBuilder b = new StringBuilder();
            for (byte x : MessageDigest.getInstance("MD5").digest(s.getBytes(StandardCharsets.UTF_8))) b.append(String.format("%02x", x));
            return b.toString();
        } catch (Exception e) { throw new RuntimeException(e); }
    }
}
