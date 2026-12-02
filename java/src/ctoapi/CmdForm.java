package ctoapi;

import com.stata.sfi.Characteristic;
import com.stata.sfi.Data;
import com.stata.sfi.ValueLabel;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** ctoapi form: a codebook of a SurveyCTO form definition (.xlsx), with parent/child links. */
final class CmdForm {

    private CmdForm() {}

    static FormDef load(Args a) throws ApiException {
        String file = a.need("file", "the form definition (.xlsx)");
        EnumSet<FormDef.Link> kinds = kinds(a.get("links", "skip repeat"));
        int levels;
        try { levels = Integer.parseInt(a.get("levels", "9")); } catch (NumberFormatException e) { throw new ApiException("levels() must be a whole number"); }
        if (levels < 0 || levels > 20) throw new ApiException("levels() must be between 0 and 20");
        return FormDef.read(file, a.get("language", ""), kinds, levels);
    }

    static EnumSet<FormDef.Link> kinds(String s) throws ApiException {
        EnumSet<FormDef.Link> k = EnumSet.noneOf(FormDef.Link.class);
        for (String w : s.toLowerCase().split("[\\s,]+")) {
            if (w.isEmpty()) continue;
            switch (w) {
                case "skip": case "relevance": k.add(FormDef.Link.SKIP); break;
                case "repeat": k.add(FormDef.Link.REPEAT); break;
                case "calc": case "calculate": case "calculation": k.add(FormDef.Link.CALC); break;
                case "filter": case "choice_filter": k.add(FormDef.Link.FILTER); break;
                case "all": k.addAll(EnumSet.allOf(FormDef.Link.class)); break;
                default: throw new ApiException("links() takes skip, repeat, calc, filter or all; not " + w);
            }
        }
        if (k.isEmpty()) throw new ApiException("links() needs at least one of skip, repeat, calc, filter");
        return k;
    }

    /** Load the codebook into the (cleared) dataset in memory. */
    static void codebook(Args a) throws ApiException {
        FormDef f = load(a);
        List<String[]> renamed = stataNames(f);
        Table t = f.codebook();
        StataData.Options o = new StataData.Options();
        o.numeric = new HashSet<>(Arrays.asList("row", "depth", "repeat_depth", "inherited_relevance", "n_options"));
        o.dates = false;
        long n = StataData.write(t, o);
        Map<String, String> lab = FormDef.labels();
        for (String c : t.columns) {
            int vi = Data.getVarIndex(c);
            if (vi < 1) continue;
            String l = lab.containsKey(c) ? lab.get(c) : FormDef.chainLabel(c);
            if (l != null) Data.setVarLabel(vi, l);
        }
        summary(f, a.flag("nosummary"));
        Out.local("_ctoapi_n_renamed", renamed.size());
        if (!a.flag("nosummary") && !renamed.isEmpty()) {
            Out.line("{txt} {bf:Stata names}  " + Out.n(renamed.size(), "field gets", "fields get")
                    + " a different name in Stata (Stata names: at most 32 characters; see variable stata_name)");
            int k = 0;
            for (String[] r : renamed) {
                if (++k > 12) { Out.line("{txt}   ... and " + (renamed.size() - 12) + " more: see variable stata_name"); break; }
                String to = "{res}" + Out.smclSafe(r[1]) + (r[2].isEmpty() ? "" : "{txt}  " + Out.smclSafe(r[2]));
                if (r[0].length() > 25) { Out.line("{txt}   " + Out.smclSafe(r[0])); Out.line("{txt}{col 6}-> " + to); }
                else Out.line("{txt}   " + Out.smclSafe(r[0]) + "{col 30}-> " + to);
            }
            Out.rule();
        }
        Out.local("_ctoapi_n", n);
        Out.local("_ctoapi_k", t.ncol());
    }

