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

    /** The JSON list of a form's files (GET /forms/{id}/files), asked for again after a minute. */
    static String fileList(String form, Result res) throws ApiException {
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
        return json;
    }

    static Result fetch(String form, String version) throws ApiException {
        if (!Session.isConnected()) throw new ApiException(0, "not connected to a SurveyCTO server; run ctoapi connect first", 198);
        Tls.guard();
        if (client == null) client = Http.newClient();
        if (sessionFor != null && !sessionFor.equals(Session.baseUrl)) { cookies.clear(); token = null; sessionFor = null; }
        Result res = new Result();
        res.route = "api";

        String json = fileList(form, res);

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

    // ------------------------------------------------------------------ printable copy and mail-merge template

    /**
     * Two files the server's website prepares for a form: a printable copy of the questionnaire (a .zip holding
     * one web page, and the form's attached files) and a Word mail-merge template (.docx).
     *
     * Neither is one of the published API operations. The website asks GET /forms/{id}/printable?download=1 or
     * /forms/{id}/mail-merge-template?type=2&groupnames=..., gets {"url":"/temp_download/<number>/<file>"} and then
     * fetches that temporary link (seen on a real server, 1 Dec 2026: the first request needs the website session
     * and its security token; the link needs the session). ctoapi tries its own login first and logs in the
     * website's way when the server refuses.
     */
    static void docs(Args a) throws ApiException {
        String form = a.need("form", "a form ID");
        String what = a.need("what", "printable, mailmerge or dotemplate");
        boolean printable = what.equals("printable"), template = what.equals("dotemplate");
        String noun = printable ? "printable copy" : template ? "import do-file" : "mail-merge template";
        if (!Session.isConnected()) throw new ApiException(0, "not connected to a SurveyCTO server; run ctoapi connect first", 198);
        Tls.guard();
        if (client == null) client = Http.newClient();
        if (sessionFor != null && !sessionFor.equals(Session.baseUrl)) { cookies.clear(); token = null; sessionFor = null; }

        // a language is checked against the server's own list first, so a mistyped name is refused with the list
        String lang = a.get("language", "");
        if (!lang.isEmpty()) lang = language(form, lang);
        // which fields the mail-merge template shows: 0 the field names, 1 the question texts, 2 both
        String fields = a.get("fields", "both").toLowerCase();
        int type = fields.equals("names") ? 0 : fields.equals("labels") ? 1 : fields.equals("both") ? 2 : -1;
        if (type < 0) throw new ApiException("fields() takes names, labels or both");
        String q = printable
                ? "/printable?download=1" + (a.flag("rules") ? "&relevancies=on&constraints=on" : "") + (lang.isEmpty() ? "" : "&lang=" + seg(lang))
                : template ? "/stata-template?dateTimeFormat=MDY&repeat_option=1" + (lang.isEmpty() ? "" : "&lang=" + seg(lang))
                : "/mail-merge-template?type=" + type + "&groupnames=" + (a.flag("groupnames") ? "true" : "false");
        String url = Session.baseUrl + "/forms/" + seg(form) + q + "&t=" + System.currentTimeMillis();
        // with a website session already open, the request carries it too, so the route counts as the website's
        String route = token == null ? "api" : "console";
        Probe.R r = get(url, true);
        if (!hasLink(r)) {
            if (r.status == 404) throw new ApiException(404, "form " + Out.smclSafe(form) + " is not on " + Out.smclSafe(Session.server), 601);
            if (token == null) login();
            r = get(url, false);
            route = "console";
        }
        if (!hasLink(r)) {
            if (r.status == 404) throw new ApiException(404, "form " + Out.smclSafe(form) + " is not on " + Out.smclSafe(Session.server), 601);
            throw new ApiException(r.status, "the server did not prepare the " + noun + " of " + Out.smclSafe(form) + " (error " + r.status
                    + "). This file comes from the server's website, not from its published API: your role may not allow it,"
                    + " or the website may have changed. You can download it on the Design tab (Download)", 672);
        }
        String link = Json.getString(Json.parse(r.text()), "url");
        if (link == null || link.isEmpty())
            throw new ApiException(0, "the server gave no download link for the " + noun + " of " + Out.smclSafe(form), 601);
        URI at = URI.create(abs(link));
        if (!Session.sameServer(at))
            throw new ApiException(0, "the server gave a download link on another address (" + Out.smclSafe(at.getHost())
                    + "); ctoapi sends your login only to " + Out.smclSafe(Session.server) + ", so it did not download it", 672);
        // The temporary link is fetched once, and again only when the server refused it for lack of a login. (A browser
        // could fetch one link twice in one session, 1 Dec 2026; why an earlier build got 404 on a refetch is not known.)
        Probe.R f = get(abs(link), token == null);
        if ((f.status == 401 || f.status == 403 || f.status == 301 || f.status == 302) && token == null) {
            login();
            f = get(abs(link), false);
            route = "console";
        }
        // A printable copy comes as a .zip (the page and the form's attached files) or, for a form with no
        // attached files, as the page alone; a mail-merge template is a .docx, which is a zip inside.
        boolean zipped = isXlsx(f);
        // (a page that asks for a password is the website's login page, not the questionnaire)
        boolean page = printable && !zipped && f.status == 200 && looksLikePage(f.body) && !f.text().contains("type=\"password\"");
        // the import do-file is plain text that Stata reads: not a zip, and not a web page
        boolean dofile = template && !zipped && f.status == 200 && f.body.length > 0 && !looksLikePage(f.body);
        if (template ? !dofile : !zipped && !page) throw new ApiException(f.status, "the server did not send the " + noun + " of " + Out.smclSafe(form)
                + (f.status != 200 ? " (error " + f.status + ")" : template ? " (it sent " + f.body.length + " bytes that are not a do-file)"
                        : " in a form ctoapi knows (it sent " + f.body.length + " bytes that are neither a zip file"
                        + (printable ? " nor a web page" : "") + ")"), 672);

        Path dir = Main.path(a.get("saving", ".")).toAbsolutePath().normalize();
        boolean replace = a.flag("replace");
        String name = link.substring(link.lastIndexOf('/') + 1);
        int cut = name.indexOf('?');
        if (cut >= 0) name = name.substring(0, cut);
        name = name.replaceAll("[^A-Za-z0-9._-]", "_");
        if (name.isEmpty() || name.startsWith(".")) name = form.replaceAll("[^A-Za-z0-9._-]", "_") + (template ? ".do" : !printable ? "_template.docx" : page ? "_printable.html" : "_printable.zip");
        if (template && !name.toLowerCase().endsWith(".do")) name = name + ".do";
        String main;
        int n = 0;
        try {
            Files.createDirectories(dir);
            if (!printable || page) {   // (the import do-file is one file too)
                // one file, saved as it came: the Word template, or the page of a form with no attached files
                if (page && !name.toLowerCase().endsWith(".html") && !name.toLowerCase().endsWith(".htm"))
                    name = name.replaceAll("\\.[A-Za-z0-9]+$", "") + ".html";
                Path out = dir.resolve(name);
                if (Files.exists(out) && !replace)
                    throw new ApiException(0, "file " + slash(out) + " already exists; add replace to overwrite it", 602);
                Files.write(out, f.body);
                main = slash(out);
                n = 1;
            } else {
                // unpack: the web page and the form's attached files, so the page can be opened as it is
                Map<Path, byte[]> files = new LinkedHashMap<>();
                long total = 0;
                try (java.util.zip.ZipInputStream z = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(f.body))) {
                    java.util.zip.ZipEntry e;
                    while ((e = z.getNextEntry()) != null) {
                        if (e.isDirectory()) continue;
                        String en = e.getName().replace('\\', '/');
                        Path out = dir.resolve(en).normalize();
                        // a name that would land outside the chosen folder is never written
                        if (en.startsWith("/") || en.contains("../") || en.contains(":") || !out.startsWith(dir))
                            throw new ApiException(0, "the printable copy holds a file with an unsafe name (" + Out.smclSafe(en) + "); nothing was saved", 672);
                        byte[] b = z.readAllBytes();
                        total += b.length;
                        if (total > 256L * 1024 * 1024) throw new ApiException(0, "the printable copy is larger than 256 MB; nothing was saved", 672);
                        files.put(out, b);
                    }
                }
                if (files.isEmpty()) throw new ApiException(0, "the printable copy of " + Out.smclSafe(form) + " came back empty", 601);
                Path first = null;
                for (Path out : files.keySet()) {
                    String low = out.getFileName().toString().toLowerCase();
                    if ((low.endsWith(".html") || low.endsWith(".htm")) && (first == null || out.getNameCount() < first.getNameCount())) first = out;
                }
                if (first == null) first = files.keySet().iterator().next();
                if (!replace) for (Path out : files.keySet())
                    if (Files.exists(out)) throw new ApiException(0, "file " + slash(out) + " already exists; add replace to overwrite it", 602);
                for (Map.Entry<Path, byte[]> e : files.entrySet()) {
                    if (e.getKey().getParent() != null) Files.createDirectories(e.getKey().getParent());
                    Files.write(e.getKey(), e.getValue());
                }
                main = slash(first);
                n = files.size();
            }
        } catch (IOException e) {
            throw new ApiException(0, "could not save the " + noun + " to " + slash(dir) + ": " + e.getMessage(), 603);
        }
        Out.local("_ctoapi_file", main);
        Out.local("_ctoapi_dir", slash(dir));
        Out.local("_ctoapi_route", route);
        Out.local("_ctoapi_nfiles", Integer.toString(n));
        Out.local("_ctoapi_language", lang);
        if (!Out.quiet) {
            if (template) {
                Out.line("{txt}SurveyCTO's import do-file for {res}" + Out.smclSafe(form) + "{txt} saved"
                        + (lang.isEmpty() ? "" : ", with labels in " + Out.smclSafe(lang)) + ": {browse \"" + main + "\"}");
                Out.line("{txt}(written by SurveyCTO, not by ctoapi: it reads the csv file you export from the server's website;"
                        + " open it and set the two folders at its top before you run it)");
            } else if (printable) {
                Out.line("{txt}Printable copy of {res}" + Out.smclSafe(form) + "{txt} saved"
                        + (a.flag("rules") ? ", with skip rules and answer checks" : "") + (lang.isEmpty() ? "" : ", in " + Out.smclSafe(lang))
                        + ": {browse \"" + main + "\"}");
                Out.line("{txt}(" + n + " file" + (n == 1 ? "" : "s") + "; open the page in a web browser to print it, or in Word to edit it first)");
            } else {
                Out.line("{txt}Mail-merge template of {res}" + Out.smclSafe(form) + "{txt} saved: {browse \"" + main + "\"}");
                Out.line("{txt}(a Word file with one fill-in field for each column of the data"
                        + (type == 0 ? ", shown by field name" : type == 1 ? ", shown by question text" : "") + ")");
            }
        }
    }

    // ------------------------------------------------------------------ a form's languages

    /**
     * The languages of a form as the server lists them: GET /forms/{id}/languages gives
     * {"defaultIndex":0,"languages":["English","Français",...]} (seen on a real server, 1 Dec 2026; an empty list
     * for a form whose labels have no language name). A website route, so the website login is used when needed.
     */
    static List<String> languages(String form) throws ApiException {
        String url = Session.baseUrl + "/forms/" + seg(form) + "/languages?t=" + System.currentTimeMillis();
        Probe.R r = get(url, true);
        if (!(r.status == 200 && r.text().contains("\"languages\""))) {
            if (r.status == 404) throw new ApiException(404, "form " + Out.smclSafe(form) + " is not on " + Out.smclSafe(Session.server), 601);
            if (token == null) login();
            r = get(url, false);
        }
        if (!(r.status == 200 && r.text().contains("\"languages\""))) {
            if (r.status == 404) throw new ApiException(404, "form " + Out.smclSafe(form) + " is not on " + Out.smclSafe(Session.server), 601);
            throw new ApiException(r.status, "the server did not give the languages of " + Out.smclSafe(form) + " (error " + r.status + ")", 672);
        }
        List<String> out = new ArrayList<>();
        List<Object> l = Json.asArray(Json.get(Json.parse(r.text()), "languages"));
        if (l != null) for (Object o : l) if (o != null && o != Json.NULL) out.add(o.toString());
        return out;
    }

    /** The server's own spelling of a language the user named (capital letters do not matter); refused if not there. */
    static String language(String form, String want) throws ApiException {
        List<String> have = languages(form);
        for (String l : have) if (l.equals(want)) return l;
        for (String l : have) if (l.equalsIgnoreCase(want.trim())) return l;
        if (have.isEmpty()) throw new ApiException(0, "form " + Out.smclSafe(form) + " has no named languages on the server, so language() cannot be used"
                + " (its labels are in a column called label, not label:English and the like)", 198);
        throw new ApiException(0, "form " + Out.smclSafe(form) + " has no language " + Out.smclSafe(want) + "; languages there: "
                + Out.smclSafe(String.join(", ", have)), 198);
    }

    // ------------------------------------------------------------------ the files attached to a form

    /**
     * The files attached to the form itself (preloaded lists, pictures, sounds), from the form's file list:
     * deployedGroupFiles.mediaFiles is {"hhlist.csv":{"filename":"hhlist.csv","downloadLink":"https://server/forms/
     * {id}/file-attachment/5/download?file=hhlist.csv&as_attachment=true",...}} (a real server, 1 Dec 2026).
     * A file already in the folder is left alone unless replace is given.
     */
    static void attached(Args a) throws ApiException {
        String form = a.need("form", "a form ID");
        if (!Session.isConnected()) throw new ApiException(0, "not connected to a SurveyCTO server; run ctoapi connect first", 198);
        Tls.guard();
        if (client == null) client = Http.newClient();
        if (sessionFor != null && !sessionFor.equals(Session.baseUrl)) { cookies.clear(); token = null; sessionFor = null; }
        Result res = new Result();
        res.route = token == null ? "api" : "console";
        Map<String, Object> media = Json.asObject(Json.get(Json.parse(fileList(form, res)), "deployedGroupFiles.mediaFiles"));
        Map<String, String> links = new LinkedHashMap<>();
        if (media != null) for (Map.Entry<String, Object> e : media.entrySet()) {
            String link = Json.getString(e.getValue(), "downloadLink");
            if (link != null && !link.isEmpty()) links.put(e.getKey(), link);
        }
        // files(): only these names (separated by |), each of which must be attached to the form
        List<String> want = new ArrayList<>();
        if (a.has("files")) for (String w : a.get("files").split("\\|")) if (!w.trim().isEmpty()) want.add(w.trim());
        for (String w : want) if (!links.containsKey(w))
            throw new ApiException(0, "form " + Out.smclSafe(form) + " has no attached file " + Out.smclSafe(w) + (links.isEmpty() ? "; it has none"
                    : "; attached files: " + Out.smclSafe(String.join(", ", links.keySet()))), 601);
        Path dir = Main.path(a.get("saving", ".")).toAbsolutePath().normalize();
        boolean replace = a.flag("replace");
        int got = 0, here = 0;
        long bytes = 0;
        List<String> saved = new ArrayList<>();
        try {
            if (!links.isEmpty()) Files.createDirectories(dir);
            for (Map.Entry<String, String> e : links.entrySet()) {
                if (!want.isEmpty() && !want.contains(e.getKey())) continue;
                Http.checkBreak();
                // the name comes from the server: only its last part is used, so it cannot leave the folder
                String name = e.getKey().replace('\\', '/');
                name = CmdAttach.safe(name.substring(name.lastIndexOf('/') + 1));
                Path out = dir.resolve(name).normalize();
                if (name.isEmpty() || !out.startsWith(dir))
                    throw new ApiException(0, "the form has an attached file with an unsafe name (" + Out.smclSafe(e.getKey()) + "); it was not saved", 672);
                saved.add(slash(out));
                if (Files.exists(out) && !replace) { here++; continue; }
                URI at = URI.create(abs(e.getValue()));
                if (!Session.sameServer(at))
                    throw new ApiException(0, "the server gave a download link on another address (" + Out.smclSafe(at.getHost())
                            + "); ctoapi sends your login only to " + Out.smclSafe(Session.server) + ", so it did not download it", 672);
                Probe.R f = get(abs(e.getValue()), token == null);
                if (f.status != 200 && token == null) {
                    login();
                    f = get(abs(e.getValue()), false);
                    res.route = "console";
                }
                if (f.status != 200) throw new ApiException(f.status, "the server did not send the attached file " + Out.smclSafe(e.getKey())
                        + " of " + Out.smclSafe(form) + " (error " + f.status + ")", 672);
                Files.write(out, f.body);
                bytes += f.body.length;
                got++;
            }
        } catch (IOException e) {
            throw new ApiException(0, "could not save the attached files to " + slash(dir) + ": " + e.getMessage(), 603);
        }
        Out.local("_ctoapi_dir", slash(dir));
        Out.local("_ctoapi_route", res.route);
        Out.local("_ctoapi_nfiles", Integer.toString(got + here));
        Out.local("_ctoapi_downloaded", Integer.toString(got));
        Out.local("_ctoapi_skipped", Integer.toString(here));
        Out.local("_ctoapi_filebytes", Long.toString(bytes));
        // (not called "files": paradata, comments and sensors return a number under that name)
        Out.local("_ctoapi_filelist", String.join("|", saved));
        Out.local("_ctoapi_attached", String.join("|", links.keySet()));
        if (!Out.quiet) {
            if (links.isEmpty()) Out.line("{txt}(form {res}" + Out.smclSafe(form) + "{txt} has no attached files)");
            else {
                Out.line("{txt}Files attached to form {res}" + Out.smclSafe(form) + "{txt}: " + got + " downloaded"
                        + (here > 0 ? ", " + here + " already here (add replace to download " + (here == 1 ? "it" : "them") + " again)" : "")
                        + "; folder {browse \"" + slash(dir) + "\"}");
                for (String f : saved) Out.line("{txt}  " + Out.smclSafe(f.substring(f.lastIndexOf('/') + 1)));
            }
        }
    }

    static boolean hasLink(Probe.R r) { return r.status == 200 && r.text().contains("\"url\""); }

    /** Whether the bytes begin like a web page: an optional byte-order mark and spaces, then a tag. */
    static boolean looksLikePage(byte[] b) {
        int i = 0;
        if (b.length >= 3 && (b[0] & 0xFF) == 0xEF && (b[1] & 0xFF) == 0xBB && (b[2] & 0xFF) == 0xBF) i = 3;
        while (i < b.length && (b[i] == ' ' || b[i] == '\n' || b[i] == '\r' || b[i] == '\t')) i++;
        return i < b.length && b[i] == '<';
    }

    static String slash(Path p) { return p.toAbsolutePath().toString().replace('\\', '/'); }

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
