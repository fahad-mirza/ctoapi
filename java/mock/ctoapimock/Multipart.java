package ctoapimock;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/** Minimal multipart/form-data parser for the mock server. */
final class Multipart {

    final Map<String, byte[]> parts = new LinkedHashMap<>();
    final Map<String, String> types = new LinkedHashMap<>();

    byte[] file(String name) { return parts.get(name); }

    String text(String name) {
        byte[] b = parts.get(name);
        return b == null ? null : new String(b, StandardCharsets.UTF_8);
    }

    static Multipart parse(byte[] body, String contentType) {
        Multipart m = new Multipart();
        int bi = contentType.indexOf("boundary=");
        if (bi < 0) return m;
        String boundary = contentType.substring(bi + 9).replace("\"", "").trim();
        byte[] delim = ("--" + boundary).getBytes(StandardCharsets.ISO_8859_1);
        int pos = indexOf(body, delim, 0);
        while (pos >= 0) {
            int start = pos + delim.length;
            if (start + 2 <= body.length && body[start] == '-' && body[start + 1] == '-') break;
            start += 2; // CRLF
            int headEnd = indexOf(body, "\r\n\r\n".getBytes(StandardCharsets.ISO_8859_1), start);
            if (headEnd < 0) break;
            String head = new String(body, start, headEnd - start, StandardCharsets.UTF_8);
            int next = indexOf(body, delim, headEnd + 4);
            if (next < 0) break;
            int dataEnd = next - 2; // strip CRLF before delimiter
            byte[] data = new byte[Math.max(0, dataEnd - (headEnd + 4))];
            System.arraycopy(body, headEnd + 4, data, 0, data.length);
            String name = null, type = "text/plain";
            for (String line : head.split("\r\n")) {
                String l = line.toLowerCase();
                if (l.startsWith("content-disposition")) {
                    int n = line.indexOf("name=\"");
                    if (n >= 0) name = line.substring(n + 6, line.indexOf('"', n + 6));
                } else if (l.startsWith("content-type:")) {
                    type = line.substring(13).trim();
                }
            }
            if (name != null) { m.parts.put(name, data); m.types.put(name, type); }
            pos = next;
        }
        return m;
    }

    static int indexOf(byte[] a, byte[] b, int from) {
        outer:
        for (int i = Math.max(0, from); i <= a.length - b.length; i++) {
            for (int j = 0; j < b.length; j++) if (a[i + j] != b[j]) continue outer;
            return i;
        }
        return -1;
    }
}
