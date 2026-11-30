package ctoapi;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A form's definition (.xlsx) from the server.
 *
 * The REST API has no endpoint for form definitions, but the server's own file list
 * GET /forms/{id}/files gives the deployed .xlsx and earlier deployed versions with download links.
 * On the real server tested (28 Nov 2026) the file list answered the API's own login; the download link is
 * tried the same way first. If the server refuses, ctoapi logs in the way the web console does
 * (security token from /index.html, POST /login, session cookie) and tries again.
 *
 * The .xlsx is kept in memory only (never written to disk unless saveform() asks), one per server,
 * form and version, so a version is downloaded once per session; disconnect forgets it. The
 * ado-files pass the marker "server:<form>:<version>" instead of a file path. The file list is
 * asked for again after a minute.
 */
final class ServerForm {

    private ServerForm() {}

    static final class Def {
        String version, link;
    }

    static final class Result {
        String spec;      // the marker for the in-memory copy
        String version;
        List<String> versions = new ArrayList<>();
        String route;     // api or console
        boolean deployed;
    }

    static HttpClient client;
    static final Map<String, String> cookies = new LinkedHashMap<>();
    static String token;          // console security token, once logged in
    static String sessionFor;     // server the session belongs to
    private static final Map<String, long[]> listedAt = new HashMap<>();
    private static final Map<String, String> listing = new HashMap<>();
    private static final Map<String, byte[]> memory = new HashMap<>();   // marker -> .xlsx bytes
    private static final Map<String, String> memoryFor = new HashMap<>(); // marker -> server it came from

    /** The .xlsx held for a marker from formfetch, or null when spec is an ordinary file path. */
    static synchronized byte[] inMemory(String spec) {
        return spec == null ? null : memory.get(spec);
    }

    static void run(Args a) throws ApiException {
        Result r = fetch(a.need("form", "a form ID"), a.get("version", ""));
        Out.local("_ctoapi_file", r.spec);
        if (a.has("saveform")) {
            Path out = Main.path(a.get("saveform"));
            if (Files.exists(out) && !a.flag("replace"))
                throw new ApiException(0, "file " + out + " already exists; add replace to overwrite it", 602);
            try {
                if (out.getParent() != null) Files.createDirectories(out.getParent());
                Files.write(out, memory.get(r.spec));
            } catch (IOException e) {
                throw new ApiException(0, "could not save the form definition to " + out + ": " + e.getMessage(), 603);
            }
            Out.local("_ctoapi_saved", out.toAbsolutePath().toString().replace('\\', '/'));
        }
        Out.local("_ctoapi_form_version", r.version);
        Out.local("_ctoapi_versions", String.join(" ", r.versions));
        Out.local("_ctoapi_route", r.route);
        if (!Out.quiet) {
            int nv = r.versions.size();
            Out.line("{txt}(form definition {res}" + Out.smclSafe(a.get("form")) + "{txt} version {res}" + Out.smclSafe(r.version)
                    + "{txt} from the server, " + (r.deployed ? "the version in use now" : "an earlier version")
                    + (nv > 1 ? "; " + nv + " versions on the server" : "") + ")");
        }
    }

    /** Drop the console session and the lists of form files (at connect and disconnect). */
    static synchronized void forget() {
        cookies.clear();
        token = null;
        sessionFor = null;
        listing.clear();
        listedAt.clear();
        memory.clear();
        memoryFor.clear();
        client = null;
    }

