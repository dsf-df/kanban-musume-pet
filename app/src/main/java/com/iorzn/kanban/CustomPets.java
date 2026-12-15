package com.iorzn.kanban;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** User-made characters, stored in app-private files/pets/<id>/ (manifest.json + images). Images never leave the phone except via export. */
public final class CustomPets {
  public static final int MAX_INPUT = 25 * 1024 * 1024, MAX_ANIM = 8 * 1024 * 1024, VIEW_SIDE = 1024, FRAME_SIDE = 768;
  private CustomPets() {}

  /** A custom character behaves like a built-in one; image paths are "u/<id>/<file>" resolved by Library.open. */
  public static final class CustomCh extends Chars.Ch {
    public final PackCore.Pack pack; public final int[] angles;
    CustomCh(PackCore.Pack p, String[] faceNames) {
      super(p.id, p.name, p.tag.isEmpty() ? "自定义角色" : p.tag, Math.max(1, p.views.size()), p.views.size() >= 2 ? p.views.size() : 0,
          Math.max(1, p.exprs.size()), faceNames, "", "", Chars.P_OPENAI, "https://api.openai.com/v1", "gpt-4o-mini");
      pack = p; angles = new int[p.views.size()]; for (int i = 0; i < angles.length; i++) angles[i] = p.views.get(i).angle;
    }
    String path(String f) { return "u/" + pack.id + "/" + f; }
    @Override public String body(int i) { return pack.views.isEmpty() ? path(pack.exprs.get(0).file) : path(pack.views.get(Math.max(0, Math.min(pack.views.size() - 1, i))).file); }
    @Override public String turn(int i) { return body(i); }
    @Override public String face(int i) { return pack.exprs.isEmpty() ? body(0) : path(pack.exprs.get(Math.max(0, Math.min(pack.exprs.size() - 1, i))).file); }
    public String frame(PackCore.Action a, int i) { return path(a.frames.get(i)); }
    public boolean hasExprArt() { return !pack.exprs.isEmpty(); }
  }

  static File root(Context c) { return new File(c.getFilesDir(), "pets"); }
  static File dir(Context c, String id) { return new File(root(c), id); }
  /** "u/<id>/<file>" -> file, or null if anything is off. */
  static File file(Context c, String path) {
    String[] p = path.split("/"); if (p.length != 3 || !"u".equals(p[0]) || !PackCore.validId(p[1]) || !PackCore.safeName(p[2])) return null;
    return new File(dir(c, p[1]), p[2]);
  }

  public static List<PackCore.Pack> list(Context c) {
    List<PackCore.Pack> out = new ArrayList<>(); File[] ds = root(c).listFiles(); if (ds == null) return out;
    java.util.Arrays.sort(ds);
    for (File d : ds) {
      if (!d.isDirectory() || !PackCore.validId(d.getName())) continue;
      File m = new File(d, PackCore.MANIFEST);
      if (!m.isFile()) { if (System.currentTimeMillis() - d.lastModified() > 24 * 3600_000L) rm(d); continue; } // abandoned drafts
      try { PackCore.Pack p = PackCore.parse(new String(Ai.readAll(new FileInputStream(m)), StandardCharsets.UTF_8)); p.id = d.getName(); out.add(p); } catch (Exception ignored) {}
    }
    return out;
  }
  public static PackCore.Pack get(Context c, String id) { for (PackCore.Pack p : list(c)) if (p.id.equals(id)) return p; return null; }

  public static CustomCh toChar(PackCore.Pack p) {
    List<String> names = new ArrayList<>(); for (PackCore.Expr e : p.exprs) names.add(e.name);
    String[] fn = names.isEmpty() ? new String[]{"日常"} : names.toArray(new String[0]);
    CustomCh ch = new CustomCh(p, fn);
    for (String l : p.lines) { Object[] s = PackCore.splitLine(l, names); int f = (Integer) s[0]; String t = (String) s[1]; if (t.isEmpty()) continue;
      ch.lines.add(new Chars.Line(Math.max(0, f), f >= 0 ? names.get(f) : "日常", t)); }
    if (ch.lines.isEmpty()) ch.lines.add(new Chars.Line(0, "日常", "你好呀，我是" + p.name + "，请多关照～"));
    return ch;
  }

