package ctoapi;

import com.stata.sfi.Characteristic;
import com.stata.sfi.Data;
import com.stata.sfi.Missing;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Local times: new variables next to the UTC ones (timezone() on data and sync, and ctoapi rezone).
 *
 * SurveyCTO's API gives every time in UTC; ctoapi keeps those as they are and adds
 * var_local = the same moment on the clock of the chosen time zone. The zone is
 *   - a name such as Africa/Nairobi (its daylight-saving rules are applied, moment by moment),
 *   - a fixed offset such as +3 or -4:30 (no daylight saving), or
 *   - a variable holding the device's own clock as text, e.g. a calculate field
 *     format-date-time(${starttime}, '%Y-%b-%e %H:%M:%S'): its gap to starttime is the offset of
 *     that submission, rounded to the nearest quarter-hour (all real time zones are whole
 *     quarter-hours; the few seconds between the two clock readings are not part of the zone).
 * Time-only answers ("2:50:15 AM", stored in UTC by SurveyCTO) become "HH:MM:SS" text on the local
 * clock; the date they belong to is taken from a reference time (SubmissionDate), and answers that
 * move to the day before or after are counted.
 *
 * ctoapi rezone, from(zone) to(zone) uses the same code for data on another clock (console exports).
 */
final class Rezone {

    private Rezone() {}

    static final long TC = StataData.TC_OFFSET_MS;

    /** A time zone as the user gave it. */
    static final class Zone {
        final String text;      // as shown in labels: "Africa/Nairobi", "UTC+05:30"
        final ZoneId id;
        Zone(String text, ZoneId id) { this.text = text; this.id = id; }
        /** Offset in milliseconds at a moment (ms since 1970). */
        long offsetMs(long epochMs) {
            return id.getRules().getOffset(Instant.ofEpochMilli(epochMs)).getTotalSeconds() * 1000L;
        }
    }

    private static final Pattern OFFSET =
            Pattern.compile("^(?:UTC|GMT)?\\s*([+-])\\s*(\\d{1,2})(?::?(\\d{2}))?$", Pattern.CASE_INSENSITIVE);

    static Zone zone(String s) throws ApiException {
        String t = s == null ? "" : s.trim();
        if (t.isEmpty()) throw new ApiException("give a time zone, e.g. Africa/Nairobi or +3");
        if (t.equalsIgnoreCase("UTC") || t.equalsIgnoreCase("GMT") || t.equals("0") || t.equals("+0")) return new Zone("UTC", ZoneOffset.UTC);
        Matcher m = OFFSET.matcher(t);
        if (m.matches()) {
            int h = Integer.parseInt(m.group(2));
            int mi = m.group(3) == null ? 0 : Integer.parseInt(m.group(3));
            if (h > 14 || mi > 59) throw new ApiException("time zone offset " + t + " is out of range (from -12:00 to +14:00)");
            int sign = m.group(1).equals("-") ? -1 : 1;
            ZoneOffset off = ZoneOffset.ofHoursMinutes(sign * h, sign * mi);
            return new Zone("UTC" + (off.getTotalSeconds() == 0 ? "" : off.getId()), off);
        }
        try {
            return new Zone(t, ZoneId.of(t));
        } catch (DateTimeException e) {
            throw new ApiException("time zone " + Out.smclSafe(t) + " is not known; use a name such as Africa/Nairobi,"
                    + " Asia/Kolkata or America/New_York (the list is at https://en.wikipedia.org/wiki/List_of_tz_database_time_zones),"
                    + " or an offset from UTC such as +3 or -4:30");
        }
    }

    // the device's clock as text: SurveyCTO's format-date-time() output and a few common forms
    private static final DateTimeFormatter[] LOCAL_TEXT = {
        new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("yyyy-MMM-d H:mm:ss").toFormatter(Locale.ENGLISH),
        new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("yyyy-MM-dd H:mm:ss").toFormatter(Locale.ENGLISH),
        new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("yyyy-MM-dd'T'H:mm:ss").toFormatter(Locale.ENGLISH),
        new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("MMM d, yyyy h:mm:ss a").toFormatter(Locale.US),
    };

    static LocalDateTime localText(String s) {
        if (s == null) return null;
        String t = s.trim().replaceAll("\\s+", " ").replace("- ", "-");
        for (DateTimeFormatter f : LOCAL_TEXT) {
            try { return LocalDateTime.parse(t, f); } catch (DateTimeParseException ignored) { }
        }
        return null;
    }

