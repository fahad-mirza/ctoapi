package com.stata.sfi;
import java.util.*;
/** Test double: characteristics as "var[name]" -> text. */
public class Characteristic {
    public static final Map<String, String> chars = new LinkedHashMap<>();
    public static int setVariableChar(String var, String name, String v) { chars.put(var + "[" + name + "]", v); return 0; }
    public static String getVariableChar(String var, String name) { return chars.getOrDefault(var + "[" + name + "]", ""); }
    public static int setDtaChar(String name, String v) { chars.put("_dta[" + name + "]", v); return 0; }
    public static String getDtaChar(String name) { return chars.getOrDefault("_dta[" + name + "]", ""); }
}
