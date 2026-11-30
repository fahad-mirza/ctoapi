package ctoapi;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Stata variable names for SurveyCTO columns.
 *
 * Stata names are at most 32 characters, start with a letter or underscore, and contain
 * letters, digits and underscores only; some words are reserved. SurveyCTO column names
 * can be longer and can contain dots and hyphens, so some columns must be renamed.
 *
 * Columns are first classified, then named in this order:
 *   1. names kept from an earlier sync of the same file (so new batches append correctly)
 *   2. names that are already valid: never changed
 *   3. stata_name from the form definition, when given
 *   4. families: all copies of one field (repeat copies name_1 name_2 ..., select_multiple
 *      options name_1 name_12 ..., GPS parts name-Latitude ...). The field part is shortened,
 *      never the ending, and every copy gets the same shortened field part, so reshape works.
 *   5. other columns that need fixing
 * A clash is resolved with _x2, _x3 ... at the very end of the name, which never looks like a
 * repeat number. A family owns its names: a plain column cannot become stem_<number>.
 */
final class Names {

    private Names() {}

    static final int MAX = 32;

    static final Set<String> RESERVED = new HashSet<>(java.util.Arrays.asList(
            "_all", "_b", "byte", "_coef", "_cons", "double", "float", "if", "in", "int", "long",
            "_n", "_N", "_pi", "_pred", "_rc", "_skip", "strL", "using", "with"));
    private static final Pattern STRN = Pattern.compile("^str[0-9]+$");
    /** Trailing _number groups (repeat copies, numeric option codes) when no form is given. */
    private static final Pattern TAIL = Pattern.compile("^(.+?)((?:_[0-9]+)+)$");
    private static final Pattern GPS = Pattern.compile("^(.+)-(Latitude|Longitude|Altitude|Accuracy)((?:_[0-9]+)*)$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern NUMTAIL = Pattern.compile("^(?:_[0-9]+)+$");

    /** One column: what it is and the name it gets. */
    static final class Col {
        String col;           // SurveyCTO column name
        String family;        // key shared by all copies of one field, or null
        String stem = "";     // field part (raw), for families
        String tail = "";     // ending kept whole (cleaned), for families: _10_2, _Latitude, _3_1
        String override = ""; // stata_name from the form
        String kind = "plain";// plain, repeat, option, gps, system
        String name;          // the Stata name
        String fstem = "";    // the shortened field part used (families)
        String mark = "";     // _x2 ... when a clash was resolved
    }

    static boolean reserved(String s) { return RESERVED.contains(s) || STRN.matcher(s).matches(); }

    static int len(String s) { return s.codePointCount(0, s.length()); }

    static String cut(String s, int n) {
        if (n <= 0) return "";
        if (len(s) <= n) return s;
        return s.substring(0, s.offsetByCodePoints(0, n));
    }

    /**
     * Characters Stata allows in names (checked in Stata 19.5, 28 Nov 2026): underscore, letters of any
     * script, combining marks (Hindi and Bengali vowel signs, Arabic short vowels, Thai marks, accents
     * typed as a separate mark) and digits of any script.
     */
    static boolean okChar(int cp) {
        if (cp == '_' || Character.isLetter(cp) || Character.isDigit(cp)) return true;
        int t = Character.getType(cp);
        return t == Character.NON_SPACING_MARK || t == Character.COMBINING_SPACING_MARK || t == Character.ENCLOSING_MARK;
    }

    /** Replace characters Stata does not allow with _; no length limit applied here. */
    static String cleanChars(String s) {
        StringBuilder b = new StringBuilder();
        s.codePoints().forEach(cp -> b.appendCodePoint(okChar(cp) ? cp : '_'));
        return b.toString();
    }

    /**
     * A valid name: one form of each letter (an accent typed as a separate mark is joined to its letter,
     * as a typed name would be), allowed characters only, and a letter or underscore first
     * (names starting with a digit or a mark, and empty or all-underscore names, get a v in front).
     */
    static String clean(String s) {
        String c = cleanChars(java.text.Normalizer.normalize(s == null ? "" : s.trim(), java.text.Normalizer.Form.NFC));
        if (c.isEmpty() || c.replace("_", "").isEmpty()) return "v" + c;
        int first = c.codePointAt(0);
        if (first != '_' && !Character.isLetter(first)) return "v" + c;
        return c;
    }

    /** Is s usable as a Stata name exactly as it is? */
    static boolean valid(String s) {
        return s != null && !s.isEmpty() && clean(s).equals(s) && len(s) <= MAX && !reserved(s);
    }

    // ------------------------------------------------------------------ classification

    static List<Col> classify(List<String> cols, FormDef f) {
        List<Col> out = new ArrayList<>();
        for (String c : cols) {
            Col x = new Col();
            x.col = c;
            out.add(x);
            if (f != null) {
                CmdForm.Match m = CmdForm.match(f, c);
                if (m == null) {
                    if (CmdForm.SYSTEM.containsKey(c) || c.startsWith("SET-OF-")) x.kind = "system";
                    continue;
                }
                FormDef.Item it = m.item;
                String idx = m.index.isEmpty() ? "" : "_" + m.index.replace(',', '_');
                if (!m.option.isEmpty()) {
                    x.kind = "option"; x.family = it.name + "#o"; x.stem = it.name;
                    x.tail = clean("x_" + m.option).substring(1) + idx;
                } else if (!m.part.isEmpty()) {
                    x.kind = "gps"; x.family = it.name + "#g"; x.stem = it.name;
                    x.tail = "_" + Character.toUpperCase(m.part.charAt(0)) + m.part.substring(1) + idx;
                } else if (!idx.isEmpty()) {
                    x.kind = "repeat"; x.family = it.name + "#r"; x.stem = it.name; x.tail = idx;
                }
                x.override = it.stataName == null ? "" : it.stataName;
                continue;
            }
            Matcher g = GPS.matcher(c);
            if (g.matches()) {
                x.kind = "gps"; x.family = g.group(1) + "#g"; x.stem = g.group(1);
                String p = g.group(2);
                x.tail = "_" + Character.toUpperCase(p.charAt(0)) + p.substring(1).toLowerCase() + g.group(3);
                continue;
            }
            Matcher t = TAIL.matcher(c);
            if (t.matches()) { x.family = t.group(1) + "#n"; x.stem = t.group(1); x.tail = t.group(2); }
        }
        if (f == null) {
            // without a form, a numbered ending is a family only when two or more columns share the field part
            Map<String, Integer> count = new LinkedHashMap<>();
            for (Col x : out) if (x.family != null && x.family.endsWith("#n")) count.merge(x.family, 1, Integer::sum);
            for (Col x : out) {
                if (x.family == null || !x.family.endsWith("#n")) continue;
                if (count.get(x.family) < 2) { x.family = null; x.stem = ""; x.tail = ""; }
                else x.kind = "repeat";
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ naming

    /**
     * Names for the columns, in order.
     * @param preset  column -> name from an earlier sync of the same file (may be null)
     */
    static List<Col> plan(List<String> cols, FormDef f, Map<String, String> preset) {
        List<Col> cs = classify(cols, f);
        Set<String> taken = new HashSet<>();
        List<String> stems = new ArrayList<>();     // family field parts (unmarked), whose numbered names they own
        Map<String, List<Col>> fams = new LinkedHashMap<>();
        for (Col x : cs) if (x.family != null) fams.computeIfAbsent(x.family, k -> new ArrayList<>()).add(x);

        // 1. names from an earlier sync
        if (preset != null) {
            taken.addAll(preset.values());
            for (Col x : cs) {
                String p = preset.get(x.col);
                if (p != null) x.name = p;
            }
            // a family seen before continues with the same field part (and clash mark)
            for (List<Col> fam : fams.values()) {
                String st = null, mk = "";
                for (Col x : fam) {
                    if (x.name == null) continue;
                    String ct = x.tail;
                    Matcher m = Pattern.compile("^(.*)" + Pattern.quote(ct) + "(_x[0-9]+)?$").matcher(x.name);
                    if (m.matches() && !m.group(1).isEmpty()) { st = m.group(1); mk = m.group(2) == null ? "" : m.group(2); break; }
                }
                if (st == null) continue;
                for (Col x : fam) {
                    x.fstem = st; x.mark = mk;
                    if (x.name != null) continue;
                    String n = st + x.tail + mk;
                    if (len(n) <= MAX && !taken.contains(n)) { x.name = n; taken.add(n); }
                }
                if (mk.isEmpty()) stems.add(st);
            }
        }

        // 2. names that are already valid
        for (List<Col> fam : fams.values()) {
            boolean natural = true;
            for (Col x : fam) {
                if (x.name != null) continue;
                if (!x.override.isEmpty() || !x.col.equals(clean(x.stem) + x.tail) || !valid(x.col) || taken.contains(x.col)) natural = false;
            }
            if (!natural) continue;
            for (Col x : fam) {
                if (x.name != null) continue;
                x.name = x.col; x.fstem = x.stem; taken.add(x.col);
            }
            if (!stems.contains(fam.get(0).stem)) stems.add(fam.get(0).stem);
        }
        for (Col x : cs) {
            if (x.name != null || x.family != null || !x.override.isEmpty()) continue;
            if (valid(x.col) && !taken.contains(x.col)) { x.name = x.col; taken.add(x.col); }
        }

        // 3. stata_name for fields outside families
        for (Col x : cs) {
            if (x.name != null || x.family != null || x.override.isEmpty()) continue;
            if (valid(x.override) && !taken.contains(x.override)) { x.name = x.override; taken.add(x.override); }
        }

        // 4. families that need a shorter or fixed field part
        for (List<Col> fam : fams.values()) {
            List<Col> todo = new ArrayList<>();
            for (Col x : fam) if (x.name == null) todo.add(x);
            if (todo.isEmpty()) continue;
            Col first = fam.get(0);
            String base = !first.override.isEmpty() && valid(first.override) ? first.override : clean(first.stem);
            int maxTail = 0;
            for (Col x : fam) maxTail = Math.max(maxTail, len(x.tail));
            if (MAX - maxTail < 1) { for (Col x : todo) x.family = null; continue; }   // left to step 5
            String st = cut(base, MAX - maxTail);
            if (reserved(st)) st = cut(st, MAX - maxTail - 1) + "_";
            String mk = "";
            if (!free(todo, st, "", taken)) {
                for (int k = 2; ; k++) {
                    mk = "_x" + k;
                    st = cut(base, MAX - maxTail - mk.length());
                    if (free(todo, st, mk, taken)) break;
                }
            }
            for (Col x : todo) { x.fstem = st; x.mark = mk; x.name = st + x.tail + mk; taken.add(x.name); }
            if (mk.isEmpty()) stems.add(st);
        }

        // 5. everything else that needs fixing
        for (Col x : cs) {
            if (x.name != null) continue;
            String base = !x.override.isEmpty() && valid(x.override) ? x.override : clean(x.col);
            String n = cut(base, MAX);
            if (reserved(n)) n = cut(n, MAX - 1) + "_";
            if (taken.contains(n) || owned(n, stems)) {
                for (int k = 2; ; k++) {
                    String mk = "_x" + k;
                    String c = cut(base, MAX - mk.length()) + mk;
                    if (!taken.contains(c)) { n = c; x.mark = mk; break; }
                }
            }
            x.name = n;
            taken.add(n);
        }
        return cs;
    }

    private static boolean free(List<Col> fam, String st, String mk, Set<String> taken) {
        if (st.isEmpty()) return false;
        for (Col x : fam) if (taken.contains(st + x.tail + mk)) return false;
        return true;
    }

    /** Is n one of a family's numbered names (stem_1, stem_2_3, ...)? */
    private static boolean owned(String n, List<String> stems) {
        for (String s : stems) {
            if (n.length() > s.length() && n.startsWith(s) && NUMTAIL.matcher(n.substring(s.length())).matches()) return true;
        }
        return false;
    }

    /** Just the names. */
    static List<String> names(List<String> cols, FormDef f, Map<String, String> preset) {
        List<String> out = new ArrayList<>();
        for (Col x : plan(cols, f, preset)) out.add(x.name);
        return out;
    }

    /** column TAB name lines (written by ctoapi sync from the saved file). */
    static Map<String, String> readMap(java.nio.file.Path p) throws ApiException {
        Map<String, String> m = new LinkedHashMap<>();
        try {
            for (String line : java.nio.file.Files.readAllLines(p, java.nio.charset.StandardCharsets.UTF_8)) {
                int t = line.indexOf('\t');
                if (t <= 0) continue;
                String c = line.substring(0, t), n = line.substring(t + 1).trim();
                if (!n.isEmpty()) m.put(c, n);
            }
        } catch (java.io.IOException e) {
            throw new ApiException(0, "could not read the name list " + p + ": " + e.getMessage(), 601);
        }
        return m;
    }
}
