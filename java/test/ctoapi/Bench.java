package ctoapi;

import com.stata.sfi.Data;
import ctoapimock.MockServer;

import java.net.HttpURLConnection;
import java.net.URL;
import java.util.List;

/**
 * Times a large download against the test server: the v1.0 way (whole reply in memory,
 * parsed into objects, then a table) and the v1.1 way (streamed to disk, parsed one
 * submission at a time). Usage: java ctoapi.Bench [submissions] [fields]
 */
public final class Bench {

    static long peak = 0;
    static volatile boolean watching = true;

    public static void main(String[] a) throws Exception {
        int n = a.length > 0 ? Integer.parseInt(a[0]) : 20000;
        int k = a.length > 1 ? Integer.parseInt(a[1]) : 200;
        Http.inStata = false;
        MockServer.startServer(0);
        String base = "http://localhost:" + MockServer.port();
        post(base + "/mock/bigform?n=" + n + "&k=" + k);
        Main.connect(new String[] {"server=" + base, "username=tester", "password=secret", "ratelimit=100000", "notest=1"});
        System.out.printf("form: %,d submissions x %d fields (%,d cells)%n", n, k + 2, (long) n * (k + 2));

        Thread w = new Thread(() -> {
            Runtime rt = Runtime.getRuntime();
            while (watching) {
                peak = Math.max(peak, rt.totalMemory() - rt.freeMemory());
                try { Thread.sleep(5); } catch (InterruptedException e) { return; }
            }
        });
        w.setDaemon(true);
        w.start();

        // v1.0 approach
        gc();
        long t0 = System.nanoTime();
        Http.Response resp = Http.send(Http.get(Api.WIDE_JSON + "bigform").q("date", "0"));
        List<Object> arr = Json.asArray(resp.json());
        Table t1 = Table.fromObjects(arr);
        long t1ms = (System.nanoTime() - t0) / 1_000_000;
        long p1 = peak;
        int rows1 = t1.nrow();
        arr = null; resp = null; t1 = null;

        // v1.1 approach (what ctoapi data now does, minus writing into Stata)
        gc();
        int gz0 = MockServer.gzipped;
        long t2s = System.nanoTime();
        Http.Response r2 = Http.send(Http.get(Api.WIDE_JSON + "bigform").q("date", "0").streamed());
        Table t2 = CmdData.jsonTable(r2);
        long t2ms = (System.nanoTime() - t2s) / 1_000_000;
        long p2 = peak;

        // writing into the (stand-in) Stata dataset
        Data.clear();
        long t3s = System.nanoTime();
        StataData.write(t2, new StataData.Options());
        long t3ms = (System.nanoTime() - t3s) / 1_000_000;
        watching = false;

        System.out.printf("v1.0 download + parse: %,6d ms, peak Java memory %,5d MB (%d rows)%n", t1ms, p1 >> 20, rows1);
        System.out.printf("v1.1 download + parse: %,6d ms, peak Java memory %,5d MB (%d rows, reply %s)%n",
                t2ms, p2 >> 20, t2.nrow(), MockServer.gzipped > gz0 ? "gzip-compressed" : "uncompressed");
        System.out.printf("type detection + write (stand-in for Stata): %,d ms%n", t3ms);
        MockServer.stop(new String[0]);
        System.exit(0);
    }

    static void gc() throws InterruptedException {
        for (int i = 0; i < 3; i++) { System.gc(); Thread.sleep(100); }
        Runtime rt = Runtime.getRuntime();
        peak = rt.totalMemory() - rt.freeMemory();
    }

    static void post(String u) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
        c.setRequestMethod("POST");
        c.getResponseCode();
        c.disconnect();
    }
}
