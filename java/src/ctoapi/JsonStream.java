package ctoapi;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads JSON from a stream, one element at a time.
 *
 * For a reply that is one big array of submissions, each submission is parsed,
 * handed on, and dropped, so memory holds the table being built rather than
 * the whole reply text plus a parsed copy of it.
 * Values are the same types as Json.parse produces.
 */
final class JsonStream {

    interface Each { void accept(Object item) throws ApiException; }

    private final Reader in;
    private final char[] buf = new char[1 << 16];
    private int pos = 0, len = 0;
    private long offset = 0;
    private final StringBuilder sb = new StringBuilder(256);
    private int depth = 0;

    private JsonStream(Reader in) { this.in = in; }

    /**
     * Call each() for every element of a top-level array. A top-level object is
     * treated as a single element, unless it holds a "data" array (paged replies),
     * whose elements are used. Returns the number of elements.
     */
    static long eachElement(Reader r, Each each) throws ApiException {
        JsonStream s = new JsonStream(r);
        try {
            s.ws();
            int c = s.peek();
            if (c == 0xFEFF) { s.next(); s.ws(); c = s.peek(); }
            if (c < 0) return 0;
            long n = 0;
            if (c == '[') {
                s.next();
                s.ws();
                if (s.peek() == ']') { s.next(); return 0; }
                while (true) {
                    s.ws();
                    each.accept(s.value());
                    n++;
                    if ((n & 1023) == 0) Http.checkBreak();
                    s.ws();
                    int d = s.next();
                    if (d == ']') break;
                    if (d != ',') throw s.err("expected ',' or ']'");
                }
            } else {
                Object o = s.value();
                List<Object> data = Json.asArray(Json.get(o, "data"));
                if (data != null) { for (Object x : data) { each.accept(x); n++; } }
                else { each.accept(o); n = 1; }
            }
            return n;
        } catch (IOException e) {
            throw new ApiException(0, "could not read the server's reply: " + e.getMessage(), 692);
        } catch (IllegalArgumentException e) {
            throw new ApiException(0, Out.smclSafe(e.getMessage()), 692);
        } finally {
            try { r.close(); } catch (IOException ignore) { }
        }
    }

    // ------------------------------------------------------------ low level

    private int peek() throws IOException {
        if (pos >= len) {
            len = in.read(buf, 0, buf.length);
            pos = 0;
            if (len <= 0) { len = 0; return -1; }
            offset += len;
        }
        return buf[pos];
    }

    private int next() throws IOException {
        int c = peek();
        if (c >= 0) pos++;
        return c;
    }

    private void ws() throws IOException {
        while (true) {
            int c = peek();
            if (c == ' ' || c == '\t' || c == '\n' || c == '\r') pos++; else return;
        }
    }

    private IllegalArgumentException err(String msg) {
        return new IllegalArgumentException("invalid JSON from the server (" + msg + ") near character "
                + (offset - len + pos));
    }

    // ------------------------------------------------------------ grammar

    private Object value() throws IOException {
        int c = peek();
        switch (c) {
            case '{':
            case '[': {
                if (++depth > Json.MAX_DEPTH) throw err("nested more than " + Json.MAX_DEPTH + " levels deep");
                Object v = c == '{' ? object() : array();
                depth--;
                return v;
            }
            case '"': return string();
            case 't': lit("true"); return Boolean.TRUE;
            case 'f': lit("false"); return Boolean.FALSE;
            case 'n': lit("null"); return Json.NULL;
            case -1: throw err("unexpected end of reply");
            default:
                if (c == '-' || (c >= '0' && c <= '9')) return number();
                throw err("unexpected character '" + (char) c + "'");
        }
    }

    private void lit(String w) throws IOException {
        for (int i = 0; i < w.length(); i++) if (next() != w.charAt(i)) throw err("expected " + w);
    }

    private Map<String, Object> object() throws IOException {
        LinkedHashMap<String, Object> m = new LinkedHashMap<>();
        next();
        ws();
        if (peek() == '}') { next(); return m; }
        while (true) {
            ws();
            if (peek() != '"') throw err("expected a key");
            String k = string();
            ws();
            if (next() != ':') throw err("expected ':'");
            ws();
            m.put(k, value());
            ws();
            int c = next();
            if (c == '}') return m;
            if (c != ',') throw err("expected ',' or '}'");
        }
    }

    private List<Object> array() throws IOException {
        ArrayList<Object> a = new ArrayList<>();
        next();
        ws();
        if (peek() == ']') { next(); return a; }
        while (true) {
            ws();
            a.add(value());
            ws();
            int c = next();
            if (c == ']') return a;
            if (c != ',') throw err("expected ',' or ']'");
        }
    }

    private String string() throws IOException {
        next();
        sb.setLength(0);
        while (true) {
            // copy plain runs straight from the buffer
            if (pos >= len && peek() < 0) throw err("unterminated string");
            int start = pos;
            while (pos < len) {
                char c = buf[pos];
                if (c == '"' || c == '\\') break;
                pos++;
            }
            sb.append(buf, start, pos - start);
            if (pos >= len) continue;
            char c = buf[pos++];
            if (c == '"') return sb.toString();
            int e = next();
            switch (e) {
                case '"': sb.append('"'); break;
                case '\\': sb.append('\\'); break;
                case '/': sb.append('/'); break;
                case 'b': sb.append('\b'); break;
                case 'f': sb.append('\f'); break;
                case 'n': sb.append('\n'); break;
                case 'r': sb.append('\r'); break;
                case 't': sb.append('\t'); break;
                case 'u': {
                    int v = 0;
                    for (int i = 0; i < 4; i++) {
                        int h = Character.digit(next(), 16);
                        if (h < 0) throw err("bad unicode escape");
                        v = v * 16 + h;
                    }
                    sb.append((char) v);
                    break;
                }
                default: throw err("bad escape");
            }
        }
    }

    private Json.Num number() throws IOException {
        StringBuilder b = new StringBuilder(16);
        while (true) {
            int c = peek();
            if ((c >= '0' && c <= '9') || c == '-' || c == '+' || c == '.' || c == 'e' || c == 'E') { b.append((char) c); pos++; }
            else break;
        }
        return new Json.Num(b.toString());
    }
}
