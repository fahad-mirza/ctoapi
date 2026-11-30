package ctoapi;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Minimal JSON parser and writer (no external libraries).
 *
 * Parsed values map to:
 *   object  -> LinkedHashMap&lt;String,Object&gt; (key order kept)
 *   array   -> ArrayList&lt;Object&gt;
 *   string  -> String
 *   number  -> Json.Num (keeps the original text, so long IDs keep every digit)
 *   boolean -> Boolean
 *   null    -> Json.NULL
 */
public final class Json {

    private Json() {}

    /** Marker for JSON null (distinct from "key absent"). */
    public static final Object NULL = new Object() {
        @Override public String toString() { return "null"; }
    };

    /** A JSON number kept as its source text. */
    public static final class Num {
        public final String text;
        public Num(String text) { this.text = text; }
        @Override public String toString() { return text; }
        public double doubleValue() { return Double.parseDouble(text); }
    }

    // ------------------------------------------------------------------ parse

    public static Object parse(String s) {
        if (s == null) throw new IllegalArgumentException("JSON text is null");
        Parser p = new Parser(s);
        p.ws();
        Object v = p.value();
        p.ws();
        if (p.i < p.s.length()) throw p.err("unexpected trailing characters");
        return v;
    }

    /** Deepest nesting read (SurveyCTO's replies are a few levels deep); deeper text is refused, not followed. */
    static final int MAX_DEPTH = 200;

    private static final class Parser {
        final String s;
        int i = 0;
        int depth = 0;
        Parser(String s) {
            // strip a UTF-8 byte-order mark if present
            this.s = (s.length() > 0 && s.charAt(0) == '\uFEFF') ? s.substring(1) : s;
        }

        IllegalArgumentException err(String msg) {
            int from = Math.max(0, i - 20), to = Math.min(s.length(), i + 20);
            return new IllegalArgumentException("Invalid JSON (" + msg + ") near position " + i
                    + ": ..." + s.substring(from, to).replace('\n', ' ') + "...");
        }

        void ws() {
            while (i < s.length()) {
                char c = s.charAt(i);
                if (c == ' ' || c == '\t' || c == '\n' || c == '\r') i++; else break;
            }
        }

        Object value() {
            if (i >= s.length()) throw err("unexpected end of text");
            char c = s.charAt(i);
            switch (c) {
                case '{':
                case '[': {
                    if (++depth > MAX_DEPTH) throw err("nested more than " + MAX_DEPTH + " levels deep");
                    Object v = c == '{' ? object() : array();
                    depth--;
                    return v;
                }
                case '"': return string();
                case 't': lit("true"); return Boolean.TRUE;
                case 'f': lit("false"); return Boolean.FALSE;
                case 'n': lit("null"); return NULL;
                default:
                    if (c == '-' || (c >= '0' && c <= '9')) return number();
                    throw err("unexpected character '" + c + "'");
            }
        }

        void lit(String w) {
            if (!s.startsWith(w, i)) throw err("expected " + w);
            i += w.length();
        }

        Map<String, Object> object() {
            LinkedHashMap<String, Object> m = new LinkedHashMap<>();
            i++; ws();
            if (i < s.length() && s.charAt(i) == '}') { i++; return m; }
            while (true) {
                ws();
                if (i >= s.length() || s.charAt(i) != '"') throw err("expected a key");
                String k = string();
                ws();
                if (i >= s.length() || s.charAt(i) != ':') throw err("expected ':'");
                i++; ws();
                m.put(k, value());
                ws();
                if (i >= s.length()) throw err("unterminated object");
                char c = s.charAt(i++);
                if (c == '}') return m;
                if (c != ',') throw err("expected ',' or '}'");
            }
        }

        List<Object> array() {
            ArrayList<Object> a = new ArrayList<>();
            i++; ws();
            if (i < s.length() && s.charAt(i) == ']') { i++; return a; }
            while (true) {
                ws();
                a.add(value());
                ws();
                if (i >= s.length()) throw err("unterminated array");
                char c = s.charAt(i++);
                if (c == ']') return a;
                if (c != ',') throw err("expected ',' or ']'");
            }
        }

