package com.iorzn.kanban;

import android.app.ActivityOptions;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Rect;
import android.os.Build;
import android.provider.Settings;
import android.util.DisplayMetrics;

import java.lang.reflect.Method;

/** Launching the official apps: plain, voice entry, or in a small freeform window when the device supports it. */
public final class Launch {
  public static boolean installed(Context c, String pkg) {
    if (pkg == null || pkg.isEmpty()) return false;
    try { c.getPackageManager().getPackageInfo(pkg, 0); return true; } catch (Exception e) { return false; }
  }
  public static boolean freeformSupported(Context c) {
    PackageManager pm = c.getPackageManager();
    boolean f = pm.hasSystemFeature("android.software.freeform_window_management");
    try { f = f || Settings.Global.getInt(c.getContentResolver(), "enable_freeform_support", 0) != 0; } catch (Exception ignored) {}
    try { f = f || Settings.Global.getInt(c.getContentResolver(), "force_resizable_activities", 0) != 0; } catch (Exception ignored) {}
    return f;
  }
  /** "直接打开 App": try a voice / assistant entry first, else the normal launcher activity. */
  public static boolean openApp(Context c, String pkg, boolean voice) {
    if (voice) {
      String[] actions = {"android.intent.action.VOICE_ASSIST", "android.intent.action.ASSIST", "android.intent.action.VOICE_COMMAND"};
      for (String a : actions) {
        Intent i = new Intent(a).setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (i.resolveActivity(c.getPackageManager()) != null) { try { c.startActivity(i); return true; } catch (Exception ignored) {} }
      }
    }
    Intent i = c.getPackageManager().getLaunchIntentForPackage(pkg);
    if (i == null) return false;
    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    try { c.startActivity(i); return true; } catch (Exception e) { return false; }
  }
  /** Web version of an official app, used when the app isn't installed or can't be started. */
  public static String webUrl(String pkg) {
    if (pkg == null) return null;
    switch (pkg) {
      case "com.openai.chatgpt": return "https://chatgpt.com";
      case "com.google.android.apps.bard": return "https://gemini.google.com";
      case "ai.x.grok": return "https://grok.com";
      case "com.anthropic.claude": return "https://claude.ai";
      case "com.facebook.aura": return "https://meta.ai";
      default: return null;
    }
  }
  public static final int OPENED_APP = 0, OPENED_WEB = 1, FAILED = -1;
  /**
   * Long-press (3 s) open: the app's normal launcher activity if installed; otherwise (or if that fails) its web page.
   * v1.6.0 tried ASSIST / VOICE_ASSIST entries first; ChatGPT answers those but shows nothing, so that is now opt-in (voice=true).
   */
  public static int openOrWeb(Context c, String pkg, boolean voice) {
    if (installed(c, pkg)) {
      if (voice && openVoice(c, pkg)) return OPENED_APP;
      Intent i = c.getPackageManager().getLaunchIntentForPackage(pkg);
      if (i != null) { i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED); try { c.startActivity(i); return OPENED_APP; } catch (Exception ignored) {} }
    }
    String u = webUrl(pkg);
    if (u != null) {
      try { c.startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(u)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return OPENED_WEB; } catch (Exception ignored) {}
    }
    return FAILED;
  }
  private static boolean openVoice(Context c, String pkg) {
    for (String a : new String[]{"android.intent.action.VOICE_ASSIST", "android.intent.action.ASSIST", "android.intent.action.VOICE_COMMAND"}) {
      Intent i = new Intent(a).setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
      if (i.resolveActivity(c.getPackageManager()) != null) { try { c.startActivity(i); return true; } catch (Exception ignored) {} }
    }
    return false;
  }
  /** Launch for the free (simulated) mode. Returns true if a small window was requested. */
  public static boolean openForDrive(Context c, String pkg, boolean preferSmall) {
    Intent i = c.getPackageManager().getLaunchIntentForPackage(pkg);
    if (i == null) return false;
    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    if (preferSmall && Build.VERSION.SDK_INT >= 24 && freeformSupported(c)) {
      try {
        DisplayMetrics dm = c.getResources().getDisplayMetrics();
        int w = (int) (dm.widthPixels * 0.55f), h = (int) (dm.heightPixels * 0.42f);
        Rect r = new Rect(dm.widthPixels - w - 8, dm.heightPixels - h - 120, dm.widthPixels - 8, dm.heightPixels - 120);
        ActivityOptions o = ActivityOptions.makeBasic();
        o.setLaunchBounds(r);
        try { Method m = ActivityOptions.class.getMethod("setLaunchWindowingMode", int.class); m.invoke(o, 5); } catch (Throwable ignored) {}
        Intent j = new Intent(i).addFlags(Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT);
        c.startActivity(j, o.toBundle());
        return true;
      } catch (Throwable ignored) {}
    }
    c.startActivity(i);
    return false;
  }
  public static void openPkg(Context c, String pkg) {
    Intent i = c.getPackageManager().getLaunchIntentForPackage(pkg);
    if (i != null) { i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); try { c.startActivity(i); } catch (Exception ignored) {} }
  }

  /** 代理模式 open_app: package name, or fuzzy match against launcher labels. */
  public static String findPkg(Context c, String q) {
    if (q == null) return null; q = q.trim(); if (q.isEmpty()) return null;
    if (q.contains(".") && installed(c, q) && c.getPackageManager().getLaunchIntentForPackage(q) != null) return q;
    PackageManager pm = c.getPackageManager();
    Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
    java.util.List<android.content.pm.ResolveInfo> l = pm.queryIntentActivities(i, 0);
    String n = q.toLowerCase(java.util.Locale.ROOT).replace(" ", "");
    String contains = null, rev = null;
    for (android.content.pm.ResolveInfo r : l) {
      String pkg = r.activityInfo.packageName;
      String lab = String.valueOf(r.loadLabel(pm)).toLowerCase(java.util.Locale.ROOT).replace(" ", "");
      if (lab.equals(n) || pkg.equalsIgnoreCase(q)) return pkg;
      if (contains == null && !lab.isEmpty() && lab.contains(n)) contains = pkg;
      if (rev == null && lab.length() >= 2 && n.contains(lab)) rev = pkg;
    }
    if (contains != null) return contains;
    if (rev != null) return rev;
    String[][] alias = {{"设置", "com.android.settings"}, {"settings", "com.android.settings"}, {"chrome", "com.android.chrome"}, {"浏览器", "com.android.chrome"},
        {"微信", "com.tencent.mm"}, {"qq", "com.tencent.mobileqq"}, {"支付宝", "com.eg.android.AlipayGphone"}, {"淘宝", "com.taobao.taobao"},
        {"小红书", "com.xingin.xhs"}, {"抖音", "com.ss.android.ugc.aweme"}, {"b站", "tv.danmaku.bili"}, {"哔哩哔哩", "tv.danmaku.bili"},
        {"chatgpt", "com.openai.chatgpt"}, {"gemini", "com.google.android.apps.bard"}, {"x", "com.twitter.android"}, {"twitter", "com.twitter.android"}};
    for (String[] a : alias) if (n.equals(a[0]) && installed(c, a[1])) return a[1];
    return null;
  }
}