    private static final Pattern TIME12 = Pattern.compile("^(\\d{1,2}):(\\d{2})(?::(\\d{2}))?\\s*([AaPp])\\.?[Mm]\\.?$");
    private static final Pattern TIME24 = Pattern.compile("^(\\d{1,2}):(\\d{2})(?::(\\d{2}))?$");

    /** Seconds after midnight for a time-only answer, or -1. */
    static int timeOfDay(String s) {
        if (s == null) return -1;
        String t = s.trim();
        Matcher m = TIME12.matcher(t);
        if (m.matches()) {
            int h = Integer.parseInt(m.group(1)), mi = Integer.parseInt(m.group(2));
            int se = m.group(3) == null ? 0 : Integer.parseInt(m.group(3));
            if (h < 1 || h > 12 || mi > 59 || se > 59) return -1;
            boolean pm = Character.toUpperCase(m.group(4).charAt(0)) == 'P';
            h = h % 12 + (pm ? 12 : 0);
            return h * 3600 + mi * 60 + se;
        }
        m = TIME24.matcher(t);
        if (m.matches()) {
            int h = Integer.parseInt(m.group(1)), mi = Integer.parseInt(m.group(2));
            int se = m.group(3) == null ? 0 : Integer.parseInt(m.group(3));
            if (h > 23 || mi > 59 || se > 59) return -1;
            return h * 3600 + mi * 60 + se;
        }
        return -1;
    }

    static String hms(int secs) {
        return String.format(Locale.ROOT, "%02d:%02d:%02d", secs / 3600, (secs / 60) % 60, secs % 60);
    }

    /** A new variable's name: base + suffix, the base shortened so the whole fits Stata's 32 characters. */
    static String newName(String base, String suffix) {
        int room = 32 - suffix.length();
        String b = base.length() > room ? base.substring(0, room) : base;
        return b + suffix;
    }

