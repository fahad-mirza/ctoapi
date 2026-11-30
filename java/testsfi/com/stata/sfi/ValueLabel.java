package com.stata.sfi;
import java.util.*;
/** Test double: value labels by name, and which label each variable uses. */
public final class ValueLabel {
    public static final Map<String, TreeMap<Integer, String>> labels = new LinkedHashMap<>();
    public static final Map<Integer, String> attached = new HashMap<>();
    public static int createLabel(String n) { labels.put(n, new TreeMap<>()); return 0; }
    public static int removeLabel(String n) { labels.remove(n); return 0; }
    public static String[] getNames() { return labels.keySet().toArray(new String[0]); }
    public static int setLabelValue(String n, int v, String l) { labels.computeIfAbsent(n, k -> new TreeMap<>()).put(v, l); return 0; }
    public static int setVarValueLabel(int v, String n) { attached.put(v, n); return 0; }
    public static String getVarValueLabel(int v) { return attached.getOrDefault(v, ""); }
    public static String getLabel(String n, double d) { return getLabel(n, (int) d); }
    public static String getLabel(String n, int v) { TreeMap<Integer, String> m = labels.get(n); String l = m == null ? null : m.get(v); return l == null ? "" : l; }
}
