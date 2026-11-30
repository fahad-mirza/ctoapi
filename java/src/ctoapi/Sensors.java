package ctoapi;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Sensor streams (sensor_stream fields in SurveyCTO Collect): one row per submission with statistics.
 *
 * Each file holds one sensor of one submission: LL light (lux), SL sound level (dB), SP sound pitch
 * (Hz), MV movement (m/s2). Its name is <XX>_<uuid>_PERIOD_<seconds>.csv, and each row is one period
 * with the columns second, count (raw readings in the period), mean, min, max, sd, fieldname.
 *
 * The statistics follow SurveyCTO's own scto package (sctostreamsum and sctofunctions.do, version
 * 1.0 of 31 Jan 2019), checked against the values SurveyCTO's sensor_statistics field computed on
 * the phone in scto's test data:
 *   mean, sd, median: of the per-period means (rows with no mean left out);
 *   min, max: the lowest "min" and highest "max" of the periods (raw readings: this is what scto's
 *     code computes, although its help file describes min and max of the period means);
 *   rows: periods with a count; readings: the sum of count; period: seconds per row;
 *   quiet: share of periods with mean sound level under 25 dB; still: mean movement under
 *     0.15 m/s2; moving: over 1.5 m/s2 (scto's help says 0.25 and 2, but its code, and the
 *     phone's own figures, use 0.15 and 1.5). Shares count every period, so a period with no
 *     reading counts as "not quiet" (as SurveyCTO's figures do).
 * A submission with files of more than one period length for a sensor gets one set of variables
 * per length, with the suffix _p<seconds> (as scto does).
 */
final class Sensors {

    private Sensors() {}

    static final Map<String, String> NAMES = new LinkedHashMap<>();
    static {
        NAMES.put("LL", "light"); NAMES.put("SL", "sound"); NAMES.put("SP", "pitch"); NAMES.put("MV", "movement");
    }
    static final Map<String, String> UNITS = Map.of("LL", "lux", "SL", "dB", "SP", "Hz", "MV", "m/s2");
    static final Pattern FILE = Pattern.compile("^([A-Za-z]{2})_([0-9a-fA-F-]{36})_PERIOD_(\\d+)\\.csv$");

    /** A share of periods within a range, e.g. lit(100 750): name, bounds and whether each end is included. */
    static final class Range {
        String sensor, name; Double lo, hi; boolean loIn, hiIn;
        boolean test(double m) {
            if (lo != null && (loIn ? m < lo : m <= lo)) return false;
            if (hi != null && (hiIn ? m > hi : m >= hi)) return false;
            return true;
        }
        String describe() {
            String u = UNITS.get(sensor);
            if (lo != null && hi != null) return "between " + num(lo) + (loIn ? " (incl.)" : " (excl.)") + " and " + num(hi) + (hiIn ? " (incl.)" : " (excl.)") + " " + u;
            if (lo != null) return (loIn ? "at least " : "over ") + num(lo) + " " + u;
            return (hiIn ? "at most " : "under ") + num(hi) + " " + u;
        }
    }

    /** 12 significant digits: as precise as the readings, and short enough to be stored as a number. */
    static String num12(double v) {
        return new java.math.BigDecimal(v).round(new java.math.MathContext(12)).stripTrailingZeros().toPlainString();
    }

    static String num(double d) { return d == Math.rint(d) ? Long.toString((long) d) : Double.toString(d); }

    static String code(String s) throws ApiException {
        String u = s.trim().toUpperCase(Locale.ROOT);
        if (NAMES.containsKey(u)) return u;
        for (Map.Entry<String, String> e : NAMES.entrySet()) if (e.getValue().equalsIgnoreCase(s.trim())) return e.getKey();
        throw new ApiException("sensor " + Out.smclSafe(s) + " not known: use LL (light), SL (sound level), SP (sound pitch) or MV (movement)");
    }

    private static final Pattern RANGE = Pattern.compile("([A-Za-z_][A-Za-z0-9_]*)\\s*([\\[(])\\s*(\\S+)\\s+(\\S+?)\\s*([\\])])");

    /** ranges("LL lit(100 750) SL loud[60 ?]"): a sensor, then one or more name(min max) for it. */
    static List<Range> ranges(String spec) throws ApiException {
        List<Range> out = new ArrayList<>();
        if (spec == null || spec.trim().isEmpty()) return out;
        String s = spec.trim();
        String sensor = null;
        int i = 0;
        while (i < s.length()) {
            while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++;
            if (i >= s.length()) break;
            Matcher m = RANGE.matcher(s);
            m.region(i, s.length());
            if (m.lookingAt()) {
                if (sensor == null) throw new ApiException("ranges(): name the sensor first, e.g. ranges(LL lit(100 750))");
                Range r = new Range();
                r.sensor = sensor;
                r.name = m.group(1);
                r.loIn = m.group(2).equals("[");
                r.hiIn = m.group(5).equals("]");
                r.lo = bound(m.group(3), r.name);
                r.hi = bound(m.group(4), r.name);
                if (r.lo == null && r.hi == null) throw new ApiException("ranges(): " + r.name + " needs at least one number (? means no limit)");
                if (r.lo != null && r.hi != null && r.lo >= r.hi) throw new ApiException("ranges(): in " + r.name + " the first number must be smaller than the second");
                if (r.name.length() > 32) throw new ApiException("ranges(): the name " + r.name + " is longer than 32 characters");
                out.add(r);
                i = m.end();
                continue;
            }
            int j = i;
            while (j < s.length() && !Character.isWhitespace(s.charAt(j))) j++;
            sensor = code(s.substring(i, j));
            i = j;
        }
        return out;
    }

    static Double bound(String t, String name) throws ApiException {
        if (t.equals("?")) return null;
        try { return Double.parseDouble(t); }
        catch (NumberFormatException e) { throw new ApiException("ranges(): " + t + " in " + name + " is not a number or ?"); }
    }

    /** One file's periods. */
    static final class Stream {
        String key, sensor; int period; Path path;
        List<double[]> rows = new ArrayList<>();        // second, count, mean, min, max, sd (NaN = empty)
        List<String> fields = new ArrayList<>();
    }

    static double d(String s) {
        if (s == null || s.trim().isEmpty()) return Double.NaN;
        try { return Double.parseDouble(s.trim()); } catch (NumberFormatException e) { return Double.NaN; }
    }

    static Stream read(Fieldwork.Src src) throws ApiException {
        String fname = src.path.getFileName().toString();
        Matcher m = FILE.matcher(fname);
        if (!m.matches()) return null;
        Stream st = new Stream();
        st.sensor = m.group(1).toUpperCase(Locale.ROOT);
        st.period = Integer.parseInt(m.group(3));
        st.key = src.key.isEmpty() ? "uuid:" + m.group(2).toLowerCase(Locale.ROOT) : src.key;
        st.path = src.path;
        Table t;
        try { t = Fieldwork.read(src.path); } catch (IOException e) { return null; }
        String[] want = {"second", "count", "mean", "min", "max", "sd"};
        int[] c = new int[want.length];
        for (int k = 0; k < want.length; k++) {
            c[k] = -1;
            for (int j = 0; j < t.ncol(); j++) if (Fieldwork.squash(t.columns.get(j)).equals(want[k])) c[k] = j;
            if (c[k] < 0) throw new ApiException(0, "sensor file " + fname + " has no column " + want[k] + "; is it a SurveyCTO sensor stream file?", 610);
        }
        int cf = -1;
        for (int j = 0; j < t.ncol(); j++) if (Fieldwork.squash(t.columns.get(j)).equals("fieldname")) cf = j;
        for (int r = 0; r < t.nrow(); r++) {
            double[] v = new double[want.length];
            for (int k = 0; k < want.length; k++) v[k] = d(t.get(r, c[k]));
            st.rows.add(v);
            st.fields.add(cf < 0 ? "" : t.get(r, cf));
        }
        return st;
    }

    static double median(List<Double> x) {
        if (x.isEmpty()) return Double.NaN;
        double[] a = x.stream().mapToDouble(Double::doubleValue).toArray();
        Arrays.sort(a);
        int n = a.length;
        return n % 2 == 1 ? a[n / 2] : (a[n / 2 - 1] + a[n / 2]) / 2.0;
    }

    static double sd(List<Double> x) {
        int n = x.size();
        if (n < 2) return Double.NaN;
        double m = 0;
        for (double v : x) m += v;
        m /= n;
        double s = 0;
        for (double v : x) s += (v - m) * (v - m);
        return Math.sqrt(s / (n - 1));
    }

    /**
     * Entry "sensors": list= or dir=, quiet= still= moving= (1), ranges=, sensors= (codes for which
     * to give the basic statistics; default every sensor found), detail=1 for one row per period.
     */
    static void run(Args a) throws ApiException {
        List<Fieldwork.Src> src = Fieldwork.sources(a, "(?i)^[A-Z]{2}_.*_PERIOD_\\d+\\.csv$");
        boolean quiet = a.flag("quiet"), still = a.flag("still"), moving = a.flag("moving");
        List<Range> ranges = ranges(a.get("ranges", ""));
        Set<String> only = new LinkedHashSet<>();
        for (String w : a.words("sensors")) only.add(code(w));
        if (quiet) only.add("SL");
        if (still || moving) only.add("MV");
        for (Range r : ranges) only.add(r.sensor);
        boolean all = a.words("sensors").isEmpty();

        List<Stream> streams = new ArrayList<>();
        int skipped = 0, other = 0;
        for (Fieldwork.Src s : src) {
            Stream st = read(s);
            if (st == null) { skipped++; continue; }
            if (!NAMES.containsKey(st.sensor)) { other++; continue; }
            if (!all && !only.contains(st.sensor)) continue;
            streams.add(st);
        }
        if (quiet && streams.stream().noneMatch(x -> x.sensor.equals("SL")))
            throw new ApiException(0, "quiet needs sound level files (SL_...), and there are none", 601);
        if ((still || moving) && streams.stream().noneMatch(x -> x.sensor.equals("MV")))
            throw new ApiException(0, "still and moving need movement files (MV_...), and there are none", 601);
        for (Range r : ranges) {
            if (streams.stream().noneMatch(x -> x.sensor.equals(r.sensor)))
                throw new ApiException(0, "ranges(): " + r.name + " needs " + NAMES.get(r.sensor) + " files (" + r.sensor + "_...), and there are none", 601);
        }
        Out.local("_ctoapi_files", streams.size());
        Out.local("_ctoapi_skipped", skipped);
        if (other > 0) Out.note(Out.n(other, "file", "files") + " of a sensor ctoapi does not summarise (for example conversation, CV_) left out");

        if (a.flag("detail")) { detail(streams, quiet, still, moving, ranges); return; }

        // which sensors have more than one period length within a submission: those get _p<period>
        Map<String, Set<String>> perKey = new LinkedHashMap<>();
        Set<String> multi = new LinkedHashSet<>();
        for (Stream st : streams) {
            Set<String> s = perKey.computeIfAbsent(st.sensor + "|" + st.key, k -> new LinkedHashSet<>());
            s.add(Integer.toString(st.period));
            if (s.size() > 1) multi.add(st.sensor);
        }

        Map<String, Map<String, String>> byKey = new TreeMap<>();
        List<String> cols = new ArrayList<>(List.of("KEY"));
        Map<String, String> labels = new LinkedHashMap<>();
        labels.put("KEY", "Submission (SurveyCTO's KEY)");
        Set<String> numeric = new LinkedHashSet<>();
        for (Stream st : streams) {
            String p = NAMES.get(st.sensor);
            String sfx = multi.contains(st.sensor) ? "_p" + st.period : "";
            String what = NAMES.get(st.sensor) + (st.sensor.equals("SL") ? " level" : st.sensor.equals("SP") ? " pitch" : "");
            String unit = UNITS.get(st.sensor);
            Map<String, String> row = byKey.computeIfAbsent(st.key, k -> new LinkedHashMap<>());
            List<Double> means = new ArrayList<>();
            double lo = Double.NaN, hi = Double.NaN, readings = 0;
            int rowsWithCount = 0;
            for (double[] v : st.rows) {
                if (!Double.isNaN(v[2])) means.add(v[2]);
                if (!Double.isNaN(v[3]) && (Double.isNaN(lo) || v[3] < lo)) lo = v[3];
                if (!Double.isNaN(v[4]) && (Double.isNaN(hi) || v[4] > hi)) hi = v[4];
                if (!Double.isNaN(v[1])) { readings += v[1]; rowsWithCount++; }
            }
            double mean = means.isEmpty() ? Double.NaN : means.stream().mapToDouble(Double::doubleValue).average().orElse(Double.NaN);
            String per = " (" + Out.n(st.period, "second", "seconds") + " per row)";
            put(row, cols, labels, numeric, p + "_mean" + sfx, mean, "Average " + what + ", " + unit + per);
            put(row, cols, labels, numeric, p + "_sd" + sfx, sd(means), "Spread of " + what + " (standard deviation of the row averages)" + per);
            put(row, cols, labels, numeric, p + "_median" + sfx, median(means), "Middle " + what + " (median of the row averages)" + per);
            put(row, cols, labels, numeric, p + "_min" + sfx, lo, "Lowest single " + what + " reading, " + unit + per);
            put(row, cols, labels, numeric, p + "_max" + sfx, hi, "Highest single " + what + " reading, " + unit + per);
            put(row, cols, labels, numeric, p + "_rows" + sfx, rowsWithCount, "Rows (periods) with readings, " + what + per);
            put(row, cols, labels, numeric, p + "_readings" + sfx, readings, "Raw readings, " + what + per);
            put(row, cols, labels, numeric, p + "_period" + sfx, st.period, "Seconds per row, " + what);
            int n = st.rows.size();
            if (quiet && st.sensor.equals("SL")) put(row, cols, labels, numeric, "sound_quiet" + sfx, share(st, x -> x < 25), "Share of the interview that was quiet (sound under 25 dB)" + per);
            if (still && st.sensor.equals("MV")) put(row, cols, labels, numeric, "movement_still" + sfx, share(st, x -> x < 0.15), "Share of the interview with the device still (movement under 0.15 m/s2)" + per);
            if (moving && st.sensor.equals("MV")) put(row, cols, labels, numeric, "movement_moving" + sfx, share(st, x -> x > 1.5), "Share of the interview with the device moving (movement over 1.5 m/s2)" + per);
            for (Range r : ranges) {
                if (!r.sensor.equals(st.sensor)) continue;
                put(row, cols, labels, numeric, r.name + sfx, share(st, r::test), "Share of the interview with " + what + " " + r.describe() + per);
            }
            if (n == 0) row.putIfAbsent(p + "_rows" + sfx, "0");
        }
        List<Map<String, String>> rows = new ArrayList<>();
        for (Map.Entry<String, Map<String, String>> e : byKey.entrySet()) {
            Map<String, String> m = new LinkedHashMap<>();
            m.put("KEY", e.getKey());
            m.putAll(e.getValue());
            rows.add(m);
        }
        Fieldwork.write(cols, rows, numeric, labels);
        Out.local("_ctoapi_n", rows.size());
        Out.local("_ctoapi_sensorvars", String.join(" ", cols.subList(1, cols.size())));
    }

    interface Test { boolean ok(double mean); }

    /** Share of the file's periods whose mean passes the test; a period with no mean counts as not passing. */
    static double share(Stream st, Test t) {
        int n = st.rows.size();
        if (n == 0) return Double.NaN;
        int k = 0;
        for (double[] v : st.rows) if (!Double.isNaN(v[2]) && t.ok(v[2])) k++;
        return (double) k / n;
    }

    static void put(Map<String, String> row, List<String> cols, Map<String, String> labels, Set<String> numeric,
                    String name, double v, String label) {
        if (!cols.contains(name)) { cols.add(name); labels.put(name, label.length() > 80 ? label.substring(0, 77) + "..." : label); numeric.add(name); }
        row.put(name, Double.isNaN(v) ? "" : (v == Math.rint(v) && Math.abs(v) < 1e15 ? Long.toString((long) v) : num12(v)));
    }

    /** One row per period of every file, with the yes/no columns (what sctostreamcsv adds to each file). */
    static void detail(List<Stream> streams, boolean quiet, boolean still, boolean moving, List<Range> ranges) throws ApiException {
        List<String> cols = new ArrayList<>(List.of("KEY", "sensor", "period", "second", "count", "mean", "min", "max", "sd", "fieldname"));
        if (quiet) cols.add("quiet");
        if (still) cols.add("still");
        if (moving) cols.add("moving");
        for (Range r : ranges) if (!cols.contains(r.name)) cols.add(r.name);
        List<Map<String, String>> rows = new ArrayList<>();
        for (Stream st : streams) {
            for (int i = 0; i < st.rows.size(); i++) {
                double[] v = st.rows.get(i);
                Map<String, String> m = new LinkedHashMap<>();
                m.put("KEY", st.key);
                m.put("sensor", NAMES.get(st.sensor));
                m.put("period", Integer.toString(st.period));
                String[] nm = {"second", "count", "mean", "min", "max", "sd"};
                for (int k = 0; k < nm.length; k++) m.put(nm[k], Double.isNaN(v[k]) ? "" : num(v[k]));
                m.put("fieldname", st.fields.get(i));
                boolean has = !Double.isNaN(v[2]);
                if (quiet) m.put("quiet", st.sensor.equals("SL") ? (has && v[2] < 25 ? "1" : "0") : "");
                if (still) m.put("still", st.sensor.equals("MV") ? (has && v[2] < 0.15 ? "1" : "0") : "");
                if (moving) m.put("moving", st.sensor.equals("MV") ? (has && v[2] > 1.5 ? "1" : "0") : "");
                for (Range r : ranges) if (r.sensor.equals(st.sensor)) m.put(r.name, has && r.test(v[2]) ? "1" : "0");
                rows.add(m);
            }
        }
        Set<String> numeric = new LinkedHashSet<>(cols);
        numeric.removeAll(List.of("KEY", "sensor", "fieldname"));
        Map<String, String> labels = new LinkedHashMap<>();
        labels.put("KEY", "Submission (SurveyCTO's KEY)");
        labels.put("sensor", "Sensor");
        labels.put("period", "Seconds per row");
        labels.put("second", "Seconds into the interview");
        labels.put("count", "Raw readings in this row");
        labels.put("mean", "Average reading in this row");
        labels.put("fieldname", "Question on screen");
        Fieldwork.write(cols, rows, numeric, labels);
        Out.local("_ctoapi_n", rows.size());
    }
}
