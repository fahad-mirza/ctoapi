package com.stata.sfi;
import java.util.*;
public final class Macro { public static final Map<String,String> locals = new HashMap<>();
  public static int setLocal(String n, String v) { locals.put(n, v); return 0; }
  public static String getLocal(String n) { return locals.get(n); } }
