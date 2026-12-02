package ctoapimock;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import ctoapimock.lib.Json;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.Executors;

/**
 * A stand-in SurveyCTO server for testing ctoapi without a real server.
 *
 * It follows the published OpenAPI specifications (Server API v1 and v2, Nov 2026):
 * same paths, parameters, status codes and error format, including the documented
 * quirks (date required on v2 wide JSON, upload mode only read from the metadata part,
 * "replace" giving 500, a missing attachment giving 400, and so on). Data is invented.
 *
 * Login: username "tester", password "secret"; or header oauth-access-token: testtoken. More logins,
 * for passwords with characters Stata treats specially, are listed where the login is checked.
 * Start from Stata:  javacall ctoapimock.MockServer start, jar(ctoapi_mock.jar) args("port=8765")
 * Control endpoints (for tests):  POST /mock/busy?n=2   next n API requests get 409 "parallel"
 *                                 POST /mock/throttle?secs=3   next date=0 request gets 417
 *                                 POST /mock/ratelimit?n=5     requests per minute before 429
 *                                 POST /mock/reset             restore the starting data
 */
public final class MockServer {

    private static HttpServer server;
    private static int port;
    static final Object LOCK = new Object();

    // ------------------------------------------------------------ state
    static int rateLimit = 100000, maxLimit = 1000, busy = 0, throttleSecs = 0;
    static long rateWindow = 60000;
    static int bigN = 0, bigK = 0;
    static String mediaDir = null;   // folder with sensor stream files for the "fieldwork" form (/mock/mediadir?path=)
    static int failNext = 0;         // API requests still to refuse (/mock/failnext)
    static int extra = 0;            // submissions added with /mock/addsub (sync tests)   // size of the generated "bigform" (benchmarks)
    static final ArrayDeque<Long> hits = new ArrayDeque<>();
    static String lineBreak = null;
    static Map<String, Map<String, Object>> datasets;               // id -> metadata
    static Map<String, LinkedHashMap<String, Map<String, String>>> records; // id -> recordId -> values
    static Map<String, Map<String, String>> recordTimes;            // id -> recordId -> modifiedAt
    static TreeMap<String, Map<String, Object>> users;
    static TreeMap<Integer, Map<String, Object>> profiles;
    static Map<String, Integer> roleProfile;
    static Map<Integer, int[]> aiRuns;                              // runId -> {polls, cancelled}
    static Map<String, Object[]> aiKeys;                            // key -> {runId, body}
    static int nextProfile, nextRun;

    // ------------------------------------------------------------ javacall entry points

    public static int start(String[] args) {
        int p = 8765;
        for (String a : args) {
            if (a.startsWith("port=")) p = Integer.parseInt(a.substring(5));
            if (a.startsWith("maxlimit=")) maxLimit = Integer.parseInt(a.substring(9));
        }
        try {
            startServer(p);
            return 0;
        } catch (java.net.BindException e) {
            // port taken: most likely the mock is already running from an earlier call
            if (ping(p, "/mock/reset")) return 0;
            System.err.println("port " + p + " is in use by another program; choose another with port()");
            return 692;
        } catch (IOException e) {
            System.err.println("mock server could not start on port " + p + ": " + e.getMessage());
            return 692;
        }
    }

    public static int stop(String[] args) {
        int p = 8765;
        for (String a : args) if (a.startsWith("port=")) p = Integer.parseInt(a.substring(5));
        if (server != null) { server.stop(0); server = null; return 0; }
        ping(p, "/mock/stop");   // started by another class loader: ask it to stop
        return 0;
    }

    static boolean ping(int p, String path) {
        try {
            java.net.HttpURLConnection c = (java.net.HttpURLConnection)
                    new java.net.URL("http://127.0.0.1:" + p + path).openConnection();
            c.setRequestMethod("POST");
            c.setConnectTimeout(2000);
            c.setReadTimeout(2000);
            int code = c.getResponseCode();
            c.disconnect();
            return code == 200;
        } catch (IOException e) {
            return false;
        }
    }

    public static void main(String[] args) throws IOException {
        start(args);
        System.out.println("mock SurveyCTO server on http://localhost:" + port);
    }

