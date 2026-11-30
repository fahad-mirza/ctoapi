package ctoapi;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A SurveyCTO form definition (XLSForm .xlsx) and the links between its fields.
 *
 * Links, from an item to the fields it depends on (its parents):
 *   SKIP   - fields named in the item's relevance, or in the relevance of any group or
 *            repeat the item sits inside (so a question in a conditional group inherits it)
 *   REPEAT - fields named in the repeat_count of any repeat the item sits inside
 *            (the question that sets how many times the repeat runs)
 *   CALC   - fields named in a calculate field's calculation
 *   FILTER - fields named in the item's choice_filter (answer options that depend on them)
 * Children are the reverse. Chains follow parents of parents (g1..), like suso_qnr.
 */
public final class FormDef {

    public enum Link { SKIP, REPEAT, CALC, FILTER }

    static final Pattern REF = Pattern.compile("\\$\\{\\s*([A-Za-z_][A-Za-z0-9_.\\-]*)\\s*\\}");

    public static final class Item {
        int row;                    // row in the survey sheet (1 = header)
        String rawType = "", fieldType = "", listName = "", itemType = "";
        String name = "", label = "", hint = "", relevance = "", constraint = "", constraintMsg = "";
        String required = "", readOnly = "", appearance = "", defaultValue = "", calculation = "";
        String repeatCount = "", choiceFilter = "", stataName = "";
        List<Item> enclosing = new ArrayList<>();   // groups and repeats, outermost first
        String effRelevance = "";
        boolean inherited;          // conditional only through an enclosing group or repeat
        Map<String, EnumSet<Link>> parents = new LinkedHashMap<>();
        Map<String, EnumSet<Link>> children = new LinkedHashMap<>();
        List<String> parentChain = new ArrayList<>();   // level 0 = direct parents, then g1, g2, ...
        List<String> childChain = new ArrayList<>();

        boolean isContainer() { return itemType.equals("group") || itemType.equals("repeat"); }

        Item innerRepeat() {
            for (int i = enclosing.size() - 1; i >= 0; i--) if (enclosing.get(i).itemType.equals("repeat")) return enclosing.get(i);
            return null;
        }

        int repeatDepth() {
            int d = 0;
            for (Item g : enclosing) if (g.itemType.equals("repeat")) d++;
            return d;
        }

        String path() {
            StringBuilder b = new StringBuilder();
            for (Item g : enclosing) { if (b.length() > 0) b.append('/'); b.append(g.name); }
            return b.toString();
        }
    }

    public final List<Item> items = new ArrayList<>();
    public final Map<String, Item> byName = new LinkedHashMap<>();
    public final Map<String, List<String[]>> choices = new LinkedHashMap<>();   // list -> {value, label}
    public String formId = "", formTitle = "", version = "", language = "";
    public final List<String> languages = new ArrayList<>();
    public final List<String> warnings = new ArrayList<>();
    /** Name each field gets in Stata data (filled by CmdForm.stataNames before the codebook). */
    public final Map<Item, String> stataNames = new java.util.HashMap<>();
    public final EnumSet<Link> kinds;
    public final int levels;

    private FormDef(EnumSet<Link> kinds, int levels) {
        this.kinds = kinds;
        this.levels = levels;
    }

    // ------------------------------------------------------------------ reading the workbook

    /**
     * A form definition named as the ado-files pass it: a file path, or the marker that ctoapi form /
     * xlsform(server) use for a form fetched from the server and held in memory (nothing on disk).
     */
    public static FormDef read(String spec, String language, EnumSet<Link> kinds, int levels) throws ApiException {
        byte[] mem = ServerForm.inMemory(spec);
        if (mem != null) return read(Xlsx.read(mem, spec), spec, language, kinds, levels);
        return read(Main.path(spec), language, kinds, levels);
    }