  /** Writes manifest atomically and mirrors name/tag/lines (small, no images) into prefs for cloud sync. */
  public static void save(Context c, PackCore.Pack p) throws Exception {
    if (!PackCore.validId(p.id)) throw new Exception("角色 ID 不对");
    if (p.name.trim().isEmpty()) throw new Exception("请先给角色起个名字");
    if (!p.hasImage()) throw new Exception("至少要有一张分镜图或表情图");
    File d = dir(c, p.id); d.mkdirs();
    for (String f : p.files()) if (!new File(d, f).isFile()) throw new Exception("缺少图片：" + f);
    File tmp = new File(d, "manifest.tmp");
    try (FileOutputStream o = new FileOutputStream(tmp)) { o.write(PackCore.toJson(p).getBytes(StandardCharsets.UTF_8)); }
    if (!tmp.renameTo(new File(d, PackCore.MANIFEST))) throw new Exception("保存失败");
    // remove images no longer referenced
    java.util.Set<String> keep = new java.util.HashSet<>(p.files()); File[] fs = d.listFiles();
    if (fs != null) for (File f : fs) if (!f.getName().equals(PackCore.MANIFEST) && !keep.contains(f.getName())) f.delete();
    String meta = meta(p); SharedPreferences.Editor e = new Store(c).sp().edit();
    if (meta.length() <= 16 * 1024) e.putString("cpet_" + p.id, meta); else e.remove("cpet_" + p.id);
    e.apply();
  }
  static String meta(PackCore.Pack p) {
    try { JSONArray l = new JSONArray(); for (String s : p.lines) l.put(s);
      return new JSONObject().put("name", p.name).put("tag", p.tag).put("lines", l).toString(); } catch (Exception e) { return ""; }
  }
  /** After a cloud restore: copy synced name/tag/lines onto pets that exist on this phone (images are not synced). */
  public static void applySynced(Context c) {
    SharedPreferences sp = new Store(c).sp();
    for (PackCore.Pack p : list(c)) {
      String m = sp.getString("cpet_" + p.id, null); if (m == null || m.equals(meta(p))) continue;
      try { JSONObject o = new JSONObject(m); PackCore.Pack q = PackCore.parse(PackCore.toJson(p));
        q.id = p.id; q.name = PackCore.clean(o.optString("name", p.name), PackCore.MAX_NAME); if (q.name.isEmpty()) q.name = p.name;
        q.tag = PackCore.clean(o.optString("tag"), 40); q.lines.clear(); JSONArray a = o.optJSONArray("lines");
        if (a != null) for (int i = 0; i < a.length() && i < PackCore.MAX_LINES; i++) { String t = PackCore.clean(a.optString(i), PackCore.MAX_LINE); if (!t.isEmpty()) q.lines.add(t); }
        save(c, q);
      } catch (Exception ignored) {}
    }
  }

  public static void delete(Context c, String id) {
    if (!PackCore.validId(id)) return; rm(dir(c, id));
    new Store(c).sp().edit().remove("cpet_" + id).apply();
  }
  static void rm(File f) { File[] k = f.listFiles(); if (k != null) for (File x : k) rm(x); f.delete(); }

  public static String newId(Context c) {
    SecureRandom r = new SecureRandom(); String id;
    do { id = PackCore.newId(r); } while (dir(c, id).exists());
    dir(c, id).mkdirs(); return id;
  }

  static byte[] readCapped(InputStream in, int cap) throws Exception {
    ByteArrayOutputStream bo = new ByteArrayOutputStream(); byte[] b = new byte[16384]; int r;
    while ((r = in.read(b)) > 0) { if (bo.size() + r > cap) throw new Exception("图片太大（超过 " + (cap >> 20) + " MB）"); bo.write(b, 0, r); }
    return bo.toByteArray();
  }