        String string() {
            i++; // opening quote
            StringBuilder b = new StringBuilder();
            while (true) {
                if (i >= s.length()) throw err("unterminated string");
                char c = s.charAt(i++);
                if (c == '"') return b.toString();
                if (c == '\\') {
                    if (i >= s.length()) throw err("bad escape");
                    char e = s.charAt(i++);
                    switch (e) {
                        case '"': b.append('"'); break;
                        case '\\': b.append('\\'); break;
                        case '/': b.append('/'); break;
                        case 'b': b.append('\b'); break;
                        case 'f': b.append('\f'); break;
                        case 'n': b.append('\n'); break;
                        case 'r': b.append('\r'); break;
                        case 't': b.append('\t'); break;
                        case 'u':
                            if (i + 4 > s.length()) throw err("bad unicode escape");
                            b.append((char) Integer.parseInt(s.substring(i, i + 4), 16));
                            i += 4;
                            break;
                        default: throw err("bad escape \\" + e);
                    }
                } else {
                    b.append(c);
                }
            }
        }

        Num number() {
            int st = i;
            if (s.charAt(i) == '-') i++;
            while (i < s.length()) {
                char c = s.charAt(i);
                if ((c >= '0' && c <= '9') || c == '.' || c == 'e' || c == 'E' || c == '+' || c == '-') i++;
                else break;
            }
            return new Num(s.substring(st, i));
        }
    }

    // ------------------------------------------------------------------ write

    public static String write(Object v) {
        StringBuilder b = new StringBuilder();
        write(b, v);
        return b.toString();
    }

    @SuppressWarnings("unchecked")
    private static void write(StringBuilder b, Object v) {
        if (v == null || v == NULL) { b.append("null"); return; }
        if (v instanceof String) { quote(b, (String) v); return; }
        if (v instanceof Num) { b.append(((Num) v).text); return; }
        if (v instanceof Boolean) { b.append(v.toString()); return; }
        if (v instanceof Integer || v instanceof Long) { b.append(v.toString()); return; }
        if (v instanceof Number) {
            double d = ((Number) v).doubleValue();
            if (d == Math.rint(d) && Math.abs(d) < 1e15) b.append((long) d); else b.append(d);
            return;
        }
        if (v instanceof Map) {
            b.append('{');
            Iterator<Map.Entry<String, Object>> it = ((Map<String, Object>) v).entrySet().iterator();
            boolean first = true;
            while (it.hasNext()) {
                Map.Entry<String, Object> e = it.next();
                if (!first) b.append(',');
                first = false;
                quote(b, e.getKey());
                b.append(':');
                write(b, e.getValue());
            }
            b.append('}');
            return;
        }
        if (v instanceof List) {
            b.append('[');
            boolean first = true;
            for (Object o : (List<Object>) v) {
                if (!first) b.append(',');
                first = false;
                write(b, o);
            }
            b.append(']');
            return;
        }
        quote(b, v.toString());
    }

    public static void quote(StringBuilder b, String s) {
        b.append('"');
        for (int k = 0; k < s.length(); k++) {
            char c = s.charAt(k);
            switch (c) {
                case '"': b.append("\\\""); break;
                case '\\': b.append("\\\\"); break;
                case '\n': b.append("\\n"); break;
                case '\r': b.append("\\r"); break;
                case '\t': b.append("\\t"); break;
                case '\b': b.append("\\b"); break;
                case '\f': b.append("\\f"); break;
                default:
                    if (c < 0x20) b.append(String.format("\\u%04x", (int) c));
                    else b.append(c);
            }
        }
        b.append('"');
    }

    // ------------------------------------------------------------------ helpers

    /** Text form of a scalar JSON value as Stata should store it ("" for null). */
    public static String scalarText(Object v) {
        if (v == null || v == NULL) return "";
        if (v instanceof Boolean) return ((Boolean) v) ? "1" : "0";
        if (v instanceof Map || v instanceof List) return write(v);
        return v.toString();
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> asObject(Object v) {
        return (v instanceof Map) ? (Map<String, Object>) v : null;
    }

    @SuppressWarnings("unchecked")
    public static List<Object> asArray(Object v) {
        return (v instanceof List) ? (List<Object>) v : null;
    }

    /** Get a nested value by dotted path, or null. */
    public static Object get(Object root, String path) {
        Object cur = root;
        for (String part : path.split("\\.")) {
            Map<String, Object> m = asObject(cur);
            if (m == null) return null;
            cur = m.get(part);
        }
        return cur;
    }

    public static String getString(Object root, String path) {
        Object v = get(root, path);
        return (v == null || v == NULL) ? null : scalarText(v);
    }

    /** Convenience builder for request bodies. */
    public static LinkedHashMap<String, Object> obj(Object... kv) {
        LinkedHashMap<String, Object> m = new LinkedHashMap<>();
        for (int k = 0; k + 1 < kv.length; k += 2) {
            if (kv[k + 1] != null) m.put((String) kv[k], kv[k + 1]);
        }
        return m;
    }
}