    public static FormDef read(Path file, String language, EnumSet<Link> kinds, int levels) throws ApiException {
        return read(Xlsx.read(file), String.valueOf(file.getFileName()), language, kinds, levels);
    }

    static FormDef read(Map<String, List<String[]>> book, String name, String language, EnumSet<Link> kinds, int levels) throws ApiException {
        List<String[]> survey = sheet(book, "survey");
        if (survey == null) throw new ApiException(0, name + " has no sheet named survey: is it a SurveyCTO form definition?", 610);
        FormDef f = new FormDef(kinds, levels);
        f.readSettings(sheet(book, "settings"));
        f.readChoices(sheet(book, "choices"), language);
        f.readSurvey(survey, language);
        f.link();
        return f;
    }

    static List<String[]> sheet(Map<String, List<String[]>> book, String name) {
        for (Map.Entry<String, List<String[]>> e : book.entrySet()) if (e.getKey().trim().equalsIgnoreCase(name)) return e.getValue();
        return null;
    }

    /** Header name -> column index; names lower-cased, spaces and repeated underscores tidied. */
    static Map<String, Integer> header(String[] h) {
        Map<String, Integer> m = new LinkedHashMap<>();
        for (int i = 0; i < h.length; i++) {
            String k = h[i].trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
            if (!k.isEmpty()) m.putIfAbsent(k, i);
        }
        return m;
    }

    static String cell(String[] row, Integer c) {
        return c == null || c >= row.length ? "" : row[c].trim();
    }

    /** The column for a possibly-translated field: label, label:English, label::English (ODK). */
    Integer col(Map<String, Integer> h, String base, String lang) {
        if (lang != null && !lang.isEmpty()) {
            String l = lang.toLowerCase(Locale.ROOT);
            for (String k : h.keySet()) {
                if (k.equals(base + ":" + l) || k.equals(base + "::" + l) || k.equals(base + ": " + l)) return h.get(k);
            }
        }
        if (h.containsKey(base)) return h.get(base);
        for (String k : h.keySet()) if (k.startsWith(base + ":")) return h.get(k);   // first translation
        return null;
    }

    Integer any(Map<String, Integer> h, String... names) {
        for (String n : names) if (h.containsKey(n)) return h.get(n);
        return null;
    }

    /** Language names as written in the headers (label:English -> English). */
    void addLanguages(String[] hdr) {
        for (String raw : hdr) {
            String k = raw.trim();
            if (!k.toLowerCase(Locale.ROOT).startsWith("label:")) continue;
            String l = k.substring(k.lastIndexOf(':') + 1).trim();
            boolean have = false;
            for (String x : languages) if (x.equalsIgnoreCase(l)) have = true;
            if (!l.isEmpty() && !have) languages.add(l);
        }
    }

    void readSettings(List<String[]> s) {
        if (s == null || s.size() < 2) return;
        Map<String, Integer> h = header(s.get(0));
        String[] r = s.get(1);
        formId = cell(r, any(h, "form_id", "form id"));
        formTitle = cell(r, any(h, "form_title", "form title"));
        version = cell(r, h.get("version"));
        String dl = cell(r, any(h, "default_language", "default language"));
        if (!dl.isEmpty() && language.isEmpty()) language = dl;
    }

    void readChoices(List<String[]> c, String lang) {
        if (c == null || c.isEmpty()) return;
        Map<String, Integer> h = header(c.get(0));
        addLanguages(c.get(0));
        if (lang != null && !lang.isEmpty()) language = lang;
        Integer ln = any(h, "list_name", "list name"), val = any(h, "value", "name"), lab = col(h, "label", language);
        for (int i = 1; i < c.size(); i++) {
            String[] r = c.get(i);
            String list = cell(r, ln);
            if (list.isEmpty()) continue;
            choices.computeIfAbsent(list, k -> new ArrayList<>()).add(new String[] {cell(r, val), cell(r, lab)});
        }
    }

