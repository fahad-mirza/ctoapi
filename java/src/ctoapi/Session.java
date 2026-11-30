package ctoapi;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;

/**
 * Connection details for the current Stata session.
 *
 * Held only in Java memory: the password or token is never written to a Stata
 * macro, scalar or file. If Java is reloaded (for example after -discard-),
 * the session is gone and -ctoapi connect- has to be run again.
 */
public final class Session {

    private Session() {}

    static String baseUrl;          // e.g. https://myserver.surveycto.com
    static String server;           // as shown to the user
    static String username;         // "" when a token is used
    static String authHeader;       // header name
    static String authValue;        // header value
    static int ratePerMinute = 30;  // SurveyCTO documents 30 requests/minute/server
    static int timeoutSeconds = 300;
    static boolean waitOnThrottle = true;   // wait out 417 "please wait N seconds" replies

    public static boolean isConnected() { return baseUrl != null && authValue != null; }

    static void require() throws ApiException {
        if (!isConnected()) {
            throw new ApiException(0, "not connected to a SurveyCTO server; run {bf:ctoapi connect} first"
                    + " (the connection is kept only in memory and is lost after {bf:discard} or a restart)", 198);
        }
    }

    static void clear() {
        baseUrl = null; server = null; username = null; authHeader = null; authValue = null;
        tls = null;
    }

    /** What the last checked connection used (filled by Http when a reply arrives over TLS). */
    static Tls.Info tls;

    /**
     * True when the address is on the connected server: same scheme, host and port.
     * ctoapi sends the login only to such addresses.
     */
    static boolean sameServer(java.net.URI u) {
        if (baseUrl == null || u == null || u.getHost() == null) return false;
        java.net.URI b = java.net.URI.create(baseUrl);
        return b.getScheme().equalsIgnoreCase(u.getScheme() == null ? "" : u.getScheme())
                && b.getHost().equalsIgnoreCase(u.getHost())
                && port(b) == port(u);
    }

    private static int port(java.net.URI u) {
        if (u.getPort() >= 0) return u.getPort();
        return "https".equalsIgnoreCase(u.getScheme()) ? 443 : 80;
    }

    /**
     * Accepts "myserver", "myserver.surveycto.com", or a full URL.
     * Plain http is only allowed for this computer (used by the test server).
     */
    static String normalizeServer(String s) throws ApiException {
        if (s == null || s.trim().isEmpty()) throw new ApiException("server() is required");
        String t = s.trim();
        while (t.endsWith("/")) t = t.substring(0, t.length() - 1);
        String url = t.contains("://") ? t : "https://" + (t.contains(".") ? t : t + ".surveycto.com");
        // read the address the way the connection will: the host is what follows any "user@" part, so
        // "http://localhost@elsewhere.org" is elsewhere.org, not this computer
        java.net.URI u;
        try { u = new java.net.URI(url); }
        catch (java.net.URISyntaxException e) { u = null; }
        String scheme = u == null || u.getScheme() == null ? "" : u.getScheme().toLowerCase(java.util.Locale.ROOT);
        String host = u == null || u.getHost() == null ? "" : u.getHost().toLowerCase(java.util.Locale.ROOT);
        if (host.isEmpty() || u.getRawUserInfo() != null || u.getRawQuery() != null || u.getRawFragment() != null) {
            throw new ApiException("server(" + Out.smclSafe(t) + ") is not a server name; give the name (myserver),"
                    + " the full name (myserver.surveycto.com) or the address (https://myserver.surveycto.com)");
        }
        if (scheme.equals("http")) {
            if (!(host.equals("localhost") || host.equals("127.0.0.1") || host.equals("[::1]"))) {
                throw new ApiException("server() must start with https:// (unencrypted http:// is allowed only for this computer, localhost)");
            }
        } else if (!scheme.equals("https")) {
            throw new ApiException("server() must start with https://");
        }
        return url;
    }

    static void setBasic(String user, String password) {
        username = user;
        authHeader = "Authorization";
        authValue = "Basic " + Base64.getEncoder().encodeToString(
                (user + ":" + password).getBytes(StandardCharsets.UTF_8));
    }

    static void setToken(String token) {
        username = "";
        authHeader = "oauth-access-token";
        authValue = token;
    }

    /**
     * Credentials file: plain text, one "key: value" or "key = value" per line, with
     * keys server, username, password (or token). Lines starting with # are ignored.
     * A three-line file with no keys is read as server, username, password
     * (the layout used by the rsurveycto R package).
     */
    static String[] readCredentials(String file) throws ApiException {
        Path p = Main.path(file);
        // a password file inside a OneDrive, Dropbox, ... folder is copied to the cloud with everything else there
        String by = Safety.syncedBy(p.toAbsolutePath().getParent() == null ? p : p.toAbsolutePath().getParent());
        if (by != null && Safety.noted.add("credentials|" + p.toAbsolutePath().normalize()) && !Out.quiet) {
            Out.line("{txt}note: the credentials file is in a folder synced by " + by + ", so your SurveyCTO password is also"
                    + " copied to the cloud. Keeping the file in a folder that is not synced is safer.");
        }
        List<String> lines;
        try {
            lines = Files.readAllLines(p, StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new ApiException(0, "could not read credentials file " + file, 601);
        }
        String srv = null, user = null, pw = null, tok = null;
        java.util.ArrayList<String> plain = new java.util.ArrayList<>();
        for (String raw : lines) {
            String line = raw.replace("\uFEFF", "").trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            int c = indexOfSep(line);
            if (c > 0) {
                String k = line.substring(0, c).trim().toLowerCase();
                String v = line.substring(c + 1).trim();
                switch (k) {
                    case "server": case "servername": srv = v; continue;
                    case "username": case "user": user = v; continue;
                    case "password": pw = v; continue;
                    case "token": case "oauth-access-token": tok = v; continue;
                    default: break;
                }
            }
            plain.add(line);
        }
        if (srv == null && user == null && pw == null && tok == null && plain.size() >= 3) {
            srv = plain.get(0); user = plain.get(1); pw = plain.get(2);
        }
        return new String[] { srv, user, pw, tok };
    }

    private static int indexOfSep(String line) {
        int a = line.indexOf(':'), b = line.indexOf('=');
        // "https://..." would otherwise split at the scheme colon
        if (a > 0 && line.toLowerCase().startsWith("http")) a = -1;
        if (a < 0) return b;
        if (b < 0) return a;
        return Math.min(a, b);
    }
}
