package com.iorzn.kanban;

import android.app.AlarmManager;
import android.app.KeyguardManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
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
    if (!(ch instanceof CustomPets.CustomCh) && "blue".equals(ch.id)) {
      for (int i : Bond.visiblePoses(c)) imgs.add(ch.body(i));
    } else for (int i = 0; i < ch.bodies; i++) imgs.add(ch.body(i));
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
    int before = Build.VERSION.SDK_INT >= 24 ? wm.getWallpaperId(WallpaperManager.FLAG_LOCK) : 0;
    if (Build.VERSION.SDK_INT >= 24) wm.setBitmap(out, null, true, WallpaperManager.FLAG_LOCK); else wm.setBitmap(out);
    int after = Build.VERSION.SDK_INT >= 24 ? wm.getWallpaperId(WallpaperManager.FLAG_LOCK) : 1;
    out.recycle();
    if (after == before) { sp.edit().putString("lock_wall_last", ch.id).apply(); return "系统没有接受新的锁屏壁纸（" + ch.name + "）。多半是系统的主题 / 杂志锁屏接管了：请到 系统设置 → 锁屏 把它换回普通壁纸"; }
    sp.edit().putString("lock_wall_last", ch.id).putLong("lock_wall_time", System.currentTimeMillis()).apply();
    return "锁屏壁纸已换成 " + ch.name + "。如果锁屏上没变，是系统主题锁屏盖住了，请在系统设置里换回默认锁屏";
  }

  public static void clearWallpaper(Context c) throws Exception {
    WallpaperManager wm = WallpaperManager.getInstance(c.getApplicationContext());
    if (Build.VERSION.SDK_INT >= 24) wm.clear(WallpaperManager.FLAG_LOCK);
  }


  // ---------------- v1.6.1: showing the pet over the lock screen, diagnosis, permission guidance ----------------
  public static final int NOTIF_ID = 4242; static final String CH_LOCK = "lockpet";
  public static volatile long lastShown = 0;

  /** Starts the lock-screen pet. If the system swallows the background start (MIUI / ColorOS / EMUI ...), falls back to a full-screen-intent notification. */
  public static void show(final Context ctx, final boolean test) {
    final Context c = ctx.getApplicationContext(); final long t0 = System.currentTimeMillis();
    final Intent i = new Intent(c, LockPetActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION).putExtra("test", test);
    try { c.startActivity(i); } catch (Exception ignored) {}
    new Handler(Looper.getMainLooper()).postDelayed(() -> { if (lastShown < t0) postFallback(c, i); }, 1500);
  }
  static void postFallback(Context c, Intent i) {
    NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE); if (nm == null) return;
    if (Build.VERSION.SDK_INT >= 26) { NotificationChannel ch = new NotificationChannel(CH_LOCK, "锁屏上的看板娘", NotificationManager.IMPORTANCE_HIGH); ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC); ch.setSound(null, null); ch.enableVibration(false); nm.createNotificationChannel(ch); }
    int fl = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
    PendingIntent pi = PendingIntent.getActivity(c, 43, new Intent(i), fl);
    Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, CH_LOCK) : new Notification.Builder(c);
    b.setSmallIcon(R.drawable.ic_stat).setContentTitle("看板娘").setContentText("点一下，看看她想对你说什么～").setContentIntent(pi).setAutoCancel(true)
      .setCategory(Notification.CATEGORY_REMINDER).setVisibility(Notification.VISIBILITY_PUBLIC).setFullScreenIntent(pi, true);
    if (Build.VERSION.SDK_INT < 26) b.setPriority(Notification.PRIORITY_HIGH);
    if (Build.VERSION.SDK_INT >= 26) b.setTimeoutAfter(20000);
    try { nm.notify(NOTIF_ID, b.build()); } catch (Exception ignored) {}
  }
  static void cancelFallback(Context c) { try { ((NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).cancel(NOTIF_ID); } catch (Exception ignored) {} }

  public static String rom() {
    String m = (Build.MANUFACTURER + " " + Build.BRAND).toLowerCase(java.util.Locale.ROOT);
    if (m.contains("xiaomi") || m.contains("redmi") || m.contains("poco")) return "xiaomi";
    if (m.contains("huawei") || m.contains("honor")) return "huawei";
    if (m.contains("oppo") || m.contains("realme") || m.contains("oneplus")) return "oppo";
    if (m.contains("vivo") || m.contains("iqoo")) return "vivo";
    if (m.contains("samsung")) return "samsung";
    return "other";
  }
  /** What to switch on in the ROM's own permission page. */
  public static String romHint() {
    switch (rom()) {
      case "xiaomi": return "小米 / 红米（MIUI / HyperOS）：权限 →「锁屏显示」「后台弹出界面」「显示悬浮窗」都选允许；自启动打开；省电策略选「无限制」。";
      case "huawei": return "华为 / 荣耀：权限 → 悬浮窗 打开；「应用启动管理」里关掉自动管理并打开「允许后台活动」；通知里允许锁屏通知。";
      case "oppo": return "OPPO / 一加 / realme（ColorOS）：权限 →「悬浮窗」「在锁屏上显示」允许；耗电管理 → 允许后台运行；允许自启动。";
      case "vivo": return "vivo / iQOO（OriginOS）：权限 →「悬浮窗」「后台弹出界面」允许；后台高耗电 → 允许。";
      case "samsung": return "三星：设置 → 应用 → 看板娘 → 显示在其他应用上层 打开；电池 → 不受限制。";
      default: return "在 系统设置 → 应用 → 看板娘 → 权限 里，打开「显示在其他应用上层」；有「锁屏显示」「后台弹出界面」之类的选项也一并允许，电池选「不受限制」。";
    }
  }
  static boolean tryStart(Context c, Intent i) { try { i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); c.startActivity(i); return true; } catch (Exception e) { return false; } }
  public static void openOverlaySettings(Context c) {
    if (!tryStart(c, new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + c.getPackageName())))) openAppDetails(c);
  }
  public static void openAppDetails(Context c) {
    if (!tryStart(c, new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + c.getPackageName())))) tryStart(c, new Intent(Settings.ACTION_SETTINGS));
  }
  /** ROM permission page (MIUI has a per-permission editor), falling back to the standard app-details page. */
  public static void openRomPermissions(Context c) {
    String pkg = c.getPackageName();
    if ("xiaomi".equals(rom())) {
      Intent a = new Intent("miui.intent.action.APP_PERM_EDITOR").setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity").putExtra("extra_pkgname", pkg);
      if (tryStart(c, a)) return;
      Intent b = new Intent("miui.intent.action.APP_PERM_EDITOR").setPackage("com.miui.securitycenter").putExtra("extra_pkgname", pkg);
      if (tryStart(c, b)) return;
    }
    openAppDetails(c);
  }
  public static void openFullScreenSettings(Context c) {
    if (Build.VERSION.SDK_INT >= 34 && tryStart(c, new Intent("android.settings.MANAGE_APP_USE_FULL_SCREEN_INTENT", Uri.parse("package:" + c.getPackageName())))) return;
    if (Build.VERSION.SDK_INT >= 26 && tryStart(c, new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, c.getPackageName()))) return;
    openAppDetails(c);
  }

  /** Human-readable checklist. ok[0] is set to true when nothing blocks the feature. */
  public static String diagnose(Context c, boolean[] ok) {
    StringBuilder sb = new StringBuilder(); boolean good = true;
    boolean on = showOn(c); sb.append(on ? "✅ 「亮屏时在锁屏上显示看板娘」已打开\n" : "❌ 「亮屏时在锁屏上显示看板娘」还没打开（先打开它）\n"); good &= on;
    boolean run = PetService.running; sb.append(run ? "✅ 桌宠正在运行\n" : "❌ 桌宠没在运行：回到 App 首页点「▶ 启动桌宠」（锁屏显示靠它监听亮屏）\n"); good &= run;
    boolean ov = Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(c); sb.append(ov ? "✅ 「显示在其他应用上层」已允许\n" : "❌ 没有「显示在其他应用上层」权限（没有它，系统不让桌宠在后台弹出锁屏画面）\n"); good &= ov;
    NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
    boolean nt = Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED;
    boolean nOn = nm == null || nm.areNotificationsEnabled();
    sb.append(nt && nOn ? "✅ 通知已允许（后备方案：锁屏上弹通知）\n" : "⚠️ 通知没开：系统拦住直接弹出时，就没有后备的锁屏通知了\n");
    if (Build.VERSION.SDK_INT >= 34 && nm != null) sb.append(nm.canUseFullScreenIntent() ? "✅ 「全屏通知」已允许\n" : "⚠️ 「全屏通知」没允许（Android 14）：后备通知只会在锁屏上显示、不会自动弹出，点「全屏通知设置」打开\n");
    if (Build.VERSION.SDK_INT >= 23) { PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
      sb.append(pm != null && pm.isIgnoringBatteryOptimizations(c.getPackageName()) ? "✅ 电池：不受限制\n" : "⚠️ 电池没设成「不受限制」，系统可能在息屏后杀掉桌宠\n"); }
    KeyguardManager km = (KeyguardManager) c.getSystemService(Context.KEYGUARD_SERVICE);
    if (km != null) sb.append(km.isDeviceSecure() ? "ℹ️ 你设了锁屏密码 / 指纹：她会显示在锁屏上，解锁要点「🔓 解锁」或直接用指纹\n" : "ℹ️ 没设锁屏密码，滑动解锁\n");
    sb.append("\n").append(romHint());
    ok[0] = good; return sb.toString();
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
