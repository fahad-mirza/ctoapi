package ctoapipush;

import com.stata.sfi.Macro;
import com.stata.sfi.SFIToolkit;

import javax.imageio.ImageIO;
import javax.xml.parsers.DocumentBuilderFactory;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * Sends generated test submissions to a SurveyCTO form, the same way SurveyCTO Collect does
 * (the OpenRosa submission interface: POST /submission with the submission XML and its files).
 *
 * This is a testing aid for the ctoapi kit, not part of the ctoapi package: the SurveyCTO REST API
 * has no way to create submissions. It reads the form's own definition from the server (formList),
 * so the XML always matches the deployed version, and fills each field by name. Fields it does not
 * know are left empty. Encrypted forms are refused (their submissions must be encrypted on the device).
 *
 * Called from Stata by ctoapi_push.ado through javacall ctoapipush.Push run.
 */
public final class Push {

    static String server, user, pass;
    static HttpClient client;
    static String digest;            // last Digest challenge, reused with a rising nonce count
    static int nc = 0;
    static boolean basic = false;

    public static int run(String[] argv) {
        Map<String, String> a = new HashMap<>();
        for (String s : argv) {
            int i = s.indexOf('=');
            if (i > 0) a.put(s.substring(0, i), s.substring(i + 1));
        }
        try {
            Path pwd = Paths.get(a.getOrDefault("pwd", "."));
            if (a.containsKey("credentials")) readCredentials(pwd.resolve(a.get("credentials")));
            if (a.containsKey("server")) server = a.get("server");
            if (a.containsKey("username")) user = a.get("username");
            if (a.containsKey("password")) pass = a.get("password");
            if (server == null || user == null || pass == null)
                throw new IOException("give credentials(file), or server(), username() and password()");
            server = normalise(server);
            String form = req(a, "form");
            int n = Integer.parseInt(a.getOrDefault("n", "12"));
            long seed = Long.parseLong(a.getOrDefault("seed", "20261127"));
            Map<String, String[]> hh = a.containsKey("hhlist") ? readList(pwd.resolve(a.get("hhlist"))) : new HashMap<>();

            try { SFIToolkit.loadStataProxySettings(); } catch (Throwable t) { /* no proxy set */ }
            client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
                    .connectTimeout(Duration.ofSeconds(30))
                    .followRedirects(HttpClient.Redirect.NORMAL).build();

            // 1. the deployed form definition, so the XML matches it exactly
            Document xf;
            try {
                String url = findForm(form);
                xf = parse(send("GET", url, null, null).body);
            } catch (FormListException e) {
                // some plans refuse the form list to programs other than SurveyCTO's own apps;
                // the kit's own test forms come with their definition, so carry on with that
                java.io.InputStream in = Push.class.getResourceAsStream("/ctoapipush/" + form + ".xml");
                if (in == null) throw e;
                say("note: " + e.getMessage());
                say("note: using the copy of the " + form + " definition that comes with the kit instead");
                xf = parse(in.readAllBytes());
            }
            Element inst = primaryInstance(xf);
            if (xf.getElementsByTagNameNS("*", "submission").getLength() > 0) {
                Element sub = (Element) xf.getElementsByTagNameNS("*", "submission").item(0);
                if (!sub.getAttribute("base64RsaPublicKey").isEmpty())
                    throw new IOException("form " + form + " is encrypted. Its submissions must be encrypted on the device, "
                            + "which this sender cannot do. Fill it in a few times with the web form instead: "
                            + server + "/collect/" + form);
            }
            say("Form " + form + " version " + inst.getAttribute("version") + " (root element " + inst.getTagName() + ")");

            // 2. generate and send
            Random rnd = new Random(seed);
            int sent = 0, failed = 0;
            for (int i = 1; i <= n; i++) {
                Gen g = new Gen(i, rnd, hh);
                StringBuilder xml = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>");
                write(xml, inst, g, true);
                List<Part> parts = new ArrayList<>();
                parts.add(new Part("xml_submission_file", "submission.xml", "text/xml",
                        xml.toString().getBytes(StandardCharsets.UTF_8)));
                parts.addAll(g.files.values());
                Resp r = postSubmission(parts);
                if (r.code == 201 || r.code == 202 || r.code == 200) {
                    sent++;
                    say("  sent submission " + i + " of " + n + " (" + g.files.size() + " file"
                            + (g.files.size() == 1 ? "" : "s") + ")");
                } else {
                    failed++;
                    err("  submission " + i + " refused (" + status(r.code) + "): " + snippet(r.body));
                    if (r.code == 401 || r.code == 402 || r.code == 403) {
                        if (r.code == 402 || r.code == 403)
                            err("SurveyCTO does not accept submissions from outside its own apps on this account or plan. "
                                    + "Fill the form a few times in the browser instead: " + server + "/collect/" + form);
                        break;
                    }
                }
            }
            say(sent + " submission" + (sent == 1 ? "" : "s") + " sent to " + form + ", " + failed + " failed");
            Macro.setLocal("_push_sent", String.valueOf(sent));
            Macro.setLocal("_push_failed", String.valueOf(failed));
            return failed > 0 && sent == 0 ? 677 : 0;
        } catch (Exception e) {
            err(e.getMessage() == null ? e.toString() : e.getMessage());
            return e instanceof AuthException ? 672 : 677;
        }
    }

