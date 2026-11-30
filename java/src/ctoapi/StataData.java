package ctoapi;

import com.stata.sfi.Data;
import com.stata.sfi.Missing;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.regex.Pattern;

/** Moves tables into the Stata dataset in memory (the ado-file has already cleared it). */
public final class StataData {

    private StataData() {}

    /** Stata's longest str# is 2045 bytes; longer text becomes strL. */
    static final int MAX_STR = 2045;
    /** Stata %tc counts milliseconds from 01jan1960; Java counts from 01jan1970. */
    static final long TC_OFFSET_MS = 315_619_200_000L;
    /** Stata %td counts days from 01jan1960. */
    static final long TD_OFFSET_DAYS = 3653L;

    enum Kind { NUMERIC, DATETIME, DATE, STRING }

    public static final class Options {
        boolean allString = false;   // keep every column as text
        boolean dates = true;        // turn recognised date/time text into Stata dates
        java.util.Set<String> numeric = null;   // if set: only these columns may become numbers
        FormDef form = null;                     // if set: names planned with the form (families, stata_name)
        java.util.Map<String, String> preset = null;   // column -> name kept from an earlier sync
    }

    // SurveyCTO's own export format, e.g. "Nov 27, 2026 1:23:45 PM"
    private static final DateTimeFormatter CTO_DT =
            DateTimeFormatter.ofPattern("MMM d, yyyy h:mm:ss a", Locale.US);
    private static final DateTimeFormatter CTO_D =
            DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US);
    private static final Pattern CTO_DT_RX =
            Pattern.compile("^[A-Z][a-z]{2} \\d{1,2}, \\d{4} \\d{1,2}:\\d{2}:\\d{2} [AP]M$");
    private static final Pattern CTO_D_RX = Pattern.compile("^[A-Z][a-z]{2} \\d{1,2}, \\d{4}$");
    private static final Pattern ISO_DT_RX =
            Pattern.compile("^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}(:\\d{2}(\\.\\d{1,9})?)?(Z|[+-]\\d{2}:?\\d{2})?$");
    private static final Pattern ISO_D_RX = Pattern.compile("^\\d{4}-\\d{2}-\\d{2}$");
    private static final Pattern OFFSET_RX = Pattern.compile(".*[+-]\\d{2}:?\\d{2}$");
    private static final Pattern OFFSET_NOCOLON_RX = Pattern.compile(".*[+-]\\d{4}$");

    /** Columns renamed by the last write, as original=new (for r(renamed)). */
    static final java.util.List<String> lastRenamed = new java.util.ArrayList<>();

    /** Write the table into the (empty) dataset in memory. Returns the number of rows. */
    public static long write(Table t, Options opt) throws ApiException {
        long n = t.nrow();
        if (t.ncol() == 0) return 0;
        if (Data.setObsTotal(n) != 0) throw new ApiException(0, "could not create " + n + " observations", 901);
        java.util.List<String> names = Names.names(t.columns, opt.form, opt.preset);
        lastRenamed.clear();
        for (int c = 0; c < t.ncol(); c++) {
            if (c % 25 == 0) Http.checkBreak();
            String orig = t.columns.get(c);
            String name = names.get(c);
            Kind kind = opt.allString || (opt.numeric != null && !opt.numeric.contains(orig))
                    ? Kind.STRING : classify(t, c, opt.dates);
            int vi;
            switch (kind) {
                case NUMERIC:
                case DATETIME:
                case DATE:
                    if (Data.addVarDouble(name) != 0) throw addFail(name);
                    vi = Data.getVarIndex(name);
                    for (int r = 0; r < n; r++) Data.storeNum(vi, (long) r + 1, toNumber(t.get(r, c), kind));
                    if (kind == Kind.DATETIME) Data.setVarFormat(vi, "%tc");
                    else if (kind == Kind.DATE) Data.setVarFormat(vi, "%td");
                    break;
                default:
                    int width = 1;
                    for (int r = 0; r < n; r++) {
                        int len = utf8Length(t.get(r, c));
                        if (len > width) width = len;
                    }
                    if (width > MAX_STR) { if (Data.addVarStrL(name) != 0) throw addFail(name); }
                    else if (Data.addVarStr(name, width) != 0) throw addFail(name);
                    vi = Data.getVarIndex(name);
                    for (int r = 0; r < n; r++) {
                        String v = t.get(r, c);
                        if (!v.isEmpty()) Data.storeStr(vi, (long) r + 1, v);
                    }
            }
            if (!name.equals(orig)) {
                Data.setVarLabel(vi, orig.length() > 80 ? orig.substring(0, 80) : orig);
                com.stata.sfi.Characteristic.setVariableChar(name, "ctoapi_column", orig);
                lastRenamed.add(orig + "=" + name);
            }
        }
        return n;
    }

    private static ApiException addFail(String name) {
        return new ApiException(0, "could not create variable " + name
                + " (too many variables? see {help set maxvar})", 900);
    }

    static Kind classify(Table t, int c, boolean dates) {
        boolean num = true, dt = dates, d = dates, any = false;
        for (int r = 0; r < t.nrow(); r++) {
            String v = t.get(r, c);
            if (v.isEmpty()) continue;
            any = true;
            if (num && !isNumber(v)) num = false;
            if (dt && !(CTO_DT_RX.matcher(v).matches() || ISO_DT_RX.matcher(v).matches())) dt = false;
            if (d && !(CTO_D_RX.matcher(v).matches() || ISO_D_RX.matcher(v).matches())) d = false;
            if (!num && !dt && !d) return Kind.STRING;
        }
        if (!any) return Kind.STRING;           // an all-empty column stays text
        if (num) return Kind.NUMERIC;
        if (dt && allParse(t, c, Kind.DATETIME)) return Kind.DATETIME;
        if (d && allParse(t, c, Kind.DATE)) return Kind.DATE;
        return Kind.STRING;
    }

    private static boolean allParse(Table t, int c, Kind k) {
        for (int r = 0; r < t.nrow(); r++) {
            String v = t.get(r, c);
            if (!v.isEmpty() && Double.isNaN(parseDate(v, k))) return false;
        }
        return true;
    }

    /** Bytes the text takes in UTF-8 (what a Stata str# counts), without building the bytes. */
    static int utf8Length(String s) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < 0x80) n++;
            else if (c < 0x800) n += 2;
            else if (Character.isHighSurrogate(c) && i + 1 < s.length() && Character.isLowSurrogate(s.charAt(i + 1))) { n += 4; i++; }
            else n += 3;
        }
        return n;
    }

    /**
     * A plain number: optional minus, digits, optional decimals, e.g. 12, -3.5, .25, 0.75.
     *  - No leading zeros (IDs like "007" stay text) and no thousands separators.
     *  - Whole numbers with more than 15 digits (long IDs) would lose digits as doubles: they stay text.
     *    Decimals are measurements (e.g. SurveyCTO's sensor shares, 0.9795918367346939): only their
     *    whole-number part is limited, the decimals are kept as precisely as a double allows.
     *  - Scientific notation counts only with a decimal point, as computers write it (1.0E-4): codes
     *    such as 12E3 are text, not twelve thousand.
     * Read one character at a time: this runs for every cell of a download.
     */
    static boolean isNumber(String v) {
        int n = v.length(), i = 0;
        if (n == 0) return false;
        if (v.charAt(0) == '-') i++;
        int whole = i;
        while (i < n && v.charAt(i) >= '0' && v.charAt(i) <= '9') i++;
        int nWhole = i - whole;
        if (nWhole > 1 && v.charAt(whole) == '0') return false;         // leading zero
        if (nWhole > 15) return false;                                   // long ID
        boolean dot = false;
        if (i < n && v.charAt(i) == '.') {
            dot = true;
            int f = ++i;
            while (i < n && v.charAt(i) >= '0' && v.charAt(i) <= '9') i++;
            if (i == f) return false;                                    // "12." has no decimals
        }
        if (nWhole == 0 && !dot) return false;
        if (i < n && (v.charAt(i) == 'e' || v.charAt(i) == 'E')) {
            if (!dot || nWhole == 0) return false;
            i++;
            if (i < n && (v.charAt(i) == '+' || v.charAt(i) == '-')) i++;
            int x = i;
            while (i < n && v.charAt(i) >= '0' && v.charAt(i) <= '9') i++;
            if (i == x) return false;
        }
        return i == n;
    }

    static double toNumber(String v, Kind k) {
        if (v == null || v.isEmpty()) return Missing.getValue();
        if (k == Kind.NUMERIC) {
            try { return Double.parseDouble(v); } catch (NumberFormatException e) { return Missing.getValue(); }
        }
        double d = parseDate(v, k);
        return Double.isNaN(d) ? Missing.getValue() : d;
    }

    /** Stata %tc (ms) or %td (days) value for a date text, or NaN. */
    static double parseDate(String v, Kind k) {
        try {
            if (k == Kind.DATETIME) {
                if (CTO_DT_RX.matcher(v).matches()) {
                    LocalDateTime t = LocalDateTime.parse(v, CTO_DT);
                    return t.toInstant(ZoneOffset.UTC).toEpochMilli() + TC_OFFSET_MS;
                }
                if (v.endsWith("Z") || OFFSET_RX.matcher(v).matches()) {
                    String iso = OFFSET_NOCOLON_RX.matcher(v).matches()
                            ? v.substring(0, v.length() - 2) + ":" + v.substring(v.length() - 2) : v;
                    // times with an offset are shown in UTC
                    return OffsetDateTime.parse(iso).toInstant().toEpochMilli() + TC_OFFSET_MS;
                }
                return LocalDateTime.parse(v).toInstant(ZoneOffset.UTC).toEpochMilli() + TC_OFFSET_MS;
            } else {
                LocalDate d = CTO_D_RX.matcher(v).matches() ? LocalDate.parse(v, CTO_D) : LocalDate.parse(v);
                return d.toEpochDay() + TD_OFFSET_DAYS;
            }
        } catch (DateTimeParseException | ArithmeticException e) {
            return Double.NaN;
        }
    }
}