    static Result fetch(String form, String version) throws ApiException {
        if (!Session.isConnected()) throw new ApiException(0, "not connected to a SurveyCTO server; run ctoapi connect first", 198);
        Tls.guard();
        if (client == null) client = Http.newClient();
        if (sessionFor != null && !sessionFor.equals(Session.baseUrl)) { cookies.clear(); token = null; sessionFor = null; }
        Result res = new Result();
        res.route = "api";

        // ------------------------------------------------------------ the list of the form's files
        String key = Session.baseUrl + "|" + form;
        String json = null;
        long[] t = listedAt.get(key);
        if (t != null && System.currentTimeMillis() - t[0] < 60_000) json = listing.get(key);
        if (json == null) {
            String url = Session.baseUrl + "/forms/" + seg(form) + "/files?t=" + System.currentTimeMillis();
            Probe.R r = get(url, true);
            if (!isList(r) && token == null) {
                if (r.status == 404) throw new ApiException(404, "form " + form + " is not on " + Session.server, 601);
                login();
                res.route = "console";
                r = get(url, false);
            } else if (!isList(r)) {
                r = get(url, false);
                res.route = "console";
            }
            if (!isList(r)) {
                if (r.status == 404) throw new ApiException(404, "form " + form + " is not on " + Session.server, 601);
                throw new ApiException(r.status, "the server did not give the list of form files for " + form + " (error " + r.status
                        + "); your role may not allow downloading form definitions. Download the .xlsx from the Design tab and use xlsform(file.xlsx)", 672);
            }
            json = r.text();
            listing.put(key, json);
            listedAt.put(key, new long[] {System.currentTimeMillis()});
        }

        // ------------------------------------------------------------ which version
        Object j = Json.parse(json);
        List<Def> defs = new ArrayList<>();
        Def dep = def(Json.get(j, "deployedGroupFiles.definitionFile"));
        if (dep != null) defs.add(dep);
        List<Object> prev = Json.asArray(Json.get(j, "previousDefinitionFiles"));
        if (prev != null) for (Object p : prev) { Def d = def(p); if (d != null) defs.add(d); }
        if (defs.isEmpty()) throw new ApiException(0, "form " + form + " has no form definition file on the server", 601);
        for (Def d : defs) if (!res.versions.contains(d.version)) res.versions.add(d.version);
        Def pick = null;
        if (version == null || version.isEmpty()) pick = defs.get(0);
        else for (Def d : defs) if (version.equals(d.version)) { pick = d; break; }
        if (pick == null) throw new ApiException(0, "form " + Out.smclSafe(form) + " has no version " + Out.smclSafe(version)
                + " on the server; versions there: " + Out.smclSafe(String.join(", ", res.versions)), 198);
        res.version = pick.version;
        if (pick.link != null && !pick.link.isEmpty() && !Session.sameServer(URI.create(abs(pick.link))))
            throw new ApiException(0, "the server gave a download link for " + form + " on another address ("
                    + Out.smclSafe(URI.create(abs(pick.link)).getHost()) + "); ctoapi sends your login only to "
                    + Out.smclSafe(Session.server) + ", so it did not download it. Download the .xlsx from the Design tab"
                    + " and use xlsform(file.xlsx)", 672);
        res.deployed = pick == defs.get(0) && dep != null;
        if (pick.link == null || pick.link.isEmpty())
            throw new ApiException(0, "the server gave no download link for version " + Out.smclSafe(pick.version) + " of " + Out.smclSafe(form), 601);

        // ------------------------------------------------------------ the .xlsx (held in memory, once per version)
        String host = Session.baseUrl.replaceAll("^https?://", "");
        res.spec = "server:" + form + ":" + pick.version;
        String mkey = host + "|" + res.spec;
        synchronized (ServerForm.class) {
            if (memory.containsKey(res.spec) && mkey.equals(memoryFor.get(res.spec))) return res;
        }
        Probe.R r = get(abs(pick.link), token == null);
        if (!isXlsx(r)) {
            if (token == null) login();
            r = get(abs(pick.link), false);
            res.route = "console";
        }
        if (!isXlsx(r)) throw new ApiException(r.status, "the server did not send the .xlsx of " + Out.smclSafe(form) + " version " + Out.smclSafe(pick.version)
                + " (error " + r.status + ")", 672);
        synchronized (ServerForm.class) {
            memory.put(res.spec, r.body);
            memoryFor.put(res.spec, mkey);
        }
        return res;
    }

    static Def def(Object o) {
        Map<String, Object> m = Json.asObject(o);
        if (m == null) return null;
        Def d = new Def();
        d.version = Json.getString(o, "formVersion");
        d.link = Json.getString(o, "downloadLink");
        if (d.version == null || d.version.isEmpty()) return null;
        return d;
    }

    static boolean isList(Probe.R r) { return r.status == 200 && r.text().contains("deployedGroupFiles"); }

    static boolean isXlsx(Probe.R r) { return r.status == 200 && r.body.length > 4 && r.body[0] == 'P' && r.body[1] == 'K'; }

    static String abs(String link) { return link.startsWith("http") ? link : Session.baseUrl + (link.startsWith("/") ? "" : "/") + link; }

