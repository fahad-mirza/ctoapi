package ctoapi;

import java.util.ArrayList;
import java.util.List;

/** CSV reading and writing (RFC 4180: quoted fields may hold commas, quotes and line breaks). */
public final class Csv {

    private Csv() {}

    /** Asks whether the user pressed Break; set by Http (kept separate so the test server needs no Stata classes). */
    static java.util.function.BooleanSupplier breakRequested = () -> false;

    /** Parse CSV text into a header row and data rows. */
    public static Table parse(String text) {
        try {
            return parse(new java.io.StringReader(text));
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);   // cannot happen with a StringReader
        }
    }

    /**
     * Parse CSV from a stream, row by row (quoted fields may span lines).
     * Short repeated values are shared between rows to save memory.
     */
    public static Table parse(java.io.Reader reader) throws java.io.IOException {
        Table t = new Table();
        Table.Pool pool = new Table.Pool();
        Chars in = new Chars(reader);
        List<String> row = new ArrayList<>();
        StringBuilder f = new StringBuilder();
        boolean inQ = false, fieldStarted = false, header = true;
        long rowsRead = 0;
        if (in.peek() == '\uFEFF') in.read();
        int ci;
        while ((ci = in.read()) >= 0) {
            char c = (char) ci;
            if (inQ) {
                if (c == '"') {
                    if (in.peek() == '"') { f.append('"'); in.read(); }   // doubled quote = literal quote
                    else inQ = false;
                } else f.append(c);
                continue;
            }
            switch (c) {
                case '"': inQ = true; fieldStarted = true; break;
                case ',': row.add(pool.get(f.toString())); f.setLength(0); fieldStarted = true; break;
                case '\r': break;
                case '\n':
                    row.add(pool.get(f.toString())); f.setLength(0);
                    if (!(row.size() == 1 && row.get(0).isEmpty() && !fieldStarted)) {
                        header = addRow(t, row, header);
                        if ((++rowsRead & 4095) == 0 && breakRequested.getAsBoolean()) {
                            throw new java.io.InterruptedIOException("--Break--");
                        }
                    }
                    row = new ArrayList<>(); fieldStarted = false;
                    break;
                default: f.append(c); fieldStarted = true;
            }
        }
        if (fieldStarted || f.length() > 0 || !row.isEmpty()) {
            row.add(pool.get(f.toString()));
            addRow(t, row, header);
        }
        reader.close();
        return t;
    }

    /** Buffered character input with one character of look-ahead. */
    private static final class Chars {
        private final java.io.Reader in;
        private final char[] buf = new char[1 << 16];
        private int pos = 0, len = 0;
        Chars(java.io.Reader in) { this.in = in; }
        int peek() throws java.io.IOException {
            if (pos >= len) {
                len = in.read(buf, 0, buf.length);
                pos = 0;
                if (len <= 0) { len = 0; return -1; }
            }
            return buf[pos];
        }
        int read() throws java.io.IOException {
            int c = peek();
            if (c >= 0) pos++;
            return c;
        }
    }

    private static boolean addRow(Table t, List<String> row, boolean header) {
        if (header) {
            t.columns.addAll(row);
            return false;
        }
        while (row.size() > t.columns.size()) t.columns.add("v" + (t.columns.size() + 1));
        t.rows.add(row.toArray(new String[0]));
        return false;
    }

    public static void appendField(StringBuilder b, String v) {
        if (v == null) v = "";
        boolean q = v.indexOf(',') >= 0 || v.indexOf('"') >= 0 || v.indexOf('\n') >= 0 || v.indexOf('\r') >= 0
                || (!v.isEmpty() && (v.charAt(0) == ' ' || v.charAt(v.length() - 1) == ' '));
        if (!q) { b.append(v); return; }
        b.append('"').append(v.replace("\"", "\"\"")).append('"');
    }

    public static String line(List<String> fields) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < fields.size(); i++) {
            if (i > 0) b.append(',');
            appendField(b, fields.get(i));
        }
        return b.append("\r\n").toString();
    }
}
