package ctoapi;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Two documents ctoapi writes itself from a form definition (nothing here comes from the server's website):
 *
 *   review  - a Word file of the questionnaire for people to read and mark up: one table row per question,
 *             shaded by the kind of question, with bands for groups and repeat groups and a colour legend.
 *   dofile  - a Stata do-file that labels data whose variables carry SurveyCTO's column names (a csv exported
 *             from the server's website, for example): variable labels and value labels.
 *
 * The Word file is written directly (a .docx is a zip of XML files), with no library, and with one fixed date
 * inside, so the same form always gives the same bytes.
 */
final class FormDocs {

    private FormDocs() {}

    // ------------------------------------------------------------------ kinds of question, and their colours

    /** Family key -> {name shown in the legend, fill colour}. The order is the order of the legend. */
    static final Map<String, String[]> FAMILY = new LinkedHashMap<>();
    static {
        FAMILY.put("text",      new String[] {"Text", "FFFFFF"});
        FAMILY.put("number",    new String[] {"Number", "FFF2CC"});
        FAMILY.put("one",       new String[] {"Choose one", "DDEBF7"});
        FAMILY.put("several",   new String[] {"Choose several", "E2EFDA"});
        FAMILY.put("date",      new String[] {"Date or time", "FCE4D6"});
        FAMILY.put("place",     new String[] {"Location", "EADCF4"});
        FAMILY.put("media",     new String[] {"Picture, sound or file", "F8CBAD"});
        FAMILY.put("note",      new String[] {"Note (nothing to answer)", "F2F2F2"});
        FAMILY.put("calc",      new String[] {"Calculation", "D9D9D9"});
        FAMILY.put("auto",      new String[] {"Filled in automatically", "D0CECE"});
        FAMILY.put("other",     new String[] {"Other", "FFFFFF"});
        FAMILY.put("group",     new String[] {"Group", "BDD7EE"});
        FAMILY.put("repeat",    new String[] {"Repeat group (asked several times)", "C6E0B4"});
    }

    static String family(FormDef.Item it) {
        if (it.itemType.equals("group")) return "group";
        if (it.itemType.equals("repeat")) return "repeat";
        if (it.itemType.equals("note")) return "note";
        if (it.itemType.equals("calculate")) return "calc";
        if (it.itemType.equals("metadata") || it.itemType.equals("paradata")) return "auto";
        String t = it.fieldType;
        if (t.startsWith("select_one")) return "one";
        if (t.startsWith("select_multiple")) return "several";
        switch (t) {
            case "text": case "barcode": case "phonenumber": return "text";
            case "integer": case "decimal": case "range": return "number";
            case "date": case "datetime": case "time": return "date";
            case "geopoint": case "geotrace": case "geoshape": return "place";
            case "image": case "audio": case "video": case "file": return "media";
            default: return "other";
        }
    }

    static boolean hidden(FormDef.Item it, boolean all) {
        String fam = family(it);
        return !all && (fam.equals("calc") || fam.equals("auto"));
    }

    /** The language asked for must be one of the form's (capital letters do not matter); returns the form's spelling. */
    static String language(FormDef f, String want) throws ApiException {
        if (want == null || want.trim().isEmpty()) return "";
        for (String l : f.languages) if (l.equalsIgnoreCase(want.trim())) return l;
        if (f.languages.isEmpty()) throw new ApiException(0, "this form has no named languages, so language() cannot be used"
                + " (its labels are in a column called label, not label:English and the like)", 198);
        throw new ApiException(0, "this form has no language " + Out.smclSafe(want) + "; its languages: "
                + Out.smclSafe(String.join(", ", f.languages)), 198);
    }

    static FormDef load(Args a) throws ApiException {
        String file = a.need("file", "the form definition (.xlsx)");
        // read once to learn the form's languages, then again in the language asked for
        FormDef f = FormDef.read(file, "", CmdForm.kinds("skip repeat"), 1);
        String lang = language(f, a.get("language", ""));
        if (!lang.isEmpty()) f = FormDef.read(file, lang, CmdForm.kinds("skip repeat"), 1);
        return f;
    }

    static String stem(FormDef f, Args a) {
        String id = f.formId;
        if (id.isEmpty()) {
            String file = a.get("file", "form").replace('\\', '/');
            id = file.substring(file.lastIndexOf('/') + 1).replaceAll("(?i)\\.xlsx?$", "");
        }
        id = CmdAttach.safe(id.replaceAll("[^\\p{L}\\p{N}._-]", "_"));
        return id.isEmpty() ? "form" : id;
    }

    // ------------------------------------------------------------------ review document (.docx)

    static void review(Args a) throws ApiException {
        FormDef f = load(a);
        boolean all = a.flag("all");
        Path dir = Main.path(a.get("saving", ".")).toAbsolutePath().normalize();
        Path out = dir.resolve(stem(f, a) + "_review.docx");
        if (Files.exists(out) && !a.flag("replace"))
            throw new ApiException(0, "file " + ServerForm.slash(out) + " already exists; add replace to overwrite it", 602);
        int[] counts = new int[3];   // rows of questions, groups, repeat groups
        byte[] docx = docx(f, all, counts);
        try {
            Files.createDirectories(dir);
            Files.write(out, docx);
        } catch (IOException e) {
            throw new ApiException(0, "could not save the review document to " + ServerForm.slash(out) + ": " + e.getMessage(), 603);
        }
        Out.local("_ctoapi_file", ServerForm.slash(out));
        Out.local("_ctoapi_dir", ServerForm.slash(dir));
        Out.local("_ctoapi_n_rows", counts[0]);
        Out.local("_ctoapi_n_groups", counts[1]);
        Out.local("_ctoapi_n_repeats", counts[2]);
        Out.local("_ctoapi_language", f.language);
        Out.local("_ctoapi_form_id", f.formId);
        Out.local("_ctoapi_form_version", f.version);
        if (!Out.quiet) {
            Out.line("{txt}Review document of {res}" + Out.smclSafe(f.formId.isEmpty() ? stem(f, a) : f.formId) + "{txt} saved"
                    + (f.language.isEmpty() ? "" : ", in " + Out.smclSafe(f.language)) + ": {browse \"" + ServerForm.slash(out) + "\"}");
            Out.line("{txt}(a Word file: " + Out.n(counts[0], "row", "rows") + ", shaded by the kind of question, "
                    + Out.n(counts[1], "group", "groups") + " and " + Out.n(counts[2], "repeat group", "repeat groups")
                    + (all ? "; calculations and automatic fields are shown too)" : "; add all to show calculations and automatic fields too)"));
        }
    }

    static final String[] HEAD = {"Name", "Kind", "Question", "Answer choices", "Asked only when", "Answer must be"};
    static final int[] WIDTH = {2000, 1500, 4400, 2600, 2300, 2300};   // twentieths of a point; 15100 in all (landscape)

    static byte[] docx(FormDef f, boolean all, int[] counts) throws ApiException {
        StringBuilder b = new StringBuilder(1 << 16);
        b.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
         .append("<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body>");
        String title = f.formTitle.isEmpty() ? (f.formId.isEmpty() ? "Questionnaire" : f.formId) : f.formTitle;
        para(b, title, 32, true, false, 0, 120);
        StringBuilder sub = new StringBuilder();
        if (!f.formId.isEmpty()) sub.append("Form ID ").append(f.formId);
        if (!f.version.isEmpty()) sub.append(sub.length() > 0 ? ", " : "").append("version ").append(f.version);
        if (!f.language.isEmpty()) sub.append(sub.length() > 0 ? ", " : "").append("language ").append(f.language);
        sub.append(sub.length() > 0 ? ". " : "").append("Written by ctoapi from the form definition, for review.");
        para(b, sub.toString(), 18, false, false, 0, 120);

        // ---- which kinds appear, for the legend
        List<String> used = new ArrayList<>();
        for (String k : FAMILY.keySet()) {
            for (FormDef.Item it : f.items) if (!hidden(it, all) && family(it).equals(k)) { used.add(k); break; }
        }
        if (!used.isEmpty()) {
            para(b, "Colours used in this document", 18, true, false, 0, 60);
            b.append("<w:tbl>").append(tblPr(false)).append("<w:tr>");
            for (String k : used) cell(b, FAMILY.get(k)[0], FAMILY.get(k)[1], 15100 / used.size(), 1, 16, false, false, 0);
            b.append("</w:tr></w:tbl>");
            para(b, "", 12, false, false, 0, 0);
        }

        // ---- the questions
        b.append("<w:tbl>").append(tblPr(true)).append("<w:tblGrid>");
        for (int w : WIDTH) b.append("<w:gridCol w:w=\"").append(w).append("\"/>");
        b.append("</w:tblGrid><w:tr><w:trPr><w:tblHeader/></w:trPr>");
        for (int i = 0; i < HEAD.length; i++) cell(b, HEAD[i], "595959", WIDTH[i], 1, 18, true, true, 0);
        b.append("</w:tr>");
        int shown = 0;
        for (FormDef.Item it : f.items) {
            if (hidden(it, all)) continue;
            String fam = family(it);
            String fill = FAMILY.get(fam)[1];
            int depth = it.enclosing.size();
            b.append("<w:tr><w:trPr><w:cantSplit/></w:trPr>");
            if (it.isContainer()) {
                String text = (fam.equals("repeat") ? "Repeat group: " : "Group: ") + (it.label.isEmpty() ? it.name : it.label + "  (" + it.name + ")")
                        + (it.repeatCount.isEmpty() ? "" : "   repeated: " + it.repeatCount)
                        + (it.relevance.isEmpty() ? "" : "   asked only when: " + it.relevance);
                cell(b, text, fill, 15100, HEAD.length, 18, true, false, depth);
                counts[fam.equals("repeat") ? 2 : 1]++;
            } else {
                cell(b, it.name + (yes(it.required) ? " *" : ""), fill, WIDTH[0], 1, 16, true, false, depth);
                cell(b, kind(it), fill, WIDTH[1], 1, 16, false, false, 0);
                cell(b, it.label + (it.hint.isEmpty() ? "" : "\n(" + it.hint + ")"), fill, WIDTH[2], 1, 18, false, false, 0);
                cell(b, choices(f, it), fill, WIDTH[3], 1, 16, false, false, 0);
                cell(b, it.relevance, fill, WIDTH[4], 1, 16, false, false, 0);
                cell(b, fam.equals("calc") ? it.calculation
                        : it.constraint + (it.constraintMsg.isEmpty() ? "" : (it.constraint.isEmpty() ? "" : "\n") + "(" + it.constraintMsg + ")"),
                        fill, WIDTH[5], 1, 16, false, false, 0);
                counts[0]++;
            }
            b.append("</w:tr>");
            shown++;
        }
        if (shown == 0) {
            b.append("<w:tr>");
            cell(b, "(this form has no questions to show)", "FFFFFF", 15100, HEAD.length, 18, false, false, 0);
            b.append("</w:tr>");
        }
        b.append("</w:tbl>");
        para(b, "* after a name: an answer is required. In the rules, ${name} stands for the answer to the question called name,"
                + " and a dot (.) for the answer to the question itself.", 16, false, false, 0, 0);
        // landscape page, narrow margins
        b.append("<w:sectPr><w:pgSz w:w=\"16838\" w:h=\"11906\" w:orient=\"landscape\"/>")
         .append("<w:pgMar w:top=\"850\" w:right=\"850\" w:bottom=\"850\" w:left=\"850\" w:header=\"400\" w:footer=\"400\" w:gutter=\"0\"/></w:sectPr>")
         .append("</w:body></w:document>");

        Map<String, String> parts = new LinkedHashMap<>();
        parts.put("[Content_Types].xml", "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
                + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
                + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
                + "<Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/>"
                + "<Override PartName=\"/word/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml\"/>"
                + "</Types>");
        parts.put("_rels/.rels", "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/>"
                + "</Relationships>");
        parts.put("word/_rels/document.xml.rels", "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>"
                + "</Relationships>");
        parts.put("word/styles.xml", "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<w:styles xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:docDefaults><w:rPrDefault><w:rPr>"
                + "<w:rFonts w:ascii=\"Calibri\" w:hAnsi=\"Calibri\" w:cs=\"Arial\" w:eastAsia=\"SimSun\"/><w:sz w:val=\"18\"/><w:szCs w:val=\"18\"/>"
                + "</w:rPr></w:rPrDefault><w:pPrDefault><w:pPr><w:spacing w:after=\"0\" w:line=\"240\" w:lineRule=\"auto\"/></w:pPr></w:pPrDefault></w:docDefaults>"
                + "<w:style w:type=\"paragraph\" w:default=\"1\" w:styleId=\"Normal\"><w:name w:val=\"Normal\"/></w:style>"
                + "</w:styles>");
        parts.put("word/document.xml", b.toString());
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(bo)) {
            for (Map.Entry<String, String> e : parts.entrySet()) {
                ZipEntry ze = new ZipEntry(e.getKey());
                ze.setTime(1767225600000L);   // one fixed date, so the same form gives the same file
                z.putNextEntry(ze);
                z.write(e.getValue().getBytes(StandardCharsets.UTF_8));
                z.closeEntry();
            }
        } catch (IOException e) {
            throw new ApiException(0, "could not build the review document: " + e.getMessage(), 603);
        }
        return bo.toByteArray();
    }

    static boolean yes(String s) {
        String t = s.trim().toLowerCase();
        return t.equals("yes") || t.equals("true") || t.equals("1") || t.equals("true()");
    }

    /** The kind of question in plain words, with SurveyCTO's own type name after it. */
    static String kind(FormDef.Item it) {
        String fam = family(it);
        String words = FAMILY.get(fam)[0];
        if (fam.equals("note")) words = "Note";
        if (fam.equals("auto")) words = "Automatic";
        if (fam.equals("media")) words = it.fieldType.equals("image") ? "Picture" : it.fieldType.equals("audio") ? "Sound"
                : it.fieldType.equals("video") ? "Video" : "File";
        if (fam.equals("number")) words = it.fieldType.equals("integer") ? "Whole number" : "Number";
        if (fam.equals("date")) words = it.fieldType.equals("date") ? "Date" : it.fieldType.equals("time") ? "Time" : "Date and time";
        return words + "\n" + it.rawType.trim();
    }

    static String choices(FormDef f, FormDef.Item it) {
        if (it.listName.isEmpty()) return "";
        List<String[]> opts = f.choices.get(it.listName);
        if (opts == null || opts.isEmpty()) return "(list " + it.listName + ": not in the choices sheet)";
        StringBuilder b = new StringBuilder();
        int n = 0;
        for (String[] o : opts) {
            if (n == 25 && opts.size() > 26) { b.append("\n... and ").append(opts.size() - n).append(" more"); break; }
            if (b.length() > 0) b.append('\n');
            b.append(o[0]).append("  ").append(o[1]);
            n++;
        }
        return b.toString();
    }

    static String tblPr(boolean fixed) {
        String line = "w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"A6A6A6\"";
        return "<w:tblPr><w:tblW w:w=\"15100\" w:type=\"dxa\"/><w:tblBorders><w:top " + line + "/><w:left " + line + "/><w:bottom " + line
                + "/><w:right " + line + "/><w:insideH " + line + "/><w:insideV " + line + "/></w:tblBorders>"
                + (fixed ? "<w:tblLayout w:type=\"fixed\"/>" : "")
                + "<w:tblCellMar><w:top w:w=\"40\" w:type=\"dxa\"/><w:left w:w=\"80\" w:type=\"dxa\"/><w:bottom w:w=\"40\" w:type=\"dxa\"/><w:right w:w=\"80\" w:type=\"dxa\"/></w:tblCellMar></w:tblPr>";
    }

    /** One table cell; a line break in the text starts a new line. depth indents (rows inside groups). */
    static void cell(StringBuilder b, String text, String fill, int width, int span, int size, boolean bold, boolean white, int depth) {
        b.append("<w:tc><w:tcPr><w:tcW w:w=\"").append(width).append("\" w:type=\"dxa\"/>");
        if (span > 1) b.append("<w:gridSpan w:val=\"").append(span).append("\"/>");
        b.append("<w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"").append(fill).append("\"/></w:tcPr>");
        // one paragraph for each line, so a line in a right-to-left script and a rule in Latin letters each run their own way
        for (String line : text.split("\n", -1)) {
            paraOpen(b, line, depth, 0);
            runs(b, line, size, bold, false, white);
            b.append("</w:p>");
        }
        b.append("</w:tc>");
    }

    static void para(StringBuilder b, String text, int size, boolean bold, boolean italic, int depth, int after) {
        paraOpen(b, text, depth, after);
        runs(b, text, size, bold, italic, false);
        b.append("</w:p>");
    }

    static void paraOpen(StringBuilder b, String text, int depth, int after) {
        boolean rtl = rightToLeft(text);
        b.append("<w:p><w:pPr>");
        if (rtl) b.append("<w:bidi/>");
        if (after > 0) b.append("<w:spacing w:after=\"").append(after).append("\"/>");
        if (depth > 0) b.append("<w:ind w:").append(rtl ? "right" : "left").append("=\"").append(Math.min(depth, 8) * 220).append("\"/>");
        b.append("</w:pPr>");
    }

    static void runs(StringBuilder b, String text, int size, boolean bold, boolean italic, boolean white) {
        boolean rtl = rightToLeft(text);
        String[] lines = text.split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            b.append("<w:r><w:rPr>");
            if (bold) b.append("<w:b/><w:bCs/>");
            if (italic) b.append("<w:i/><w:iCs/>");
            if (white) b.append("<w:color w:val=\"FFFFFF\"/>");
            b.append("<w:sz w:val=\"").append(size).append("\"/><w:szCs w:val=\"").append(size).append("\"/>");
            if (rtl) b.append("<w:rtl/>");
            b.append("</w:rPr>");
            if (i > 0) b.append("<w:br/>");
            b.append("<w:t xml:space=\"preserve\">").append(xml(lines[i])).append("</w:t></w:r>");
        }
    }

    /** Whether the text is mainly in a right-to-left script (Arabic, Urdu, Persian, Hebrew, ...). */
    static boolean rightToLeft(String s) {
        int r = 0, l = 0;
        for (int i = 0; i < s.length(); ) {
            int c = s.codePointAt(i);
            i += Character.charCount(c);
            byte d = Character.getDirectionality(c);
            if (d == Character.DIRECTIONALITY_RIGHT_TO_LEFT || d == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC) r++;
            else if (d == Character.DIRECTIONALITY_LEFT_TO_RIGHT) l++;
        }
        return r > l;
    }

    /** Text made safe for XML: the five special characters, and characters XML does not allow are dropped. */
    static String xml(String s) {
        StringBuilder b = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); ) {
            int c = s.codePointAt(i);
            i += Character.charCount(c);
            if (c == '&') b.append("&amp;");
            else if (c == '<') b.append("&lt;");
            else if (c == '>') b.append("&gt;");
            else if (c == '"') b.append("&quot;");
            else if (c == '\t' || c == '\r') b.append(' ');
            else if (c < 0x20 || c == 0xFFFE || c == 0xFFFF || (c >= 0xD800 && c <= 0xDFFF)) continue;
            else b.appendCodePoint(c);
        }
        return b.toString();
    }

    // ------------------------------------------------------------------ a do-file that labels

    static void dofile(Args a) throws ApiException {
        FormDef f = load(a);
        Path out = Main.path(a.need("dofile", "the do-file to write, dofile(file.do)")).toAbsolutePath().normalize();
        if (!out.getFileName().toString().toLowerCase().endsWith(".do")) out = out.resolveSibling(out.getFileName() + ".do");
        if (Files.exists(out) && !a.flag("replace"))
            throw new ApiException(0, "file " + ServerForm.slash(out) + " already exists; add replace to overwrite it", 602);
        int[] counts = new int[4];   // fields labelled, sets of answer labels, fields passed over, tick-several option columns
        String text = dofileText(f, counts);
        try {
            if (out.getParent() != null) Files.createDirectories(out.getParent());
            Files.write(out, text.getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new ApiException(0, "could not save the do-file to " + ServerForm.slash(out) + ": " + e.getMessage(), 603);
        }
        Out.local("_ctoapi_file", ServerForm.slash(out));
        Out.local("_ctoapi_n_fields", counts[0]);
        Out.local("_ctoapi_n_valuelabels", counts[1]);
        Out.local("_ctoapi_n_skipped", counts[2]);
        Out.local("_ctoapi_language", f.language);
        Out.local("_ctoapi_form_id", f.formId);
        Out.local("_ctoapi_form_version", f.version);
        if (!Out.quiet) {
            Out.line("{txt}Do-file that labels data of {res}" + Out.smclSafe(f.formId.isEmpty() ? stem(f, a) : f.formId) + "{txt} saved"
                    + (f.language.isEmpty() ? "" : ", in " + Out.smclSafe(f.language)) + ": {browse \"" + ServerForm.slash(out) + "\"}");
            Out.line("{txt}(labels for " + Out.n(counts[0], "field", "fields") + " and " + Out.n(counts[1], "set", "sets")
                    + " of answer labels (value labels)" + (counts[2] > 0 ? "; " + counts[2] + " passed over, listed at the end of the file" : "")
                    + "; run it with the data in memory)");
        }
    }

    /** What a field SurveyCTO fills in by itself holds, for fields with no label of their own. */
    static String automatic(FormDef.Item it) {
        switch (it.fieldType) {
            case "start": return "Date and time the interview started";
            case "end": return "Date and time the interview ended";
            case "today": return "Date of the interview";
            case "deviceid": return "ID of the device";
            case "username": return "Username of the person who filled in the form";
            case "duration": return "Length of the interview in seconds";
            case "caseid": return "ID of the case";
            case "text audit": return "File with the time spent on each question (text audit)";
            case "comments": return "File with the comments";
            default: return it.name;
        }
    }

    /** Text that is safe inside Stata's compound quotes and is not read as a macro. */
    static String stata(String s, int max) {
        String t = s.replaceAll("\\$\\{\\s*([^}]*?)\\s*\\}", "[$1]").replace('`', '\'').replaceAll("[\\r\\n\\t]+", " ")
                .replaceAll("\\$(?=[A-Za-z_{])", "\\$ ").replace("\"'", "\" '").replaceAll("\\\\+$", "").trim();
        if (max > 0 && t.codePointCount(0, t.length()) > max) t = t.substring(0, t.offsetByCodePoints(0, max - 3)) + "...";
        return t;
    }

    static String dofileText(FormDef f, int[] counts) {
        StringBuilder b = new StringBuilder(1 << 14);
        String nl = "\n";
        b.append("* Labels for the SurveyCTO form ").append(stata(f.formTitle.isEmpty() ? f.formId : f.formTitle, 0));
        if (!f.formId.isEmpty()) b.append(" (form ID ").append(f.formId).append(f.version.isEmpty() ? "" : ", version " + f.version).append(")");
        b.append(nl);
        if (!f.language.isEmpty()) b.append("* Language of the labels: ").append(f.language).append(nl);
        b.append("* Written by ctoapi ").append(Version.VERSION).append(" from the form definition.").append(nl)
         .append("*").append(nl)
         .append("* How to use: load the data, then run this file:  do \"this file.do\"").append(nl)
         .append("* It is for data whose variables carry SurveyCTO's own column names, such as a csv file exported").append(nl)
         .append("* from the server's website. It labels the variables it finds and passes over the rest, so it").append(nl)
         .append("* can be run on the main data and on the data of a repeat group alike.").append(nl)
         .append("* (Data downloaded with  ctoapi data ..., xlsform()  is labelled already.)").append(nl)
         .append("* A label longer than 80 characters is cut, because Stata allows no more.").append(nl).append(nl)
         .append("version 14").append(nl).append(nl)
         .append("* ---- one small program does the work").append(nl)
         .append("* _ctoapi_lab name depth \"label\" [answer labels]").append(nl)
         .append("*   depth 0: the variable called name. depth 1 or more (a question inside that many repeat groups):").append(nl)
         .append("*   also its numbered copies name_1, name_2, ... (name_1_2 for a repeat inside a repeat).").append(nl)
         .append("capture program drop _ctoapi_lab").append(nl)
         .append("program define _ctoapi_lab").append(nl)
         .append("    args stem depth lab vl").append(nl)
         .append("    local tries `stem'").append(nl)
         .append("    if \"`stem'\" != lower(\"`stem'\") local tries `stem' `=lower(\"`stem'\")'").append(nl)
         .append("    foreach s of local tries {").append(nl)
         .append("        local all").append(nl)
         .append("        capture confirm variable `s', exact").append(nl)
         .append("        if !_rc local all `s'").append(nl)
         .append("        if `depth' > 0 {").append(nl)
         .append("            capture unab more : `s'_*").append(nl)
         .append("            if !_rc local all `all' `more'").append(nl)
         .append("        }").append(nl)
         .append("        foreach v of local all {").append(nl)
         .append("            local tail = substr(\"`v'\", strlen(\"`s'\") + 1, .)").append(nl)
         .append("            local show").append(nl)
         .append("            if \"`tail'\" != \"\" {").append(nl)
         .append("                if !regexm(\"`tail'\", \"^(_[0-9]+)+$\") continue").append(nl)
         .append("                local nums = subinstr(substr(\"`tail'\", 2, .), \"_\", \" \", .)").append(nl)
         .append("                if `: word count `nums'' > `depth' continue").append(nl)
         .append("                local show = \" [\" + subinstr(\"`nums'\", \" \", \", \", .) + \"]\"").append(nl)
         .append("            }").append(nl)
         .append("            label variable `v' `\"`lab'`show'\"'").append(nl)
         .append("            if \"`vl'\" != \"\" {").append(nl)
         .append("                capture confirm numeric variable `v'").append(nl)
         .append("                if !_rc label values `v' `vl'").append(nl)
         .append("            }").append(nl)
         .append("        }").append(nl)
         .append("    }").append(nl)
         .append("end").append(nl).append(nl);

        // ---- answer labels: one set for each choice list whose codes are whole numbers
        b.append("* ---- answer labels (value labels)").append(nl);
        Map<String, String> setOf = new LinkedHashMap<>();   // list -> label name, for the lists that got a set
        List<String> textLists = new ArrayList<>();
        for (Map.Entry<String, List<String[]>> e : f.choices.entrySet()) {
            boolean used = false;
            for (FormDef.Item it : f.items) if (it.fieldType.startsWith("select_one") && it.listName.equals(e.getKey())) used = true;
            if (!used) continue;
            boolean ok = !e.getValue().isEmpty();
            for (String[] o : e.getValue()) if (!o[0].matches("-?\\d{1,9}")) { ok = false; break; }
            if (!ok) { textLists.add(e.getKey()); continue; }
            String ln = CmdForm.labelName(e.getKey());
            b.append("capture label drop ").append(ln).append(nl);
            for (String[] o : e.getValue())
                b.append("label define ").append(ln).append(' ').append(o[0]).append(" `\"").append(stata(o[1].isEmpty() ? o[0] : o[1], 0)).append("\"', modify").append(nl);
            setOf.put(e.getKey(), ln);
            counts[1]++;
        }
        boolean several = false;
        for (FormDef.Item it : f.items) if (it.fieldType.startsWith("select_multiple")) several = true;
        if (several) {
            b.append("capture label drop ctoapi_yesno").append(nl)
             .append("label define ctoapi_yesno 0 `\"No\"' 1 `\"Yes\"', modify").append(nl);
            counts[1]++;
        }
        if (!textLists.isEmpty()) b.append("* (no answer labels for these lists, whose codes are not whole numbers: ")
                .append(String.join(", ", textLists)).append(")").append(nl);
        b.append(nl).append("* ---- the questions").append(nl);

        List<String> skipped = new ArrayList<>();
        for (FormDef.Item it : f.items) {
            if (it.isContainer() || it.name.isEmpty()) continue;
            // the variable is looked for under SurveyCTO's column name; Stata cuts a longer name to 32 characters when it reads a csv
            String name = it.name;
            if (name.length() > 32 && name.matches("[A-Za-z_][A-Za-z0-9_]*")) name = name.substring(0, 32);
            if (!Names.valid(name)) { skipped.add(it.name + " (not a name Stata can use)"); counts[2]++; continue; }
            int depth = it.repeatDepth();
            String lab = it.label.isEmpty() ? (it.itemType.equals("calculate") ? "Calculation: " + it.name : automatic(it)) : it.label;
            String vl = it.fieldType.startsWith("select_one") && setOf.containsKey(it.listName) ? " " + setOf.get(it.listName) : "";
            b.append("_ctoapi_lab ").append(name).append(' ').append(depth).append(" `\"").append(stata(lab, 80 - (depth > 0 ? 4 + 4 * depth : 0)))
             .append("\"'").append(vl).append(nl);
            counts[0]++;
            if (it.fieldType.startsWith("select_multiple")) {
                List<String[]> opts = f.choices.get(it.listName);
                if (opts != null) for (String[] o : opts) {
                    String col = name + "_" + o[0];
                    if (!o[0].matches("[A-Za-z0-9_]+") || !Names.valid(col)) continue;
                    // one column for each answer choice, 1 when it was ticked
                    b.append("_ctoapi_lab ").append(col).append(' ').append(depth).append(" `\"")
                     .append(stata(lab, 44)).append(": ").append(stata(o[1].isEmpty() ? o[0] : o[1], 30 - (depth > 0 ? 4 + 4 * depth : 0)))
                     .append("\"' ctoapi_yesno").append(nl);
                    counts[3]++;
                }
            }
            if (family(it).equals("place")) {
                String[][] parts = {{"Latitude", "latitude"}, {"Longitude", "longitude"}, {"Altitude", "altitude"}, {"Accuracy", "accuracy"}};
                for (String[] p : parts) for (String sep : new String[] {"_", ""}) {
                    String col = name + sep + p[0];
                    if (Names.valid(col)) b.append("_ctoapi_lab ").append(col).append(" 0 `\"").append(stata(lab, 64)).append(" (").append(p[1]).append(")\"'").append(nl);
                }
            }
        }
        b.append(nl).append("* ---- SurveyCTO's own columns").append(nl);
        String[][] sys = {{"SubmissionDate", "Date and time the submission reached the server"}, {"KEY", "Unique ID of the submission"},
                {"PARENT_KEY", "ID of the row this row belongs to"}, {"formdef_version", "Version of the form that was filled in"},
                {"review_status", "Review status"}, {"review_quality", "Review quality"}, {"instanceID", "Unique ID of the submission"}};
        for (String[] s : sys) b.append("_ctoapi_lab ").append(s[0]).append(" 0 `\"").append(s[1]).append("\"'").append(nl);
        if (!skipped.isEmpty()) {
            b.append(nl).append("* ---- passed over").append(nl);
            for (String s : skipped) b.append("* ").append(stata(s, 0)).append(nl);
        }
        b.append(nl).append("program drop _ctoapi_lab").append(nl);
        return b.toString();
    }
}
