package ctoapi;

import com.stata.sfi.Characteristic;
import com.stata.sfi.Data;
import com.stata.sfi.Missing;
import com.stata.sfi.ValueLabel;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * ctoapi attachments: download the media files named in the data in memory.
 *
 * For each observation and each media variable, the file name is taken from the
 * value (a file name or a SurveyCTO attachment URL) and fetched with
 *   GET  /api/v2/forms/{formID}/submissions/{instanceID}/attachments/{filename}
 *   POST (same path, multipart private_key) for encrypted forms.
 * If that fails and the value is a full URL on the same server, the URL itself is tried.
 * Every download counts toward the 30-requests-a-minute limit.
 *
 * name(varlist) and folders(varlist) give the files names you can read, as they are saved:
 *   [folder values/] value_value_question[_repeat numbers]_first 8 of KEY.ext
 * The question, repeat numbers and KEY are always there, so two files can never share a name
 * and a file can always be traced back to its submission.
 */
final class CmdAttach {

    private CmdAttach() {}

    static void attachments(Args a) throws ApiException {
        String form = a.need("form", "form()");
        Path dir = Main.path(a.need("dir", "saving()"));
        List<String> vars = a.words("vars");
        List<String> pathVars = a.words("pathvars");
        String idVar = a.get("idvar", "KEY");
        String touse = a.need("touse", "touse");
        boolean replace = a.flag("replace");
        boolean subfolders = a.flag("subfolders");
        byte[] key = a.has("key") ? CmdData.readKey(a.get("key")) : null;
        Out.local("_ctoapi_synced", Safety.noteSynced(dir, "attachments (photos, audio, text audits)", true));
        // types(jpg png ...): only files with these extensions
        java.util.Set<String> types = new java.util.HashSet<>();
        for (String x : a.words("types")) types.add(x.toLowerCase().replaceFirst("^\\.", ""));

        try { Files.createDirectories(dir); }
        catch (IOException e) { throw new ApiException(0, "could not create folder " + dir, 603); }

        int idIdx = Data.getVarIndex(idVar);
        if (idIdx < 1 || !Data.isVarTypeString(idIdx)) {
            throw new ApiException(0, "variable " + idVar + " (the submission ID, e.g. uuid:...) not found or not text;"
                    + " name it with id()", 111);
        }
        int tIdx = Data.getVarIndex(touse);
        int[] vIdx = new int[vars.size()];
        int[] pIdx = new int[vars.size()];
        for (int i = 0; i < vars.size(); i++) {
            vIdx[i] = Data.getVarIndex(vars.get(i));
            if (vIdx[i] < 1 || !Data.isVarTypeString(vIdx[i])) {
                throw new ApiException(0, "variable " + vars.get(i) + " not found or not text", 111);
            }
            pIdx[i] = i < pathVars.size() ? Data.getVarIndex(pathVars.get(i)) : -1;
        }

        // count the work first so progress can show "n of total"
        long nObs = Data.getObsTotal();
        long total = 0;
        for (long r = 1; r <= nObs; r++) {
            if (Data.getNum(tIdx, r) != 1) continue;
            for (int vi : vIdx) if (wanted(str(vi, r), types)) total++;
        }
        if (total > 30) {
            long mins = (total + Session.ratePerMinute - 1) / Session.ratePerMinute;
            Out.note(Out.n(total, "file", "files") + " to download; at " + Session.ratePerMinute
                    + " requests a minute this takes at least " + Out.n(mins, "minute", "minutes"));
        }

        // name() and folders(): the variables whose values go into file names and folders
        int[] nameIdx = varIndexes(a.words("namevars"), "name()");
        int[] folderIdx = varIndexes(a.words("foldervars"), "folders()");
        boolean naming = nameIdx.length > 0 || folderIdx.length > 0;
        // the question each media variable holds: its SurveyCTO column (kept when Stata had to rename
        // it), which for a repeat group already carries the repeat numbers, e.g. member_photo_2
        String[] field = new String[vars.size()];
        for (int i = 0; i < field.length; i++) {
            String col = Characteristic.getVariableChar(vars.get(i), "ctoapi_column");
            field[i] = col == null || col.trim().isEmpty() ? vars.get(i) : col.trim();
        }
        if (naming) {
            // every name is worked out before anything is downloaded: two files must never share one
            java.util.Map<String, String> seenAt = new java.util.HashMap<>();
            for (long r = 1; r <= nObs; r++) {
                if (Data.getNum(tIdx, r) != 1) continue;
                String[] id = instance(str(idIdx, r));
                for (int i = 0; i < vIdx.length; i++) {
                    String val = str(vIdx[i], r).trim();
                    if (!wanted(val, types)) continue;
                    String fname = fileName(val);
                    if (fname.isEmpty() || id[0].isEmpty()) continue;
                    Path t = named(dir, folderIdx, nameIdx, r, field[i], id, fname);
                    String full = t.toAbsolutePath().normalize().toString();
                    if (full.length() > MAX_PATH) throw new ApiException(0, "a file name would be too long for Windows ("
                            + full.length() + " characters with its folder; the limit is " + MAX_PATH + "): "
                            + Out.smclSafe(t.getFileName().toString()) + ". Use fewer variables in name() or folders(), or a shorter saving() folder", 198);
                    String where = "row " + r + ", " + vars.get(i);
                    String first = seenAt.putIfAbsent(full.toLowerCase(java.util.Locale.ROOT), where);
                    if (first != null) throw new ApiException(0, "two files would get the same name, "
                            + Out.smclSafe(t.getFileName().toString()) + " (" + first + " and " + where + "). The name ends with the first 8"
                            + " characters of " + idVar + ", so check that " + idVar + " is different for every submission", 459);
                }
            }
        }

        long done = 0, got = 0, skipped = 0, failed = 0;
        java.util.Map<String, long[]> byType = new java.util.LinkedHashMap<>();   // kind -> downloaded, present, failed, bytes
        Out.Progress prog = new Out.Progress("files");
        for (long r = 1; r <= nObs; r++) {
            if (Data.getNum(tIdx, r) != 1) continue;
            // in a repeat group's own data the KEY is "uuid:.../members[2]": the submission is the part
            // before the first slash, the rest gives the repeat numbers
            String[] id = instance(str(idIdx, r));
            String inst = id[0];
            for (int i = 0; i < vIdx.length; i++) {
                String val = str(vIdx[i], r).trim();
                if (!wanted(val, types)) continue;
                done++;
                String fname = fileName(val);
                long[] bt = byType.computeIfAbsent(kind(fname.isEmpty() ? val : fname), k -> new long[4]);
                if (fname.isEmpty() || inst.isEmpty()) { failed++; bt[2]++; continue; }
                Path target = naming ? named(dir, folderIdx, nameIdx, r, field[i], id, fname)
                        : subfolders ? dir.resolve(safe(inst)).resolve(fname) : dir.resolve(fname);
                if (Files.exists(target) && !replace) {
                    skipped++;
                    bt[1]++;
                    bt[3] += size(target);
                    store(pIdx[i], r, target);
                    continue;
                }
                try {
                    Files.createDirectories(target.getParent());
                    fetch(form, inst, fname, val, key, target);
                    got++;
                    bt[0]++;
                    bt[3] += size(target);
                    store(pIdx[i], r, target);
                } catch (ApiException e) {
                    if (e instanceof ApiException.Break) throw e;
                    if (e.status == 401 || e.status == 412) throw e;   // no point carrying on
                    failed++;
                    bt[2]++;
                    Out.note("could not download " + Out.smclSafe(fname) + " for " + Out.smclSafe(inst) + ": " + e.getMessage());
                } catch (IOException e) {
                    throw new ApiException(0, "could not write to " + target.getParent(), 603);
                }
                prog.update(done, total);
            }
        }
        prog.finish(done, total);
        // notable=1 (paradata, comments, sensors): the files go to a temporary folder, so the table is
        // left out; progress, pauses and failure notes are still shown
        boolean table = !a.flag("notable") && !Out.quiet;
        long tb = 0;
        StringBuilder rs = new StringBuilder();
        for (java.util.Map.Entry<String, long[]> e : byType.entrySet()) {
            long[] v = e.getValue();
            tb += v[3];
            if (rs.length() > 0) rs.append(';');
            rs.append(e.getKey().replaceAll("[^a-z]+", "_").replaceAll("_+$", "")).append(' ').append(v[0]).append(' ').append(v[1]).append(' ').append(v[2]).append(' ').append(v[3]);
        }
        if (!byType.isEmpty()) {
            Out.local("_ctoapi_bytype", rs.toString());
            Out.local("_ctoapi_filebytes", tb);
        }
        if (table) {
            Out.title("ctoapi attachments", form, Out.n(got + skipped + failed, "file", "files"));
            Out.line("{txt} {bf:Files by type}{col 34}{ralign 11:downloaded}{col 46}{ralign 13:already here}{col 60}{ralign 7:failed}{col 68}{ralign 10:size}");
            for (java.util.Map.Entry<String, long[]> e : byType.entrySet()) {
                long[] v = e.getValue();
                Out.line("{txt}   " + Out.smclSafe(e.getKey()) + "{col 34}{res}{ralign 11:" + Out.num(v[0]) + "}{col 46}{ralign 13:"
                        + Out.num(v[1]) + "}{col 60}" + (v[2] > 0 ? "{err}" : "") + "{ralign 7:" + Out.num(v[2]) + "}{res}{col 68}{ralign 10:" + human(v[3]) + "}");
            }
            if (byType.size() > 1) {
                Out.line("{txt}   {bf:Total}{col 34}{res}{ralign 11:" + Out.num(got) + "}{col 46}{ralign 13:" + Out.num(skipped)
                        + "}{col 60}{ralign 7:" + Out.num(failed) + "}{col 68}{ralign 10:" + human(tb) + "}");
            }
            if (byType.isEmpty()) Out.line("{txt}   (no files to fetch)");
            Out.rule();
            Out.row("Folder", "{res}" + Out.smclSafe(dir.toAbsolutePath().normalize().toString().replace('\\', '/')));
            if (folderIdx.length > 0) {
                List<String> fv = a.words("foldervars");
                Out.row("Folders", fv.size() == 1 ? "{txt}one for each value of {res}" + fv.get(0)
                        : "{txt}one inside the other, by {res}" + String.join("{txt}, then {res}", fv));
            }
            if (naming) {
                String say = (nameIdx.length > 0 ? String.join(" ", a.words("namevars")) + ", then " : "")
                        + "the question name, any repeat number and the first 8 characters of " + idVar;
                String label = "File names";
                for (String ln : wrap(say, 56)) { Out.row(label, "{txt}" + ln); label = ""; }
            }
            Out.rule();
        }
        Out.local("_ctoapi_downloaded", got);
        Out.local("_ctoapi_skipped", skipped);
        Out.local("_ctoapi_failed", failed);
        Out.local("_ctoapi_dir", slashes(dir));
    }

