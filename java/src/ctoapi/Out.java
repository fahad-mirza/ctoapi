package ctoapi;

import com.stata.sfi.Macro;
import com.stata.sfi.SFIToolkit;

/** Output to the Stata Results window, and values handed back to the ado-file. */
public final class Out {

    private Out() {}

    static boolean verbose = false;
    static boolean quiet = false;

    public static void line(String smcl) {
        if (!quiet) SFIToolkit.displayln(smcl);
    }

    public static void note(String msg) {
        if (!quiet) SFIToolkit.displayln("{txt}note: " + msg);
    }

    public static void progressNote(String msg) {
        if (!quiet) SFIToolkit.displayln("{txt}  ... " + msg);
    }

    public static void debug(String msg) {
        if (verbose) SFIToolkit.displayln("{txt}{p 2 4 2}[ctoapi] " + smclSafe(msg) + "{p_end}");
    }

    public static void error(String msg) {
        SFIToolkit.errorln("{err}{p 0 4 2}" + msg + "{p_end}");
    }

    /** Pass a value back to the calling ado-file as a local macro. */
    public static void local(String name, String value) {
        Macro.setLocal(name, value == null ? "" : value);
        if (name.startsWith("_ctoapi_")) setNames.add(name.substring(8));
    }

    public static void local(String name, long value) {
        local(name, Long.toString(value));
    }

    /** Names of the results set during this call, passed back as local _ctoapi__names. */
    static final java.util.LinkedHashSet<String> setNames = new java.util.LinkedHashSet<>();

    static void publishNames() {
        Macro.setLocal("_ctoapi__names", String.join(" ", setNames));
    }

    /** "1 file", "3 files": a count with the right singular or plural word. */
    /**
     * A server timestamp as people read it: "2026-11-28T22:54:48.936977200Z" -> "28 Nov 2026 22:54:48 UTC" (day always two digits: "01 Mar").
     * Text that is not a timestamp comes back unchanged.
     */
    public static String when(String iso) {
        if (iso == null || iso.isEmpty()) return iso;
        try {
            java.time.OffsetDateTime t = java.time.OffsetDateTime.parse(iso.trim());
            java.time.ZonedDateTime u = t.atZoneSameInstant(java.time.ZoneOffset.UTC);
            return u.format(java.time.format.DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm:ss", java.util.Locale.ENGLISH)) + " UTC";
        } catch (Exception e) {
            return iso;
        }
    }

    /** A field name from the API as words: "createdOn" -> "Created on", "roleId" -> "Role ID". */
    public static String words(String key) {
        if (key == null || key.isEmpty()) return key;
        String w = key.replaceAll("([a-z0-9])([A-Z])", "$1 $2").replace('_', ' ').toLowerCase(java.util.Locale.ROOT);
        w = w.replaceAll("\\bid\\b", "ID").replaceAll("\\bai\\b", "AI");
        return Character.toUpperCase(w.charAt(0)) + w.substring(1);
    }

    /**
     * A permission name from the API as plain words: "viewFormDataInAggregate" -> "view form data in
     * aggregate". Split automatically, so permissions SurveyCTO adds later read well too.
     */
    public static String permission(String key) {
        if (key == null || key.isEmpty()) return key;
        if (key.equals("fullAdmin")) return "full administrator";
        if (key.equals("admin")) return "administrator";
        String w = key.replaceAll("([a-z0-9])([A-Z])", "$1 $2").replace('_', ' ').toLowerCase(java.util.Locale.ROOT);
        return w.replaceAll("\\bai\\b", "AI").replaceAll("\\bid\\b", "ID");
    }

    public static String n(long count, String one, String many) {
        return count + " " + (count == 1 ? one : many);
    }

    /** Escape braces so text from the server cannot be read as SMCL directives. */
    public static String smclSafe(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '{') b.append("{c -(}");
            else if (c == '}') b.append("{c )-}");
            else b.append(c);
        }
        return b.toString();
    }

    /** Prints "n of total" at most every few seconds during long downloads. */
    public static final class Progress {
        private final String what;
        private long lastPrint = System.currentTimeMillis();
        private long shown = -1;          // the count last printed (-1: nothing printed yet)
        public Progress(String what) { this.what = what; }
        public void update(long done, long total) {
            long now = System.currentTimeMillis();
            if (now - lastPrint < 5000) return;
            lastPrint = now;
            print(done, total);
        }
        /** At the end: if a count was shown along the way, show the final one too, so the last line is "n of n". */
        public void finish(long done, long total) {
            if (shown >= 0 && shown != done) print(done, total);
        }
        private void print(long done, long total) {
            shown = done;
            progressNote(total > 0 ? done + " of " + total + " " + what : done + " " + what);
        }
    }

    // ------------------------------------------------------------------ shared table layout
    /** Width of every ctoapi table; labels start in column 2, values in column 22. */
    static final int W = 78;

    static void rule() { line("{txt}{hline " + W + "}"); }

    /** Title bar: command in bold, the subject, and text on the right (e.g. a version or time). */
    static void title(String cmd, String subject, String right) {
        line("");
        rule();
        String r = right == null ? "" : right;
        line("{txt} {bf:" + cmd + "}  {res}" + smclSafe(subject)
                + (r.isEmpty() ? "" : "{txt}{col " + (W - r.length()) + "}" + smclSafe(r)));
        rule();
    }

    /** One row: label at column 2, value (SMCL allowed) from column 22. */
    static void row(String label, String valueSmcl) {
        line("{txt} " + smclSafe(label) + "{col 22}" + valueSmcl);
    }

    /** Number with thousands separators. */
    static String num(long n) { return String.format(java.util.Locale.US, "%,d", n); }
}
