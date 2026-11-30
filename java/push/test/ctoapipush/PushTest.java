package ctoapipush;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Offline test: a small OpenRosa server with Digest login, receiving what Push sends. */
public class PushTest {
    static final List<String> xmls = new ArrayList<>();
    static final List<String> fileNames = new ArrayList<>();
    static int fails = 0, checks = 0;
    static final String NONCE = "abc123nonce";
    static boolean refuseList = false, refuseSubmit = false;

    public static void main(String[] a) throws Exception {
        Path dir = Paths.get(a[0]);
        HttpServer s = HttpServer.create(new InetSocketAddress("127.0.0.1", 8799), 0);
        s.createContext("/", ex -> {
            try { handle(ex, dir); } catch (Exception e) { e.printStackTrace(); ex.sendResponseHeaders(500, -1); }
            ex.close();
        });
        s.start();
        String srv = "server=http://localhost:8799";
        int rc = Push.run(new String[]{srv, "username=tester", "password=wrong", "form=ctoapi_test", "n=2"});
        ck("wrong password refused", rc == 672);
        Push.digest = null; Push.basic = false;
        rc = Push.run(new String[]{srv, "username=tester", "password=secret", "form=ctoapi_test", "n=12",
                "hhlist=" + dir.resolve("../../../realserver/hhlist.csv")});
        ck("push returns 0", rc == 0);
        ck("12 submissions received", xmls.size() == 12);
        String x1 = xmls.get(0), x3 = xmls.get(2);
        ck("root element and version", x1.contains("<data id=\"ctoapi_test\" version=\"2611271\">"));
        ck("template repeat copy used, members present", x1.contains("<members><member_name>"));
        ck("no jr:template attribute in submission", !x1.contains("template"));
        ck("instanceID", x1.contains("<instanceID>uuid:"));
        ck("hhid with leading zeros", x1.contains("<hhid>001</hhid>"));
        ck("region from hhlist", x1.contains("<region>South</region>"));
        ck("long note", x1.contains("x".repeat(2990)));
        ck("quotes escaped", x3.contains("O'Brien, &quot;Pat&quot;"));
        ck("18-digit id", x1.contains("<big_id>123456789012345001</big_id>"));
        ck("photo file sent", fileNames.contains("photo_001.jpg"));
        ck("text audit file sent", fileNames.contains("ta_001.csv"));
        ck("no photo when consent 0", !fileNames.contains("photo_004.jpg") && xmls.get(3).contains("<photo></photo>"));
        ck("timestamps with seconds", Pattern.compile("<starttime>2026-11-\\d\\dT\\d\\d:\\d\\d:00\\.000-05:00</starttime>").matcher(x1).find());
        rc = Push.run(new String[]{srv, "username=tester", "password=secret", "form=ctoapi_test_secure", "n=1"});
        ck("encrypted form refused", rc == 677 && xmls.size() == 12);
        rc = Push.run(new String[]{srv, "username=tester", "password=secret", "form=nosuch", "n=1"});
        ck("unknown form refused", rc == 677);
        // plans that refuse the form list: the kit's copy of the definition is used
        refuseList = true;
        rc = Push.run(new String[]{srv, "username=tester", "password=secret", "form=ctoapi_test", "n=2"});
        ck("form list refused (402): bundled definition used", rc == 0 && xmls.size() == 14);
        ck("bundled definition gives the same XML shape", xmls.get(13).contains("<data id=\"ctoapi_test\" version=\"2611271\">")
                && xmls.get(13).contains("<text_audit>ta_002.csv</text_audit>"));
        rc = Push.run(new String[]{srv, "username=tester", "password=secret", "form=other_form", "n=1"});
        ck("form list refused, form not bundled: error", rc == 677);
        refuseSubmit = true;
        rc = Push.run(new String[]{srv, "username=tester", "password=secret", "form=ctoapi_test", "n=3"});
        ck("submissions refused (402): stops after the first", rc == 677 && xmls.size() == 14);
        refuseList = false; refuseSubmit = false;
        System.out.println(x1.substring(0, Math.min(700, x1.length())).replace("x".repeat(2990), "x...x"));
        s.stop(0);
        System.out.println("PushTest: " + (checks - fails) + " of " + checks + " passed");
        System.exit(fails == 0 ? 0 : 1);
    }