    private static void fetch(String form, String inst, String fname, String val, byte[] key, Path target)
            throws ApiException {
        String path = Api.FORMS + Http.seg(form) + "/submissions/" + Http.seg(inst)
                + "/attachments/" + Http.seg(fname);
        try {
            if (key != null) {
                Http.Multipart m = new Http.Multipart().file("private_key", "private_key.pem", "application/x-pem-file", key);
                Http.send(Http.post(path).multipart(m).save(target).safeToRetry());
            } else {
                try {
                    Http.send(Http.get(path).save(target));
                } catch (ApiException e405) {
                    if (e405.status != 405) throw e405;
                    Http.send(Http.post(path).save(target).safeToRetry());   // the documented method
                }
            }
        } catch (ApiException e) {
            String alt = sameServerUrl(val);
            if (alt == null || e instanceof ApiException.Break || e.status == 401 || e.status == 412) throw e;
            Out.debug("v2 attachment endpoint failed (" + e.status + "); trying the URL from the data");
            Http.send(Http.get(alt).save(target));
        }
    }

    /** Longest full path (folder and name) that every Windows program can open. */
    static final int MAX_PATH = 250;

    private static int[] varIndexes(List<String> names, String option) throws ApiException {
        int[] idx = new int[names.size()];
        for (int i = 0; i < idx.length; i++) {
            idx[i] = Data.getVarIndex(names.get(i));
            if (idx[i] < 1) throw new ApiException(0, "variable " + names.get(i) + " in " + option + " not found", 111);
        }
        return idx;
    }