    // ------------------------------------------------------------------ the submission XML

    /** Writes an element and its children, filling leaves from the generator; repeats use the jr:template copy. */
    static void write(StringBuilder x, Element e, Gen g, boolean root) {
        String name = e.getTagName();
        List<Element> kids = children(e);
        if (root) {
            x.append('<').append(name).append(" id=\"").append(esc(e.getAttribute("id"))).append('"');
            if (!e.getAttribute("version").isEmpty()) x.append(" version=\"").append(esc(e.getAttribute("version"))).append('"');
            x.append('>');
        } else {
            x.append('<').append(name).append('>');
        }
        if (kids.isEmpty()) {
            x.append(esc(g.value(name)));
        } else {
            // a repeat appears as a jr:template copy plus maybe one plain copy; use the template once per row
            Map<String, Element> templates = new LinkedHashMap<>();
            for (Element k : kids) if (isTemplate(k)) templates.put(k.getTagName(), k);
            for (Element k : kids) {
                String kn = k.getTagName();
                if (templates.containsKey(kn)) {
                    if (k != templates.get(kn)) continue;        // skip the plain copy
                    int rows = g.rows(kn);
                    for (int r = 1; r <= rows; r++) {
                        g.enter(kn, r);
                        write(x, k, g, false);
                        g.leave(kn);
                    }
                } else if (kn.equals("meta")) {
                    x.append("<meta><instanceID>").append(g.instanceId).append("</instanceID></meta>");
                } else {
                    write(x, k, g, false);
                }
            }
        }
        x.append("</").append(name).append('>');
    }

    static boolean isTemplate(Element e) {
        return e.hasAttributeNS("http://openrosa.org/javarosa", "template") || e.hasAttribute("jr:template");
    }

    /** Test data, made up but realistic, with the awkward cases the ctoapi checks look for. */
    static final class Gen {
        final int i;
        final Random rnd;
        final Map<String, String[]> hh;
        final String instanceId = "uuid:" + UUID.randomUUID();
        final Map<String, Part> files = new LinkedHashMap<>();
        final Map<String, Integer> pos = new HashMap<>();
        final String hhid;
        final boolean consent;
        final int members;
        final int[] plots;
        final OffsetDateTime start;

        static final java.time.format.DateTimeFormatter ISO =
                java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSXXX");
        static final String[] FIRST = {"Amina", "Bilal", "Chen", "Dana", "Esi", "Farid", "Grace", "Hassan", "Ines", "Juan", "Kofi", "Lena"};
        static final String[] LAST = {"Khan", "Mensah", "Garcia", "Nguyen", "Okafor", "Silva", "Rossi", "Ali", "Dubois", "Smith"};