    void readSurvey(List<String[]> s, String lang) throws ApiException {
        Map<String, Integer> h = header(s.get(0));
        if (lang != null && !lang.isEmpty()) language = lang;
        Integer cType = h.get("type"), cName = h.get("name");
        if (cType == null || cName == null) throw new ApiException(0, "the survey sheet needs type and name columns", 610);
        Integer cLabel = col(h, "label", language), cHint = col(h, "hint", language);
        Integer cRel = any(h, "relevance", "relevant"), cCons = h.get("constraint");
        Integer cConsMsg = col(h, "constraint message", language);
        if (cConsMsg == null) cConsMsg = col(h, "constraint_message", language);
        Integer cReq = h.get("required"), cRO = any(h, "read only", "read_only"), cApp = h.get("appearance");
        Integer cDef = h.get("default"), cCalc = h.get("calculation"), cRC = any(h, "repeat_count", "repeat count");
        Integer cCF = any(h, "choice_filter", "choice filter");
        Integer cSN = any(h, "stata_name", "stata name", "stataname");
        addLanguages(s.get(0));

        List<Item> stack = new ArrayList<>();
        for (int i = 1; i < s.size(); i++) {
            String[] r = s.get(i);
            String type = cell(r, cType).toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
            if (type.isEmpty()) continue;
            String t = type.replace("begin_", "begin ").replace("end_", "end ");
            if (t.startsWith("end group") || t.startsWith("end repeat")) {
                String kind = t.startsWith("end group") ? "group" : "repeat";
                int k = stack.size() - 1;
                while (k >= 0 && !stack.get(k).itemType.equals(kind)) k--;
                if (k < 0) { warnings.add("row " + (i + 1) + ": end " + kind + " without a matching begin " + kind); continue; }
                while (stack.size() > k) stack.remove(stack.size() - 1);
                continue;
            }
            Item it = new Item();
            it.row = i + 1;
            it.rawType = cell(r, cType);
            it.name = cell(r, cName);
            it.label = clean(cell(r, cLabel));
            it.hint = clean(cell(r, cHint));
            it.relevance = cell(r, cRel);
            it.constraint = cell(r, cCons);
            it.constraintMsg = clean(cell(r, cConsMsg));
            it.required = cell(r, cReq);
            it.readOnly = cell(r, cRO);
            it.appearance = cell(r, cApp);
            it.defaultValue = cell(r, cDef);
            it.calculation = cell(r, cCalc);
            it.repeatCount = cell(r, cRC);
            it.choiceFilter = cell(r, cCF);
            it.stataName = cell(r, cSN);
            if (!it.stataName.isEmpty() && !Names.valid(it.stataName)) {
                warnings.add("row " + it.row + " (" + it.name + "): stata_name " + it.stataName + " is not a valid Stata name; ignored");
                it.stataName = "";
            }
            it.enclosing = new ArrayList<>(stack);

            if (t.startsWith("begin group")) { it.fieldType = "begin group"; it.itemType = "group"; }
            else if (t.startsWith("begin repeat")) { it.fieldType = "begin repeat"; it.itemType = "repeat"; }
            else {
                String[] w = t.split(" ");
                it.fieldType = w[0];
                if ((w[0].startsWith("select_one") || w[0].startsWith("select_multiple")) && w.length > 1) it.listName = cell(r, cType).trim().split("\\s+")[1];
                if (w[0].equals("text") && w.length > 1 && w[1].equals("audit")) it.fieldType = "text audit";
                if (w[0].equals("audio") && w.length > 1 && w[1].equals("audit")) it.fieldType = "audio audit";
                if (w[0].equals("speed") && w.length > 1) it.fieldType = type;
                it.itemType = itemType(it.fieldType);
            }
            items.add(it);
            if (!it.name.isEmpty()) {
                if (byName.containsKey(it.name)) warnings.add("row " + it.row + ": the name " + it.name + " is used twice");
                else byName.put(it.name, it);
            }
            if (it.isContainer()) stack.add(it);
        }
        if (!stack.isEmpty()) warnings.add("the form ends inside " + stack.get(stack.size() - 1).itemType + " " + stack.get(stack.size() - 1).name);
    }

