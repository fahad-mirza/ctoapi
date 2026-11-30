package ctoapi;

import java.util.List;

/** ctoapi connect / disconnect / status */
final class CmdConnect {

    private CmdConnect() {}

    static void connect(Args a) throws ApiException {
        String srv = a.get("server"), user = a.get("username"), pw = a.get("password"), tok = a.get("token");
        if (a.has("credentials")) {
            String[] c = Session.readCredentials(a.get("credentials"));
            if (srv == null) srv = c[0];
            if (user == null) user = c[1];
            if (pw == null) pw = c[2];
            if (tok == null) tok = c[3];
        }
        String base = Session.normalizeServer(srv);
        if (tok == null && (user == null || pw == null)) {
            throw new ApiException("give username() and password(), token(), or credentials() with those details");
        }

        // every option is checked before the session is touched
        int rate = a.integer("ratelimit", 30), timeout = a.integer("timeout", 300);
        if (rate < 1) throw new ApiException("ratelimit() must be at least 1");
        if (timeout < 1) throw new ApiException("timeout() must be at least 1 second");

        // keep the old session until the new one is confirmed
        String oBase = Session.baseUrl, oServer = Session.server, oUser = Session.username,
               oHeader = Session.authHeader, oValue = Session.authValue;
        int oRate = Session.ratePerMinute, oTimeout = Session.timeoutSeconds;
        boolean oWait = Session.waitOnThrottle;
        Session.baseUrl = base;
        Session.server = base.replaceFirst("^https?://", "");
        if (tok != null) Session.setToken(tok); else Session.setBasic(user, pw);
        Session.ratePerMinute = rate;
        Session.timeoutSeconds = timeout;
        Session.waitOnThrottle = !a.flag("nowait");
        Http.reset();
        // nothing from an earlier login carries over (console session, cached lists of form files)
        ServerForm.forget();
        Probe.forget();
        CmdDataset.pendingUnique.clear();
        Tls.Info oTls = Session.tls;
        Session.tls = null;
        int cleaned = Safety.cleanStale();
        Out.local("_ctoapi_cleaned", cleaned);
        if (cleaned > 0 && !Out.quiet)
            Out.line("{txt}(removed " + Out.n(cleaned, "unfinished download file", "unfinished download files")
                    + " left in the temporary folder by an earlier session)");

        if (a.flag("notest")) {
            report(-1, a.flag("verbose"));
            return;
        }
        try {
            Object o = Http.send(Http.get(Api.FORM_IDS)).json();
            List<Object> ids = Json.asArray(o);
            report(ids == null ? -1 : ids.size(), a.flag("verbose"));
        } catch (ApiException e) {
            // restore the previous session, if any, so a typo does not log you out
            Session.baseUrl = oBase; Session.server = oServer; Session.username = oUser;
            Session.authHeader = oHeader; Session.authValue = oValue;
            Session.ratePerMinute = oRate; Session.timeoutSeconds = oTimeout; Session.waitOnThrottle = oWait;
            Session.tls = oTls;
            throw e;
        }
    }