    static void summary(FormDef f, boolean quiet) {
        int q = 0, g = 0, rp = 0, notes = 0, calc = 0, meta = 0, para = 0, own = 0, inh = 0, eff = 0, maxDepth = 0, maxRep = 0;
        int skip = 0, rep = 0, both = 0, withParents = 0, withChildren = 0, sel = 0, cons = 0, req = 0;
        for (FormDef.Item it : f.items) {
            switch (it.itemType) {
                case "question": q++; break;
                case "group": g++; break;
                case "repeat": rp++; break;
                case "note": notes++; break;
                case "calculate": calc++; break;
                case "metadata": meta++; break;
                case "paradata": para++; break;
                default:
            }
            if (!it.relevance.isEmpty()) own++;
            if (it.inherited) inh++;
            if (!it.effRelevance.isEmpty()) eff++;
            maxDepth = Math.max(maxDepth, it.enclosing.size());
            maxRep = Math.max(maxRep, it.repeatDepth());
            String lt = FormDef.linkType(FormDef.union(it.parents));
            if (lt.startsWith("both")) both++;
            else if (lt.startsWith("skip")) skip++;
            else if (lt.startsWith("repeat")) rep++;
            if (!it.parents.isEmpty()) withParents++;
            if (!it.children.isEmpty()) withChildren++;
            if (!it.listName.isEmpty()) sel++;
            if (!it.constraint.isEmpty()) cons++;
            if (it.required.toLowerCase().startsWith("y") || it.required.equalsIgnoreCase("true")) req++;
        }
        Out.local("_ctoapi_n_items", f.items.size());
        Out.local("_ctoapi_n_questions", q);
        Out.local("_ctoapi_n_groups", g);
        Out.local("_ctoapi_n_repeats", rp);
        Out.local("_ctoapi_n_calculate", calc);
        Out.local("_ctoapi_n_relevant", own);
        Out.local("_ctoapi_n_inherited", inh);
        Out.local("_ctoapi_n_conditional", eff);
        Out.local("_ctoapi_n_skip", skip);
        Out.local("_ctoapi_n_repeatlink", rep);
        Out.local("_ctoapi_n_both", both);
        Out.local("_ctoapi_max_depth", maxDepth);
        Out.local("_ctoapi_max_repeat_depth", maxRep);
        Out.local("_ctoapi_n_warnings", f.warnings.size());
        Out.local("_ctoapi_form_id", f.formId);
        Out.local("_ctoapi_form_title", f.formTitle);
        Out.local("_ctoapi_form_version", f.version);
        Out.local("_ctoapi_languages", String.join(" ", f.languages));
        if (quiet) return;

        String subject = f.formTitle.isEmpty() ? f.formId : f.formTitle + (f.formId.isEmpty() ? "" : " (" + f.formId + ")");
        Out.title("ctoapi form", subject, f.version.isEmpty() ? "" : "version " + f.version);
        if (!f.languages.isEmpty()) Out.row("Languages", "{res}" + Out.smclSafe(String.join(", ", f.languages))
                + (f.language.isEmpty() ? "" : "{txt}   (labels in {res}" + Out.smclSafe(f.language) + "{txt})"));
        Out.row("Items", "{res}" + f.items.size());
        Out.rule();
        // two columns: the form's structure, and how items depend on each other
        String[][] left = {
            {"Questions", "" + q}, {"  select one / multiple", "" + sel}, {"  required", "" + req},
            {"  with an answer check", "" + cons}, {"Groups", "" + g}, {"Repeats", "" + rp},
            {"Calculations", "" + calc}, {"Notes", "" + notes}, {"Automatic fields (meta)", "" + (meta + para)}, {"", ""}};
        String[][] right = {
            {"Own skip rule (relevance)", "" + own}, {"Skip rule from a group", "" + inh},
            {"Asked only sometimes", "" + eff}, {"Deepest group nesting", "" + maxDepth}, {"Deepest repeat nesting", "" + maxRep},
            {"Depend on another field:", ""}, {"  by a skip rule only", "" + skip}, {"  by a repeat count only", "" + rep},
            {"  by both", "" + both}, {"Depend on / feed into", withParents + " / " + withChildren}};
        Out.line("{txt} {bf:What the form holds}{col 42}{bf:How fields depend on each other}");
        for (int i = 0; i < left.length; i++) {
            StringBuilder b = new StringBuilder("{txt}   ").append(Out.smclSafe(left[i][0]));
            if (!left[i][1].isEmpty()) b.append("{col 31}{res}{ralign 6:").append(left[i][1]).append("}");
            b.append("{txt}{col 44}").append(Out.smclSafe(right[i][0]));
            if (!right[i][1].isEmpty()) b.append("{col 71}{res}{ralign 7:").append(right[i][1]).append("}");
            Out.line(b.toString());
        }
        Out.rule();
        if (!f.warnings.isEmpty()) {
            Out.line("{txt} {bf:" + Out.n(f.warnings.size(), "note", "notes") + " on the form}");
            int k = 0;
            for (String w : f.warnings) {
                if (++k > 10) { Out.line("{txt}   ... and " + (f.warnings.size() - 10) + " more"); break; }
                Out.line("{txt}{p 3 5 2}" + Out.smclSafe(w) + "{p_end}");
            }
            Out.rule();
        }
    }