    /**
     * Entry "rezone": vars=%tc variables, timevars=time-only text variables, zone=... or
     * zonevar=... (with startvar=), from= (the clock the data is on; default UTC), suffix=, ref=
     * (reference time for time-only answers), replace=1.
     */
    static void run(Args a) throws ApiException {
        List<String> vars = a.words("vars");
        List<String> timevars = a.words("timevars");
        String suffix = a.get("suffix", "_local");
        boolean replace = a.flag("replace");
        Zone from = zone(a.get("from", "UTC"));
        Zone to = a.has("zone") ? zone(a.get("zone")) : null;
        String zoneVar = a.get("zonevar", "");
        if (to == null && zoneVar.isEmpty()) throw new ApiException("give the time zone: timezone(name or offset) or timezone(variable)");
        long n = Data.getObsTotal();

        // per-submission offsets from the device's own clock
        long[] obsOffset = null;           // ms to add to UTC, per observation (Long.MIN_VALUE = unknown)
        int flagged = 0, unread = 0, zeroes = 0, known = 0;
        List<Long> flaggedRows = new ArrayList<>();
        if (!zoneVar.isEmpty()) {
            int zv = Data.getVarIndex(zoneVar);
            if (zv < 1 || !Data.isVarTypeString(zv)) throw new ApiException(0, "variable " + zoneVar + " (the device's own clock, as text) not found or not text", 111);
            String startVar = a.get("startvar", "starttime");
            int sv = Data.getVarIndex(startVar);
            if (sv < 1 || Data.isVarTypeString(sv)) throw new ApiException(0, "variable " + startVar + " (the start time in UTC, %tc) not found; it is needed with timezone(" + zoneVar + ")", 111);
            obsOffset = new long[(int) n];
            for (long r = 1; r <= n; r++) {
                obsOffset[(int) r - 1] = Long.MIN_VALUE;
                String txt = Data.getStr(zv, r);
                double st = Data.getNum(sv, r);
                if (txt == null || txt.trim().isEmpty() || Missing.isMissing(st)) continue;
                LocalDateTime loc = localText(txt);
                if (loc == null) { unread++; continue; }
                long locMs = loc.toInstant(ZoneOffset.UTC).toEpochMilli();
                long utcMs = (long) st - TC;
                double offMin = (locMs - utcMs) / 60000.0;
                long q = Math.round(offMin / 15.0) * 15;
                double residualSec = Math.abs(offMin - q) * 60;
                if (residualSec > 60) { flagged++; if (flaggedRows.size() < 20) flaggedRows.add(r); }
                if (q < -12 * 60 || q > 14 * 60) { unread++; continue; }
                obsOffset[(int) r - 1] = q * 60000L;
                known++;
                if (q == 0) zeroes++;
            }
            // tz_offset: hours ahead of UTC, per submission
            String ov = newName("tz_offset", "");
            int oi = Data.getVarIndex(ov);
            if (oi > 0 && !replace) throw new ApiException(0, "variable " + ov + " already exists; add replace to overwrite it", 110);
            if (oi > 0 && Data.isVarTypeString(oi)) throw new ApiException(0, "variable " + ov + " exists and holds text; rename or drop it first", 110);
            if (oi < 1) { if (Data.addVarDouble(ov) != 0) throw new ApiException(0, "could not create " + ov, 900); oi = Data.getVarIndex(ov); }
            for (long r = 1; r <= n; r++) {
                long o = obsOffset[(int) r - 1];
                Data.storeNum(oi, r, o == Long.MIN_VALUE ? Missing.getValue() : o / 3600000.0);
            }
            Data.setVarLabel(oi, "Hours ahead of UTC on the device (from " + zoneVar + ")");
        }

        String zoneText = to != null ? to.text : "device clock from " + zoneVar;
        List<String> made = new ArrayList<>();
        // ---------------------------------------------------------------- date-time variables
        for (String v : vars) {
            int vi = Data.getVarIndex(v);
            if (vi < 1 || Data.isVarTypeString(vi)) throw new ApiException(0, "variable " + v + " is not a date-time (%tc) variable", 109);
            String nv = newName(v, suffix);
            int ni = Data.getVarIndex(nv);
            if (ni > 0 && !replace) throw new ApiException(0, "variable " + nv + " already exists; add replace to overwrite it", 110);
            if (ni > 0 && Data.isVarTypeString(ni)) throw new ApiException(0, "variable " + nv + " exists and holds text, so it cannot take a date and time; rename or drop it first", 110);
            if (ni < 1) { if (Data.addVarDouble(nv) != 0) throw new ApiException(0, "could not create " + nv, 900); ni = Data.getVarIndex(nv); }
            for (long r = 1; r <= n; r++) {
                double x = Data.getNum(vi, r);
                if (Missing.isMissing(x)) { Data.storeNum(ni, r, Missing.getValue()); continue; }
                long ms = (long) x - TC;                            // on the "from" clock
                long utc = ms - from.offsetMs(ms - from.offsetMs(ms));   // to UTC (offset looked up at that moment)
                long add;
                if (obsOffset != null) {
                    long o = obsOffset[(int) r - 1];
                    if (o == Long.MIN_VALUE) { Data.storeNum(ni, r, Missing.getValue()); continue; }
                    add = o;
                } else add = to.offsetMs(utc);
                Data.storeNum(ni, r, (double) (utc + add + TC));
            }
            Data.setVarFormat(ni, "%tc");
            Data.setVarLabel(ni, label(Data.getVarLabel(vi), v, zoneText));
            Characteristic.setVariableChar(nv, "ctoapi_timezone", zoneText);
            Characteristic.setVariableChar(nv, "ctoapi_from", v);
            made.add(nv);
        }

        // ---------------------------------------------------------------- time-only answers
        int earlier = 0, later = 0, badTimes = 0;
        String refVar = a.get("ref", "");
        int ri = refVar.isEmpty() ? -1 : Data.getVarIndex(refVar);
        for (String v : timevars) {
            int vi = Data.getVarIndex(v);
            if (vi < 1 || !Data.isVarTypeString(vi)) throw new ApiException(0, "variable " + v + " is not a time-only answer (text such as 2:50:15 AM)", 109);
            String nv = newName(v, suffix);
            int ni = Data.getVarIndex(nv);
            if (ni > 0 && !replace) throw new ApiException(0, "variable " + nv + " already exists; add replace to overwrite it", 110);
            if (ni > 0 && !Data.isVarTypeString(ni)) throw new ApiException(0, "variable " + nv + " exists and holds numbers, so it cannot take a time as text; rename or drop it first", 110);
            if (ni < 1) { if (Data.addVarStr(nv, 8) != 0) throw new ApiException(0, "could not create " + nv, 900); ni = Data.getVarIndex(nv); }
            for (long r = 1; r <= n; r++) {
                String s = Data.getStr(vi, r);
                if (s == null || s.trim().isEmpty()) { Data.storeStr(ni, r, ""); continue; }
                int tod = timeOfDay(s);
                if (tod < 0) { badTimes++; Data.storeStr(ni, r, ""); continue; }
                // the moment the answer stands for: its time of day on the date of the reference time
                long refMs = System.currentTimeMillis();
                if (ri > 0) {
                    double x = Data.getNum(ri, r);
                    if (!Missing.isMissing(x)) refMs = (long) x - TC;
                }
                long dayStart = Math.floorDiv(refMs, 86400000L) * 86400000L;
                long ms = dayStart + tod * 1000L;                  // on the "from" clock
                long utc = ms - from.offsetMs(ms);
                long add;
                if (obsOffset != null) {
                    long o = obsOffset[(int) r - 1];
                    if (o == Long.MIN_VALUE) { Data.storeStr(ni, r, ""); continue; }
                    add = o;
                } else add = to.offsetMs(utc);
                long shift = utc - ms + add;                        // total shift in ms
                long localSec = tod + shift / 1000;
                if (localSec < 0) earlier++;
                else if (localSec >= 86400) later++;
                Data.storeStr(ni, r, hms((int) Math.floorMod(localSec, 86400L)));
            }
            Data.setVarLabel(ni, label(Data.getVarLabel(vi), v, zoneText));
            Characteristic.setVariableChar(nv, "ctoapi_timezone", zoneText);
            Characteristic.setVariableChar(nv, "ctoapi_from", v);
            made.add(nv);
        }

        Out.local("_ctoapi_tzvars", String.join(" ", made));
        Out.local("_ctoapi_timezone", zoneText);
        Out.local("_ctoapi_n_earlier", earlier);
        Out.local("_ctoapi_n_later", later);
        if (obsOffset != null) {
            Out.local("_ctoapi_n_clockwrong", flagged);
            Out.local("_ctoapi_n_unread", unread);
        }
        if (a.flag("quietly")) return;
        if (!made.isEmpty()) {
            boolean fromUtc = "UTC".equals(from.text);
            boolean toUtc = to != null && "UTC".equals(to.text);
            String what = fromUtc ? " added in local time, " + Out.smclSafe(zoneText)
                    : (toUtc ? " added in UTC" : " added on the " + Out.smclSafe(zoneText) + " clock") + ", converted from " + Out.smclSafe(from.text);
            Out.line("{txt}(" + Out.n(made.size(), "variable", "variables") + what + ": "
                    + Out.smclSafe(String.join(" ", made)) + (fromUtc ? "; the UTC originals are kept)" : "; the originals are kept)"));
        }
        if (earlier + later > 0) {
            Out.note(Out.n(earlier + later, "time-only answer", "time-only answers") + " moved to "
                    + (later == 0 ? "the day before" : earlier == 0 ? "the day after" : "the day before or after")
                    + " on the local clock (a time-only answer has no date of its own)");
        }
        if (badTimes > 0) Out.note(Out.n(badTimes, "time-only answer", "time-only answers") + " could not be read as a time and were left empty");
        if (obsOffset != null) {
            if (known > 0 && zeroes == known)
                Out.note(zoneVar + " gives UTC for every submission, so the local times equal UTC. SurveyCTO's web forms work in UTC"
                        + " here; use a time zone name such as timezone(Africa/Nairobi) instead");
            if (flagged > 0)
                Out.note(Out.n(flagged, "submission's", "submissions'") + " device clock looks wrong (its time is not a whole quarter-hour"
                        + " away from UTC); the nearest real time zone was used. Rows: " + joinRows(flaggedRows) + (flagged > flaggedRows.size() ? ", ..." : ""));
            if (unread > 0) Out.note(Out.n(unread, "value", "values") + " of " + zoneVar + " could not be read as a date and time; those local times are empty");
        }
    }

    private static String joinRows(List<Long> rows) {
        StringBuilder b = new StringBuilder();
        for (Long r : rows) { if (b.length() > 0) b.append(", "); b.append(r); }
        return b.toString();
    }

    static String label(String old, String var, String zone) {
        String base = old == null || old.isEmpty() ? var : old;
        String l = base + " (local time, " + zone + ")";
        return l.length() > 80 ? l.substring(0, 77) + "..." : l;
    }
}
