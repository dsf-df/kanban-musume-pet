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
}