    static String itemType(String ft) {
        switch (ft) {
            case "note": return "note";
            case "calculate": case "calculate_here": return "calculate";
            case "start": case "end": case "today": case "deviceid": case "subscriberid": case "simserial":
            case "simserialnumber": case "phonenumber": case "username": case "caseid": case "duration":
                return "metadata";
            case "text audit": case "audio audit": case "comments": case "sensor_statistic": case "sensor_stream":
                return "paradata";
            default:
                if (ft.startsWith("sensor_") || ft.startsWith("speed")) return "paradata";
                return "question";
        }
    }

    /** Labels may hold HTML (<b>, <span ...>) and field references; keep the text readable. */
    static String clean(String s) {
        if (s.isEmpty()) return s;
        return s.replaceAll("(?s)<[^>]+>", "").replace("&nbsp;", " ").replace("&amp;", "&")
                .replace("&lt;", "<").replace("&gt;", ">").replaceAll("[ \\t]+", " ").trim();
    }

    // ------------------------------------------------------------------ links

    static Set<String> refs(String expr) {
        Set<String> out = new LinkedHashSet<>();
        if (expr == null || expr.isEmpty()) return out;
        Matcher m = REF.matcher(expr);
        while (m.find()) out.add(m.group(1));
        return out;
    }

    void link() {
        for (Item it : items) {
            // effective relevance: enclosing groups and repeats first, then the item's own
            List<String> parts = new ArrayList<>();
            for (Item g : it.enclosing) if (!g.relevance.isEmpty()) parts.add(g.relevance);
            boolean outer = !parts.isEmpty();
            if (!it.relevance.isEmpty()) parts.add(it.relevance);
            if (parts.size() == 1) it.effRelevance = parts.get(0);
            else if (!parts.isEmpty()) {
                StringBuilder b = new StringBuilder();
                for (String p : parts) { if (b.length() > 0) b.append(" and "); b.append('(').append(p).append(')'); }
                it.effRelevance = b.toString();
            }
            it.inherited = outer && it.relevance.isEmpty();

            for (String p : refs(it.effRelevance)) add(it, p, Link.SKIP);
            for (Item g : it.enclosing) if (g.itemType.equals("repeat")) for (String p : refs(g.repeatCount)) add(it, p, Link.REPEAT);
            if (it.itemType.equals("repeat")) for (String p : refs(it.repeatCount)) add(it, p, Link.REPEAT);
            if (kinds.contains(Link.CALC)) for (String p : refs(it.calculation)) add(it, p, Link.CALC);
            if (kinds.contains(Link.FILTER)) for (String p : refs(it.choiceFilter)) add(it, p, Link.FILTER);
        }
        // children: the reverse of direct parents
        for (Item it : items) {
            if (it.name.isEmpty()) continue;
            for (Map.Entry<String, EnumSet<Link>> e : it.parents.entrySet()) {
                Item p = byName.get(e.getKey());
                if (p == null) continue;
                p.children.computeIfAbsent(it.name, k -> EnumSet.noneOf(Link.class)).addAll(e.getValue());
            }
        }
        for (Item it : items) {
            it.parentChain = chain(it.parents.keySet(), true, it.name);
            it.childChain = chain(it.children.keySet(), false, it.name);
        }
    }

    private void add(Item it, String parent, Link k) {
        if (!kinds.contains(k)) return;
        if (parent.equals(it.name)) return;
        if (!byName.containsKey(parent)) {
            String w = "row " + it.row + " (" + (it.name.isEmpty() ? it.rawType : it.name) + ") refers to ${" + parent + "}, which is not in the form";
            if (!warnings.contains(w)) warnings.add(w);
            return;
        }
        it.parents.computeIfAbsent(parent, x -> EnumSet.noneOf(Link.class)).add(k);
    }

