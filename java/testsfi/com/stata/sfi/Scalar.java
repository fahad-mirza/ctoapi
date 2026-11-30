package com.stata.sfi;
import java.util.*;
public final class Scalar { public static final Map<String,String> strings = new HashMap<>();
  public static String getString(String n) { return strings.get(n); }
  public static int setString(String n, String v) { strings.put(n, v); return 0; } }