    /**
     * The name each field will get in Stata data, worked out by naming the columns the server
     * would send (repeat copies up to two digits per level, one column per option).
     * Returns {field, Stata name, note} for every field whose name changes.
     */
    static List<String[]> stataNames(FormDef f) {
        List<String> cols = new ArrayList<>();
        Map<FormDef.Item, String> firstCol = new HashMap<>();
        for (FormDef.Item it : f.items) {
            if (it.isContainer() || it.name.isEmpty()) continue;
            String idx = "_99".repeat(it.repeatDepth());
            List<String[]> opts = it.fieldType.startsWith("select_multiple") ? f.choices.get(it.listName) : null;
            if (opts != null && !opts.isEmpty()) {
                for (String[] o : opts) { String c = it.name + "_" + o[0] + idx; cols.add(c); firstCol.putIfAbsent(it, c); }
            } else {
                cols.add(it.name + idx);
                firstCol.put(it, it.name + idx);
            }
        }
        Map<String, Names.Col> byCol = new HashMap<>();
        for (Names.Col x : Names.plan(cols, f, null)) byCol.put(x.col, x);
        List<String[]> out = new ArrayList<>();
        for (FormDef.Item it : f.items) {
            Names.Col x = byCol.get(firstCol.get(it));
            if (x == null) continue;
            String shown;
            if (x.family != null) {
                String pat = "_#".repeat(it.repeatDepth());
                shown = x.fstem + (x.kind.equals("option") ? "_<code>" : "") + pat + x.mark;
            } else shown = x.name;
            f.stataNames.put(it, shown);
            String plainShown = x.family != null ? x.fstem : shown;
            if (plainShown.equals(it.name) && x.mark.isEmpty()) continue;
            String note = "";
            if (!it.stataName.isEmpty() && (x.family != null ? x.fstem : x.name).equals(it.stataName)) note = "(stata_name)";
            else if (x.family == null && it.repeatDepth() == 0 && shown.matches(".*_[0-9]+$"))
                note = "(looks like a repeat copy, but is not)";
            else if (!x.mark.isEmpty()) note = "(clash with another name)";
            else if (Names.len(it.name) > Names.MAX || x.family != null && Names.len(x.col) > Names.MAX) note = "(too long)";
            else if (!Names.cleanChars(it.name).equals(it.name)) note = "(characters Stata does not allow)";
            else if (Names.reserved(it.name)) note = "(a word Stata reserves)";
            out.add(new String[] {it.name, shown, note});
        }
        return out;
    }

    static List<String> warnings(FormDef f) { return f.warnings; }
    static Set<String> names(FormDef f) { return f.byName.keySet(); }