    /** {submission ID, repeat numbers}: "uuid:ab12/members[2]/plots[1]" gives {"uuid:ab12", "2_1"}. */
    static String[] instance(String key) {
        String k = key == null ? "" : key.trim();
        int s = k.indexOf('/');
        if (s < 0) return new String[] {k, ""};
        StringBuilder rep = new StringBuilder();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\[(\\d+)\\]").matcher(k.substring(s));
        while (m.find()) { if (rep.length() > 0) rep.append('_'); rep.append(m.group(1)); }
        return new String[] {k.substring(0, s), rep.toString()};
    }

    /** The first 8 letters and digits of a submission ID, without its "uuid:" start. */
    static String key8(String inst) {
        String k = inst.replaceFirst("(?i)^uuid:", "").replaceAll("[^A-Za-z0-9]", "");
        return k.isEmpty() ? "nokey" : k.substring(0, Math.min(8, k.length()));
    }

    /** One value as part of a file or folder name: safe characters, no spaces, at most 40 characters. */
    static String part(String value, String ifEmpty) {
        String t = safe(value == null ? "" : value).replaceAll("\\s+", "_");
        if (t.length() > 40) t = t.substring(0, 40).replaceAll("[. _]+$", "");
        return t.isEmpty() ? ifEmpty : t;
    }

