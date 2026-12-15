package com.iorzn.kanban;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.widget.Toast;

import java.nio.charset.StandardCharsets;

/** Update check against blog.iorzn.com/kanban/version.json: on launch at most once a day (switchable), or by hand. */
public final class Updater {
  private Updater() {}
  static boolean autoOn(Context c) { return new Store(c).sp().getBoolean("upd_auto", true); }

  public static void checkOnLaunch(Activity a) {
    SharedPreferences sp = new Store(a).sp();
    if (!autoOn(a) || !UpdateCore.due(sp.getLong("upd_last", 0), System.currentTimeMillis())) return;
    check(a, false);
  }

  public static void check(final Activity a, final boolean manual) {
    final Context c = a.getApplicationContext();
    new Thread(() -> {
      try {
        long now = System.currentTimeMillis();
        String q = manual ? String.valueOf(now / 60000L) : String.valueOf(now / UpdateCore.DAY);
        UpdateCore u = UpdateCore.parse(new String(Net.get(UpdateCore.URL + "?v=" + q, 16 * 1024), StandardCharsets.UTF_8));
        SharedPreferences sp = new Store(c).sp(); sp.edit().putLong("upd_last", now).apply();
        int skip = manual ? -1 : sp.getInt("upd_skip", -1);
        boolean newer = u.newerThan(BuildInfo.code(c), skip);
        a.runOnUiThread(() -> {
          if (a.isFinishing()) return;
          if (newer) show(a, u);
          else if (manual) Toast.makeText(a, "已经是最新版（" + BuildInfo.name(c) + "）", Toast.LENGTH_SHORT).show();
        });
      } catch (Exception e) {
        if (manual) a.runOnUiThread(() -> Toast.makeText(a, "检查更新失败：" + e.getMessage(), Toast.LENGTH_SHORT).show());
      }
    }, "update").start();
  }

  private static void show(Activity a, UpdateCore u) {
    new AlertDialog.Builder(a).setTitle("🎉 看板娘有新版本 " + u.versionName)
      .setMessage((u.changelog.isEmpty() ? "" : u.changelog + "\n\n") + "当前版本：" + BuildInfo.name(a) + "。下载后直接安装即可覆盖升级，设置不会丢。")
      .setPositiveButton("下载新版", (d, w) -> { try { a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(u.apk))); } catch (Exception ignored) {} })
      .setNeutralButton("跳过这个版本", (d, w) -> new Store(a).sp().edit().putInt("upd_skip", u.versionCode).apply())
      .setNegativeButton("以后再说", null).show();
  }
}
