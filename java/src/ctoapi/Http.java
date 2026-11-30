package ctoapi;

import com.stata.sfi.SFIToolkit;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ProxySelector;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * HTTP layer for the SurveyCTO API.
 *
 * - Sends one request at a time (the server rejects parallel requests with 409).
 * - Spaces requests so no more than Session.ratePerMinute go out in any 60 seconds
 *   (SurveyCTO's limit is 30 per minute per server; going over returns 429).
 * - Retries 429 and "parallel request" 409 replies after a pause, and waits out
 *   417 "please wait N seconds" replies to date=0 requests when allowed.
 * - Turns error replies into ApiException with SurveyCTO's own message.
 */
public final class Http {
    /** replies that came gzip-compressed during the current command (reported as r(compressed)) */
    static int gzipReplies = 0;
    /** bytes of reply bodies received during the current command, after decompression (r(bytes)) */
    static long bytesIn = 0;

    private Http() {}

    private static HttpClient client;

    static {
        Csv.breakRequested = () -> {
            try { checkBreak(); return false; } catch (ApiException e) { return true; }
        };
    }
    private static final ArrayDeque<Long> sent = new ArrayDeque<>();
    static boolean proxyLoaded = false;
    /** Set by tests to run without the Stata Break key check. */
    static boolean inStata = true;
    /** Test hooks: length of the rate-limit window, and a multiplier for retry pauses. */
    static long windowMs = 60_000L;
    static double pauseScale = 1.0;

    // ------------------------------------------------------------ responses

    public static final class Response {
        public final int status;
        public final byte[] body;
        public final String contentType;
        /** When the request asked for it, the reply body as a (decompressed) temporary file. */
        public final Path file;
        /** Location header of a redirect reply. */
        String location;
        Response(int status, byte[] body, String contentType) { this(status, body, contentType, null); }
        Response(int status, byte[] body, String contentType, Path file) {
            this.status = status; this.body = body; this.contentType = contentType; this.file = file;
        }
        /** Read the body as text, whether it is in memory or in a temporary file. */
        public java.io.Reader reader() throws ApiException {
            try {
                if (file != null) return Files.newBufferedReader(file, StandardCharsets.UTF_8);
            } catch (IOException e) {
                throw new ApiException(0, "could not read the downloaded reply: " + e.getMessage(), 692);
            }
            return new java.io.StringReader(text());
        }
        /** Remove the temporary file, if any. */
        public void discard() {
            if (file != null) try { Files.deleteIfExists(file); } catch (IOException ignore) { }
        }
        public String text() { return body == null ? "" : new String(body, StandardCharsets.UTF_8); }
        public Object json() throws ApiException {
            String t = text().trim();
            if (t.isEmpty()) return Json.NULL;
            try { return Json.parse(t); }
            catch (IllegalArgumentException e) {
                throw new ApiException(status, "the server's reply was not valid JSON: "
                        + (t.length() > 200 ? t.substring(0, 200) + "..." : t), 198);
            }
        }
    }

    // ------------------------------------------------------------ request spec

    public static final class Req {
        final String method;
        final String path;
        final LinkedHashMap<String, String> query = new LinkedHashMap<>();
        final LinkedHashMap<String, String> headers = new LinkedHashMap<>();
        byte[] body;
        String contentType;
        Path saveTo;            // stream a 200 reply straight to this file
        boolean toTemp;         // stream a 200 reply to a temporary file (large downloads)
        boolean idempotent;     // safe to retry after a network error or 5xx

        Req(String method, String path) {
            this.method = method;
            this.path = path;
            this.idempotent = method.equals("GET");
        }
        Req q(String k, String v) { if (v != null && !v.isEmpty()) query.put(k, v); return this; }
        Req header(String k, String v) { if (v != null && !v.isEmpty()) headers.put(k, v); return this; }
        Req json(Object o) {
            body = Json.write(o).getBytes(StandardCharsets.UTF_8);
            contentType = "application/json";
            return this;
        }
        Req multipart(Multipart m) { body = m.bytes(); contentType = m.contentType(); return this; }
        Req save(Path p) { saveTo = p; return this; }
        /** Keep a large reply out of memory: it is written to a temporary file as it arrives. */
        Req streamed() { toTemp = true; return this; }
        Req safeToRetry() { idempotent = true; return this; }
    }

    public static Req get(String path) { return new Req("GET", path); }
    public static Req post(String path) { return new Req("POST", path); }
    public static Req put(String path) { return new Req("PUT", path); }
    public static Req patch(String path) { return new Req("PATCH", path); }
    public static Req delete(String path) { return new Req("DELETE", path); }

    // ------------------------------------------------------------ multipart

    public static final class Multipart {
        private final String boundary = "----ctoapi" + UUID.randomUUID().toString().replace("-", "");
        private final ByteArrayOutputStream out = new ByteArrayOutputStream();

        /** A name inside a part header: no quotes or line breaks, which would end the header early. */
        private static String plain(String s) { return s == null ? "" : s.replaceAll("[\"\\r\\n]", "_"); }

        public Multipart file(String name, String filename, String type, byte[] data) {
            head("Content-Disposition: form-data; name=\"" + plain(name) + "\"; filename=\"" + plain(filename) + "\"\r\n"
                    + "Content-Type: " + type + "\r\n");
            write(data);
            write("\r\n".getBytes(StandardCharsets.UTF_8));
            return this;
        }

        public Multipart text(String name, String value) {
            head("Content-Disposition: form-data; name=\"" + plain(name) + "\"\r\n"
                    + "Content-Type: text/plain; charset=UTF-8\r\n");
            write(value.getBytes(StandardCharsets.UTF_8));
            write("\r\n".getBytes(StandardCharsets.UTF_8));
            return this;
        }

        public Multipart json(String name, Object value) {
            head("Content-Disposition: form-data; name=\"" + plain(name) + "\"\r\n"
                    + "Content-Type: application/json\r\n");
            write(Json.write(value).getBytes(StandardCharsets.UTF_8));
            write("\r\n".getBytes(StandardCharsets.UTF_8));
            return this;
        }

        private void head(String h) {
            write(("--" + boundary + "\r\n" + h + "\r\n").getBytes(StandardCharsets.UTF_8));
        }
        private void write(byte[] b) { out.write(b, 0, b.length); }

        byte[] bytes() {
            ByteArrayOutputStream all = new ByteArrayOutputStream();
            byte[] b = out.toByteArray();
            all.write(b, 0, b.length);
            byte[] end = ("--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8);
            all.write(end, 0, end.length);
            return all.toByteArray();
        }
        String contentType() { return "multipart/form-data; boundary=" + boundary; }
    }

    // ------------------------------------------------------------ sending

    static synchronized HttpClient client() {
        if (client == null) client = newClient();
        return client;
    }

    /**
     * Every connection ctoapi opens is built here: Stata's proxy settings, TLS 1.3 or 1.2 only,
     * the standard certificate checks, and no automatic redirects (a redirect could carry the
     * login to another address; the callers follow only redirects within the connected server).
     */
    static synchronized HttpClient newClient() {
        if (inStata && !proxyLoaded) {
            try { SFIToolkit.loadStataProxySettings(); } catch (Throwable t) { /* no proxy set */ }
            proxyLoaded = true;
        }
        HttpClient.Builder b = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)   // one request at a time anyway; avoids HTTP/2 upgrade quirks
                .connectTimeout(Duration.ofSeconds(30))
                .followRedirects(HttpClient.Redirect.NEVER)
                .sslParameters(Tls.parameters())
                .proxy(ProxySelector.getDefault());
        // a proxy that needs a password (set httpproxyauth on): use the login Stata registered
        boolean proxyAuth = System.getProperty("http.proxyUser") != null || System.getProperty("https.proxyUser") != null;
        java.net.Authenticator auth = java.net.Authenticator.getDefault();
        if (proxyAuth && auth != null) {
            // the proxy's login is given to the proxy only: a server asking for a login gets no answer
            // (ctoapi sends its own SurveyCTO login itself, and only to the connected server)
            final java.net.Authenticator stata = auth;
            b.authenticator(new java.net.Authenticator() {
                @Override protected java.net.PasswordAuthentication getPasswordAuthentication() {
                    if (getRequestorType() != RequestorType.PROXY) return null;
                    return stata.requestPasswordAuthenticationInstance(getRequestingHost(), getRequestingSite(),
                            getRequestingPort(), getRequestingProtocol(), getRequestingPrompt(), getRequestingScheme(),
                            getRequestingURL(), getRequestorType());
                }
            });
            // Java turns off Basic proxy authentication for https by default; allow it unless set by the user
            if (System.getProperty("jdk.http.auth.tunneling.disabledSchemes") == null) {
                System.setProperty("jdk.http.auth.tunneling.disabledSchemes", "");
            }
        }
        return b.build();
    }

    /** Drop the client so proxy settings are read again on the next request. */
    static synchronized void reset() { client = null; proxyLoaded = false; }

    public static Response send(Req r) throws ApiException {
        Session.require();
        Tls.guard();
        int attempt = 0, hops = 0;
        String target = null;   // set when following a redirect within the server
        while (true) {
            attempt++;
            throttle();
            Response resp;
            try {
                resp = once(r, target);
            } catch (java.net.http.HttpTimeoutException e) {
                if (r.idempotent && attempt <= 2) {
                    Out.note("no reply within " + Session.timeoutSeconds + " seconds; trying again");
                    continue;
                }
                throw new ApiException(0, "no reply from " + Session.server + " within " + Session.timeoutSeconds
                        + " seconds (" + r.method + " " + r.path + "). Try again, or allow longer with"
                        + " {bf:ctoapi connect, ... timeout(}{it:seconds}{bf:)}", 631);
            } catch (IOException e) {
                String why = tlsFailure(e);
                if (why != null) {
                    // never retried and never worked around: no data goes over a connection that failed these checks
                    throw new ApiException(0, "the secure connection to " + Out.smclSafe(Session.server) + " was refused: "
                            + Out.smclSafe(why) + ". ctoapi only connects when the server's certificate is valid and belongs to"
                            + " the server. Check the server name; if it is right, your network may be replacing certificates"
                            + " (ask your IT team)", 631);
                }
                if (r.idempotent && attempt <= 3) {
                    Out.note("network problem (" + Out.smclSafe(e.getMessage()) + "); trying again in " + (5 * attempt) + " seconds");
                    sleep((long) (5000L * attempt * pauseScale));
                    continue;
                }
                throw new ApiException(0, "could not reach " + Out.smclSafe(Session.server) + ": " + Out.smclSafe(e.getMessage())
                        + ". Check the server name and your internet or proxy settings"
                        + " (Stata's {bf:set httpproxy} settings are used).", 631);
            } catch (InterruptedException e) {
                throw new ApiException.Break();
            }

            int st = resp.status;
            if (st >= 200 && st < 300) return resp;
            if (st == 301 || st == 302 || st == 303 || st == 307 || st == 308) {
                URI to = redirectTarget(resp, target == null ? url(r) : target);
                if (to == null || !Session.sameServer(to)) {
                    throw new ApiException(st, "the server asked to send this request to another address ("
                            + Out.smclSafe(to == null ? "no address given" : to.getScheme() + "://" + to.getHost()
                            + (to.getPort() >= 0 ? ":" + to.getPort() : "")) + "); ctoapi sends your login only to "
                            + Out.smclSafe(Session.server) + ", so it stopped. Check the server name in ctoapi connect", 672);
                }
                boolean keepsMethod = st == 307 || st == 308 || r.method.equals("GET");
                if (!keepsMethod) throw new ApiException(st, "the server redirected a " + r.method
                        + " request (error " + st + "); ctoapi does not resend it as a different kind of request", 672);
                if (++hops > 5) throw new ApiException(st, "the server redirected the request more than 5 times", 672);
                Out.debug("redirect within the server to " + to.getRawPath());
                target = to.toString();
                attempt--;      // a redirect is not a failed attempt
                continue;
            }

            String msg = Out.smclSafe(errorMessage(resp));
            if (st == 429 && attempt <= 6) {
                long wait = (long) (15000L * attempt * pauseScale);
                Out.note("SurveyCTO's limit of 30 requests a minute was reached (rate limit); waiting " + (wait / 1000) + " seconds");
                sleep(wait);
                continue;
            }
            if (st == 409 && isParallelRejection(msg) && attempt <= 6) {
                Out.note("the server is still busy with another request (it handles one at a time); trying again in 5 seconds");
                sleep((long) (5000 * pauseScale));
                continue;
            }
            if (st == 417) {
                int secs = waitSeconds(msg);
                if (Session.waitOnThrottle && secs > 0 && secs <= 900 && attempt <= 2) {
                    Out.note("SurveyCTO allows downloading all submissions at once only every few minutes; waiting "
                            + Out.n(secs, "second", "seconds") + " as the server asked");
                    sleep((long) ((secs + 2) * 1000L * pauseScale));
                    continue;
                }
                throw new ApiException(417, msg + " (to download only newer submissions, give a since() date;"
                        + " {bf:ctoapi} waits by itself unless you connected with {bf:nowait})");
            }
            if (st >= 500 && r.idempotent && attempt <= 2) {
                Out.note("the server had a problem on its side (error " + st + "); trying again in 5 seconds");
                sleep((long) (5000 * pauseScale));
                continue;
            }
            throw new ApiException(st, describe(st, msg));
        }
    }

    /** A plain-language reason when the error is a failed encryption or certificate check, else null. */
    static String tlsFailure(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            String m = String.valueOf(t.getMessage()).toLowerCase(java.util.Locale.ROOT);
            if (t instanceof java.security.cert.CertificateExpiredException) return "the server's certificate has expired";
            if (t instanceof java.security.cert.CertificateException || t instanceof java.security.cert.CertPathValidatorException
                    || t instanceof javax.net.ssl.SSLHandshakeException || t instanceof javax.net.ssl.SSLPeerUnverifiedException) {
                if (m.contains("subject alternative") || m.contains("no name matching") || m.contains("hostname"))
                    return "the certificate was issued for a different server name";
                if (m.contains("pkix") || m.contains("unable to find valid certification path") || m.contains("trust"))
                    return "the certificate is not signed by an authority Java trusts";
                if (m.contains("expired") || m.contains("validity")) return "the server's certificate has expired";
                if (m.contains("protocol") || m.contains("no appropriate"))
                    return "the server offered only an old encryption version (ctoapi needs TLS 1.2 or newer)";
                if (t instanceof javax.net.ssl.SSLHandshakeException) return "the encryption handshake failed (" + t.getMessage() + ")";
            }
        }
        return null;
    }

    /** The full address of a request on the connected server. */
    static String url(Req r) {
        StringBuilder url = new StringBuilder(Session.baseUrl).append(r.path);
        if (!r.query.isEmpty()) {
            url.append(r.path.contains("?") ? '&' : '?');
            boolean first = true;
            for (Map.Entry<String, String> e : r.query.entrySet()) {
                if (!first) url.append('&');
                first = false;
                url.append(enc(e.getKey())).append('=').append(enc(e.getValue()));
            }
        }
        return url.toString();
    }

    static URI redirectTarget(Response resp, String from) {
        if (resp.location == null || resp.location.isEmpty()) return null;
        try { return URI.create(from).resolve(resp.location.trim()); }
        catch (IllegalArgumentException e) { return null; }
    }

    private static Response once(Req r, String target) throws IOException, InterruptedException {
        String url = target != null ? target : url(r);
        URI uri = URI.create(url);
        HttpRequest.Builder b = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(Session.timeoutSeconds))
                .header("User-Agent", "ctoapi-stata/" + Version.VERSION)
                .header("Accept", "*/*")
                .header("Accept-Encoding", "gzip");   // big JSON/CSV replies shrink 5-10x if the server compresses
        // the login goes only to the connected server (also checked for redirects in send())
        if (Session.sameServer(uri)) b.header(Session.authHeader, Session.authValue);
        for (Map.Entry<String, String> e : r.headers.entrySet()) b.header(e.getKey(), e.getValue());
        HttpRequest.BodyPublisher pub = (r.body == null)
                ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofByteArray(r.body);
        if (r.contentType != null) b.header("Content-Type", r.contentType);
        b.method(r.method, pub);

        Out.debug(r.method + " " + url);
        HttpResponse<InputStream> hr = client().send(b.build(), HttpResponse.BodyHandlers.ofInputStream());
        Session.tls = hr.sslSession().isPresent() ? Tls.of(hr.sslSession().get(), uri) : Tls.plain(uri);
        String ct = hr.headers().firstValue("Content-Type").orElse("");
        String loc = hr.headers().firstValue("Location").orElse(null);
        boolean gz = hr.headers().firstValue("Content-Encoding").orElse("").toLowerCase().contains("gzip");
        if (gz) gzipReplies++;
        boolean ok = hr.statusCode() >= 200 && hr.statusCode() < 300;
        try (InputStream raw = hr.body();
             InputStream in = gz ? new java.util.zip.GZIPInputStream(raw, 65536) : raw) {
            if (r.saveTo != null && ok) {
                Path tmp = r.saveTo.resolveSibling(r.saveTo.getFileName() + ".part");
                try (OutputStream o = Files.newOutputStream(tmp)) {
                    in.transferTo(o);
                } catch (IOException e) {
                    Files.deleteIfExists(tmp);      // no half-written copy left behind
                    throw e;
                }
                bytesIn += Files.size(tmp);
                try { Files.move(tmp, r.saveTo, StandardCopyOption.REPLACE_EXISTING); }
                catch (IOException e) { Files.deleteIfExists(tmp); throw e; }
                return new Response(hr.statusCode(), null, ct);
            }
            if (r.toTemp && ok) {
                Path tmp = Files.createTempFile("ctoapi", ".part");
                try (OutputStream o = new java.io.BufferedOutputStream(Files.newOutputStream(tmp), 65536)) {
                    in.transferTo(o);
                } catch (IOException e) {
                    Files.deleteIfExists(tmp);
                    throw e;
                }
                bytesIn += Files.size(tmp);
                Out.debug("reply: " + Files.size(tmp) + " bytes" + (gz ? " (sent compressed)" : ""));
                return new Response(hr.statusCode(), null, ct, tmp);
            }
            byte[] body = in.readAllBytes();
            bytesIn += body.length;
            Response resp = new Response(hr.statusCode(), body, ct);
            resp.location = loc;
            return resp;
        }
    }

    /** Wait until another request fits within the rate limit. */
    private static void throttle() throws ApiException {
        long window = windowMs;
        while (true) {
            long now = System.currentTimeMillis();
            while (!sent.isEmpty() && now - sent.peekFirst() >= window) sent.pollFirst();
            if (sent.size() < Math.max(1, Session.ratePerMinute)) {
                sent.addLast(now);
                return;
            }
            long wait = window - (now - sent.peekFirst()) + 50;
            if (wait > 3000) Out.progressNote("pausing " + (wait / 1000 + 1) + " s to stay under SurveyCTO's limit of " + Session.ratePerMinute + " requests a minute");
            sleep(wait);
        }
    }

    /** Time spent waiting (rate limit, "busy", "please wait"), left out of the download time. */
    static long sleptMs = 0;

    /** Sleep in small steps so the Break key still works. */
    static void sleep(long ms) throws ApiException {
        sleptMs += Math.max(0, ms);
        long end = System.currentTimeMillis() + ms;
        while (true) {
            long left = end - System.currentTimeMillis();
            if (left <= 0) return;
            try { Thread.sleep(Math.min(left, 250)); }
            catch (InterruptedException e) { throw new ApiException.Break(); }
            checkBreak();
        }
    }

    static void checkBreak() throws ApiException {
        if (!inStata) return;
        int rc;
        try { rc = SFIToolkit.pollnow(); } catch (Throwable t) { rc = 0; }
        if (rc != 0) throw new ApiException.Break();
    }

    // ------------------------------------------------------------ errors

    /** SurveyCTO's error text: {"error":{"code":..,"message":..}} or {"error":"text"}, else the raw body. */
    static String errorMessage(Response resp) {
        String t = resp.text().trim();
        if (t.startsWith("{")) {
            try {
                Object o = Json.parse(t);
                Object err = Json.get(o, "error");
                if (err instanceof String) return (String) err;
                String m = Json.getString(o, "error.message");
                if (m != null && !m.isEmpty()) return unescapeHtml(m);
                String m2 = Json.getString(o, "message");
                if (m2 != null && !m2.isEmpty()) return unescapeHtml(m2);
            } catch (IllegalArgumentException ignore) { /* fall through */ }
        }
        if (t.startsWith("<")) return "";   // an HTML error page says nothing useful
        return t.length() > 300 ? t.substring(0, 300) + "..." : t;
    }

    static String describe(int st, String msg) {
        String base;
        switch (st) {
            case 400: base = "the server could not accept the request (error 400)"; break;
            case 401: base = "login failed (error 401): check the username and password, or the access token"; break;
            case 403: base = "not allowed (error 403; your role or your SurveyCTO plan may not permit this)"; break;
            case 404: base = "not found (error 404)"; break;
            case 409: base = "the server refused because this clashes with something already there (error 409)"; break;
            case 412: base = "your role is not allowed to use the API (error 412); in the SurveyCTO console, turn on \"Allow server API access\" for the role"; break;
            default: base = "the server answered with error " + st;
        }
        return (msg == null || msg.isEmpty()) ? base : base + ": " + msg;
    }

    static boolean isParallelRejection(String msg) {
        String m = msg == null ? "" : msg.toLowerCase();
        return m.contains("parallel") || m.contains("currently being served");
    }

    private static final Pattern WAIT = Pattern.compile("(\\d+)\\s*second");

    static int waitSeconds(String msg) {
        if (msg == null) return 0;
        Matcher m = WAIT.matcher(msg);
        return m.find() ? Integer.parseInt(m.group(1)) : 0;
    }

    static String unescapeHtml(String s) {
        return s.replace("&#39;", "'").replace("&quot;", "\"").replace("&lt;", "<")
                .replace("&gt;", ">").replace("&amp;", "&");
    }

    // ------------------------------------------------------------ url helpers

    static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20");
    }

    /** Encode a value for use as one path segment (keeps ':' readable, e.g. uuid:...). */
    public static String seg(String s) {
        return enc(s).replace("%3A", ":");
    }

    /** Collect every page of a cursor-paginated list endpoint. */
    public static List<Object> allPages(Req template, int limit, Out.Progress progress) throws ApiException {
        ArrayList<Object> rows = new ArrayList<>();
        String cursor = null;
        long total = -1;
        while (true) {
            Req r = new Req(template.method, template.path);
            r.query.putAll(template.query);
            r.headers.putAll(template.headers);
            r.body = template.body;
            r.contentType = template.contentType;
            r.idempotent = true;   // listing and searching do not change anything
            r.query.put("limit", Integer.toString(limit));
            if (cursor != null) r.query.put("cursor", cursor);
            Object o = send(r).json();
            List<Object> data;
            if (o instanceof List) {           // some list endpoints return a bare array
                data = Json.asArray(o);
                rows.addAll(data);
                break;
            }
            data = Json.asArray(Json.get(o, "data"));
            if (data != null) rows.addAll(data);
            String t = Json.getString(o, "total");
            if (t != null) { try { total = (long) Double.parseDouble(t); } catch (NumberFormatException ignore) { } }
            if (progress != null) progress.update(rows.size(), total);
            Object nc = Json.get(o, "nextCursor");
            if (nc == null || nc == Json.NULL || Json.scalarText(nc).isEmpty()
                    || data == null || data.isEmpty()) break;
            cursor = Json.scalarText(nc);
        }
        return rows;
    }
}