    /** values_question[_repeat]_key8.ext, e.g. 001_North_member_photo_2_a1b2c3d4.jpg */
    static String newName(List<String> values, String field, String repeat, String inst, String serverName) {
        StringBuilder sb = new StringBuilder();
        for (String v : values) sb.append(part(v, "missing")).append('_');
        sb.append(part(field, "file"));
        if (!repeat.isEmpty()) sb.append('_').append(repeat);
        sb.append('_').append(key8(inst));
        int d = serverName.lastIndexOf('.');
        if (d > 0 && serverName.length() - d <= 10) sb.append(serverName.substring(d));
        return sb.toString();
    }

    private static Path named(Path dir, int[] folderIdx, int[] nameIdx, long r, String field, String[] id, String serverName) {
        Path p = dir;
        for (int f : folderIdx) p = p.resolve(part(text(f, r), "_missing"));
        List<String> vals = new java.util.ArrayList<>();
        for (int n : nameIdx) vals.add(text(n, r));
        return p.resolve(newName(vals, field, id[1], id[0], serverName));
    }

    private static final java.time.format.DateTimeFormatter DAY = java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final java.time.format.DateTimeFormatter DAYTIME = java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    /** A variable's value as it should read in a name: the text, the value label, a date as 20261128, or the number. */
    private static String text(int var, long obs) {
        if (Data.isVarTypeString(var)) return str(var, obs).trim();
        double d = Data.getNum(var, obs);
        if (Missing.isMissing(d)) return "";
        return numberText(d, Data.getVarFormat(var), ValueLabel.getVarValueLabel(var));
    }

    static String numberText(double d, String format, String labelName) {
        String fmt = format == null ? "" : format;
        boolean whole = d == Math.rint(d) && Math.abs(d) < 1e15;
        if (labelName != null && !labelName.isEmpty() && whole && Math.abs(d) < Integer.MAX_VALUE) {
            String lab = ValueLabel.getLabel(labelName, d);
            if (lab != null && !lab.trim().isEmpty()) return lab.trim();
        }
        // Stata dates count from 1 Jan 1960: days (%td) or thousandths of a second (%tc)
        if (fmt.startsWith("%td") && whole) return java.time.LocalDate.of(1960, 1, 1).plusDays((long) d).format(DAY);
        if (fmt.startsWith("%tc") || fmt.startsWith("%tC")) {
            return java.time.LocalDateTime.of(1960, 1, 1, 0, 0).plus(java.time.Duration.ofMillis((long) d)).format(DAYTIME);
        }
        if (whole) return Long.toString((long) d);
        return java.math.BigDecimal.valueOf(d).stripTrailingZeros().toPlainString();
    }

    /** A non-empty value whose file type is wanted (all types when types() is empty). */
    static boolean wanted(String val, java.util.Set<String> types) {
        if (val == null || val.trim().isEmpty()) return false;
        if (types.isEmpty()) return true;
        String f = fileName(val.trim());
        int d = f.lastIndexOf('.');
        return d >= 0 && types.contains(f.substring(d + 1).toLowerCase());
    }