    static void ck(String l, boolean ok) { checks++; if (!ok) fails++; System.out.println((ok ? "ok:   " : "FAIL: ") + l); }

    static String md5(String s) throws Exception {
        StringBuilder b = new StringBuilder();
        for (byte x : MessageDigest.getInstance("MD5").digest(s.getBytes(StandardCharsets.UTF_8))) b.append(String.format("%02x", x));
        return b.toString();
    }

    static void handle(HttpExchange ex, Path dir) throws Exception {
        String auth = ex.getRequestHeaders().getFirst("Authorization");
        boolean ok = false;
        if (auth != null && auth.startsWith("Digest ")) {
            Map<String, String> p = Push.params(auth.substring(7));
            String ha1 = md5("tester:ctotest:secret"), ha2 = md5(ex.getRequestMethod() + ":" + p.get("uri"));
            String want = md5(ha1 + ":" + NONCE + ":" + p.get("nc") + ":" + p.get("cnonce") + ":auth:" + ha2);
            ok = want.equals(p.get("response")) && ex.getRequestURI().toString().equals(p.get("uri"));
        }
        if (!ok) {
            ex.getResponseHeaders().add("WWW-Authenticate", "Digest realm=\"ctotest\", qop=\"auth\", nonce=\"" + NONCE + "\", opaque=\"op1\"");
            ex.sendResponseHeaders(401, -1);
            return;
        }
        String path = ex.getRequestURI().getPath();
        byte[] out;
        int code = 200;
        if ((path.equals("/formList") && refuseList) || (path.equals("/submission") && refuseSubmit)) {
            out = "<html><head><style>body {font-family:Tahoma}</style></head><body><h1>HTTP Status 402 – Payment Required</h1></body></html>".getBytes(StandardCharsets.UTF_8);
            code = 402;
        } else if (path.equals("/formList")) {
            out = ("<xforms xmlns=\"http://openrosa.org/xforms/xformsList\">"
                + "<xform><formID>ctoapi_test</formID><name>t</name><version>2611271</version><downloadUrl>http://localhost:8799/forms/ctoapi_test.xml</downloadUrl></xform>"
                + "<xform><formID>ctoapi_test_secure</formID><name>s</name><version>2611271</version><downloadUrl>http://localhost:8799/forms/ctoapi_test_secure.xml</downloadUrl></xform>"
                + "</xforms>").getBytes(StandardCharsets.UTF_8);
        } else if (path.startsWith("/forms/")) {
            out = Files.readAllBytes(dir.resolve(path.substring(7)));
        } else if (path.equals("/submission")) {
            String ct = ex.getRequestHeaders().getFirst("Content-Type");
            String b = ct.substring(ct.indexOf("boundary=") + 9);
            String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.ISO_8859_1);
            Matcher m = Pattern.compile("name=\"([^\"]+)\"; filename=\"([^\"]+)\"").matcher(body);
            while (m.find()) if (!m.group(1).equals("xml_submission_file")) fileNames.add(m.group(2));
            int i = body.indexOf("<?xml"), j = body.indexOf("\r\n--" + b, i);
            String xml = new String(body.substring(i, j).getBytes(StandardCharsets.ISO_8859_1), StandardCharsets.UTF_8);
            javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder()
                .parse(new java.io.ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));   // must be well-formed
            xmls.add(xml);
            code = 201;
            out = "<OpenRosaResponse xmlns=\"http://openrosa.org/http/response\"><message>ok</message></OpenRosaResponse>".getBytes(StandardCharsets.UTF_8);
        } else { ex.sendResponseHeaders(404, -1); return; }
        ex.sendResponseHeaders(code, out.length);
        try (OutputStream o = ex.getResponseBody()) { o.write(out); }
    }
}
