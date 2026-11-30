package ctoapi;

import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.ProxySelector;
import java.net.URI;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSession;

/**
 * Encryption settings and the connection report.
 *
 * Every connection ctoapi opens:
 *  - allows only TLS 1.3 and TLS 1.2 (Java and the server pick the newest both support);
 *  - checks the server's certificate the standard way (signed by an authority Java trusts,
 *    issued for this server name, not expired); ctoapi never turns these checks off;
 *  - does not follow redirects by itself (Http and ServerForm decide, and send the login
 *    only to the connected server).
 */
final class Tls {

    private Tls() {}

    /** The versions ctoapi allows, newest first. */
    static final List<String> FLOOR = Arrays.asList("TLSv1.3", "TLSv1.2");

    /** The allowed versions this Java supports (TLS 1.2 is in every Java that runs ctoapi). */
    static List<String> allowed() {
        List<String> out = new ArrayList<>();
        try {
            List<String> sup = Arrays.asList(SSLContext.getDefault().getSupportedSSLParameters().getProtocols());
            for (String p : FLOOR) if (sup.contains(p)) out.add(p);
        } catch (Exception e) {
            out.add("TLSv1.2");
        }
        return out;
    }

    /** Java's own defaults, limited to the allowed versions, with the server-name check on. */
    static SSLParameters parameters() {
        SSLParameters p;
        try { p = SSLContext.getDefault().getDefaultSSLParameters(); }
        catch (Exception e) { p = new SSLParameters(); }
        p.setProtocols(allowed().toArray(new String[0]));
        p.setEndpointIdentificationAlgorithm("HTTPS");
        return p;
    }

    /**
     * Refuse to run when the Java setting that switches off the server-name check is on:
     * with it, any server holding any valid certificate could pose as SurveyCTO.
     */
    static void guard() throws ApiException {
        String v = System.getProperty("jdk.internal.httpclient.disableHostnameVerification");
        if (v != null && !v.equalsIgnoreCase("false")) {
            throw new ApiException(0, "Java is set to skip checking that the server's certificate belongs to the server"
                    + " (jdk.internal.httpclient.disableHostnameVerification); ctoapi does not connect without that check."
                    + " Remove the setting from Stata's Java options and restart Stata", 672);
        }
    }

    // ---------------------------------------------------------------- report

    /** Encryption and certificate details of one connection. */
    static final class Info {
        String protocol = "", cipher = "";
        String subject = "", issuer = "", root = "", expires = "";
        String inspection = "";     // name of a network-inspection product seen in the certificates, if any
        String proxy = "";          // host:port of the proxy used, if any
        boolean encrypted;
    }

    static Info of(SSLSession s, URI uri) {
        Info i = new Info();
        i.encrypted = true;
        i.protocol = s.getProtocol();
        i.cipher = s.getCipherSuite();
        try {
            Certificate[] chain = s.getPeerCertificates();
            if (chain.length > 0 && chain[0] instanceof X509Certificate) {
                X509Certificate c = (X509Certificate) chain[0];
                i.subject = cn(c.getSubjectX500Principal().getName());
                i.issuer = name(c.getIssuerX500Principal().getName());
                SimpleDateFormat f = new SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH);
                f.setTimeZone(TimeZone.getTimeZone("UTC"));
                i.expires = f.format(c.getNotAfter());
                X509Certificate top = (X509Certificate) chain[chain.length - 1];
                i.root = name(top.getIssuerX500Principal().getName());
            }
            for (Certificate c : chain) {
                if (!(c instanceof X509Certificate)) continue;
                X509Certificate x = (X509Certificate) c;
                String hit = inspector(x.getSubjectX500Principal().getName() + " " + x.getIssuerX500Principal().getName());
                if (hit != null) { i.inspection = hit; break; }
            }
        } catch (Exception e) {
            // no certificate details (should not happen on an https reply)
        }
        i.proxy = proxyFor(uri);
        return i;
    }

    static Info plain(URI uri) {
        Info i = new Info();
        i.encrypted = false;
        i.proxy = proxyFor(uri);
        return i;
    }

    /** Products that decrypt and re-encrypt HTTPS traffic on organisation networks. */
    static final String[][] INSPECTORS = {
        {"zscaler", "Zscaler"}, {"netskope", "Netskope"}, {"palo alto", "Palo Alto Networks"},
        {"fortinet", "Fortinet"}, {"fortigate", "Fortinet"}, {"forcepoint", "Forcepoint"},
        {"websense", "Forcepoint"}, {"blue coat", "Blue Coat"}, {"bluecoat", "Blue Coat"},
        {"symantec web", "Symantec Web Security"}, {"cisco umbrella", "Cisco Umbrella"},
        {"sophos", "Sophos"}, {"mcafee web", "McAfee Web Gateway"}, {"skyhigh", "Skyhigh"},
        {"check point", "Check Point"}, {"checkpoint", "Check Point"}, {"barracuda", "Barracuda"},
        {"iboss", "iboss"}, {"menlo security", "Menlo Security"}, {"cloudflare gateway", "Cloudflare Gateway"},
        {"cloudflare for teams", "Cloudflare Gateway"}, {"ssl inspection", "an SSL inspection service"},
        {"tls inspection", "a TLS inspection service"}, {"ssl decrypt", "an SSL decryption service"},
    };

    static String inspector(String dn) {
        String d = dn.toLowerCase(Locale.ROOT);
        for (String[] k : INSPECTORS) if (d.contains(k[0])) return k[1];
        return null;
    }

    static String proxyFor(URI uri) {
        try {
            ProxySelector ps = ProxySelector.getDefault();
            if (ps == null || uri == null) return "";
            for (Proxy p : ps.select(uri)) {
                if (p.type() != Proxy.Type.DIRECT && p.address() instanceof InetSocketAddress) {
                    InetSocketAddress a = (InetSocketAddress) p.address();
                    return a.getHostString() + ":" + a.getPort();
                }
            }
        } catch (Exception e) { /* none */ }
        return "";
    }

    /** CN of a distinguished name, or the whole name when there is no CN. */
    static String cn(String dn) {
        String v = part(dn, "CN");
        return v.isEmpty() ? dn : v;
    }

    /** "CN, O" (organisation added when it says something the CN does not). */
    static String name(String dn) {
        String c = part(dn, "CN"), o = part(dn, "O");
        if (c.isEmpty()) return o.isEmpty() ? dn : o;
        if (o.isEmpty() || c.toLowerCase(Locale.ROOT).contains(o.toLowerCase(Locale.ROOT))) return c;
        return c + " (" + o + ")";
    }

    static String part(String dn, String key) {
        // RFC 2253 names: comma-separated, commas inside values escaped with a backslash
        StringBuilder cur = new StringBuilder();
        List<String> parts = new ArrayList<>();
        for (int k = 0; k < dn.length(); k++) {
            char ch = dn.charAt(k);
            if (ch == '\\' && k + 1 < dn.length()) { cur.append(dn.charAt(++k)); continue; }
            if (ch == ',') { parts.add(cur.toString()); cur.setLength(0); continue; }
            cur.append(ch);
        }
        parts.add(cur.toString());
        for (String p : parts) {
            int e = p.indexOf('=');
            if (e > 0 && p.substring(0, e).trim().equalsIgnoreCase(key)) return p.substring(e + 1).trim();
        }
        return "";
    }

    static String javaVersion() {
        return System.getProperty("java.version", "?");
    }

    /** A trust store chosen in Java's options instead of Java's own list of authorities. */
    static String customTrustStore() {
        String t = System.getProperty("javax.net.ssl.trustStore");
        return t == null ? "" : t;
    }
}
