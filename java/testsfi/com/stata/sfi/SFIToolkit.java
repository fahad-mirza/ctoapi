package com.stata.sfi;
public final class SFIToolkit {
  public static final StringBuilder log = new StringBuilder();
  public static void displayln(String s) { log.append(s).append('\n'); System.out.println(s); }
  public static void errorln(String s) { log.append(s).append('\n'); System.out.println("ERR " + s); }
  public static int pollnow() { return 0; }
  public static void loadStataProxySettings() { } }
