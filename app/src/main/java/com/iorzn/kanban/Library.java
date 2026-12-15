package com.iorzn.kanban;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Shared content library: downloads new/changed images and lines from the blog server, verifies sha256, caches them. */
public final class Library {
  private static final long AUTO_EVERY = 12L * 3600 * 1000;
  private static final Set<String> applied = new HashSet<>();
  private static volatile boolean busy;
  private Library() {}

  static File dir(Context c) { return new File(c.getFilesDir(), "library"); }
  private static SharedPreferences sp(Context c) { return c.getSharedPreferences("library", Context.MODE_PRIVATE); }

  /** Cached library image if present, else the bundled asset. */
  public static InputStream open(Context c, String path) throws Exception {
    if (path.startsWith("u/")) { File f = CustomPets.file(c, path); if (f != null && f.isFile()) return new FileInputStream(f); throw new java.io.FileNotFoundException(path); }
    if (LibraryCore.safePath(path)) { File f = new File(dir(c), path); if (f.isFile()) return new FileInputStream(f); }
    return c.getAssets().open(path);
  }

  public static void autoRefresh(Context c) {
    SharedPreferences p = sp(c); long now = System.currentTimeMillis();
    if (now - p.getLong("last", 0) < AUTO_EVERY && now >= p.getLong("last", 0)) return;
    new Thread(() -> { try { refresh(c, false); } catch (Exception ignored) {} }, "library").start();
  }

  /** Returns a short Chinese summary. Runs on a worker thread. */
  public static synchronized String refresh(Context ctx, boolean manual) throws Exception {
    if (busy) return "正在更新中…"; busy = true;
    Context c = ctx.getApplicationContext();
    try {
      byte[] mj = Net.get(LibraryCore.BASE + "manifest.json?v=" + (System.currentTimeMillis() / 3600000L), LibraryCore.MAX_MANIFEST);
      List<LibraryCore.Item> items = LibraryCore.parse(new String(mj, StandardCharsets.UTF_8));
      SharedPreferences p = sp(c); Map<String, String> have = new HashMap<>(), bundled = new HashMap<>();
      for (LibraryCore.Item it : items) {
        String h = p.getString("have:" + it.path, null); if (h != null && new File(dir(c), it.path).isFile()) have.put(it.path, h);
        if (!it.sha256.equals(have.get(it.path))) bundled.put(it.path, assetSha(c, it.path));
      }
      ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
      boolean metered = cm != null && cm.isActiveNetworkMetered();
      List<LibraryCore.Item> todo = LibraryCore.plan(items, have, bundled, metered, manual);
      int ok = 0, bad = 0;
      for (LibraryCore.Item it : todo) {
        try {
          byte[] d = Net.get(it.url(), LibraryCore.MAX_ITEM + 1);
          if (!LibraryCore.verify(it, d) || ("lines".equals(it.type) && LibraryCore.parseLines(d) == null)) { bad++; continue; }
          File f = new File(dir(c), it.path); f.getParentFile().mkdirs();
          File tmp = new File(f.getPath() + ".tmp");
          try (FileOutputStream o = new FileOutputStream(tmp)) { o.write(d); }
          if (!tmp.renameTo(f)) { bad++; continue; }
          p.edit().putString("have:" + it.path, it.sha256).apply(); ok++;
        } catch (Exception e) { bad++; }
      }
      p.edit().putLong("last", System.currentTimeMillis()).putInt("count", items.size()).apply();
      if (ok > 0) new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> apply(c)); // characters are read on the main thread
      int skipped = LibraryCore.plan(items, have, bundled, metered, true).size() - todo.size();
      return "共 " + items.size() + " 项，新下载 " + ok + " 项" + (bad > 0 ? "，失败/校验不通过 " + bad + " 项" : "") + (skipped > 0 ? "，移动网络下跳过 " + skipped + " 张图片（连上 Wi-Fi 或手动刷新再下）" : "");
    } finally { busy = false; }
  }

  /** Merge cached lines into the characters (idempotent). Call on startup and after a refresh. */
  public static synchronized void apply(Context c) {
    File d = new File(dir(c), "lines"); File[] fs = d.listFiles(); if (fs == null) return;
    for (File f : fs) {
      if (!f.getName().endsWith(".json")) continue;
      try (FileInputStream in = new FileInputStream(f)) {
        byte[] data = Ai.readAll(in); String sha = SyncCrypto.hex(SyncCrypto.sha256(data));
        if (!applied.add(f.getName() + ":" + sha)) continue;
        JSONObject o = LibraryCore.parseLines(data); if (o == null) continue;
        Chars.Ch ch = null; for (Chars.Ch x : Chars.ALL) if (x.id.equals(o.optString("character"))) ch = x;
        if (ch == null) continue;
        JSONArray ls = o.optJSONArray("lines");
        if (ls != null) for (int i = 0; i < ls.length() && i < 100; i++) {
          JSONObject l = ls.optJSONObject(i); if (l == null) continue;
          String t = l.optString("text", "").trim(); if (t.isEmpty() || t.length() > 200) continue;
          boolean dup = false; for (Chars.Line e : ch.lines) if (e.text.equals(t)) dup = true;
          int face = Math.max(0, Math.min(ch.faces - 1, l.optInt("face", 0)));
          if (!dup) ch.lines.add(new Chars.Line(face, l.optString("mood", ""), t));
        }
        JSONArray q = o.optJSONArray("q");
        if (q != null) for (int i = 0; i < q.length() && i < 100; i++) {
          String t = q.optString(i, "").trim().replace("{P}", "主人"); if (t.isEmpty() || t.length() > 200 || ch.q.contains(t)) continue; ch.q.add(t);
        }
      } catch (Exception ignored) {}
    }
  }

  public static String status(Context c) {
    SharedPreferences p = sp(c); long last = p.getLong("last", 0);
    int cached = 0; for (String k : p.getAll().keySet()) if (k.startsWith("have:")) cached++;
    return last == 0 ? "还没有从服务器更新过（离线时使用 App 自带的内容）" : "上次更新：" + android.text.format.DateFormat.format("MM-dd HH:mm", last) + "，服务器共 " + p.getInt("count", 0) + " 项，本机已缓存 " + cached + " 项新内容";
  }

  private static String assetSha(Context c, String path) {
    SharedPreferences p = sp(c); String k = "asset:" + path + ":" + BuildInfo.code(c);
    String v = p.getString(k, null); if (v != null) return v.isEmpty() ? null : v;
    try (InputStream in = c.getAssets().open(path)) { v = SyncCrypto.hex(SyncCrypto.sha256(Ai.readAll(in))); } catch (Exception e) { v = ""; }
    p.edit().putString(k, v).apply(); return v.isEmpty() ? null : v;
  }
}
