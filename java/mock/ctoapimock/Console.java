package ctoapimock;

import com.sun.net.httpserver.Headers;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The parts of a SurveyCTO server outside the REST API that the form-definition probe tries,
 * modelled on what a real server did in a browser (28 Nov 2026):
 *   /formList and /forms/{id}/xml   OpenRosa blank-form download (basic login here)
 *   /index.html                     gives a security token (X-csrf-token)
 *   POST /login                     username, password, csrf_token -> session cookie JSESSIONID
 *   /forms/{id}/files               list of the form's files; needs the session
 *   /forms/{id}/file-attachment/4/download   the .xlsx (from /mock/formfile?path=...; household has one built in)
 *   /forms/{id}/design              form as JSON; needs the session and the token
 *   /forms/{id}/printable, /forms/{id}/mail-merge-template, /forms/{id}/stata-template
 *                                   answer {"url":"/temp_download/<n>/<file>"}; a real server (1 Dec 2026) wanted the
 *                                   session and the token for these, and the session for the link
 *   /forms/{id}/languages           {"defaultIndex":0,"languages":[...]}: household has English and French, the others none
 *   /forms/{id}/file-attachment/5/download?file=name   a file attached to the form (household: hhlist.csv;
 *                                   secure_form: hhlist.csv and villages.csv)
 */
public final class Console {

    private Console() {}

    static volatile String formFile = null;
    /** Whether the file list and downloads accept the API's basic login (a real server did, 28 Nov 2026). */
    static volatile boolean basicFiles = true;
    /** Security test: the file list gives a download link on another server. */
    static volatile boolean awayLink = false;
    public static volatile int downloads = 0;
    static final String TOKEN = "mocktoken";
    static final String SESSION = "sess-ok";
    static final List<String> FORMS = List.of("household", "secure_form", "longnames", "village");
    /** Temporary download links handed out: number -> what was asked ("rules", a language, a template type; joined by |). */
    static final Map<String, String> TEMP = new java.util.concurrent.ConcurrentHashMap<>();
    /** The files attached to each practice form (name -> content). */
    static Map<String, String> attached(String id) {
        Map<String, String> m = new java.util.LinkedHashMap<>();
        if (id.equals("household") || id.equals("secure_form")) m.put("hhlist.csv", "hhid,region\n001,North\n");
        if (id.equals("secure_form")) m.put("villages.csv", "village,region\nA,North\nB,South\n");
        return m;
    }
    static List<String> languages(String id) { return id.equals("household") ? List.of("English", "French") : List.of(); }
    static volatile long tempNo = 1796140000000L;