    public static synchronized void startServer(int p) throws IOException {
        if (server != null) return;
        reset();
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", p), 0);
        server.createContext("/", MockServer::handle);
        server.setExecutor(Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r, "ctoapi-mock");
            t.setDaemon(true);
            return t;
        }));
        server.start();
        port = server.getAddress().getPort();
    }

    public static int port() { return port; }

    static void reset() {
        synchronized (LOCK) {
            rateLimit = 100000; rateWindow = 60000; busy = 0; extra = 0; throttleSecs = 0; hits.clear(); lineBreak = null;
            datasets = new LinkedHashMap<>(); records = new HashMap<>(); recordTimes = new HashMap<>(); Datasets.seenFields.clear();
            users = new TreeMap<>(); profiles = new TreeMap<>(); roleProfile = new HashMap<>();
            aiRuns = new HashMap<>(); aiKeys = new HashMap<>();
            nextProfile = 1; nextRun = 100;
            Map<String, Object> cases = Json.obj("id", "cases", "title", "Cases", "discriminator", "CASES",
                    "groupId", new Json.Num("1"), "allowOfflineUpdates", true, "uniqueRecordField", "id",
                    "createdOn", "2026-01-05T10:00:00Z", "modifiedOn", "2026-01-05T10:00:00Z", "status", "READY",
                    "version", new Json.Num("1"));
            datasets.put("cases", new LinkedHashMap<>(cases));
            LinkedHashMap<String, Map<String, String>> recs = new LinkedHashMap<>();
            Map<String, String> times = new LinkedHashMap<>();
            for (int i = 1; i <= 3; i++) {
                String id = "H00" + i;
                LinkedHashMap<String, String> v = new LinkedHashMap<>();
                v.put("id", id); v.put("label", "Household " + i); v.put("users", "enum" + i); v.put("formids", "household");
                recs.put(id, v);
                times.put(id, "2026-01-0" + (5 + i) + "T08:00:00Z");
            }
            records.put("cases", recs);
            recordTimes.put("cases", times);
            users.put("admin@example.org", Json.obj("username", "admin@example.org", "roleId", "admin"));
            users.put("enum1", Json.obj("username", "enum1", "roleId", "enumerator"));
        }
    }

    // ------------------------------------------------------------ dispatch

    static void handle(HttpExchange ex) throws IOException {
        Reply r;
        try {
            r = route(ex);
        } catch (Exception e) {
            r = err(500, "mock server error: " + e);
        }
        byte[] b = r.body == null ? new byte[0] : r.body;
        String ae = ex.getRequestHeaders().getFirst("Accept-Encoding");
        if (ae != null && ae.contains("gzip") && b.length > 1024 && r.status == 200) {
            ByteArrayOutputStream z = new ByteArrayOutputStream();
            try (java.util.zip.GZIPOutputStream g = new java.util.zip.GZIPOutputStream(z)) { g.write(b); }
            b = z.toByteArray();
            ex.getResponseHeaders().set("Content-Encoding", "gzip");
            gzipped++;
        }
        ex.getResponseHeaders().set("Content-Type", r.type);
        for (Map.Entry<String, String> e : r.headers.entrySet()) ex.getResponseHeaders().add(e.getKey(), e.getValue());
        ex.sendResponseHeaders(r.status, b.length == 0 ? -1 : b.length);
        if (b.length > 0) try (OutputStream o = ex.getResponseBody()) { o.write(b); }
        ex.close();
    }

    static final class Reply {
        int status; byte[] body; String type;
        Map<String, String> headers = new LinkedHashMap<>();
        Reply(int s, byte[] b, String t) { status = s; body = b; type = t; }
        Reply h(String k, String v) { headers.put(k, v); return this; }
    }

    static Reply json(int st, Object o) {
        return new Reply(st, Json.write(o).getBytes(StandardCharsets.UTF_8), "application/json");
    }
    static Reply ok(Object o) { return json(200, o); }
    static Reply text(String t, String type) { return new Reply(200, t.getBytes(StandardCharsets.UTF_8), type); }
    static Reply err(int st, String msg) {
        return json(st, Json.obj("error", Json.obj("code", new Json.Num(Integer.toString(st)), "message", msg, "responseObject", Json.NULL)));
    }

    /** Every API request received, as "METHOD rawpath" (used by the coverage check). */
    public static final List<String> seen = Collections.synchronizedList(new ArrayList<>());
    public static volatile int gzipped = 0;

    static Reply route(HttpExchange ex) throws IOException {
        String method = ex.getRequestMethod();
        URI uri = ex.getRequestURI();
        String path = uri.getRawPath();
        if (path.startsWith("/api/")) seen.add(method + " " + path);
        Map<String, String> q = query(uri.getRawQuery());
        byte[] body = readAll(ex.getRequestBody());
        String ctype = ex.getRequestHeaders().getFirst("Content-Type");

        // the test server answers only when it is addressed as this computer: a web page open in a
        // browser cannot reach it under another name (DNS rebinding)
        String hostHeader = ex.getRequestHeaders().getFirst("Host");
        String hostName = hostHeader == null ? "" : hostHeader.replaceFirst(":\\d+$", "").toLowerCase();
        if (!(hostName.equals("localhost") || hostName.equals("127.0.0.1") || hostName.equals("[::1]")))
            return err(403, "The test server only answers requests addressed to localhost");
        if (path.startsWith("/mock/")) return control(path, q);
        // the web console and the OpenRosa form list (not part of the REST API)
        Reply con = Console.route(method, path, q, body, ex.getRequestHeaders());
        if (con != null) return con;

        // authentication
        String auth = ex.getRequestHeaders().getFirst("Authorization");
        String tok = ex.getRequestHeaders().getFirst("oauth-access-token");
        // logins: tester/secret, and users whose passwords hold characters that Stata treats specially
        // (a double quote, a dollar sign, a left quote, spaces at the ends); tokens: testtoken and tok$en
        boolean authed = "testtoken".equals(tok) || "tok$en".equals(tok);
        for (String login : new String[] {"tester:secret", "quoter:pa\"ss", "dollar:pa$word", "digit:pa$5",
                "enddollar:pa$", "dollar: pa$word ", "ticker:pa`x'ss", "mix:a\"b$c`d'e"}) {
            if (("Basic " + Base64.getEncoder().encodeToString(login.getBytes(StandardCharsets.UTF_8))).equals(auth)) authed = true;
        }
        if (!authed) return err(401, "Full authentication is required to access this resource");
        // /mock/failnext?n=N: the next N API requests are refused, to test what a command does when a download fails
        if (failNext > 0) { failNext--; return err(400, "This request was refused on purpose (test server, /mock/failnext)"); }

        synchronized (LOCK) {
            long now = System.currentTimeMillis();
            while (!hits.isEmpty() && now - hits.peekFirst() > rateWindow) hits.pollFirst();
            if (hits.size() >= rateLimit) return err(429, "Too many requests");
            hits.addLast(now);
            if (busy > 0) {
                busy--;
                return err(409, "Your request was rejected because another one is currently being served; the server API does not support parallel requests, so please try again.");
            }
        }

        List<String> seg = segments(path);
        if (seg.size() < 2 || !seg.get(0).equals("api")) return err(404, "Not found");
        String ver = seg.get(1);
        List<String> s = seg.subList(2, seg.size());
        Multipart mp = (ctype != null && ctype.startsWith("multipart/form-data")) ? Multipart.parse(body, ctype) : null;

        if (ver.equals("v1")) return v1(method, s, q);
        if (!ver.equals("v2")) return err(404, "Not found");
        if (s.isEmpty()) return err(404, "Not found");
        switch (s.get(0)) {
            case "forms": return forms(method, s, q, body, mp);
            case "datasets": return Datasets.route(method, s, q, body, mp);
            case "groups": return Admin.groups(q);
            case "roles": return Admin.roles(s, q);
            case "teams": return Admin.teams(q);
            case "users": return Admin.users(method, s, q, body, mp);
            case "workflow-profiles": return Admin.profiles(method, s, body);
            case "ai": return Admin.ai(method, s, body, ex.getRequestHeaders().getFirst("Idempotency-Key"));
            case "mock-redirect": {
                // security tests: a redirect within this server is followed; one to another address is refused
                String kind = s.size() > 1 ? s.get(1) : "";
                Reply r = new Reply(302, new byte[0], "text/plain");
                if (kind.equals("home")) return r.h("Location", "/api/v2/forms/ids");
                if (kind.equals("away")) return r.h("Location", "https://elsewhere.example/api/v2/forms/ids");
                if (kind.equals("loop")) return r.h("Location", "/api/v2/mock-redirect/loop");
                if (kind.equals("post")) return new Reply(307, new byte[0], "text/plain").h("Location", "/api/v2/mock-redirect/echo");
                if (kind.equals("echo")) return ok(Json.obj("method", method, "bytes", new Json.Num(Integer.toString(body.length))));
                return err(404, "Not found");
            }
            default: return err(404, "Not found");
        }
    }

    static Reply control(String path, Map<String, String> q) {
        synchronized (LOCK) {
            switch (path) {
                case "/mock/busy": busy = Integer.parseInt(q.getOrDefault("n", "1")); break;
                case "/mock/throttle": throttleSecs = Integer.parseInt(q.getOrDefault("secs", "3")); break;
                case "/mock/ratelimit": rateLimit = Integer.parseInt(q.getOrDefault("n", "30")); rateWindow = Long.parseLong(q.getOrDefault("window", "60000")); hits.clear(); break;
                case "/mock/maxlimit": maxLimit = Integer.parseInt(q.getOrDefault("n", "1000")); break;
                case "/mock/bigform": bigN = Integer.parseInt(q.getOrDefault("n", "10000")); bigK = Integer.parseInt(q.getOrDefault("k", "100")); break;
                case "/mock/reset": reset(); maxLimit = 1000; failNext = 0; Console.basicFiles = true; Console.awayLink = false; Admin.wfPremium = true; Admin.wfLegacy = false; break;
                case "/mock/wfplan": Admin.wfPremium = !"0".equals(q.getOrDefault("premium", "1")); break;
                case "/mock/wflegacy": Admin.wfLegacy = "1".equals(q.getOrDefault("on", "1")); break;
                case "/mock/failnext": failNext = Integer.parseInt(q.getOrDefault("n", "1")); break;
                case "/mock/addsub": extra += Integer.parseInt(q.getOrDefault("n", "1")); break;
                case "/mock/formfile": {
                    // only form definitions: the test server never hands out other files
                    String ff = q.get("path");
                    if (ff != null && !ff.toLowerCase().endsWith(".xlsx")) return err(400, "path must be an .xlsx file");
                    Console.formFile = ff;
                    break;
                }
                case "/mock/mediadir": mediaDir = q.get("path"); break;
                case "/mock/consoleonly": Console.basicFiles = !"1".equals(q.getOrDefault("on", "1")); break;
                case "/mock/awaylink": Console.awayLink = "1".equals(q.getOrDefault("on", "1")); break;
                case "/mock/stop": {
                    final HttpServer srv = server;
                    server = null;
                    if (srv != null) new Thread(() -> srv.stop(1)).start();
                    break;
                }
                default: return err(404, "unknown mock control");
            }
        }
        return ok(Json.obj("ok", true));
    }

    // ------------------------------------------------------------ form data

    static final DateTimeFormatter CTO = DateTimeFormatter.ofPattern("MMM d, yyyy h:mm:ss a", Locale.US);

    /** Submissions of the test forms: household (plain) and secure_form (encrypted). */
    static List<LinkedHashMap<String, String>> submissions(String form) {
        List<LinkedHashMap<String, String>> out = new ArrayList<>();
        if (form.equals("bigform")) return new ArrayList<>();
        if (form.equals("longnames")) return longnames();
        if (form.equals("fieldwork")) return fieldwork();
        if (form.equals("village")) return Village.wide();
        if (!(form.equals("household") || form.equals("secure_form"))) return null;
        String[] status = {"approved", "approved", "rejected", "approved"};
        for (int i = 1; i <= 4 + extra; i++) {
            LinkedHashMap<String, String> m = new LinkedHashMap<>();
            LocalDateTime sub = LocalDateTime.of(2026, 3, i, 9 + (i % 12), 15, 0);
            m.put("SubmissionDate", sub.format(CTO));
            m.put("starttime", sub.minusMinutes(40).format(CTO));
            m.put("endtime", sub.minusMinutes(5).format(CTO));
            m.put("deviceid", "collect:dev" + i);
            m.put("hhid", "00" + i);
            m.put("age", Integer.toString(30 + i * 7));
            // two questions with numbered answer choices, so the questionnaire can add value labels:
            // consent (1 yes, 0 no; income is asked only when it is 1) and main_crop (1 Maize, 2 Rice, 3 Wheat)
            m.put("consent", (i == 2 || i > 4) ? "0" : "1");
            m.put("income", (i == 2 || i > 4) ? "" : Double.toString(1250.5 * i));
            m.put("name", i == 3 ? "O'Brien, \"Pat\"" : "Respondent " + i);
            m.put("visit_date", LocalDateTime.of(2026, 2, 20 + i, 0, 0).toLocalDate().format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)));
            m.put("photo", "https://localhost/view/submission-attachment/photo_" + i + ".jpg?uuid=uuid:000" + i);
            m.put("gps-Latitude", "33.6" + i);
            m.put("gps-Longitude", "73.0" + i);
            m.put("notes", i == 1 ? "x".repeat(3000) : "line one\nline two");
            m.put("member_name_1", "Ali " + i);
            m.put("member_name_2", i % 2 == 0 ? "Sara " + i : "");
            m.put("big_id", "123456789012345678");
            m.put("main_crop", Integer.toString(i % 3 + 1));
            m.put("instanceID", "uuid:000" + i);
            m.put("KEY", "uuid:000" + i);
            m.put("review_status", i <= 4 ? status[i - 1] : "approved");
            out.add(m);
        }
        return out;
    }

    /**
     * "fieldwork" (1.3.0 tests): text audits, comments, sensor streams and clocks. The KEYs are those of
     * SurveyCTO's scto test data, so the sensor files of /mock/mediadir (scto's data_1) belong to them,
     * and pct_quiet / pct_still / pct_moving are SurveyCTO's own phone figures from that data.
     */
    static final String[][] FIELDWORK = {
        // uuid, pct_quiet, pct_still, pct_moving
        {"994fd948-6ff7-4c99-b569-3746e17aa1ab", "0.0", "0.0", "0.06976744186046512"},
        {"d2042d7c-d2c1-4f42-b035-dda063b9b6af", "0.0", "0.23529411764705882", "0.2647058823529412"},
        {"eed22267-f6e3-4b38-8711-dc1d53354f92", "0.0", "0.0", "0.0"},
        {"d8debf0a-9a2a-4724-b726-07cc6dc15a11", "0.0", "0.33783783783783783", "0.1891891891891892"},
        {"08c131b3-c08e-4af9-ba8a-810e963e7d68", "0.0", "0.9795918367346939", "0.0"},
    };

    static List<LinkedHashMap<String, String>> fieldwork() {
        List<LinkedHashMap<String, String>> out = new ArrayList<>();
        String base = "https://localhost/view/submission-attachment/";
        for (int i = 0; i < FIELDWORK.length; i++) {
            String u = FIELDWORK[i][0];
            LinkedHashMap<String, String> m = new LinkedHashMap<>();
            // submitted 29 Nov 2026 02:50 UTC (21:50 the evening before in Washington) and a summer one
            LocalDateTime sub = i == 4 ? LocalDateTime.of(2026, 7, 1, 12, 0, 0) : LocalDateTime.of(2026, 11, 29, 2, 50 + i, 22);
            m.put("SubmissionDate", sub.format(CTO));
            m.put("starttime", sub.minusMinutes(3).format(CTO));
            m.put("endtime", sub.minusSeconds(1).format(CTO));
            m.put("deviceid", "collect:dev" + (i % 2 + 1));
            m.put("visit_time", sub.minusMinutes(2).format(DateTimeFormatter.ofPattern("h:mm:ss a", Locale.US)));
            // the device's own clock at the start: Washington (UTC-5 in winter, UTC-4 in summer)
            m.put("starttime_local_text", sub.minusMinutes(3).minusHours(i == 4 ? 4 : 5).plusSeconds(2)
                    .format(DateTimeFormatter.ofPattern("yyyy-MMM-d HH:mm:ss", Locale.ENGLISH)));
            m.put("text_audit", base + "TA_" + u + ".csv?uuid=uuid:" + u);
            m.put("field_comments", i < 2 ? base + "Comments-" + u + ".csv?uuid=uuid:" + u : "");
            m.put("stream_light", base + "LL_" + u + "_PERIOD_1.csv?uuid=uuid:" + u);
            m.put("stream_mov", base + "MV_" + u + "_PERIOD_1.csv?uuid=uuid:" + u);
            m.put("stream_sound", base + "SL_" + u + "_PERIOD_1.csv?uuid=uuid:" + u);
            m.put("pct_quiet", FIELDWORK[i][1]);
            m.put("pct_still", FIELDWORK[i][2]);
            m.put("pct_moving", FIELDWORK[i][3]);
            m.put("instanceID", "uuid:" + u);
            m.put("KEY", "uuid:" + u);
            m.put("review_status", "approved");
            out.add(m);
        }
        return out;
    }

    /** The content of a fieldwork attachment: a text audit, a comments file, or a sensor file from mediaDir. */
    static byte[] fieldworkFile(String file) throws java.io.IOException {
        if (file.startsWith("TA_")) {
            int k = 0;
            for (int i = 0; i < FIELDWORK.length; i++) if (file.contains(FIELDWORK[i][0])) k = i;
            return ("Field name,Total duration (seconds),First appeared (seconds into survey)\n"
                    + "hhid," + (8 + k) + ",0\nconsent,1,9\nmembers[1]/member_name,4,10\nmembers[2]/member_name," + (k % 2) + ",14\n"
                    + "age,2,15\nend_note,1,17\n").getBytes(StandardCharsets.UTF_8);
        }
        if (file.startsWith("Comments-")) {
            return "fieldname,comment\nage,\"Unsure, said \"\"about 40\"\"\"\nhhid,second visit\n".getBytes(StandardCharsets.UTF_8);
        }
        // only sensor stream files, by their exact name pattern (no folders, no other files)
        if (mediaDir == null || !file.matches("[A-Za-z]{2}_[0-9a-fA-F-]{36}_PERIOD_\\d+\\.csv")) throw new java.io.FileNotFoundException(file);
        return java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(mediaDir, file));
    }

    /** A form whose column names Stata cannot use as they are (ctoapi 1.2.1 naming tests). */
    static List<LinkedHashMap<String, String>> longnames() {
        List<LinkedHashMap<String, String>> out = new ArrayList<>();
        for (int i = 1; i <= 4 + extra; i++) {
            LinkedHashMap<String, String> m = new LinkedHashMap<>();
            LocalDateTime sub = LocalDateTime.of(2026, 4, i, 10, 0, 0);
            m.put("SubmissionDate", sub.format(CTO));
            m.put("section.a.q1", "a" + i);
            m.put("q_1", "plain" + i);
            m.put("q.1", "dotted" + i);
            m.put("2023_income", Integer.toString(100 * i));
            m.put("str10", "s" + i);
            m.put("\u00e2ge", Integer.toString(20 + i));
            m.put("\u0928\u093e\u092e", "naam " + i);      // Hindi with a vowel sign
            m.put("e\u0301te", "summer " + i);               // e + a separate accent mark
            m.put("Age", Integer.toString(40 + i));
            m.put("age", Integer.toString(50 + i));
            m.put("relationship_to_household_head_member_1", "head");
            m.put("relationship_to_household_head_member_2", "spouse");
            m.put("relationship_to_household_head_member_10", i % 2 == 0 ? "child" : "");
            m.put("plot_area_measured_in_acres_by_enumerator_1_2", "1.5");
            m.put("plot_area_measured_in_acres_by_enumerator_10_12", "2.5");
            m.put("crops_grown_on_this_plot_last_season_1", "1");
            m.put("crops_grown_on_this_plot_last_season_12", "0");
            m.put("location_of_the_household_dwelling-Latitude", "33.7");
            m.put("location_of_the_household_dwelling-Longitude", "73.1");
            // later submissions no longer have this field (a new form version dropped it): without the
            // names saved by sync, the next column would take its Stata name
            if (i <= 3) m.put("what_is_the_main_source_of_drinking_water", "piped");
            m.put("what_is_the_main_source_of_drinking_water_other", "well " + i);
            m.put("total_monthly_household_expenditure_on_food", Integer.toString(500 + i));
            m.put("instanceID", "uuid:ln" + i);
            m.put("KEY", "uuid:ln" + i);
            m.put("review_status", "approved");
            out.add(m);
        }
        return out;
    }

    static long epochSeconds(String cto) {
        return LocalDateTime.parse(cto, CTO).toEpochSecond(ZoneOffset.UTC);
    }

    /** Filter by review status (approved only when r is absent) and an exclusive date bound. */
    static List<LinkedHashMap<String, String>> filtered(String form, String r, String date) {
        List<LinkedHashMap<String, String>> all = submissions(form);
        if (all == null) return null;
        List<String> ok = new ArrayList<>();
        for (String x : (r == null || r.isEmpty() ? "approved" : r).split("[|,]")) ok.add(x.trim().toLowerCase());
        long since = 0;
        if (date != null && !date.equals("0")) {
            long d = Long.parseLong(date);
            since = d > 100_000_000_000L ? d / 1000 : d;   // seconds or milliseconds
        }
        List<LinkedHashMap<String, String>> out = new ArrayList<>();
        for (LinkedHashMap<String, String> m : all) {
            if (!ok.contains(m.get("review_status"))) continue;
            // the server keeps milliseconds but shows whole seconds, so a submission received at
            // 11:15:00.5 is still "after" 11:15:00 (seen on a real server, 28 Nov 2026)
            if (since > 0 && epochSeconds(m.get("SubmissionDate")) * 1000 + 500 <= since * 1000) continue;
            out.add(m);
        }
        return out;
    }

    static Reply forms(String method, List<String> s, Map<String, String> q, byte[] body, Multipart mp) {
        // GET /api/v2/forms/ids
        if (s.size() == 2 && s.get(1).equals("ids") && method.equals("GET")) {
            return ok(new ArrayList<Object>(List.of("household", "secure_form", "village")));
        }
        // /api/v2/forms/data/wide/json/{formID}
        if (s.size() == 5 && s.get(1).equals("data") && s.get(2).equals("wide") && s.get(3).equals("json")) {
            if (!(method.equals("GET") || method.equals("POST"))) return err(405, "Method not allowed");
            String form = s.get(4);
            if (form.equals("bigform")) return bigForm(false);
            String date = q.get("date");
            if (date == null) return err(400, "Please provide a date using the 'date' parameter.");
            if (date.equals("0")) {
                synchronized (LOCK) {
                    if (throttleSecs > 0) {
                        int secs = throttleSecs;
                        throttleSecs = 0;
                        return err(417, "Please wait for " + secs + " seconds before retrying to pull all submissions for this form.");
                    }
                }
            }
            List<LinkedHashMap<String, String>> rows = filtered(form, q.get("r"), date);
            if (rows == null) return err(404, "Form not found");
            byte[] key = mp == null ? null : mp.file("private_key");
            if (key != null && key.length > 50 * 1024) return err(400, "File size must not exceed 50KB.");
            if (form.equals("secure_form") && !validKey(key)) {
                // without the key only the unencrypted metadata comes back
                List<Object> meta = new ArrayList<>();
                for (LinkedHashMap<String, String> m : rows) {
                    meta.add(Json.obj("SubmissionDate", m.get("SubmissionDate"), "KEY", m.get("KEY"),
                            "instanceID", m.get("instanceID"), "encrypted", "true"));
                }
                return ok(meta);
            }
            return ok(new ArrayList<Object>(rows));
        }
        // /api/v2/forms/{formID}/submissions[/search | /{instanceID}/attachments/{file}]
        if (s.size() >= 3 && s.get(2).equals("submissions")) {
            String form = s.get(1);
            if (submissions(form) == null) return err(404, "Form not found");
            if (s.size() == 6 && s.get(4).equals("attachments")) {
                String inst = s.get(3), file = s.get(5);
                if (inst.isEmpty()) return err(400, "No instance ID was specified.");
                boolean exists = false;
                for (Map<String, String> m : submissions(form)) {
                    if (!m.get("KEY").equals(inst)) continue;
                    for (String v : m.values()) if (v != null && v.contains("/" + file + "?")) exists = true;
                    if (m.containsKey("photo") && m.get("photo").contains("/" + file)) exists = true;
                }
                if (!exists) return err(400, "No submission attachment was found with '" + file + "' as the filename.");
                if (form.equals("fieldwork")) {
                    try { return new Reply(200, fieldworkFile(file), "text/csv"); }
                    catch (java.io.IOException e) { return err(400, "No submission attachment was found with '" + file + "' as the filename."); }
                }
                if (form.equals("secure_form") && !validKey(mp == null ? null : mp.file("private_key"))) {
                    return new Reply(200, ("ENCRYPTED:" + file).getBytes(StandardCharsets.UTF_8), "application/octet-stream");
                }
                return new Reply(200, ("IMAGE:" + inst + ":" + file).getBytes(StandardCharsets.UTF_8), "image/jpeg");
            }
            Map<String, Object> search = null;
            if (s.size() == 4 && s.get(3).equals("search") && method.equals("POST")) {
                search = body.length == 0 ? null : Json.asObject(Json.parse(new String(body, StandardCharsets.UTF_8)));
            } else if (s.size() == 3 && method.equals("POST") && mp != null) {
                String sj = mp.text("search");
                if (sj != null) search = Json.asObject(Json.parse(sj));
                if (form.equals("secure_form") && !validKey(mp.file("private_key"))) {
                    return err(400, "This form is encrypted; supply the private_key part");
                }
            } else if (!(s.size() == 3 && method.equals("GET"))) {
                return err(405, "Method not allowed");
            }
            return submissionPage(form, q, search);
        }
        return err(404, "Not found");
    }

    /** A large invented form for timing: bigN submissions x bigK fields of mixed types. */
    static Reply bigForm(boolean csv) {
        StringBuilder b = new StringBuilder(bigN * bigK * 12 + 64);
        String[] regions = {"North", "South", "East", "West", "Central"};
        if (csv) {
            b.append("KEY,SubmissionDate");
            for (int c = 0; c < bigK; c++) b.append(",f").append(c);
            b.append("\r\n");
        } else b.append('[');
        for (int r = 0; r < bigN; r++) {
            String date = LocalDateTime.of(2026, 1, 1, 0, 0).plusMinutes(r).format(CTO);
            if (csv) b.append("uuid:").append(r).append(",\"").append(date).append('"');
            else {
                if (r > 0) b.append(',');
                b.append("{\"KEY\":\"uuid:").append(r).append("\",\"SubmissionDate\":\"").append(date).append('"');
            }
            for (int c = 0; c < bigK; c++) {
                String v;
                switch (c % 4) {
                    case 0: v = Integer.toString((r * 31 + c) % 100); break;          // small integers
                    case 1: v = regions[(r + c) % 5]; break;                           // repeated text
                    case 2: v = Double.toString(((r * 7 + c) % 1000) / 10.0); break;   // decimals
                    default: v = (r + c) % 3 == 0 ? "" : "answer " + ((r + c) % 50);   // text with gaps
                }
                if (csv) b.append(',').append(v);
                else b.append(",\"f").append(c).append("\":\"").append(v).append('"');
            }
            if (csv) b.append("\r\n"); else b.append('}');
        }
        if (!csv) b.append(']');
        return new Reply(200, b.toString().getBytes(StandardCharsets.UTF_8), csv ? "text/csv" : "application/json");
    }

    static boolean validKey(byte[] k) {
        return k != null && new String(k, StandardCharsets.UTF_8).contains("TESTKEY");
    }

    static Reply submissionPage(String form, Map<String, String> q, Map<String, Object> search) {
        int limit;
        try { limit = Integer.parseInt(q.getOrDefault("limit", "20")); }
        catch (NumberFormatException e) { return err(400, "Invalid limit value."); }
        if (limit < 1 || limit > maxLimit) return err(400, "Invalid limit value. Must be between 1 and " + maxLimit + ".");
        List<Map<String, Object>> rows = new ArrayList<>();
        for (LinkedHashMap<String, String> m : submissions(form)) {
            LinkedHashMap<String, Object> o = new LinkedHashMap<>();
            Instant sub = LocalDateTime.parse(m.get("SubmissionDate"), CTO).toInstant(ZoneOffset.UTC);
            o.put("submissionId", m.get("KEY"));
            o.put("reviewStatus", m.get("review_status").toUpperCase());
            o.put("formDefinitionVersion", "2026030101");
            o.put("submissionDate", sub.toString());
            o.put("completionDate", sub.minusSeconds(300).toString());
            for (Map.Entry<String, String> e : m.entrySet()) {
                if (!e.getKey().equals("SubmissionDate") && !e.getKey().equals("review_status")) o.put(e.getKey(), e.getValue());
            }
            rows.add(o);
        }
        if (search != null) {
            List<Object> filters = Json.asArray(search.get("filters"));
            if (filters != null) {
                for (Object fo : filters) {
                    Map<String, Object> f = Json.asObject(fo);
                    String field = Json.scalarText(f.get("field")), op = Json.scalarText(f.get("operator")),
                           val = Json.scalarText(f.get("value"));
                    if (!List.of("submissionId", "reviewStatus", "formDefinitionVersion", "submissionDate", "completionDate").contains(field)) {
                        return err(400, "Filters may only reference metadata fields; '" + field + "' is not one");
                    }
                    rows.removeIf(row -> !matches(Json.scalarText(row.get(field)), op, val));
                }
            }
            List<Object> fields = Json.asArray(search.get("fields"));
            if (fields != null) {
                List<Map<String, Object>> slim = new ArrayList<>();
                for (Map<String, Object> row : rows) {
                    LinkedHashMap<String, Object> o = new LinkedHashMap<>();
                    for (Object k : fields) if (row.containsKey(k.toString())) o.put(k.toString(), row.get(k.toString()));
                    slim.add(o);
                }
                rows = slim;
            }
        }
        String dir = q.getOrDefault("orderByDirection", "ASC");
        if (dir.equalsIgnoreCase("DESC")) Collections.reverse(rows);
        return page(new ArrayList<Object>(rows), q, limit, o -> Json.scalarText(Json.asObject(o).get("submissionId")));
    }

    static boolean matches(String v, String op, String val) {
        switch (op) {
            case "eq": return v.equals(val);
            case "contains": return v.contains(val);
            case "gt": return v.compareTo(val) > 0;
            case "gte": return v.compareTo(val) >= 0;
            case "lt": return v.compareTo(val) < 0;
            case "lte": return v.compareTo(val) <= 0;
            case "in": for (String x : val.split(",")) if (v.equals(x.trim())) return true; return false;
            default: return false;
        }
    }

    interface KeyOf { String key(Object o); }

    /** Cursor pagination: the cursor is the key of the last item on the previous page. */
    static Reply page(List<Object> items, Map<String, String> q, int limit, KeyOf keyOf) {
        String cursor = q.get("cursor");
        int start = 0;
        if (cursor != null) {
            for (int i = 0; i < items.size(); i++) if (keyOf.key(items.get(i)).equals(cursor)) start = i + 1;
        }
        int end = Math.min(items.size(), start + limit);
        List<Object> data = new ArrayList<>(items.subList(start, end));
        Object next = end < items.size() ? keyOf.key(items.get(end - 1)) : Json.NULL;
        return ok(Json.obj("total", new Json.Num(Integer.toString(items.size())), "limit",
                new Json.Num(Integer.toString(limit)), "data", data, "nextCursor", next));
    }

    static int limitOf(Map<String, String> q) {
        try { return Integer.parseInt(q.getOrDefault("limit", "20")); } catch (NumberFormatException e) { return -1; }
    }

    // ------------------------------------------------------------ v1

    static Reply v1(String method, List<String> s, Map<String, String> q) {
        if (s.size() >= 3 && s.get(0).equals("forms") && s.get(1).equals("settings") && s.get(2).equals("csv")) {
            if (method.equals("POST")) { synchronized (LOCK) { lineBreak = q.getOrDefault("v", ""); } return ok(Json.obj("success", true)); }
            if (method.equals("DELETE")) { synchronized (LOCK) { lineBreak = null; } return ok(Json.obj("success", true)); }
            return err(405, "Method not allowed");
        }
        if (!method.equals("GET")) return err(405, "Method not allowed");
        if (s.size() == 4 && s.get(1).equals("files") && s.get(2).equals("csv")) {
            String form = s.get(3);
            if (submissions(form) == null) return err(404, "Not found - Form does not exist");
            String base = "http://localhost:" + port + "/api/v1/forms/data/csv/" + form;
            // fieldwork also has a repeat group inside members (plots) and one beside it (assets); so has village
            if (form.equals("village")) return text(base + "\n" + base + "/members\n" + base + "/plots\n" + base + "/assets\n", "text/plain");
            return text(base + "\n" + base + "/members\n" + (form.equals("fieldwork") ? base + "/plots\n" + base + "/assets\n" : ""), "text/plain");
        }
        if (s.size() == 5 && s.get(1).equals("data") && s.get(2).equals("wide") && s.get(4).equals("bigform")) {
            return bigForm(s.get(3).equals("csv"));
        }
        if (s.size() == 5 && s.get(1).equals("data") && s.get(2).equals("wide")) {
            List<LinkedHashMap<String, String>> rows = filtered(s.get(4), q.get("r"), s.get(3).equals("json") ? q.get("date") : null);
            if (rows == null) return err(404, "Not found - Form does not exist");
            if (s.get(3).equals("json")) return ok(new ArrayList<Object>(rows));
            return text(toCsv(rows, true), "text/csv");
        }
        if ((s.size() == 4 || s.size() == 5) && s.get(1).equals("data") && s.get(2).equals("csv")) {
            List<LinkedHashMap<String, String>> rows = filtered(s.get(3), q.get("r"), null);
            if (rows == null) return err(404, "Not found - Form does not exist");
            if (s.get(3).equals("village")) {
                List<LinkedHashMap<String, String>> part = Village.longPart(s.size() == 5 ? s.get(4) : "", rows);
                if (part == null) return err(404, "Not found - Form or repeat group does not exist");
                return text(toCsv(part, false), "text/csv");
            }
            if (s.size() == 5) {
                boolean fw = s.get(3).equals("fieldwork");
                String rg = s.get(4);
                if (!rg.equals("members") && !(fw && (rg.equals("plots") || rg.equals("assets"))))
                    return err(404, "Not found - Form or repeat group does not exist");
                List<LinkedHashMap<String, String>> rep = new ArrayList<>();
                if (rg.equals("plots")) {
                    // two plots for the second member of every submission; the first member has none
                    for (LinkedHashMap<String, String> m : rows) for (int j = 1; j <= 2; j++) {
                        LinkedHashMap<String, String> r = new LinkedHashMap<>();
                        r.put("plot_size", j == 1 ? "0.5" : "1.2");
                        r.put("PARENT_KEY", m.get("KEY") + "/members[2]");
                        r.put("KEY", m.get("KEY") + "/members[2]/plots[" + j + "]");
                        r.put("SET-OF-plots", m.get("KEY") + "/members[2]/plots");
                        rep.add(r);
                    }
                    return text(toCsv(rep, false), "text/csv");
                }
                if (rg.equals("assets")) {
                    // one asset for each of the first two submissions; the others have none
                    int n = 0;
                    for (LinkedHashMap<String, String> m : rows) {
                        if (++n > 2) break;
                        LinkedHashMap<String, String> r = new LinkedHashMap<>();
                        r.put("asset_name", n == 1 ? "Bicycle" : "Radio");
                        r.put("PARENT_KEY", m.get("KEY"));
                        r.put("KEY", m.get("KEY") + "/assets[1]");
                        r.put("SET-OF-assets", m.get("KEY") + "/assets");
                        rep.add(r);
                    }
                    return text(toCsv(rep, false), "text/csv");
                }
                for (LinkedHashMap<String, String> m : rows) {
                    for (int k = 1; k <= 2; k++) {
                        String nm = m.get("member_name_" + k);
                        if (nm == null) nm = fw ? "Member " + k : "";
                        if (nm.isEmpty()) continue;
                        LinkedHashMap<String, String> r = new LinkedHashMap<>();
                        r.put("member_name", nm);
                        r.put("member_age", Integer.toString(10 * k + 5));
                        r.put("PARENT_KEY", m.get("KEY"));
                        r.put("KEY", m.get("KEY") + "/members[" + k + "]");
                        r.put("SET-OF-members", m.get("KEY") + "/members");
                        rep.add(r);
                    }
                }
                return text(toCsv(rep, false), "text/csv");
            }
            List<LinkedHashMap<String, String>> main = new ArrayList<>();
            for (LinkedHashMap<String, String> m : rows) {
                LinkedHashMap<String, String> c = new LinkedHashMap<>(m);
                c.remove("member_name_1"); c.remove("member_name_2");
                c.put("SET-OF-members", m.get("KEY") + "/members");
                main.add(c);
            }
            return text(toCsv(main, false), "text/csv");
        }
        return err(404, "Not found");
    }

    static String toCsv(List<LinkedHashMap<String, String>> rows, boolean wide) {
        StringBuilder b = new StringBuilder();
        if (rows.isEmpty()) return "";
        List<String> cols = new ArrayList<>(rows.get(0).keySet());
        b.append(ctoapimock.lib.Csv.line(cols));
        for (Map<String, String> m : rows) {
            List<String> vals = new ArrayList<>();
            for (String c : cols) {
                String v = m.getOrDefault(c, "");
                if (wide && v.length() > 16384) v = v.substring(0, 16384);
                if (lineBreak != null) v = v.replace("\n", lineBreak);
                vals.add(v);
            }
            b.append(ctoapimock.lib.Csv.line(vals));
        }
        return b.toString();
    }

    // ------------------------------------------------------------ plumbing

    static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        in.transferTo(o);
        return o.toByteArray();
    }

    static Map<String, String> query(String raw) {
        LinkedHashMap<String, String> m = new LinkedHashMap<>();
        if (raw == null || raw.isEmpty()) return m;
        for (String kv : raw.split("&")) {
            int e = kv.indexOf('=');
            String k = URLDecoder.decode(e < 0 ? kv : kv.substring(0, e), StandardCharsets.UTF_8);
            String v = e < 0 ? "" : URLDecoder.decode(kv.substring(e + 1), StandardCharsets.UTF_8);
            m.put(k, v);
        }
        return m;
    }

    static List<String> segments(String rawPath) {
        List<String> out = new ArrayList<>();
        for (String p : rawPath.split("/")) {
            if (p.isEmpty()) continue;
            out.add(URLDecoder.decode(p.replace("+", "%2B"), StandardCharsets.UTF_8));
        }
        return out;
    }
}