    static String seg(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20"); }

    // ------------------------------------------------------------------ requests

    /** GET with the API's own login (apiLogin) or with the console session (cookie and token). */
    static Probe.R get(String url, boolean apiLogin) throws ApiException {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(120)).GET();
        boolean home = Session.sameServer(URI.create(url));
        if (apiLogin && home) b.header(Session.authHeader, Session.authValue);
        if (token != null && home) b.header("X-csrf-token", token);
        return send(b);
    }

    static Probe.R send(HttpRequest.Builder b) throws ApiException {
        b.header("User-Agent", "ctoapi/" + Version.VERSION);
        if (!cookies.isEmpty() && Session.sameServer(b.build().uri())) {
            StringBuilder c = new StringBuilder();
            for (Map.Entry<String, String> e : cookies.entrySet()) { if (c.length() > 0) c.append("; "); c.append(e.getKey()).append('=').append(e.getValue()); }
            b.header("Cookie", c.toString());
        }
        HttpResponse<byte[]> h;
        try {
            h = client.send(b.build(), HttpResponse.BodyHandlers.ofByteArray());
        } catch (InterruptedException e) {
            throw new ApiException.Break();
        } catch (IOException e) {
            String why = Http.tlsFailure(e);
            if (why != null) throw new ApiException(0, "the secure connection to " + Out.smclSafe(Session.server)
                    + " was refused: " + Out.smclSafe(why), 631);
            throw new ApiException(0, "could not reach " + Out.smclSafe(Session.server) + ": " + Out.smclSafe(e.getMessage()), 631);
        }
        Probe.R r = new Probe.R();
        r.status = h.statusCode();
        r.body = h.body() == null ? new byte[0] : h.body();
        r.headers = h.headers().map();
        Http.bytesIn += r.body.length;
        for (String sc : r.all("Set-Cookie")) {
            String nv = sc.split(";", 2)[0];
            int eq = nv.indexOf('=');
            if (eq > 0) cookies.put(nv.substring(0, eq).trim(), nv.substring(eq + 1).trim());
        }
        String nt = r.header("X-csrf-token");
        if (nt != null && token != null) token = nt;
        return r;
    }

    /** Log in the way the web console does: a security token, then the login form; keeps the session cookie. */
    static void login() throws ApiException {
        if (!Session.authValue.startsWith("Basic ")) throw new ApiException(0, "to send the form definition, the server wants the login you "
                + "use on its website (web-console login), which needs a username and password, not an access token", 672);
        String up = new String(java.util.Base64.getDecoder().decode(Session.authValue.substring(6)), StandardCharsets.UTF_8);
        String user = up.substring(0, up.indexOf(':')), pass = up.substring(up.indexOf(':') + 1);
        cookies.clear();
        token = null;
        Probe.R r = send(HttpRequest.newBuilder(URI.create(Session.baseUrl + "/index.html")).timeout(Duration.ofSeconds(60)).GET());
        String tk = r.header("X-csrf-token");
        if (tk == null) {
            r = send(HttpRequest.newBuilder(URI.create(Session.baseUrl + "/")).timeout(Duration.ofSeconds(60)).GET());
            tk = r.header("X-csrf-token");
        }
        if (tk == null) throw new ApiException(r.status, "the server did not send the security code its website login needs (error " + r.status + ")", 672);
        String body = "username=" + URLEncoder.encode(user, StandardCharsets.UTF_8) + "&password=" + URLEncoder.encode(pass, StandardCharsets.UTF_8)
                + "&csrf_token=" + URLEncoder.encode(tk, StandardCharsets.UTF_8);
        r = send(HttpRequest.newBuilder(URI.create(Session.baseUrl + "/login?spring-security-redirect=%2F")).timeout(Duration.ofSeconds(60))
                .header("Content-Type", "application/x-www-form-urlencoded").header("X-csrf-token", tk)
                .POST(HttpRequest.BodyPublishers.ofString(body)));
        String loc = r.header("Location");
        String nt = r.header("X-csrf-token");
        boolean bad = loc != null && (loc.contains("error") || loc.contains("/login"));
        if (bad || !cookies.containsKey("JSESSIONID") || r.status >= 400)
            throw new ApiException(r.status, "the website login (console login) was refused (error " + r.status + "); accounts that sign in with single sign-on "
                    + "or a second step cannot use it. Download the .xlsx from the Design tab and use xlsform(file.xlsx)", 672);
        token = nt != null ? nt : tk;
        sessionFor = Session.baseUrl;
    }
}
