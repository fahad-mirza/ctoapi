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
    static final List<String> FORMS = List.of("household", "secure_form", "longnames");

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
        boolean filesOk = session || (basicFiles && basic && (rest.equals("files") || rest.equals("file-attachment")));
        if (!filesOk) return MockServer.err(403, "Forbidden");
        if (rest.equals("files")) {
            String link = (awayLink ? "https://elsewhere.example" : base) + "/forms/" + id + "/file-attachment/4/download?file=" + id + ".xlsx&as_attachment=true";
            String json = "{\"xForm\":{\"formId\":\"" + id + "\",\"version\":\"2611281\"},\"deployedGroupFiles\":{\"definitionFile\":{\"id\":0,"
                    + "\"formVersion\":\"2611281\",\"filename\":\"" + id + ".xlsx\",\"downloadLink\":\"" + link + "\"},"
                    + "\"xmlDefinitionFile\":{\"downloadLink\":\"" + base + "/forms/" + id + "/xml?t=1\"},\"mediaFiles\":{}},"
                    + "\"draftGroupFiles\":null,\"previousDefinitionFiles\":[{\"formVersion\":\"2611270\",\"filename\":\"" + id + ".xlsx\","
                    + "\"downloadLink\":\"" + base + "/forms/" + id + "/file-attachment/3/download?file=" + id + ".xlsx&as_attachment=true\"}]}";
            return MockServer.text(json, "application/json");
        }
        if (rest.equals("file-attachment")) {
            // No file given through /mock/formfile: the household and fieldwork forms have a questionnaire
            // built in, so xlsform(server) works on the practice server with no setup. Other forms have none.
            boolean builtIn = id.equals("household") || id.equals("fieldwork");
            if (formFile == null && !builtIn) return MockServer.err(404, "Not found");
            downloads++;
            try {
                byte[] xlsx;
                // fieldwork always uses its own built-in questionnaire (a file given for the tests is household's)
                if (formFile == null || id.equals("fieldwork")) {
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

    static Map<String, String> form(String body) {
        Map<String, String> m = new HashMap<>();
        for (String kv : body.split("&")) {
            int e = kv.indexOf('=');
            if (e > 0) m.put(URLDecoder.decode(kv.substring(0, e), StandardCharsets.UTF_8), URLDecoder.decode(kv.substring(e + 1), StandardCharsets.UTF_8));
        }
        return m;
    }
}
