package ctoapimock.lib;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A rectangular table of text values, built from CSV or from a list of JSON objects. */
public final class Table {

    public final List<String> columns = new ArrayList<>();
    public final List<String[]> rows = new ArrayList<>();

    public int ncol() { return columns.size(); }
    public int nrow() { return rows.size(); }

    public int indexOf(String col) { return columns.indexOf(col); }

    /**
     * Build a table from JSON objects. Nested objects are flattened with "_" between
     * levels (casesManagementOptions_displayMode); arrays are kept as compact JSON text.
     * Columns appear in the order first seen.
     */
    public static Table fromObjects(List<Object> items) {
        Builder b = new Builder();
        for (Object it : items) b.add(it);
        return b.build();
    }

    /** Builds a table one JSON object at a time (used while a reply is still streaming in). */
    public static final class Builder {
        private final LinkedHashMap<String, Integer> idx = new LinkedHashMap<>();
        private final List<String[]> rows = new ArrayList<>();
        private final Pool pool = new Pool();
        private final LinkedHashMap<String, String> scratch = new LinkedHashMap<>();

        public void add(Object it) {
            scratch.clear();
            Map<String, Object> o = Json.asObject(it);
            if (o != null) flatten("", o, scratch);
            else scratch.put("value", Json.scalarText(it));   // a list of plain values, e.g. form IDs
            for (String k : scratch.keySet()) idx.putIfAbsent(k, idx.size());
            String[] row = new String[idx.size()];
            for (Map.Entry<String, String> e : scratch.entrySet()) row[idx.get(e.getKey())] = pool.get(e.getValue());
            rows.add(row);
        }

        public Table build() {
            Table t = new Table();
            t.columns.addAll(idx.keySet());
            for (String[] r : rows) {
                for (int c = 0; c < r.length; c++) if (r[c] == null) r[c] = "";
                t.rows.add(r);
            }
            return t;
        }
    }

    /**
     * Shares identical short values ("", "1", "yes", a district name...) between rows.
     * Survey data repeats these constantly, so this cuts memory use a lot on big forms.
     */
    public static final class Pool {
        private final java.util.HashMap<String, String> m = new java.util.HashMap<>();
        public String get(String s) {
            if (s == null || s.length() > 32) return s;
            String p = m.get(s);
            if (p != null) return p;
            if (m.size() < 500_000) m.put(s, s);
            return s;
        }
    }

    public String get(int r, int c) {
        String[] row = rows.get(r);
        if (c >= row.length) return "";
        String v = row[c];
        return v == null ? "" : v;
    }

    private static void flatten(String prefix, Map<String, Object> o, Map<String, String> out) {
        for (Map.Entry<String, Object> e : o.entrySet()) {
            String k = prefix.isEmpty() ? e.getKey() : prefix + "_" + e.getKey();
            Object v = e.getValue();
            Map<String, Object> sub = Json.asObject(v);
            if (sub != null && !sub.isEmpty()) flatten(k, sub, out);
            else if (sub != null) out.put(k, "");
            else out.put(k, Json.scalarText(v));
        }
    }

    /** Keep only these columns, in this order (missing ones are added empty). */
    public Table select(List<String> keep) {
        Table t = new Table();
        t.columns.addAll(keep);
        int[] map = new int[keep.size()];
        for (int i = 0; i < keep.size(); i++) map[i] = columns.indexOf(keep.get(i));
        for (String[] r : rows) {
            String[] nr = new String[keep.size()];
            for (int i = 0; i < map.length; i++) nr[i] = (map[i] >= 0 && map[i] < r.length) ? r[map[i]] : "";
            t.rows.add(nr);
        }
        return t;
    }

    /** Rename columns that start with a prefix (e.g. strip "values_" from dataset records). */
    public void stripPrefix(String prefix) {
        for (int i = 0; i < columns.size(); i++) {
            String c = columns.get(i);
            if (c.startsWith(prefix) && c.length() > prefix.length()) {
                String bare = c.substring(prefix.length());
                if (!columns.contains(bare)) columns.set(i, bare);
            }
        }
    }

    public void renameColumn(String from, String to) {
        int i = columns.indexOf(from);
        if (i >= 0 && !columns.contains(to)) columns.set(i, to);
    }

    public String toCsv() {
        StringBuilder b = new StringBuilder();
        b.append(Csv.line(columns));
        for (String[] r : rows) {
            List<String> l = new ArrayList<>();
            for (int c = 0; c < columns.size(); c++) l.add(c < r.length ? r[c] : "");
            b.append(Csv.line(l));
        }
        return b.toString();
    }
}