        Gen(int i, Random rnd, Map<String, String[]> hh) {
            this.i = i;
            this.rnd = rnd;
            this.hh = hh;
            hhid = String.format("%03d", i);
            consent = i % 4 != 0;                        // every 4th household: no photo
            members = 1 + rnd.nextInt(4);
            plots = new int[members + 1];
            for (int m = 1; m <= members; m++) plots[m] = rnd.nextInt(3);   // 0 to 2 plots each
            start = OffsetDateTime.of(2026, 11, 2 + (i % 20), 8 + rnd.nextInt(8), rnd.nextInt(60), 0, 0, ZoneOffset.ofHours(-5));
        }

        int rows(String repeat) {
            if (repeat.equals("members")) return members;
            if (repeat.equals("plots")) return plots[pos.getOrDefault("members", 1)];
            return 1;
        }
        void enter(String repeat, int r) { pos.put(repeat, r); }
        void leave(String repeat) { pos.remove(repeat); }

        String value(String f) {
            int m = pos.getOrDefault("members", 1);
            switch (f) {
                case "starttime": return start.format(ISO);
                case "endtime": return start.plusMinutes(12 + rnd.nextInt(30)).format(ISO);
                case "deviceid": return "ctoapi-push";
                case "hhid": return hhid;
                case "region": { String[] r = hh.get(hhid); return r == null ? "" : r[0]; }
                case "resp_name":
                    if (i == 3) return "O'Brien, \"Pat\"";                    // quotes and a comma
                    if (i == 5) return "Zoë Ångström-Łukasz";                  // non-ASCII letters
                    return FIRST[i % FIRST.length] + " " + LAST[(i * 7) % LAST.length];
                case "age": return String.valueOf(18 + rnd.nextInt(60));
                case "income": return (i % 3 == 0) ? "" : String.format(java.util.Locale.ROOT, "%.2f", 50 + rnd.nextDouble() * 950);
                case "visit_date": return LocalDate.from(start).toString();
                case "consent": return consent ? "1" : "0";
                case "crops": { String[] c = {"1", "2", "3", "96"}; return c[i % 4] + (i % 2 == 0 ? " " + c[(i + 1) % 4] : ""); }
                case "gps": return String.format(java.util.Locale.ROOT, "%.6f %.6f %.1f %.1f",
                        38.9 + rnd.nextDouble() * 0.1, -77.1 + rnd.nextDouble() * 0.1, 50 + rnd.nextDouble() * 20, 3 + rnd.nextDouble() * 10);
                case "notes":
                    if (i == 1) return "Long note: " + "x".repeat(2990);       // over 2045 bytes: strL in Stata
                    if (i == 2) return "First line\nSecond line, with a comma\nThird line";
                    return "Visit " + i + " went well.";
                case "big_id": return String.valueOf(123456789012345000L + i);  // 18 digits: must stay text
                case "photo":
                    if (!consent) return "";
                    String pf = "photo_" + hhid + ".jpg";
                    files.put(pf, new Part(pf, pf, "image/jpeg", photo(i)));
                    return pf;
                case "text_audit": {
                    String tf = "ta_" + hhid + ".csv";
                    StringBuilder t = new StringBuilder("Field name,Total duration (seconds),First appeared (seconds into survey)\n");
                    int at = 0;
                    for (String q : new String[]{"hhid", "resp_name", "age", "income", "visit_date", "consent", "crops", "gps", "notes", "big_id"}) {
                        int d = 2 + rnd.nextInt(40);
                        t.append(q).append(',').append(d).append(',').append(at).append('\n');
                        at += d;
                    }
                    files.put(tf, new Part(tf, tf, "text/csv", t.toString().getBytes(StandardCharsets.UTF_8)));
                    return tf;
                }
                case "member_name": return m == 1 ? FIRST[i % FIRST.length] : FIRST[(i + m * 5) % FIRST.length];
                case "member_age": return String.valueOf(m == 1 ? 30 + rnd.nextInt(30) : rnd.nextInt(70));
                case "plot_size": return String.format(java.util.Locale.ROOT, "%.2f", 0.25 + rnd.nextDouble() * 4);
                case "n_members": return String.valueOf(members);
                default: return "";
            }
        }
    }

