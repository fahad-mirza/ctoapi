package ctoapi;

import com.sun.net.httpserver.HttpsConfigurator;
import com.sun.net.httpserver.HttpsParameters;
import com.sun.net.httpserver.HttpsServer;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.util.Arrays;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicInteger;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;

/**
 * Encrypted-connection tests on real HTTPS test servers, with test certificates made by
 * build.sh (keytool):
 *   good       CN=localhost, in the trusted list
 *   wrong      CN=wronghost.example, in the trusted list (right authority, wrong server name)
 *   untrusted  CN=localhost, not in the trusted list
 *   inspect    CN=localhost, O=Zscaler Inc. (stands in for a network inspection gateway)
 * The JVM runs with javax.net.ssl.trustStore = the test list (see build.sh).
 */
final class TlsTest {

    private TlsTest() {}

    static final String LOGIN = "Basic " + Base64.getEncoder().encodeToString("tester:secret".getBytes(StandardCharsets.UTF_8));

    static final class Srv {
        HttpsServer s;
        final AtomicInteger hits = new AtomicInteger();
        final AtomicInteger logins = new AtomicInteger();
        int port() { return s.getAddress().getPort(); }
        String url() { return "https://localhost:" + port(); }
    }

    static Srv start(Path ks, String... protocols) throws Exception {
        KeyStore k = KeyStore.getInstance("PKCS12");
        try (InputStream in = Files.newInputStream(ks)) { k.load(in, "changeit".toCharArray()); }
        KeyManagerFactory kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        kmf.init(k, "changeit".toCharArray());
        SSLContext ctx = SSLContext.getInstance("TLS");
        ctx.init(kmf.getKeyManagers(), null, null);
        Srv srv = new Srv();
        srv.s = HttpsServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        srv.s.setHttpsConfigurator(new HttpsConfigurator(ctx) {
            @Override public void configure(HttpsParameters p) {
                SSLParameters sp = ctx.getDefaultSSLParameters();
                if (protocols.length > 0) sp.setProtocols(protocols);
                p.setSSLParameters(sp);
            }
        });
        srv.s.createContext("/", ex -> {
            srv.hits.incrementAndGet();
            String auth = ex.getRequestHeaders().getFirst("Authorization");
            if (auth != null) srv.logins.incrementAndGet();
            String path = ex.getRequestURI().getPath();
            int st = 200;
            String body = "";
            if (path.equals("/api/v2/forms/ids")) {
                if (LOGIN.equals(auth)) body = "[\"a\",\"b\"]"; else { st = 401; body = "{\"error\":{\"message\":\"no\"}}"; }
            } else if (path.startsWith("/go/")) {
                // redirect to the port given after /go/ (another test server on this computer)
                st = 302;
                ex.getResponseHeaders().add("Location", "https://localhost:" + path.substring(4) + "/api/v2/forms/ids");
            } else st = 404;
            byte[] b = body.getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(st, b.length == 0 ? -1 : b.length);
            try (OutputStream o = ex.getResponseBody()) { if (b.length > 0) o.write(b); }
        });
        srv.s.start();
        return srv;
    }

