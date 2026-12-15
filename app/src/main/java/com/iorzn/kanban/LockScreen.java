package com.iorzn.kanban;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.app.WallpaperManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Build;
import android.util.DisplayMetrics;
import android.view.WindowManager;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Lock screen: rotating lock wallpaper (WallpaperManager FLAG_LOCK, inexact AlarmManager) — default off. */
public final class LockScreen {
  public static final String ACTION_WALL = "com.iorzn.kanban.LOCK_WALL";
  private LockScreen() {}

  static SharedPreferences sp(Context c) { return new Store(c).sp(); }
  public static boolean wallOn(Context c) { return sp(c).getBoolean("lock_wall", false); }
  public static int wallEveryMin(Context c) { return sp(c).getInt("lock_wall_every", 60); }
  public static boolean showOn(Context c) { return sp(c).getBoolean("lock_show", false); }
  public static int showSecs(Context c) { return sp(c).getInt("lock_show_secs", 8); }

  /** (Re)arms or cancels the wallpaper alarm to match settings. Safe to call often. */
  public static void schedule(Context c) {
    AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE); if (am == null) return;
    int fl = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
    PendingIntent pi = PendingIntent.getBroadcast(c, 41, new Intent(c, LockReceiver.class).setAction(ACTION_WALL), fl);
    am.cancel(pi);
    if (!wallOn(c)) return;
    long every = Math.max(15, wallEveryMin(c)) * 60_000L;
    am.setInexactRepeating(AlarmManager.RTC, System.currentTimeMillis() + every, every, pi);
  }

  /** Picks a character (rotation pool) and one of its images (poses + expressions), composes a phone-sized picture, sets it as lock wallpaper. Worker thread. */
  public static String setWallpaper(Context ctx) throws Exception {
    Context c = ctx.getApplicationContext();
    WallpaperManager wm = WallpaperManager.getInstance(c);
    if (Build.VERSION.SDK_INT >= 24 && (!wm.isWallpaperSupported() || !wm.isSetWallpaperAllowed())) throw new Exception("这台手机不允许 App 设置壁纸");
    // own list (worker thread): never touch Chars.ALL here, the pet uses it on the main thread
    List<Chars.Ch> chars = new ArrayList<>(Chars.BUILTIN); for (PackCore.Pack p : CustomPets.list(c)) chars.add(CustomPets.toChar(p));
    List<String> ids = new ArrayList<>(); for (Chars.Ch x : chars) ids.add(x.id);
    SharedPreferences sp = sp(c); Random r = new Random();
    String id = RotationCore.next(ids, RotationCore.parseIds(sp.getString("rot_pool", "")), sp.getString("lock_wall_last", ""), r);
    Chars.Ch ch = chars.get(Math.max(0, ids.indexOf(id)));
    List<String> imgs = new ArrayList<>();
    for (int i = 0; i < ch.bodies; i++) imgs.add(ch.body(i));
    if (ch instanceof CustomPets.CustomCh && ((CustomPets.CustomCh) ch).hasExprArt()) for (int i = 0; i < ch.faces; i++) imgs.add(ch.face(i));
    Bitmap art = null;
    for (int t = 0; t < 4 && art == null && !imgs.isEmpty(); t++) {
      String p = imgs.get(r.nextInt(imgs.size()));
      try (InputStream in = Library.open(c, p)) { art = BitmapFactory.decodeStream(in); } catch (Exception ignored) {}
    }
    if (art == null) throw new Exception("读不到 " + ch.name + " 的图片");
    DisplayMetrics dm = new DisplayMetrics();
    ((WindowManager) c.getSystemService(Context.WINDOW_SERVICE)).getDefaultDisplay().getRealMetrics(dm);
    int w = Math.min(dm.widthPixels, 1440), h = Math.min(dm.heightPixels, 3200);
    Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); Canvas cv = new Canvas(out);
    Paint bg = new Paint(); bg.setShader(new LinearGradient(0, 0, 0, h, 0xFFF6F4FF, 0xFFD9D3FF, Shader.TileMode.CLAMP)); cv.drawRect(0, 0, w, h, bg);
    float maxW = w * 0.86f, maxH = h * 0.62f, k = Math.min(maxW / art.getWidth(), maxH / art.getHeight());
    float aw = art.getWidth() * k, ah = art.getHeight() * k, left = (w - aw) / 2f, top = h - ah - h * 0.08f;
    Paint pp = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    cv.drawBitmap(art, null, new RectF(left, top, left + aw, top + ah), pp); art.recycle();
    if (Build.VERSION.SDK_INT >= 24) wm.setBitmap(out, null, true, WallpaperManager.FLAG_LOCK); else wm.setBitmap(out);
    out.recycle();
    sp.edit().putString("lock_wall_last", ch.id).putLong("lock_wall_time", System.currentTimeMillis()).apply();
    return "锁屏壁纸已换成 " + ch.name;
  }

  public static void clearWallpaper(Context c) throws Exception {
    WallpaperManager wm = WallpaperManager.getInstance(c.getApplicationContext());
    if (Build.VERSION.SDK_INT >= 24) wm.clear(WallpaperManager.FLAG_LOCK);
  }

  /** Alarm target (not exported). */
  public static class LockReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
      if (i == null || !ACTION_WALL.equals(i.getAction()) || !wallOn(c)) return;
      final PendingResult pr = goAsync();
      new Thread(() -> { try { setWallpaper(c); } catch (Throwable ignored) {} finally { pr.finish(); } }, "lockwall").start();
    }
  }
  /** Re-arms the alarm after reboot / app update (exported only for these protected system broadcasts). */
  public static class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
      String a = i == null ? "" : String.valueOf(i.getAction());
      if (Intent.ACTION_BOOT_COMPLETED.equals(a) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)) schedule(c);
    }
  }
}