    static byte[] photo(int i) {
        try {
            BufferedImage im = new BufferedImage(320, 240, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = im.createGraphics();
            g.setColor(new Color(Color.HSBtoRGB((i * 0.13f) % 1f, 0.5f, 0.85f)));
            g.fillRect(0, 0, 320, 240);
            g.setColor(Color.WHITE);
            g.fillRect(60, 90, 200, 110);
            g.setColor(Color.DARK_GRAY);
            g.fillRect(140, 140, 40, 60);
            try { g.drawString("ctoapi test household " + i, 80, 60); } catch (Throwable t) { /* no fonts: plain picture */ }
            g.dispose();
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            ImageIO.write(im, "jpg", o);
            return o.toByteArray();
        } catch (Throwable t) {
            // no image support in this Java: a tiny valid JPEG (1x1 grey)
            return Base64.getDecoder().decode("/9j/4AAQSkZJRgABAQEASABIAAD/2wBDAP//////////////////////////////////////////////////////////////////////////////////////wgALCAABAAEBAREA/8QAFBABAAAAAAAAAAAAAAAAAAAAAP/aAAgBAQABPxA=");
        }
    }

    // ------------------------------------------------------------------ server calls

    static String findForm(String form) throws IOException {
        Resp r = send("GET", server + "/formList", null, null);
        if (r.code != 200) throw new FormListException("the server refused the form list (" + status(r.code) + ")");
        Document d = parse(r.body);
        NodeList xs = d.getElementsByTagNameNS("*", "xform");
        List<String> ids = new ArrayList<>();
        for (int k = 0; k < xs.getLength(); k++) {
            Element x = (Element) xs.item(k);
            String id = text(x, "formID");
            ids.add(id);
            if (form.equals(id)) {
                String u = text(x, "downloadUrl");
                if (u.isEmpty()) throw new IOException("the form list gives no download address for " + form);
                return u;
            }
        }
        throw new IOException("form " + form + " is not on " + server + " (or this user cannot fill it). Forms there: "
                + (ids.isEmpty() ? "none" : String.join(", ", ids)) + ". Upload realserver/" + form + ".xlsx first.");
    }

    static Resp postSubmission(List<Part> parts) throws IOException {
        String b = "----ctoapipush" + UUID.randomUUID().toString().replace("-", "");
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        for (Part p : parts) {
            o.writeBytes(("--" + b + "\r\nContent-Disposition: form-data; name=\"" + p.name + "\"; filename=\"" + p.file
                    + "\"\r\nContent-Type: " + p.type + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
            o.writeBytes(p.data);
            o.writeBytes("\r\n".getBytes(StandardCharsets.UTF_8));
        }
        o.writeBytes(("--" + b + "--\r\n").getBytes(StandardCharsets.UTF_8));
        return send("POST", server + "/submission", o.toByteArray(), "multipart/form-data; boundary=" + b);
    }

    /** One request with OpenRosa headers; answers a Digest or Basic login challenge and retries once. */
    static Resp send(String method, String url, byte[] body, String type) throws IOException {
        for (int attempt = 0; attempt < 3; attempt++) {
            HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(120))
                    .header("X-OpenRosa-Version", "1.0")
                    .header("User-Agent", "ctoapi-push (ctoapi test kit)");
            if (type != null) b.header("Content-Type", type);
            String auth = authHeader(method, URI.create(url));
            if (auth != null) b.header("Authorization", auth);
            b.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofByteArray(body));
            HttpResponse<byte[]> r;
            try {
                r = client.send(b.build(), HttpResponse.BodyHandlers.ofByteArray());
            } catch (InterruptedException e) {
                throw new IOException("interrupted");
            }
            if (r.statusCode() == 401) {
                String ch = r.headers().allValues("WWW-Authenticate").stream()
                        .filter(h -> h.regionMatches(true, 0, "Digest", 0, 6)).findFirst().orElse(null);
                boolean stale = ch != null && ch.toLowerCase().contains("stale=true");
                if (ch != null && (digest == null || stale || attempt == 0)) {
                    digest = ch;
                    nc = 0;
                    continue;
                }
                if (ch == null && !basic) { basic = true; continue; }
                throw new AuthException("login refused (HTTP 401): check the username and password. "
                        + "This user also needs permission to submit data to the form.");
            }
            return new Resp(r.statusCode(), r.body());
        }
        throw new AuthException("login refused (HTTP 401) after retrying");
    }

    static String authHeader(String method, URI u) {
        if (digest != null) {
            Map<String, String> p = params(digest.substring(6));
            String realm = p.getOrDefault("realm", ""), nonce = p.getOrDefault("nonce", "");
            String qop = p.get("qop");
            String uri = u.getRawPath() + (u.getRawQuery() == null ? "" : "?" + u.getRawQuery());
            String ha1 = md5(user + ":" + realm + ":" + pass), ha2 = md5(method + ":" + uri);
            StringBuilder h = new StringBuilder("Digest username=\"" + user + "\", realm=\"" + realm + "\", nonce=\"" + nonce
                    + "\", uri=\"" + uri + "\"");
            if (qop != null) {
                String q = qop.contains("auth") ? "auth" : qop;
                String ncs = String.format("%08x", ++nc), cnonce = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
                h.append(", qop=").append(q).append(", nc=").append(ncs).append(", cnonce=\"").append(cnonce).append('"')
                 .append(", response=\"").append(md5(ha1 + ":" + nonce + ":" + ncs + ":" + cnonce + ":" + q + ":" + ha2)).append('"');
            } else {
                h.append(", response=\"").append(md5(ha1 + ":" + nonce + ":" + ha2)).append('"');
            }
            if (p.containsKey("opaque")) h.append(", opaque=\"").append(p.get("opaque")).append('"');
            if (p.containsKey("algorithm")) h.append(", algorithm=").append(p.get("algorithm"));
            return h.toString();
        }
        if (basic) return "Basic " + Base64.getEncoder().encodeToString((user + ":" + pass).getBytes(StandardCharsets.UTF_8));
        return null;
    }

    static Map<String, String> params(String s) {
        Map<String, String> m = new HashMap<>();
        Matcher x = Pattern.compile("(\\w+)\\s*=\\s*(?:\"([^\"]*)\"|([^,\\s]+))").matcher(s);
        while (x.find()) m.put(x.group(1).toLowerCase(), x.group(2) != null ? x.group(2) : x.group(3));
        return m;
    }

    // ------------------------------------------------------------------ helpers

    static Element primaryInstance(Document xf) throws IOException {
        NodeList ins = xf.getElementsByTagNameNS("*", "instance");
        for (int k = 0; k < ins.getLength(); k++) {
            Element in = (Element) ins.item(k);
            if (in.hasAttribute("id") || in.hasAttribute("src")) continue;   // secondary instances (choices, csv)
            for (Element c : children(in)) return c;
        }
        throw new IOException("could not find the form's data structure in its definition");
    }

    static List<Element> children(Element e) {
        List<Element> l = new ArrayList<>();
        for (Node n = e.getFirstChild(); n != null; n = n.getNextSibling())
            if (n instanceof Element) l.add((Element) n);
        return l;
    }

    static String text(Element e, String tag) {
        NodeList l = e.getElementsByTagNameNS("*", tag);
        return l.getLength() == 0 ? "" : l.item(0).getTextContent().trim();
    }

    static Document parse(byte[] xml) throws IOException {
        try {
            DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
            f.setNamespaceAware(true);
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            return f.newDocumentBuilder().parse(new ByteArrayInputStream(xml));
        } catch (Exception e) {
            throw new IOException("the server's reply is not the XML expected: " + snippet(xml));
        }
    }

    static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    static String md5(String s) {
        try {
            byte[] h = MessageDigest.getInstance("MD5").digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder b = new StringBuilder();
            for (byte x : h) b.append(String.format("%02x", x));
            return b.toString();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    static String normalise(String s) throws IOException {
        s = s.trim();
        while (s.endsWith("/")) s = s.substring(0, s.length() - 1);
        if (!s.contains("://")) s = s.contains(".") ? "https://" + s : "https://" + s + ".surveycto.com";
        boolean local = s.startsWith("http://localhost") || s.startsWith("http://127.0.0.1");
        if (s.startsWith("http://") && !local) throw new IOException("server() must use https://");
        return s;
    }

    static void readCredentials(Path p) throws IOException {
        if (!Files.exists(p)) throw new IOException("credentials file not found: " + p);
        for (String line : Files.readAllLines(p, StandardCharsets.UTF_8)) {
            line = line.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            int i = line.indexOf(':');
            if (i < 0) continue;
            String k = line.substring(0, i).trim().toLowerCase(), v = line.substring(i + 1).trim();
            if (k.equals("server")) server = v;
            else if (k.equals("username")) user = v;
            else if (k.equals("password")) pass = v;
        }
    }

    /** hhlist.csv: hhid, region, ... (first column is the key). Values with commas are not expected. */
    static Map<String, String[]> readList(Path p) throws IOException {
        Map<String, String[]> m = new HashMap<>();
        if (!Files.exists(p)) return m;
        List<String> lines = Files.readAllLines(p, StandardCharsets.UTF_8);
        for (int k = 1; k < lines.size(); k++) {
            String[] c = lines.get(k).split(",", -1);
            if (c.length > 1) m.put(c[0].trim(), new String[]{c[1].trim()});
        }
        return m;
    }

    static String req(Map<String, String> a, String k) throws IOException {
        String v = a.get(k);
        if (v == null || v.isEmpty()) throw new IOException(k + "() is required");
        return v;
    }

    static String status(int code) {
        switch (code) {
            case 401: return "HTTP 401, login refused";
            case 402: return "HTTP 402, Payment Required: not included in this SurveyCTO plan";
            case 403: return "HTTP 403, not allowed for this user";
            case 404: return "HTTP 404, not found";
            default: return "HTTP " + code;
        }
    }

    static String snippet(byte[] b) {
        String s = b == null ? "" : new String(b, StandardCharsets.UTF_8)
                .replaceAll("(?is)<(style|script|head)[^>]*>.*?</\\1>", " ")
                .replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ").trim();
        return s.length() > 300 ? s.substring(0, 300) + "..." : s;
    }

    static void say(String s) {
        StringBuilder b = new StringBuilder("{txt}");
        for (char c : s.toCharArray()) b.append(c == '{' ? "{c -(}" : c == '}' ? "{c )-}" : String.valueOf(c));
        SFIToolkit.displayln(b.toString());
    }
    static void err(String s) { SFIToolkit.errorln(s.replace("{", "(").replace("}", ")")); }

    static final class Part {
        final String name, file, type;
        final byte[] data;
        Part(String name, String file, String type, byte[] data) { this.name = name; this.file = file; this.type = type; this.data = data; }
    }

    static final class Resp {
        final int code;
        final byte[] body;
        Resp(int code, byte[] body) { this.code = code; this.body = body; }
    }

    static final class FormListException extends IOException {
        FormListException(String m) { super(m); }
    }

    static final class AuthException extends IOException {
        AuthException(String m) { super(m); }
    }
}