    static MockServer.Reply route(String method, String path, Map<String, String> q, byte[] body, Headers h) {
        String base = "http://localhost:" + MockServer.port();
        boolean basic = ("Basic " + Base64.getEncoder().encodeToString("tester:secret".getBytes(StandardCharsets.UTF_8)))
                .equals(h.getFirst("Authorization"));
        String cookie = h.getFirst("Cookie");
        boolean session = cookie != null && cookie.contains("JSESSIONID=" + SESSION);
        boolean token = TOKEN.equals(h.getFirst("X-csrf-token"));

        if (path.equals("/formList")) {
            if (!basic) return new MockServer.Reply(401, new byte[0], "text/plain").h("WWW-Authenticate", "Basic realm=\"mock\"");
            StringBuilder b = new StringBuilder("<xforms xmlns=\"http://openrosa.org/xforms/xformsList\">\n");
            for (String f : FORMS) b.append("<xform><formID>").append(f).append("</formID><name>").append(f)
                    .append("</name><version>2611281</version><downloadUrl>").append(base).append("/forms/").append(f)
                    .append("/xml</downloadUrl></xform>\n");
            b.append("</xforms>\n");
            return MockServer.text(b.toString(), "text/xml");
        }
        if (path.equals("/index.html") || path.equals("/")) {
            return MockServer.text("<html>mock console</html>", "text/html").h("X-csrf-token", TOKEN).h("Set-Cookie", "JSESSIONID=pre; Path=/");
        }
        if (path.equals("/login") && method.equals("POST")) {
            Map<String, String> f = form(new String(body, StandardCharsets.UTF_8));
            boolean ok = "tester".equals(f.get("username")) && "secret".equals(f.get("password")) && TOKEN.equals(f.get("csrf_token"));
            MockServer.Reply r = new MockServer.Reply(302, new byte[0], "text/html");
            if (ok) return r.h("Location", base + "/").h("Set-Cookie", "JSESSIONID=" + SESSION + "; Path=/; HttpOnly");
            return r.h("Location", base + "/login?error=1");
        }
        if (path.startsWith("/temp_download/")) {
            if (!session && !(basicFiles && basic)) return MockServer.err(403, "Forbidden");
            String[] t = path.substring(15).split("/");
            // a link works once here, stricter than the real server seen (1 Dec 2026), so a needless refetch fails a test
            if (t.length != 2 || !TEMP.containsKey(t[0])) return MockServer.err(404, "Not found");
            String asked = "|" + TEMP.remove(t[0]) + "|";
            boolean withRules = asked.contains("|rules|"), french = asked.contains("|lang=French|");
            if (t[1].startsWith("import_") && t[1].endsWith(".do")) {
                String fid = t[1].substring(7, t[1].length() - 3);
                return MockServer.text("* import_" + fid + ".do\n*\n* Imports and aggregates \"" + fid + "\" (ID: " + fid + ") data.\n*\n"
                        + "* Inputs: \"" + fid + "_WIDE.csv\"\n* Outputs: \"" + fid + ".dta\"\n\nclear all\nset more off\n"
                        + "label variable age \"" + (french ? "\u00c2ge" : "Age of respondent") + "\"\n", "application/octet-stream");
            }
            String form = t[1].replaceAll("_(printable\\.zip|printable\\.html|template\\.docx)$", "");
            try {
                if (t[1].endsWith("_printable.zip") || t[1].endsWith("_printable.html")) {
                    String page = "<html><head><title>" + form + "</title></head><body><h1>" + form + " (practice form)</h1>"
                            + "<table><tr><th>Field</th><th>Question</th><th>Answer</th></tr>"
                            + "<tr><td>hhid (required)</td><td>Household ID</td><td></td></tr>"
                            + "<tr><td>age</td><td>" + (french ? "\u00c2ge" : "Age of respondent")
                            + (withRules ? " Response constrained to: . &gt;= 15 and . &lt;= 99" : "") + "</td><td></td></tr>"
                            + "<tr><td>photo</td><td>Photo of dwelling"
                            + (withRules ? " Question relevant when: ${consent} = 1" : "") + "</td><td></td></tr>"
                            + "</table></body></html>";
                    // a form with no attached files gets the page alone, not a zip
                    if (t[1].endsWith("_printable.html")) return MockServer.text(page, "application/octet-stream");
                    return new MockServer.Reply(200, zip(new String[] {form + "_printable.html", "images/hhlist.csv"},
                            new String[] {page, "hhid,region\n001,North\n"}), "application/octet-stream");
                }
                // type 0 shows the field names, type 1 the question texts, type 2 both
                boolean names = !asked.contains("|type=1|"), labels = !asked.contains("|type=0|");
                String h1 = (labels ? "Household ID" : "") + (names && labels ? " (hhid)" : names ? "hhid" : "");
                String h2 = (labels ? "Age of respondent" : "") + (names && labels ? " (age)" : names ? "age" : "");
                String doc = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\">"
                        + "<w:body><w:p><w:r><w:t>" + h1 + "</w:t></w:r></w:p><w:p><w:r><w:instrText> MERGEFIELD hhid </w:instrText></w:r></w:p>"
                        + "<w:p><w:r><w:t>" + h2 + "</w:t></w:r></w:p><w:p><w:r><w:instrText> MERGEFIELD age </w:instrText></w:r></w:p></w:body></w:document>";
                return new MockServer.Reply(200, zip(new String[] {"[Content_Types].xml", "word/document.xml"},
                        new String[] {"<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"/>", doc}), "application/octet-stream");
            } catch (java.io.IOException e) {
                return MockServer.err(500, "could not build the file");
            }
        }
        if (!path.startsWith("/forms/")) return null;
        String[] s = path.substring(7).split("/");
        String id = URLDecoder.decode(s[0], StandardCharsets.UTF_8);
        if (!FORMS.contains(id) && !id.equals("fieldwork")) return MockServer.err(404, "Not found");
        String rest = s.length > 1 ? s[1] : "";
        if (rest.equals("xml")) {
            if (!basic && !session) return new MockServer.Reply(401, new byte[0], "text/plain").h("WWW-Authenticate", "Basic realm=\"mock\"");
            return MockServer.text("<?xml version=\"1.0\"?>\n<h:html xmlns=\"http://www.w3.org/2002/xforms\" xmlns:h=\"http://www.w3.org/1999/xhtml\">"
                    + "<h:head><model><instance><" + id + " id=\"" + id + "\" version=\"2611281\"/></instance></model></h:head></h:html>\n", "text/xml");
        }
        if (rest.equals("languages")) {
            if (!((session && token) || (basicFiles && basic))) return MockServer.err(403, "Forbidden");
            StringBuilder l = new StringBuilder();
            for (String x : languages(id)) l.append(l.length() > 0 ? "," : "").append('"').append(x).append('"');
            return MockServer.text("{\"defaultIndex\":0,\"languages\":[" + l + "]}", "application/json;charset=UTF-8");
        }
        if (rest.equals("printable") || rest.equals("mail-merge-template") || rest.equals("stata-template")) {
            // a real server refuses these without the security token (403 in a browser's address bar, 1 Dec 2026)
            boolean ok = (session && token) || (basicFiles && basic);
            if (!ok) return MockServer.err(403, "Forbidden");
            String no = Long.toString(tempNo++);
            TEMP.put(no, (rest.equals("printable") && "on".equals(q.get("relevancies")) && "on".equals(q.get("constraints")) ? "rules|" : "")
                    + (q.get("lang") != null ? "lang=" + q.get("lang") + "|" : "") + (q.get("type") != null ? "type=" + q.get("type") : ""));
            if (rest.equals("stata-template"))
                return MockServer.text("{\"url\":\"/temp_download/" + no + "/import_" + id + ".do\"}", "application/json;charset=UTF-8");
            // only household has an attached file (its household list), so only its printable copy is a zip
            String ext = !rest.equals("printable") ? "_template.docx" : id.equals("household") ? "_printable.zip" : "_printable.html";
            return MockServer.text("{\"url\":\"/temp_download/" + no + "/" + id + ext + "\"}",
                    "application/json;charset=UTF-8");
        }
        boolean filesOk = session || (basicFiles && basic && (rest.equals("files") || rest.equals("file-attachment")));
        if (!filesOk) return MockServer.err(403, "Forbidden");
        if (rest.equals("files")) {
            String link = (awayLink ? "https://elsewhere.example" : base) + "/forms/" + id + "/file-attachment/4/download?file=" + id + ".xlsx&as_attachment=true";
            StringBuilder media = new StringBuilder();
            for (String fn : attached(id).keySet()) media.append(media.length() > 0 ? "," : "").append('"').append(fn).append("\":{\"id\":5,\"formVersion\":null,\"filename\":\"")
                    .append(fn).append("\",\"downloadLink\":\"").append(awayLink ? "https://elsewhere.example" : base).append("/forms/").append(id)
                    .append("/file-attachment/5/download?file=").append(fn).append("&as_attachment=true\"}");
            String json = "{\"xForm\":{\"formId\":\"" + id + "\",\"version\":\"2611281\"},\"deployedGroupFiles\":{\"definitionFile\":{\"id\":0,"
                    + "\"formVersion\":\"2611281\",\"filename\":\"" + id + ".xlsx\",\"downloadLink\":\"" + link + "\"},"
                    + "\"xmlDefinitionFile\":{\"downloadLink\":\"" + base + "/forms/" + id + "/xml?t=1\"},\"mediaFiles\":{" + media + "}},"
                    + "\"draftGroupFiles\":null,\"previousDefinitionFiles\":[{\"formVersion\":\"2611270\",\"filename\":\"" + id + ".xlsx\","
                    + "\"downloadLink\":\"" + base + "/forms/" + id + "/file-attachment/3/download?file=" + id + ".xlsx&as_attachment=true\"}]}";
            return MockServer.text(json, "application/json");
        }
        if (rest.equals("file-attachment") && q.get("file") != null && !q.get("file").endsWith(".xlsx")) {
            String text = attached(id).get(q.get("file"));
            if (text == null) return MockServer.err(404, "Not found");
            return MockServer.text(text, "text/csv");
        }
        if (rest.equals("file-attachment")) {
            // No file given through /mock/formfile: the household and fieldwork forms have a questionnaire
            // built in, so xlsform(server) works on the practice server with no setup. Other forms have none.
            boolean builtIn = id.equals("household") || id.equals("fieldwork") || id.equals("village");
            if (formFile == null && !builtIn) return MockServer.err(404, "Not found");
            downloads++;
            try {
                byte[] xlsx;
                // fieldwork always uses its own built-in questionnaire (a file given for the tests is household's)
                if (formFile == null || id.equals("fieldwork") || id.equals("village")) {
                    try (java.io.InputStream in = Console.class.getResourceAsStream(id + "_form.xlsx")) {
                        if (in == null) return MockServer.err(404, "Not found");
                        xlsx = in.readAllBytes();
                    }
                } else xlsx = Files.readAllBytes(Paths.get(formFile));
                return new MockServer.Reply(200, xlsx,
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            } catch (Exception e) {
                return MockServer.err(404, "Not found");
            }
        }
        if (rest.equals("design")) {
            if (!token) return MockServer.err(403, "Forbidden");
            return MockServer.text("{\"fieldsRowsAndColumns\":[[\"type\",\"name\",\"label\"]],\"choicesRowsAndColumns\":[[\"list_name\",\"value\",\"label\"]]}",
                    "application/json");
        }
        return MockServer.err(404, "Not found");
    }

    static byte[] zip(String[] names, String[] texts) throws java.io.IOException {
        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
        try (java.util.zip.ZipOutputStream z = new java.util.zip.ZipOutputStream(bo)) {
            for (int i = 0; i < names.length; i++) {
                java.util.zip.ZipEntry e = new java.util.zip.ZipEntry(names[i]);
                e.setTime(1767225600000L);   // a fixed date, so the same request gives the same bytes
                z.putNextEntry(e);
                z.write(texts[i].getBytes(StandardCharsets.UTF_8));
                z.closeEntry();
            }
        }
        return bo.toByteArray();
    }

    static Map<String, String> form(String body) {
        Map<String, String> m = new HashMap<>();
        for (String kv : body.split("&")) {
            int e = kv.indexOf('=');
            if (e > 0) m.put(URLDecoder.decode(kv.substring(0, e), StandardCharsets.UTF_8), URLDecoder.decode(kv.substring(e + 1), StandardCharsets.UTF_8));
        }
        return m;
    }
}