    // ------------------------------------------------------------------ applying a form to downloaded data

    /** Columns SurveyCTO adds to every export (wide JSON / CSV and v2 submissions). */
    static final Map<String, String> SYSTEM = new HashMap<>();
    static {
        String[][] s = {
            {"SubmissionDate", "Date and time the submission reached the server"},
            {"submissionDate", "Date and time the submission reached the server"},
            {"CompletionDate", "Date and time the form was completed on the device"},
            {"completionDate", "Date and time the form was completed on the device"},
            {"KEY", "Unique submission key"},
            {"instanceID", "Submission ID"},
            {"submissionId", "Submission ID"},
            {"instanceName", "Submission name"},
            {"formdef_version", "Version of the form used"},
            {"formDefinitionVersion", "Version of the form used"},
            {"review_status", "Review status"},
            {"reviewStatus", "Review status"},
            {"review_comments", "Review comments"},
            {"review_quality", "Review quality"},
            {"reviewQuality", "Review quality"},
            {"review_corrections", "Review corrections"},
            {"duration", "Interview duration (seconds)"},
            {"caseid", "Case ID"},
            {"PARENT_KEY", "Key of the parent row (repeat groups)"},
        };
        for (String[] x : s) SYSTEM.put(x[0], x[1]);
    }

    static final Pattern GPS = Pattern.compile("^(.+?)[-_](Latitude|Longitude|Altitude|Accuracy)((?:_[0-9]+)*)$", Pattern.CASE_INSENSITIVE);
    static final Pattern IDX = Pattern.compile("^(.+?)((?:_[0-9]+)+)$");

    static final class Match {
        FormDef.Item item;
        String index = "";    // repeat instance, e.g. "2" or "1,3"
        String option = "";   // select_multiple option code
        String part = "";     // geopoint part
        Match(FormDef.Item it) { item = it; }
    }

    /** Which form field a data column holds, if any. */
    static Match match(FormDef f, String col) {
        FormDef.Item it = f.byName.get(col);
        if (it != null && !it.isContainer()) return new Match(it);

        Matcher g = GPS.matcher(col);
        if (g.matches()) {
            Match m = match(f, g.group(1) + g.group(3));
            if (m != null && m.item.fieldType.equals("geopoint")) { m.part = g.group(2).toLowerCase(); return m; }
        }
        // select_multiple outside repeats: name_<option code>
        for (FormDef.Item x : f.items) {
            if (!x.fieldType.startsWith("select_multiple") || !col.startsWith(x.name + "_")) continue;
            String rest = col.substring(x.name.length() + 1);
            List<String[]> opts = f.choices.get(x.listName);
            if (opts == null) continue;
            for (String[] o : opts) {
                if (o[0].equals(rest) && x.repeatDepth() == 0) { Match m = new Match(x); m.option = rest; return m; }
                if (rest.startsWith(o[0] + "_") && IDX.matcher("x" + rest.substring(o[0].length())).matches()) {
                    String ix = rest.substring(o[0].length() + 1);
                    if (ix.split("_").length <= x.repeatDepth()) { Match m = new Match(x); m.option = o[0]; m.index = ix.replace('_', ','); return m; }
                }
            }
        }
        // repeat copies in wide data: name_1, name_1_2 (nested repeats)
        Matcher m = IDX.matcher(col);
        if (m.matches()) {
            String[] ix = m.group(2).substring(1).split("_");
            for (int k = 1; k <= ix.length; k++) {
                StringBuilder base = new StringBuilder(m.group(1));
                for (int j = 0; j < ix.length - k; j++) base.append('_').append(ix[j]);
                FormDef.Item x = f.byName.get(base.toString());
                if (x == null || x.isContainer()) continue;
                if (k <= Math.max(1, x.repeatDepth()) && x.repeatDepth() > 0) {
                    Match r = new Match(x);
                    r.index = String.join(",", Arrays.copyOfRange(ix, ix.length - k, ix.length));
                    return r;
                }
            }
        }
        return null;
    }