    static void run(Path dir) throws Exception {
        System.out.println("== encrypted connections (HTTPS test servers)");
        SelfTest.check("allowed versions are TLS 1.3 and 1.2 only", Tls.allowed().equals(Arrays.asList("TLSv1.3", "TLSv1.2")));
        java.util.List<String> p = Arrays.asList(Tls.parameters().getProtocols());
        SelfTest.check("old versions not offered", !p.contains("TLSv1.1") && !p.contains("TLSv1") && !p.contains("SSLv3"));
        SelfTest.check("server-name check on", "HTTPS".equals(Tls.parameters().getEndpointIdentificationAlgorithm()));

        Srv good = start(dir.resolve("good.p12"));
        Srv old = start(dir.resolve("good.p12"), "TLSv1.2");
        Srv wrong = start(dir.resolve("wrong.p12"));
        Srv untrusted = start(dir.resolve("untrusted.p12"));
        Srv inspect = start(dir.resolve("inspect.p12"));
        try {
            int rc = SelfTest.call("connect", "server=" + good.url(), "username=tester", "password=secret", "verbose=1");
            String log = com.stata.sfi.SFIToolkit.log.toString();
            SelfTest.check("https connect", rc == 0 && "2".equals(SelfTest.L("nforms")));
            SelfTest.check("r(tls) TLSv1.3", "TLSv1.3".equals(SelfTest.L("tls")));
            SelfTest.check("r(tls_cipher) given", SelfTest.L("tls_cipher") != null && SelfTest.L("tls_cipher").startsWith("TLS_"));
            SelfTest.check("r(cert_subject) localhost", "localhost".equals(SelfTest.L("cert_subject")));
            SelfTest.check("r(cert_issuer) given", "localhost".equals(SelfTest.L("cert_issuer")));
            SelfTest.check("r(cert_expires) given", SelfTest.L("cert_expires") != null && SelfTest.L("cert_expires").matches("\\d+ \\w{3} \\d{4}"));
            SelfTest.check("no inspection flagged", SelfTest.L("inspection") == null || SelfTest.L("inspection").isEmpty());
            SelfTest.check("verbose block shown", log.contains("Encryption      {res}TLSv1.3") && log.contains("Valid until")
                    && log.contains("Proxy           {res}none (direct connection)") && log.contains("allows TLSv1.3, TLSv1.2"));
            SelfTest.check("status shows encryption", SelfTest.call("status") == 0
                    && com.stata.sfi.SFIToolkit.log.toString().contains("Encryption: {res}TLSv1.3"));

            rc = SelfTest.call("connect", "server=" + good.url(), "username=tester", "password=secret");
            SelfTest.check("one-line report by default", rc == 0 && com.stata.sfi.SFIToolkit.log.toString()
                    .contains("(encrypted with {res}TLSv1.3{txt}; server identity checked: certificate for {res}localhost{txt} issued by {res}localhost{txt})"));

            rc = SelfTest.call("connect", "server=" + old.url(), "username=tester", "password=secret");
            SelfTest.check("server with TLS 1.2 only: 1.2 used", rc == 0 && "TLSv1.2".equals(SelfTest.L("tls")));

            int before = wrong.logins.get();
            rc = SelfTest.call("connect", "server=" + wrong.url(), "username=tester", "password=secret");
            log = com.stata.sfi.SFIToolkit.log.toString();
            SelfTest.check("certificate for another server name refused", rc == 631 && log.contains("different server name"));
            SelfTest.check("  no login reached it", wrong.logins.get() == before);
            SelfTest.check("  previous connection kept", Session.isConnected() && Session.baseUrl.equals(old.url()));

            rc = SelfTest.call("connect", "server=" + untrusted.url(), "username=tester", "password=secret");
            log = com.stata.sfi.SFIToolkit.log.toString();
            SelfTest.check("certificate from an unknown authority refused", rc == 631 && log.contains("not signed by an authority Java trusts"));
            SelfTest.check("  no login reached it", untrusted.logins.get() == 0);

            rc = SelfTest.call("connect", "server=" + inspect.url(), "username=tester", "password=secret");
            log = com.stata.sfi.SFIToolkit.log.toString();
            SelfTest.check("inspection gateway named", rc == 0 && "Zscaler".equals(SelfTest.L("inspection")) && log.contains("network inspection service"));

            // a redirect to another server on this computer: refused before anything is sent there
            SelfTest.call("connect", "server=" + good.url(), "username=tester", "password=secret");
            int ih = inspect.hits.get();
            rc = SelfTest.call("request", "method=GET", "path=/go/" + inspect.port());
            SelfTest.check("https redirect to another server refused", rc == 672
                    && com.stata.sfi.SFIToolkit.log.toString().contains("sends your login only to"));
            SelfTest.check("  nothing sent to the other server", inspect.hits.get() == ih);

            System.setProperty("jdk.internal.httpclient.disableHostnameVerification", "true");
            rc = SelfTest.call("connect", "server=" + good.url(), "username=tester", "password=secret");
            SelfTest.check("refuses when Java's server-name check is switched off", rc == 672);
            System.clearProperty("jdk.internal.httpclient.disableHostnameVerification");
        } finally {
            for (Srv s : new Srv[] {good, old, wrong, untrusted, inspect}) s.s.stop(0);
            SelfTest.call("disconnect");
        }
    }
}
