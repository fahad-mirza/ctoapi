package ctoapi;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Text audits (paradata) and comments, stacked into one long dataset: one row per question visit
 * or per comment, with the submission's KEY.
 *
 * Text audit files (one per submission) have the columns "Field name", "Total duration (seconds)"
 * and "First appeared (seconds into survey)"; checked on a real server, 28 Nov 2026. Comments files
 * have "fieldname" and "comment". Other columns (forms with more detailed text audits) are kept.
 * Files come from a list written by the ado-file (KEY, path, enumerator) or from a folder, where
 * the KEY is read from the file name (TA_<uuid>.csv, Comments-<uuid>.csv).
 */
final class Fieldwork {

    private Fieldwork() {}

    static final Pattern UUID = Pattern.compile("([0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12})");

    /** One file to read: the submission's KEY, the path and the enumerator (may be empty). */
    static final class Src {
        final String key, enumerator; final Path path;
        Src(String key, Path path, String enumerator) { this.key = key; this.path = path; this.enumerator = enumerator; }
    }

    /** The files: from list=file (tab-separated KEY, path[, enumerator]) or from dir= with a name pattern. */
    static List<Src> sources(Args a, String filePattern) throws ApiException {
        List<Src> out = new ArrayList<>();
        if (a.has("list")) {
            Path lf = Main.path(a.get("list"));
            try {
                for (String line : Files.readAllLines(lf, StandardCharsets.UTF_8)) {
                    if (line.trim().isEmpty()) continue;
                    String[] p = line.split("\t", -1);
                    if (p.length < 2 || p[1].trim().isEmpty()) continue;
                    out.add(new Src(p[0].trim(), Main.path(p[1].trim()), p.length > 2 ? p[2] : ""));
                }
            } catch (IOException e) {
                throw new ApiException(0, "could not read the list of files " + lf, 601);
            }
            return out;
        }
        Path dir = Main.path(a.need("dir", "a folder"));
        if (!Files.isDirectory(dir)) throw new ApiException(0, "folder " + dir + " not found", 601);
        List<Path> files = new ArrayList<>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir)) {
            for (Path p : ds) if (Files.isRegularFile(p) && p.getFileName().toString().matches(filePattern)) files.add(p);
        } catch (IOException e) {
            throw new ApiException(0, "could not read folder " + dir, 601);
        }
        files.sort(null);
        for (Path p : files) {
            Matcher m = UUID.matcher(p.getFileName().toString());
            out.add(new Src(m.find() ? "uuid:" + m.group(1).toLowerCase(Locale.ROOT) : "", p, ""));
        }
        return out;
    }

    /** A column name as a Stata name: "Total duration (seconds)" -> "total_duration_seconds". */
    static String stataName(String s) {
        String w = s.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", "");
        if (w.isEmpty()) w = "column";
        if (Character.isDigit(w.charAt(0))) w = "v" + w;
        return w.length() > 32 ? w.substring(0, 32) : w;
    }

    static String squash(String s) { return s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", ""); }

    static Table read(Path p) throws IOException {
        try (Reader r = Files.newBufferedReader(p, StandardCharsets.UTF_8)) {
            return Csv.parse(r);
        }
    }

    private static final Pattern INDEX = Pattern.compile("\\[(\\d+)\\]");

    /** "members[2]/plots[1]/plot_size" -> {"plot_size", "2,1"}; "consent" -> {"consent", ""}. */
    static String[] field(String path) {
        String p = path == null ? "" : path.trim();
        if (p.indexOf('[') < 0) return new String[] {p.substring(p.lastIndexOf('/') + 1), ""};   // most rows: no repeat
        String last = p.substring(p.lastIndexOf('/') + 1);
        StringBuilder idx = new StringBuilder();
        Matcher m = INDEX.matcher(p);
        while (m.find()) { if (idx.length() > 0) idx.append(','); idx.append(m.group(1)); }
        return new String[] {INDEX.matcher(last).replaceAll(""), idx.toString()};
    }

    // =================================================================== text audits

    static void paradata(Args a) throws ApiException {
        List<Src> src = sources(a, "(?i).*\\.csv");
        Map<String, String> types = formTypes(a);
        boolean enums = false;
        for (Src s : src) if (!s.enumerator.isEmpty()) { enums = true; break; }
        // fixed columns, then any extra columns in the order first seen
        List<String> extra = new ArrayList<>();
        Map<String, String> extraName = new LinkedHashMap<>();
        List<Map<String, String>> rows = new ArrayList<>();
        int files = 0, unreadable = 0;
        for (Src s : src) {
            Table t;
            try { t = read(s.path); } catch (IOException e) { unreadable++; continue; }
            int cField = -1, cDur = -1, cFirst = -1;
            for (int c = 0; c < t.ncol(); c++) {
                String q = squash(t.columns.get(c));
                if (cField < 0 && (q.equals("fieldname") || q.equals("field"))) cField = c;
                else if (cDur < 0 && q.startsWith("totalduration")) cDur = c;
                else if (cFirst < 0 && q.startsWith("firstappeared")) cFirst = c;
                else {
                    String n = stataName(t.columns.get(c));
                    if (!extraName.containsKey(t.columns.get(c))) { extraName.put(t.columns.get(c), n); extra.add(t.columns.get(c)); }
                }
            }
            // a text audit has a field name and a duration (a comments file, say, does not)
            if (cField < 0 || (cDur < 0 && cFirst < 0)) { unreadable++; extraName.keySet().removeIf(k -> !usedBefore(rows, extraName.get(k))); continue; }
            files++;
            for (int r = 0; r < t.nrow(); r++) {
                Map<String, String> m = new LinkedHashMap<>();
                String fp = t.get(r, cField);
                String[] f = field(fp);
                m.put("KEY", s.key);
                if (enums) m.put("enumerator", s.enumerator);
                m.put("order", Integer.toString(r + 1));
                m.put("field", f[0]);
                m.put("fieldpath", fp);
                m.put("repeat", f[1]);
                if (types != null) m.put("field_type", types.getOrDefault(f[0], ""));
                m.put("seconds", cDur < 0 ? "" : t.get(r, cDur));
                m.put("first_appeared", cFirst < 0 ? "" : t.get(r, cFirst));
                for (int c = 0; c < t.ncol(); c++) {
                    if (c == cField || c == cDur || c == cFirst) continue;
                    m.put(extraName.get(t.columns.get(c)), t.get(r, c));
                }
                rows.add(m);
            }
        }
        List<String> cols = new ArrayList<>(List.of("KEY"));
        if (enums) cols.add("enumerator");
        cols.addAll(List.of("order", "field", "fieldpath", "repeat"));
        if (types != null) cols.add("field_type");
        cols.addAll(List.of("seconds", "first_appeared"));
        Set<String> used = new LinkedHashSet<>(cols);
        extra.removeIf(e -> !extraName.containsKey(e));
        for (String e : extra) {
            String n = extraName.get(e);
            while (used.contains(n)) n = Rezone.newName(n, "_2");
            extraName.put(e, n);
            used.add(n);
            cols.add(n);
        }
        Set<String> numeric = new LinkedHashSet<>(List.of("order", "seconds", "first_appeared"));
        for (String e : extra) numeric.add(extraName.get(e));
        Map<String, String> labels = new LinkedHashMap<>();
        labels.put("KEY", "Submission (SurveyCTO's KEY)");
        labels.put("enumerator", "Enumerator");
        labels.put("order", "Order on screen within the interview");
        labels.put("field", "Question (field name)");
        labels.put("fieldpath", "Question with its group and repeat path, as in the text audit");
        labels.put("repeat", "Repeat instance(s), e.g. 2 or 2,1");
        labels.put("field_type", "Question type, from the form");
        labels.put("seconds", "Seconds on screen (total duration)");
        labels.put("first_appeared", "First appeared (seconds into the interview)");
        for (String e : extra) labels.put(extraName.get(e), e.length() > 80 ? e.substring(0, 80) : e);
        write(cols, rows, numeric, labels);
        Out.local("_ctoapi_files", files);
        Out.local("_ctoapi_unreadable", unreadable);
        Out.local("_ctoapi_n", rows.size());
    }

    private static boolean usedBefore(List<Map<String, String>> rows, String name) {
        for (Map<String, String> m : rows) if (m.containsKey(name)) return true;
        return false;
    }

    /** Field name -> type from xlsform=, so notes and calculations can be left out of "rushed". */
    static Map<String, String> formTypes(Args a) throws ApiException {
        if (!a.has("xlsform")) return null;
        FormDef f = FormDef.read(a.get("xlsform"), "", CmdForm.kinds("skip repeat"), 1);
        Map<String, String> m = new LinkedHashMap<>();
        for (FormDef.Item it : f.items) m.put(it.name, it.itemType);
        return m;
    }

    // =================================================================== comments

    static void comments(Args a) throws ApiException {
        List<Src> src = sources(a, "(?i).*\\.csv");
        boolean enums = false;
        for (Src s : src) if (!s.enumerator.isEmpty()) { enums = true; break; }
        List<Map<String, String>> rows = new ArrayList<>();
        int files = 0, unreadable = 0;
        for (Src s : src) {
            Table t;
            try { t = read(s.path); } catch (IOException e) { unreadable++; continue; }
            int cField = -1, cText = -1;
            for (int c = 0; c < t.ncol(); c++) {
                String q = squash(t.columns.get(c));
                if (cField < 0 && (q.equals("fieldname") || q.equals("field"))) cField = c;
                else if (cText < 0 && q.startsWith("comment")) cText = c;
            }
            if (cField < 0 || cText < 0) { unreadable++; continue; }
            files++;
            for (int r = 0; r < t.nrow(); r++) {
                Map<String, String> m = new LinkedHashMap<>();
                String fp = t.get(r, cField);
                String[] f = field(fp);
                m.put("KEY", s.key);
                if (enums) m.put("enumerator", s.enumerator);
                m.put("field", f[0]);
                m.put("fieldpath", fp);
                m.put("repeat", f[1]);
                m.put("comment", t.get(r, cText));
                rows.add(m);
            }
        }
        List<String> cols = new ArrayList<>(List.of("KEY"));
        if (enums) cols.add("enumerator");
        cols.addAll(List.of("field", "fieldpath", "repeat", "comment"));
        Map<String, String> labels = new LinkedHashMap<>();
        labels.put("KEY", "Submission (SurveyCTO's KEY)");
        labels.put("enumerator", "Enumerator");
        labels.put("field", "Question (field name)");
        labels.put("fieldpath", "Question with its group and repeat path");
        labels.put("repeat", "Repeat instance(s), e.g. 2 or 2,1");
        labels.put("comment", "Comment");
        write(cols, rows, new LinkedHashSet<>(), labels);
        Out.local("_ctoapi_files", files);
        Out.local("_ctoapi_unreadable", unreadable);
        Out.local("_ctoapi_n", rows.size());
    }

    // =================================================================== into Stata

    static void write(List<String> cols, List<Map<String, String>> rows, Set<String> numeric, Map<String, String> labels) throws ApiException {
        Table t = new Table();
        t.columns.addAll(cols);
        for (Map<String, String> m : rows) {
            String[] r = new String[cols.size()];
            for (int c = 0; c < cols.size(); c++) {
                String v = m.get(cols.get(c));
                r[c] = v == null ? "" : v;
            }
            t.rows.add(r);
        }
        StataData.Options opt = new StataData.Options();
        opt.numeric = numeric;
        opt.dates = false;
        StataData.write(t, opt);
        for (Map.Entry<String, String> e : labels.entrySet()) {
            int vi = com.stata.sfi.Data.getVarIndex(e.getKey());
            if (vi > 0) com.stata.sfi.Data.setVarLabel(vi, e.getValue());
        }
    }
}