    /**
     * The label of a column SurveyCTO adds itself, or null when the column is not one of them.
     * In long format the submission's ID arrives under its group, as meta-instanceID.
     */
    static String system(String col) {
        String sys = SYSTEM.get(col);
        if (sys == null && col.startsWith("SET-OF-")) sys = "Link to the rows of repeat group " + col.substring(7);
        if (sys == null && (col.equals("meta-instanceID") || col.equals("meta-instanceName"))) sys = SYSTEM.get(col.substring(5));
        return sys;
    }

    /** ctoapi data ..., form(): labels, value labels and links on the dataset in memory. */
    static void apply(Args a) throws ApiException {
        FormDef f = load(a);
        boolean labels = !a.flag("nolabels"), values = !a.flag("novaluelabels");
        int nv = Data.getVarCount(), matched = 0, system = 0, vl = 0;
        List<String> unmatched = new ArrayList<>();
        Set<String> made = new LinkedHashSet<>();
        Map<String, Integer> byList = new HashMap<>();
        for (int v = 1; v <= nv; v++) {
            if (v % 50 == 0) Http.checkBreak();
            String name = Data.getVarName(v);
            String lab = Data.getVarLabel(v);
            String orig = Characteristic.getVariableChar(name, "ctoapi_column");   // the SurveyCTO column, for renamed variables
            if (orig == null || orig.isEmpty()) orig = lab != null && !lab.isEmpty() && !lab.contains(" ") ? lab : name;   // files from ctoapi 1.2.0
            Match m = match(f, orig);
            if (m == null && !orig.equals(name)) m = match(f, name);
            if (m == null) {
                String sys = system(orig);
                if (sys == null && name.startsWith("SET_OF_")) sys = "Link to the rows of repeat group " + name.substring(7);
                if (sys != null) {
                    system++;
                    if (labels) Data.setVarLabel(v, sys);
                    Characteristic.setVariableChar(name, "ctoapi_field", orig);
                    Characteristic.setVariableChar(name, "ctoapi_type", "surveycto column");
                } else if (!name.startsWith("_")) {
                    unmatched.add(name);
                }
                continue;
            }
            matched++;
            FormDef.Item it = m.item;
            String text = it.label.isEmpty() ? it.name : it.label;
            String opt = "";
            if (!m.option.isEmpty()) {
                for (String[] o : f.choices.get(it.listName)) if (o[0].equals(m.option)) opt = o[1];
                text = text + ": " + (opt.isEmpty() ? m.option : opt);
            }
            if (!m.part.isEmpty()) text = text + " (" + m.part + ")";
            if (!m.index.isEmpty()) text = text + " [" + m.index + "]";
            if (labels) Data.setVarLabel(v, text.length() > 80 ? text.substring(0, 77) + "..." : text);

            setChar(name, "ctoapi_field", it.name);
            setChar(name, "ctoapi_type", it.fieldType + (it.listName.isEmpty() ? "" : " " + it.listName));
            setChar(name, "ctoapi_label", text);
            setChar(name, "ctoapi_relevance", it.effRelevance);
            setChar(name, "ctoapi_link", FormDef.linkType(FormDef.union(it.parents)));
            setChar(name, "ctoapi_parents", FormDef.linkList(it.parents));
            setChar(name, "ctoapi_children", FormDef.linkList(it.children));
            setChar(name, "ctoapi_group", it.path());
            FormDef.Item rp = it.innerRepeat();
            setChar(name, "ctoapi_repeat", rp == null ? "" : rp.name);
            setChar(name, "ctoapi_index", m.index);
            setChar(name, "ctoapi_option", m.option);
            setChar(name, "ctoapi_constraint", it.constraint);

            if (!values || Data.isVarTypeString(v)) continue;
            if (!m.option.isEmpty()) {
                // select_multiple: one 0/1 column per option
                if (made.add("ctoapi_yesno")) {
                    ValueLabel.removeLabel("ctoapi_yesno");
                    ValueLabel.createLabel("ctoapi_yesno");
                    ValueLabel.setLabelValue("ctoapi_yesno", 0, "No");
                    ValueLabel.setLabelValue("ctoapi_yesno", 1, "Yes");
                    vl++;
                }
                ValueLabel.setVarValueLabel(v, "ctoapi_yesno");
            } else if (it.fieldType.startsWith("select_one") && m.part.isEmpty()) {
                String ln = labelName(it.listName);
                if (!byList.containsKey(ln)) {
                    List<String[]> opts = f.choices.get(it.listName);
                    boolean ok = opts != null && !opts.isEmpty();
                    if (ok) for (String[] o : opts) if (!o[0].matches("-?\\d{1,9}")) { ok = false; break; }
                    if (ok) {
                        ValueLabel.removeLabel(ln);
                        ValueLabel.createLabel(ln);
                        for (String[] o : opts) ValueLabel.setLabelValue(ln, Integer.parseInt(o[0]), o[1].isEmpty() ? o[0] : o[1]);
                        vl++;
                    }
                    byList.put(ln, ok ? 1 : 0);
                }
                if (byList.get(ln) == 1) ValueLabel.setVarValueLabel(v, ln);
            }
        }
        Characteristic.setDtaChar("ctoapi_form_id", f.formId);
        Characteristic.setDtaChar("ctoapi_form_version", f.version);
        Characteristic.setDtaChar("ctoapi_form_file", a.has("fileas") ? a.get("fileas")
                : ServerForm.inMemory(a.get("file")) != null ? "server" : Main.path(a.get("file")).toAbsolutePath().normalize().toString().replace('\\', '/'));

        int total = nv;
        if (!a.flag("quietly")) {
            Out.line("{txt}Form {res}" + Out.smclSafe(f.formId.isEmpty() ? a.get("file") : f.formId)
                    + (f.version.isEmpty() ? "" : "{txt} (version {res}" + Out.smclSafe(f.version) + "{txt})")
                    + "{txt}: " + Out.n(matched, "variable", "variables") + " matched to questions in the form, "
                    + system + " added by SurveyCTO itself"
                    + (unmatched.isEmpty() ? "" : ", " + unmatched.size() + " not in the form")
                    + (vl > 0 ? "; " + Out.n(vl, "set", "sets") + " of answer labels added (value labels)" : ""));
            if (!unmatched.isEmpty()) {
                List<String> show = unmatched.size() > 12 ? unmatched.subList(0, 12) : unmatched;
                Out.line("{txt}{p 2 4 2}not in the form: {res}" + Out.smclSafe(String.join(" ", show))
                        + (unmatched.size() > 12 ? "{txt} ..." : "") + "{p_end}");
            }
        }
        Out.local("_ctoapi_matched", matched);
        Out.local("_ctoapi_n_system", system);
        Out.local("_ctoapi_n_unmatched", unmatched.size());
        Out.local("_ctoapi_unmatched", String.join(" ", unmatched));
        Out.local("_ctoapi_n_valuelabels", vl);
        Out.local("_ctoapi_k", total);
        Out.local("_ctoapi_form_id", f.formId);
        Out.local("_ctoapi_form_version", f.version);
    }

    static void setChar(String var, String name, String value) {
        if (value != null && !value.isEmpty()) Characteristic.setVariableChar(var, name, value);
    }

    /** A valid Stata value-label name for a choice list. */
    static String labelName(String list) {
        String n = list.replaceAll("[^A-Za-z0-9_]", "_");
        if (n.isEmpty() || !Character.isLetter(n.charAt(0)) && n.charAt(0) != '_') n = "l_" + n;
        return n.length() > 32 ? n.substring(0, 32) : n;
    }
}