    /** Level 0 = the direct set, then parents (or children) of those, and so on, each level new names only. */
    private List<String> chain(Set<String> direct, boolean up, String self) {
        List<String> out = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        if (!self.isEmpty()) seen.add(self);
        Set<String> level = new TreeSet<>(direct);
        for (int l = 0; l <= levels && !level.isEmpty(); l++) {
            out.add(String.join("#", level));
            seen.addAll(level);
            Set<String> next = new TreeSet<>();
            for (String n : level) {
                Item x = byName.get(n);
                if (x == null) continue;
                next.addAll(up ? x.parents.keySet() : x.children.keySet());
            }
            next.removeAll(seen);
            level = next;
        }
        return out;
    }

    /** skip, repeat, both (skip and repeat), then +calc / +filter. */
    static String linkType(Set<Link> s) {
        if (s.isEmpty()) return "";
        StringBuilder b = new StringBuilder();
        boolean sk = s.contains(Link.SKIP), rp = s.contains(Link.REPEAT);
        if (sk && rp) b.append("both");
        else if (sk) b.append("skip");
        else if (rp) b.append("repeat");
        if (s.contains(Link.CALC)) b.append(b.length() > 0 ? "+" : "").append("calc");
        if (s.contains(Link.FILTER)) b.append(b.length() > 0 ? "+" : "").append("filter");
        return b.toString();
    }