    /** The encryption line(s) after "Connected to ...", and the r() results that go with them. */
    static void tlsReport(boolean verbose) {
        Tls.Info t = Session.tls;
        String allowed = String.join(" ", Tls.allowed());
        Out.local("_ctoapi_java", Tls.javaVersion());
        Out.local("_ctoapi_tls_allowed", allowed);
        if (t == null) {
            Out.local("_ctoapi_tls", "");
            if (verbose) Out.line("{txt}  Encryption      (not checked: no request was sent)");
            return;
        }
        Out.local("_ctoapi_tls", t.encrypted ? t.protocol : "none");
        Out.local("_ctoapi_tls_cipher", t.cipher);
        Out.local("_ctoapi_cert_subject", t.subject);
        Out.local("_ctoapi_cert_issuer", t.issuer);
        Out.local("_ctoapi_cert_root", t.root);
        Out.local("_ctoapi_cert_expires", t.expires);
        Out.local("_ctoapi_inspection", t.inspection);
        Out.local("_ctoapi_proxy", t.proxy);
        Out.local("_ctoapi_truststore", Tls.customTrustStore().replace('\\', '/'));
        if (Out.quiet) return;
        if (!t.encrypted) {
            Out.line("{txt}(not encrypted: local test server on this computer)");
        } else if (!verbose) {
            Out.line("{txt}(encrypted with {res}" + Out.smclSafe(t.protocol) + "{txt}; server identity checked: certificate for {res}" + Out.smclSafe(t.subject)
                    + "{txt} issued by {res}" + Out.smclSafe(t.issuer) + "{txt})");
        } else {
            Out.line("{txt}  Encryption      {res}" + Out.smclSafe(t.protocol) + "{txt} (" + Out.smclSafe(t.cipher) + ")");
            Out.line("{txt}  Certificate     {res}" + Out.smclSafe(t.subject) + "{txt}, issued by {res}" + Out.smclSafe(t.issuer));
            if (!t.root.isEmpty() && !t.root.equals(t.issuer))
                Out.line("{txt}  Top authority   {res}" + Out.smclSafe(t.root));
            Out.line("{txt}  Valid until     {res}" + Out.smclSafe(t.expires));
            Out.line("{txt}  Proxy           {res}" + (t.proxy.isEmpty() ? "none (direct connection)" : Out.smclSafe(t.proxy)));
            String ts = Tls.customTrustStore();
            Out.line("{txt}  Trusted list    {res}" + (ts.isEmpty() ? "Java's own list of certificate authorities"
                    : "set in Java options: " + Out.smclSafe(ts.replace('\\', '/'))));
            Out.line("{txt}  Java            {res}" + Out.smclSafe(Tls.javaVersion()) + "{txt} (allows " + Out.smclSafe(allowed.replace(" ", ", ")) + ")");
            Out.line("{txt}  (a certificate is the server's digital ID card; see {help ctoapi##security:Data security})");
        }
        if (t.encrypted && !t.inspection.isEmpty()) {
            Out.line("{txt}note: the certificate comes from {res}" + Out.smclSafe(t.inspection) + "{txt}, a network inspection service (it decrypts traffic to scan it):"
                    + " your organisation's network decrypts this connection on its way to SurveyCTO and can read the data."
                    + " This is usually an IT security policy; ask your IT team if it should apply to survey data.");
        }
    }

    private static void report(int nforms, boolean verbose) {
        boolean token = Session.username == null || Session.username.isEmpty();
        Out.line("{txt}Connected to {res}" + Out.smclSafe(Session.server) + (token ? "{txt} with an access token"
                : "{txt} as {res}" + Out.smclSafe(Session.username)) + "{txt}"
                + (nforms >= 0 ? " ({res}" + nforms + "{txt} form" + (nforms == 1 ? "" : "s") + " visible)" : ""));
        Out.local("_ctoapi_server", Session.server);
        Out.local("_ctoapi_url", Session.baseUrl);
        Out.local("_ctoapi_username", Session.username);
        Out.local("_ctoapi_nforms", nforms < 0 ? "" : Integer.toString(nforms));
        Out.local("_ctoapi_ratelimit", Session.ratePerMinute);
        tlsReport(verbose);
    }

    static void disconnect(Args a) {
        boolean was = Session.isConnected();
        String s = Session.server;
        Session.clear();
        Http.reset();
        ServerForm.forget();
        Probe.forget();
        CmdDataset.pendingUnique.clear();
        Out.line(was ? "{txt}Disconnected from {res}" + Out.smclSafe(s) : "{txt}(not connected)");
    }

    static void status(Args a) {
        if (!Session.isConnected()) {
            Out.line("{txt}Not connected. Use {bf:ctoapi connect}.");
            Out.local("_ctoapi_connected", "0");
            return;
        }
        String who = Session.username == null || Session.username.isEmpty() ? "(an access token)" : Session.username;
        Out.line("{txt}Server:     {res}" + Out.smclSafe(Session.baseUrl));
        Out.line("{txt}User:       {res}" + Out.smclSafe(who));
        Out.line("{txt}Requests:   {res}" + Session.ratePerMinute + "{txt} a minute at most (rate limit)");
        Out.line("{txt}ctoapi:     {res}" + Version.VERSION + "{txt} (" + Version.DATE + ")");
        Tls.Info t = Session.tls;
        if (t != null) Out.line("{txt}Encryption: {res}" + (t.encrypted ? Out.smclSafe(t.protocol) + "{txt}, certificate issued by {res}"
                + Out.smclSafe(t.issuer) : "none (local test server)"));
        Out.local("_ctoapi_connected", "1");
        Out.local("_ctoapi_server", Session.server);
        Out.local("_ctoapi_url", Session.baseUrl);
        Out.local("_ctoapi_username", Session.username);
        Out.local("_ctoapi_ratelimit", Session.ratePerMinute);
    }
}
