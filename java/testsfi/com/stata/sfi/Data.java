package com.stata.sfi;
import java.util.*;
/** Test double for Stata's Data class: an in-memory dataset. */
public final class Data {
    public static final List<String> names = new ArrayList<>();
    public static final List<Object[]> cols = new ArrayList<>();   // String[] or double[]
    public static final List<String> formats = new ArrayList<>(), labels = new ArrayList<>(), types = new ArrayList<>();
    public static long nobs = 0;
    public static void clear() { names.clear(); cols.clear(); formats.clear(); labels.clear(); types.clear(); nobs = 0; }
    public static int setObsTotal(long n) {
        for (int i = 0; i < cols.size(); i++) { cols.set(i, grow(cols.get(i), n, types.get(i))); }
        nobs = n; return 0;
    }
    static Object[] grow(Object[] a, long n, String t) {
        Object[] b = new Object[(int) n];
        for (int i = 0; i < b.length; i++) b[i] = i < a.length ? a[i] : (t.equals("double") ? (Object) Missing.getValue() : "");
        return b;
    }
    private static int add(String n, String t) {
        if (names.contains(n)) return 110;
        if (!n.matches("[\\p{L}_][\\p{L}\\p{M}\\p{Nd}_]*") || n.codePointCount(0, n.length()) > 32) return 198;   // as Stata 19.5 accepts
        names.add(n); types.add(t); formats.add(t.equals("double") ? "%10.0g" : "%s"); labels.add("");
        Object[] c = new Object[(int) nobs];
        for (int i = 0; i < c.length; i++) c[i] = t.equals("double") ? (Object) Missing.getValue() : "";
        cols.add(c); return 0;
    }
    public static int addVarDouble(String n) { return add(n, "double"); }
    public static int addVarStr(String n, int w) { if (w < 1 || w > 2045) return 198; return add(n, "str" + w); }
    public static int addVarStrL(String n) { return add(n, "strL"); }
    public static int getVarIndex(String n) { int i = names.indexOf(n); return i < 0 ? -1 : i + 1; }
    public static int storeNum(int v, long o, double d) { cols.get(v - 1)[(int) o - 1] = d; return 0; }
    public static int storeStr(int v, long o, String s) {
        String t = types.get(v - 1);
        if (t.startsWith("str") && !t.equals("strL")) {
            int w = Integer.parseInt(t.substring(3));
            if (s.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > w) throw new IllegalStateException("string too wide for " + t);
        }
        cols.get(v - 1)[(int) o - 1] = s; return 0;
    }
    public static String getStr(int v, long o) { return (String) cols.get(v - 1)[(int) o - 1]; }
    public static double getNum(int v, long o) { return (Double) cols.get(v - 1)[(int) o - 1]; }
    public static long getObsTotal() { return nobs; }
    public static boolean isVarTypeString(int v) { return types.get(v - 1).startsWith("str"); }
    public static int setVarFormat(int v, String f) { formats.set(v - 1, f); return 0; }
    public static String getVarFormat(int v) { String f = formats.get(v - 1); return f == null ? "" : f; }
    public static int setVarLabel(int v, String l) { labels.set(v - 1, l); return 0; }
    public static int getVarCount() { return names.size(); }
    public static String getVarName(int v) { return names.get(v - 1); }
    public static String getVarLabel(int v) { return labels.get(v - 1); }
    public static Object val(String var, int obs) { return cols.get(names.indexOf(var))[obs - 1]; }
}