    static String linkList(Map<String, EnumSet<Link>> m) {
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, EnumSet<Link>> e : m.entrySet()) out.add(e.getKey() + ":" + linkType(e.getValue()));
        Collections.sort(out);
        return String.join("#", out);
    }

    static EnumSet<Link> union(Map<String, EnumSet<Link>> m) {
        EnumSet<Link> s = EnumSet.noneOf(Link.class);
        for (EnumSet<Link> v : m.values()) s.addAll(v);
        return s;
    }

    // ------------------------------------------------------------------ the codebook table

    static final String[][] COLUMNS = {
        {"row", "Row in the survey sheet"},
        {"item_type", "Item type: question, group, repeat, note, calculate, metadata, paradata"},
        {"field_type", "SurveyCTO field type"},
        {"list_name", "Choice list (select_one / select_multiple)"},
        {"variable", "Field name"},
        {"stata_name", "Name in Stata data (_# = repeat number, _<code> = option code)"},
        {"var_label", "Label (question text)"},
        {"hint", "Hint"},
        {"group_path", "Enclosing groups and repeats, outermost first (/-separated)"},
        {"parent_group", "Innermost enclosing group or repeat"},
        {"depth", "Nesting depth (0 = not inside any group)"},
        {"repeat_depth", "Number of enclosing repeats"},
        {"repeat_name", "Innermost enclosing repeat"},
        {"relevance", "Own relevance (skip logic)"},
        {"effective_relevance", "Own relevance joined with that of every enclosing group and repeat"},
        {"inherited_relevance", "1 = conditional only through an enclosing group or repeat"},
        {"constraint", "Constraint"},
        {"constraint_msg", "Constraint message"},
        {"required", "Required"},
        {"read_only", "Read only"},
        {"appearance", "Appearance"},
        {"default", "Default value"},
        {"calculation", "Calculation"},
        {"repeat_count", "Repeat count (begin repeat rows)"},
        {"choice_filter", "Choice filter"},
        {"n_options", "Number of answer options"},
        {"options_values", "Answer option codes (|-separated)"},
        {"options_text", "Answer option labels (|-separated)"},
        {"link_type", "How this item depends on its parents: skip, repeat, both (+calc, +filter)"},
        {"parent_links", "Direct parents with link type (#-separated, name:type)"},
    };

    public Table codebook() {
        Table t = new Table();
        for (String[] c : COLUMNS) t.columns.add(c[0]);
        t.columns.add("parentvar");
        for (int g = 1; g <= levels; g++) t.columns.add("g" + g + "parentvar");
        t.columns.add("childvar");
        for (int g = 1; g <= levels; g++) t.columns.add("g" + g + "childvar");
        t.columns.add("child_links");
        t.columns.add("child_link_type");

        for (Item it : items) {
            String[] r = new String[t.ncol()];
            int k = 0;
            List<String[]> opts = it.listName.isEmpty() ? null : choices.get(it.listName);
            if (!it.listName.isEmpty() && opts == null && !it.fieldType.contains("from_file"))
                warnOnce("row " + it.row + " (" + it.name + "): choice list " + it.listName + " is not on the choices sheet");
            Item ir = it.innerRepeat();
            r[k++] = Integer.toString(it.row);
            r[k++] = it.itemType;
            r[k++] = it.fieldType;
            r[k++] = it.listName;
            r[k++] = it.name;
            r[k++] = stataNames.getOrDefault(it, "");
            r[k++] = it.label;
            r[k++] = it.hint;
            r[k++] = it.path();
            r[k++] = it.enclosing.isEmpty() ? "" : it.enclosing.get(it.enclosing.size() - 1).name;
            r[k++] = Integer.toString(it.enclosing.size());
            r[k++] = Integer.toString(it.repeatDepth());
            r[k++] = ir == null ? "" : ir.name;
            r[k++] = it.relevance;
            r[k++] = it.effRelevance;
            r[k++] = it.inherited ? "1" : "0";
            r[k++] = it.constraint;
            r[k++] = it.constraintMsg;
            r[k++] = it.required;
            r[k++] = it.readOnly;
            r[k++] = it.appearance;
            r[k++] = it.defaultValue;
            r[k++] = it.calculation;
            r[k++] = it.repeatCount;
            r[k++] = it.choiceFilter;
            r[k++] = opts == null ? "0" : Integer.toString(opts.size());
            r[k++] = opts == null ? "" : join(opts, 0);
            r[k++] = opts == null ? "" : join(opts, 1);
            r[k++] = linkType(union(it.parents));
            r[k++] = linkList(it.parents);
            for (int g = 0; g <= levels; g++) r[k++] = g < it.parentChain.size() ? it.parentChain.get(g) : "";
            for (int g = 0; g <= levels; g++) r[k++] = g < it.childChain.size() ? it.childChain.get(g) : "";
            r[k++] = linkList(it.children);
            r[k++] = linkType(union(it.children));
            t.rows.add(r);
        }
        return t;
    }

    void warnOnce(String w) { if (!warnings.contains(w)) warnings.add(w); }

    static String join(List<String[]> opts, int i) {
        StringBuilder b = new StringBuilder();
        for (String[] o : opts) { if (b.length() > 0) b.append('|'); b.append(o[i]); }
        return b.toString();
    }

    /** Labels for the chain columns. */
    static String chainLabel(String col) {
        if (col.equals("parentvar")) return "Direct parents (fields this item depends on, #-separated)";
        if (col.equals("childvar")) return "Direct children (fields that depend on this item, #-separated)";
        if (col.equals("child_links")) return "Direct children with link type (#-separated, name:type)";
        if (col.equals("child_link_type")) return "How this item's children depend on it: skip, repeat, both (+calc, +filter)";
        Matcher m = Pattern.compile("^g(\\d+)(parent|child)var$").matcher(col);
        if (m.matches()) return "Generation " + m.group(1) + " " + m.group(2) + "s (" + m.group(2) + "s of the previous level)";
        return null;
    }

    static Map<String, String> labels() {
        Map<String, String> m = new HashMap<>();
        for (String[] c : COLUMNS) m.put(c[0], c[1]);
        return m;
    }
}
