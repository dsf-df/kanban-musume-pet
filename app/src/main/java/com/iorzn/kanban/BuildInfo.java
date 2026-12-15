package com.iorzn.kanban;

import android.content.Context;

final class BuildInfo {
  private BuildInfo() {}
  @SuppressWarnings("deprecation")
  static int code(Context c) {
    try { android.content.pm.PackageInfo i = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
      return android.os.Build.VERSION.SDK_INT >= 28 ? (int) i.getLongVersionCode() : i.versionCode; } catch (Exception e) { return 0; }
  }
  static String name(Context c) {
    try { return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName; } catch (Exception e) { return ""; }
  }
}
