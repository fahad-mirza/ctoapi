package ctoapi;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import javax.xml.parsers.SAXParser;
import javax.xml.parsers.SAXParserFactory;
import org.xml.sax.Attributes;
import org.xml.sax.helpers.DefaultHandler;

/**
 * Reads the sheets of an .xlsx workbook as rows of text, with no outside libraries.
 * An .xlsx file is a zip of XML parts: xl/workbook.xml names the sheets, its relationships
 * file says which part holds each sheet, and xl/sharedStrings.xml holds most of the text.
 * Based on the reader in suso_qnr (namespace-prefixed tags, inline strings, leading slashes).
 */
public final class Xlsx {

    private Xlsx() {}

    /** Every sheet, by name (in workbook order), as rows of cell text. Row 0 is the first sheet row. */
    public static Map<String, List<String[]>> read(Path file) throws ApiException {
        byte[] data;
        try {
            data = java.nio.file.Files.readAllBytes(file);
        } catch (java.nio.file.NoSuchFileException e) {
            throw new ApiException(0, "file not found: " + file, 601);
        } catch (IOException e) {
            throw new ApiException(0, "could not read " + file + ": " + e.getMessage(), 601);
        }
        return read(data, String.valueOf(file.getFileName()));
    }

    /** The same, from the bytes of a workbook held in memory (e.g. a form fetched from the server). */
    public static Map<String, List<String[]>> read(byte[] data, String name) throws ApiException {
        try {
            Map<String, byte[]> ent = new LinkedHashMap<>();       // lower-case path without leading slash -> content
            try (java.util.zip.ZipInputStream zin = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(data))) {
                ZipEntry ze;
                long total = 0;
                while ((ze = zin.getNextEntry()) != null) {
                    String n = ze.getName().replace('\\', '/');
                    while (n.startsWith("/")) n = n.substring(1);
                    n = n.toLowerCase();
                    // only the workbook's own XML parts are read (not pictures or other attachments), and
                    // only up to a limit: a small file that unpacks to gigabytes is refused, not unpacked
                    if (!(n.startsWith("xl/") && (n.endsWith(".xml") || n.endsWith(".rels")))) continue;
                    byte[] b = zin.readNBytes((int) Math.min(Integer.MAX_VALUE, MAX_UNPACKED - total + 1));
                    total += b.length;
                    if (total > MAX_UNPACKED) throw new ApiException(0, name + " is too large to be a form definition (over "
                            + (MAX_UNPACKED >> 20) + " MB when unpacked)", 610);
                    ent.put(n, b);
                }
            }
            if (ent.isEmpty()) throw new java.util.zip.ZipException("not a zip file");
            Map<String, String> parts = new LinkedHashMap<>();
            for (String k : ent.keySet()) parts.put(k, k);
            List<String> shared = new ArrayList<>();
            String ss = parts.get("xl/sharedstrings.xml");
            if (ss != null) try (InputStream in = new java.io.ByteArrayInputStream(ent.get(ss))) { shared = sharedStrings(in); }

            // sheet names -> relationship ids -> part names
            List<String[]> sheets = new ArrayList<>();          // {name, rId}
            String wb = parts.get("xl/workbook.xml");
            if (wb != null) try (InputStream in = new java.io.ByteArrayInputStream(ent.get(wb))) { sheets = workbookSheets(in); }
            Map<String, String> rels = new LinkedHashMap<>();
            String rp = parts.get("xl/_rels/workbook.xml.rels");
            if (rp != null) try (InputStream in = new java.io.ByteArrayInputStream(ent.get(rp))) { rels = relationships(in); }

            Map<String, List<String[]>> out = new LinkedHashMap<>();
            int k = 0;
            for (String[] s : sheets) {
                k++;
                String target = rels.get(s[1]);
                String part;
                if (target != null) {
                    String t = target.replace('\\', '/');
                    if (t.startsWith("/")) t = t.substring(1);
                    else if (!t.startsWith("xl/")) t = "xl/" + t;
                    part = parts.get(t.toLowerCase());
                } else {
                    part = parts.get("xl/worksheets/sheet" + k + ".xml");
                }
                if (part == null) continue;
                try (InputStream in = new java.io.ByteArrayInputStream(ent.get(part))) {
                    out.put(s[0], sheet(in, shared));
                }
            }
            if (out.isEmpty()) {   // no workbook.xml: take the worksheets in order
                for (Map.Entry<String, String> e : parts.entrySet()) {
                    if (e.getKey().startsWith("xl/worksheets/sheet") && e.getKey().endsWith(".xml")) {
                        try (InputStream in = new java.io.ByteArrayInputStream(ent.get(e.getValue()))) {
                            out.put("sheet" + (out.size() + 1), sheet(in, shared));
                        }
                    }
                }
            }
            return out;
        } catch (java.util.zip.ZipException e) {
            throw new ApiException(0, "could not read " + name + " as an .xlsx workbook"
                    + " (save the form as .xlsx; .xls and .csv are not read)", 610);
        } catch (IOException e) {
            throw new ApiException(0, "could not read " + name + ": " + e.getMessage(), 601);
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw new ApiException(0, "could not read the workbook " + name + ": " + e, 610);
        }
    }

    /** The most a workbook may unpack to (form definitions are a few MB at most). */
    static final long MAX_UNPACKED = 256L << 20;

    /** An XML reader that never fetches anything named inside the file (no DOCTYPE, no outside entities). */
    private static SAXParser parser() throws Exception {
        SAXParserFactory f = SAXParserFactory.newInstance();
        f.setNamespaceAware(true);
        f.setFeature(javax.xml.XMLConstants.FEATURE_SECURE_PROCESSING, true);
        f.setFeature("http://xml.org/sax/features/external-general-entities", false);
        f.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        return f.newSAXParser();
    }

    static List<String> sharedStrings(InputStream is) throws Exception {
        final List<String> out = new ArrayList<>();
        parser().parse(is, new DefaultHandler() {
            final StringBuilder si = new StringBuilder(), t = new StringBuilder();
            boolean inT = false, inRph = false;
            @Override public void startElement(String u, String l, String q, Attributes a) {
                if (l.equals("si")) si.setLength(0);
                else if (l.equals("rPh")) inRph = true;          // phonetic hints: not part of the text
                else if (l.equals("t") && !inRph) { inT = true; t.setLength(0); }
            }
            @Override public void characters(char[] ch, int s, int n) { if (inT) t.append(ch, s, n); }
            @Override public void endElement(String u, String l, String q) {
                if (l.equals("t") && inT) { si.append(t); inT = false; }
                else if (l.equals("rPh")) inRph = false;
                else if (l.equals("si")) out.add(si.toString());
            }
        });
        return out;
    }

    static List<String[]> workbookSheets(InputStream is) throws Exception {
        final List<String[]> out = new ArrayList<>();
        parser().parse(is, new DefaultHandler() {
            @Override public void startElement(String u, String l, String q, Attributes a) {
                if (!l.equals("sheet")) return;
                String id = null;
                for (int i = 0; i < a.getLength(); i++) if (a.getLocalName(i).equals("id")) id = a.getValue(i);
                out.add(new String[] {a.getValue("name") == null ? "" : a.getValue("name"), id});
            }
        });
        return out;
    }

    static Map<String, String> relationships(InputStream is) throws Exception {
        final Map<String, String> out = new LinkedHashMap<>();
        parser().parse(is, new DefaultHandler() {
            @Override public void startElement(String u, String l, String q, Attributes a) {
                if (l.equals("Relationship")) out.put(a.getValue("Id"), a.getValue("Target"));
            }
        });
        return out;
    }

    static List<String[]> sheet(InputStream is, final List<String> shared) throws Exception {
        final TreeMap<Integer, TreeMap<Integer, String>> rows = new TreeMap<>();
        parser().parse(is, new DefaultHandler() {
            String ref = "", type = "";
            int rowNo = -1, colNo = -1;
            final StringBuilder v = new StringBuilder(), inl = new StringBuilder();
            boolean inV = false, inIs = false, inIsT = false;
            @Override public void startElement(String u, String l, String q, Attributes a) {
                switch (l) {
                    case "row": {
                        String r = a.getValue("r");
                        rowNo = r != null ? Integer.parseInt(r) - 1 : rowNo + 1;
                        colNo = -1;
                        break;
                    }
                    case "c":
                        ref = a.getValue("r") == null ? "" : a.getValue("r");
                        type = a.getValue("t") == null ? "" : a.getValue("t");
                        v.setLength(0);
                        inl.setLength(0);
                        colNo++;
                        break;
                    case "v": inV = true; v.setLength(0); break;
                    case "is": inIs = true; inl.setLength(0); break;
                    case "t": if (inIs) inIsT = true; break;
                    default:
                }
            }
            @Override public void characters(char[] ch, int s, int n) {
                if (inV) v.append(ch, s, n);
                if (inIsT) inl.append(ch, s, n);
            }
            @Override public void endElement(String u, String l, String q) {
                switch (l) {
                    case "v": inV = false; break;
                    case "t": inIsT = false; break;
                    case "is": inIs = false; break;
                    case "c": {
                        String val;
                        String raw = v.toString().trim();
                        if (type.equals("inlineStr")) val = inl.toString();
                        else if (type.equals("s")) {
                            try {
                                int i = Integer.parseInt(raw);
                                val = i >= 0 && i < shared.size() ? shared.get(i) : raw;
                            } catch (NumberFormatException e) { val = raw; }
                        } else if (type.equals("b")) val = raw.equals("1") ? "TRUE" : "FALSE";
                        else if (type.equals("str") || type.equals("e")) val = v.toString();
                        else val = number(raw);
                        int[] pos = position(ref);
                        int r = pos != null ? pos[0] : rowNo, c = pos != null ? pos[1] : colNo;
                        if (pos != null) colNo = c;
                        if (r >= 0 && c >= 0 && !val.isEmpty()) rows.computeIfAbsent(r, x -> new TreeMap<>()).put(c, val);
                        break;
                    }
                    default:
                }
            }
        });
        int maxCol = 0;
        for (TreeMap<Integer, String> r : rows.values()) if (!r.isEmpty()) maxCol = Math.max(maxCol, r.lastKey());
        List<String[]> out = new ArrayList<>();
        int last = rows.isEmpty() ? -1 : rows.lastKey();
        for (int r = 0; r <= last; r++) {          // keep empty rows, so row numbers match the sheet
            String[] row = new String[maxCol + 1];
            Arrays.fill(row, "");
            TreeMap<Integer, String> cells = rows.get(r);
            if (cells != null) for (Map.Entry<Integer, String> e : cells.entrySet()) row[e.getKey()] = e.getValue();
            out.add(row);
        }
        return out;
    }

    /** Numbers stored by Excel: whole numbers without ".0", others as written. */
    static String number(String raw) {
        if (raw.isEmpty()) return raw;
        try {
            double d = Double.parseDouble(raw);
            if (d == Math.rint(d) && Math.abs(d) < 1e15) return Long.toString((long) d);
        } catch (NumberFormatException e) { /* keep as written */ }
        return raw;
    }

    /** "AB12" -> {11, 27} (0-based row, column). */
    static int[] position(String ref) {
        int i = 0;
        while (i < ref.length() && Character.isLetter(ref.charAt(i))) i++;
        if (i == 0 || i == ref.length()) return null;
        try {
            int row = Integer.parseInt(ref.substring(i)) - 1, col = 0;
            for (char ch : ref.substring(0, i).toUpperCase().toCharArray()) col = col * 26 + (ch - 'A' + 1);
            return new int[] {row, col - 1};
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
