package ctoapi;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

/**
 * Arguments from the ado-file, passed to javacall as "key=value" strings.
 * Repeated keys are allowed (e.g. several filter= arguments).
 */
public final class Args {

    private final LinkedHashMap<String, List<String>> map = new LinkedHashMap<>();

    public Args(String[] args) {
        if (args == null) return;
        for (String a : args) {
            if (a == null) continue;
            int eq = a.indexOf('=');
            String k = eq < 0 ? a : a.substring(0, eq);
            String v = eq < 0 ? "1" : a.substring(eq + 1);
            // "scalar:password=NAME": the value is in the Stata string scalar NAME. Passwords and tokens
            // travel this way, because text that passes through Stata's macros can lose a dollar sign
            // or a left quote. The scalar is emptied as soon as it has been read.
            if (k.trim().toLowerCase().startsWith("scalar:")) {
                k = k.trim().substring(7);
                String name = v.trim();
                String held = com.stata.sfi.Scalar.getString(name);
                v = held == null ? "" : held;
                com.stata.sfi.Scalar.setString(name, "");
            }
            map.computeIfAbsent(k.trim().toLowerCase(), x -> new ArrayList<>()).add(v);
        }
    }

    public boolean has(String k) {
        List<String> l = map.get(k);
        return l != null && !l.isEmpty() && !l.get(0).isEmpty();
    }

    public String get(String k) { return get(k, null); }

    public String get(String k, String dflt) {
        List<String> l = map.get(k);
        return (l == null || l.isEmpty() || l.get(0).isEmpty()) ? dflt : l.get(0);
    }

    public String need(String k, String what) throws ApiException {
        String v = get(k);
        if (v == null) throw new ApiException(what + " is required");
        return v;
    }

    public List<String> all(String k) {
        List<String> l = map.get(k);
        List<String> out = new ArrayList<>();
        if (l != null) for (String s : l) if (!s.isEmpty()) out.add(s);
        return out;
    }

    /** Space-separated list in one argument (Stata namelist). */
    public List<String> words(String k) {
        List<String> out = new ArrayList<>();
        String v = get(k);
        if (v == null) return out;
        for (String w : v.trim().split("\\s+")) if (!w.isEmpty()) out.add(w);
        return out;
    }

    public boolean flag(String k) {
        String v = get(k);
        return v != null && !(v.equals("0") || v.equalsIgnoreCase("false") || v.equalsIgnoreCase("no"));
    }

    public int integer(String k, int dflt) throws ApiException {
        String v = get(k);
        if (v == null) return dflt;
        try { return Integer.parseInt(v.trim()); }
        catch (NumberFormatException e) { throw new ApiException(k + "() must be a whole number"); }
    }

    /** A whole number typed by the user, as a JSON number: anything else is refused, never sent as it is. */
    static Json.Num wholeNumber(String v, String what) throws ApiException {
        String t = v == null ? "" : v.trim();
        if (!t.matches("-?\\d{1,18}")) throw new ApiException(what + " must be a whole number, not " + Out.smclSafe(t));
        return new Json.Num(t);
    }
}