  /**
   * Validates and stores one image into dir as base.png (re-encoded, downscaled to maxSide) or, for animations when allowed,
   * the original bytes as base.gif / base.webp. Returns the stored file name.
   */
  public static String storeImage(byte[] d, File dir, String base, int maxSide, boolean keepAnim) throws Exception {
    String t = PackCore.sniff(d); if (t == null) throw new Exception("不是支持的图片（PNG / JPG / WebP / GIF）");
    if (keepAnim && PackCore.animated(d)) {
      if (d.length > MAX_ANIM) throw new Exception("动图太大（超过 8 MB）");
      if (android.os.Build.VERSION.SDK_INT >= 28) { // make sure it decodes
        try { android.graphics.ImageDecoder.decodeDrawable(android.graphics.ImageDecoder.createSource(java.nio.ByteBuffer.wrap(d))); }
        catch (Exception e) { throw new Exception("动图解码失败"); }
      }
      String name = base + "." + t; try (FileOutputStream o = new FileOutputStream(new File(dir, name))) { o.write(d); } return name;
    }
    BitmapFactory.Options op = new BitmapFactory.Options(); op.inJustDecodeBounds = true;
    BitmapFactory.decodeByteArray(d, 0, d.length, op);
    if (op.outWidth <= 0 || op.outHeight <= 0) throw new Exception("图片解码失败");
    if ((long) op.outWidth * op.outHeight > 80_000_000L) throw new Exception("图片像素太多");
    int s = 1; while (Math.max(op.outWidth, op.outHeight) / (s * 2) >= maxSide) s *= 2;
    BitmapFactory.Options o2 = new BitmapFactory.Options(); o2.inSampleSize = s;
    Bitmap b = BitmapFactory.decodeByteArray(d, 0, d.length, o2); if (b == null) throw new Exception("图片解码失败");
    int m = Math.max(b.getWidth(), b.getHeight());
    if (m > maxSide) { float k = maxSide / (float) m; Bitmap sc = Bitmap.createScaledBitmap(b, Math.max(1, Math.round(b.getWidth() * k)), Math.max(1, Math.round(b.getHeight() * k)), true); if (sc != b) b.recycle(); b = sc; }
    String name = base + ".png";
    try (FileOutputStream o = new FileOutputStream(new File(dir, name))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    b.recycle(); return name;
  }
  public static String importUri(Context c, Uri u, String id, String base, int maxSide, boolean keepAnim) throws Exception {
    try (InputStream in = c.getContentResolver().openInputStream(u)) {
      if (in == null) throw new Exception("读不到图片");
      return storeImage(readCapped(in, MAX_INPUT), dir(c, id), base, maxSide, keepAnim);
    }
  }
  public static String uniq(String prefix) { return prefix + "_" + Long.toString(System.nanoTime() & 0xffffffL, 36) + Integer.toString(new SecureRandom().nextInt(1296), 36); }

  /** Imports a shared zip as a NEW character (fresh id). Every image is decoded and re-encoded (animations kept as-is). */
  public static PackCore.Pack importZip(Context c, InputStream in) throws Exception {
    Map<String, byte[]> files = PackCore.readZip(in);
    PackCore.Pack p = PackCore.fromZip(files);
    String id = newId(c); File d = dir(c, id);
    try {
      Map<String, String> renamed = new HashMap<>(); int n = 0;
      java.util.Set<String> animFiles = new java.util.HashSet<>(); for (PackCore.Action a : p.actions) if (!a.anim.isEmpty()) animFiles.add(a.anim);
      for (String f : p.files()) {
        if (renamed.containsKey(f)) continue;
        boolean anim = animFiles.contains(f); boolean view = false; for (PackCore.View v : p.views) if (v.file.equals(f)) view = true;
        renamed.put(f, storeImage(files.get(f), d, "i" + (n++), view ? VIEW_SIDE : FRAME_SIDE, anim));
      }
      for (PackCore.View v : p.views) v.file = renamed.get(v.file);
      for (PackCore.Expr e : p.exprs) e.file = renamed.get(e.file);
      for (PackCore.Action a : p.actions) { for (int i = 0; i < a.frames.size(); i++) a.frames.set(i, renamed.get(a.frames.get(i))); if (!a.anim.isEmpty()) a.anim = renamed.get(a.anim); }
      p.id = id; save(c, p); return p;
    } catch (Exception e) { rm(d); throw e; }
  }

  public static void exportZip(Context c, String id, OutputStream os) throws Exception {
    PackCore.Pack p = get(c, id); if (p == null) throw new Exception("找不到这个角色");
    Map<String, byte[]> files = new HashMap<>();
    for (String f : p.files()) try (FileInputStream in = new FileInputStream(new File(dir(c, id), f))) { files.put(f, Ai.readAll(in)); }
    PackCore.writeZip(os, p, files);
  }
}