    /** Path (with query) of a URL on the connected server, or null. */
    static String sameServerUrl(String val) {
        if (!val.startsWith("http")) return null;
        try {
            URI u = URI.create(val);
            URI b = URI.create(Session.baseUrl);
            if (u.getHost() == null || !u.getHost().equalsIgnoreCase(b.getHost())) return null;
            String p = u.getRawPath() + (u.getRawQuery() != null ? "?" + u.getRawQuery() : "");
            return p.isEmpty() ? null : p;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** The file name in a value: "photo.jpg", ".../attachments/photo.jpg", or ...?name=photo.jpg style URLs. */
    static String fileName(String val) {
        String v = val;
        int q = v.indexOf('?');
        String query = q >= 0 ? v.substring(q + 1) : "";
        if (q >= 0) v = v.substring(0, q);
        int s = v.lastIndexOf('/');
        String last = s >= 0 ? v.substring(s + 1) : v;
        last = java.net.URLDecoder.decode(last.replace("+", "%2B"), StandardCharsets.UTF_8);
        // legacy "view/submission-attachment?..." URLs carry the name in the query
        if (!last.contains(".") && !query.isEmpty()) {
            for (String kv : query.split("&")) {
                int e = kv.indexOf('=');
                if (e > 0) {
                    String k = kv.substring(0, e).toLowerCase(), x = kv.substring(e + 1);
                    if (k.equals("filename") || k.equals("name") || k.equals("file")) {
                        last = java.net.URLDecoder.decode(x, StandardCharsets.UTF_8);
                        break;
                    }
                }
            }
        }
        return safe(last);
    }

    /** A string that is safe as a single file or folder name on Windows, macOS and Linux. */
    static String safe(String s) {
        String t = s.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").trim();
        // Windows drops dots and spaces at the end of a name, and keeps some names for devices (CON, NUL, COM1, ...)
        if (t.isEmpty()) return "";                 // no name at all: the caller reports it
        t = t.replaceAll("[. ]+$", "");
        if (t.isEmpty()) return "_";
        if (t.matches("(?i)(con|prn|aux|nul|com[1-9]|lpt[1-9])(\\..*)?")) t = "_" + t;
        return t;
    }

    private static String str(int var, long obs) {
        String s = Data.getStr(var, obs);
        return s == null ? "" : s;
    }

    private static void store(int pvar, long obs, Path p) {
        if (pvar > 0) Data.storeStr(pvar, obs, slashes(p));
    }

    /** The full path with forward slashes: Stata reads them on every system, and they are safe next to macros. */
    static String slashes(Path p) {
        return p.toAbsolutePath().normalize().toString().replace('\\', '/');
    }

    /** Words of a sentence on lines of at most width characters. */
    static List<String> wrap(String text, int width) {
        List<String> out = new java.util.ArrayList<>();
        StringBuilder ln = new StringBuilder();
        for (String w : text.trim().split("\\s+")) {
            if (ln.length() > 0 && ln.length() + 1 + w.length() > width) { out.add(ln.toString()); ln.setLength(0); }
            if (ln.length() > 0) ln.append(' ');
            ln.append(w);
        }
        if (ln.length() > 0) out.add(ln.toString());
        return out;
    }

    /** What kind of file, from its extension. */
    static String kind(String name) {
        String n = name.toLowerCase();
        int q = n.indexOf('?');
        if (q >= 0) n = n.substring(0, q);
        String ext = n.lastIndexOf('.') >= 0 ? n.substring(n.lastIndexOf('.') + 1) : "";
        switch (ext) {
            case "jpg": case "jpeg": case "png": case "gif": case "heic": case "webp": case "bmp": return "photos (" + ext + ")";
            case "m4a": case "amr": case "mp3": case "wav": case "aac": case "ogg": case "opus": return "audio (" + ext + ")";
            case "mp4": case "3gp": case "3gpp": case "mov": case "webm": return "video (" + ext + ")";
            case "csv": return "csv (audits/comments/sensors)";
            case "pdf": case "doc": case "docx": case "xlsx": case "txt": return "documents (" + ext + ")";
            default: return ext.isEmpty() ? "other" : "other (" + ext + ")";
        }
    }

    static long size(Path p) {
        try { return Files.size(p); } catch (IOException e) { return 0; }
    }

    static String human(long b) {
        if (b >= 1L << 30) return String.format(java.util.Locale.ROOT, "%.1f GB", b / (double) (1L << 30));
        if (b >= 1L << 20) return String.format(java.util.Locale.ROOT, "%.1f MB", b / (double) (1L << 20));
        if (b >= 1024) return String.format(java.util.Locale.ROOT, "%.0f KB", b / 1024.0);
        return Out.n(b, "byte", "bytes");
    }
}
