package com.iorzn.kanban;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Custom pet pack: manifest.json + flat image files. Pure Java (unit-tested on desktop).
 * Zip import is defensive: flat safe names only (no paths, no ".."), entry/total size caps counted while inflating, entry count cap.
 */
public final class PackCore {
  public static final int MAX_ENTRIES = 400, MAX_ENTRY = 12 * 1024 * 1024, MAX_TOTAL = 80 * 1024 * 1024, MAX_MANIFEST = 256 * 1024;
  public static final int MAX_VIEWS = 36, MAX_EXPR = 40, MAX_ACTIONS = 30, MAX_FRAMES = 120, MAX_LINES = 200, MAX_LINE = 200, MAX_NAME = 24;
  public static final String MANIFEST = "manifest.json";
  private PackCore() {}

  public static final class View { public String file; public int angle; public View(String f, int a) { file = f; angle = a; } }
  public static final class Expr { public String name, file; public Expr(String n, String f) { name = n; file = f; } }
  public static final class Action {
    public String name; public final List<String> frames = new ArrayList<>(); public int fps = 8; public String anim = "";
    public Action(String n) { name = n; }
  }
  public static final class Pack {
    public String id = "", name = "", tag = "";
    public final List<String> lines = new ArrayList<>();
    public final List<View> views = new ArrayList<>();
    public final List<Expr> exprs = new ArrayList<>();
    public final List<Action> actions = new ArrayList<>();
    public List<String> files() {
      List<String> l = new ArrayList<>();
      for (View v : views) l.add(v.file); for (Expr e : exprs) l.add(e.file);
      for (Action a : actions) { l.addAll(a.frames); if (!a.anim.isEmpty()) l.add(a.anim); }
      return l;
    }
    public boolean hasImage() { return !views.isEmpty() || !exprs.isEmpty(); }
  }

  /** Flat file name: letters/digits/_ . - only, no "..", image extension. */
  public static boolean safeName(String n) {
    if (n == null || n.length() > 64 || n.contains("..")) return false;
    if (!n.matches("^[A-Za-z0-9_][A-Za-z0-9_.\\-]*$")) return false;
    String l = n.toLowerCase(java.util.Locale.ROOT);
    return l.endsWith(".png") || l.endsWith(".jpg") || l.endsWith(".jpeg") || l.endsWith(".webp") || l.endsWith(".gif");
  }
  public static boolean validId(String id) { return id != null && id.matches("^u[0-9a-f]{8}$"); }
  public static String newId(Random r) { return "u" + String.format(java.util.Locale.US, "%08x", r.nextInt()); }

  /** Angles for n turnaround views picked in order: 0 = 正面, going round evenly. */
  public static int angleFor(int i, int n) { return n <= 0 ? 0 : Math.round(i * 360f / n) % 360; }

  static String clean(String s, int max) {
    if (s == null) return ""; s = s.replaceAll("[\\p{Cntrl}]", " ").trim();
    return s.length() > max ? s.substring(0, max) : s;
  }
  private static String file(Object o) throws Exception {
    String f = o == null ? "" : String.valueOf(o);
    if (!safeName(f)) throw new Exception("文件名不安全：" + clean(f, 40));
    return f;
  }

  public static Pack parse(String json) throws Exception {
    if (json == null || json.length() > MAX_MANIFEST) throw new Exception("manifest.json 太大");
    JSONObject o = new JSONObject(json);
    if (o.optInt("format", 1) != 1) throw new Exception("角色包版本太新，请先升级 App");
    Pack p = new Pack();
    p.id = validId(o.optString("id")) ? o.optString("id") : "";
    p.name = clean(o.optString("name"), MAX_NAME); if (p.name.isEmpty()) throw new Exception("角色包没有名字");
    p.tag = clean(o.optString("tag"), 40);
    JSONArray a = o.optJSONArray("lines");
    if (a != null) for (int i = 0; i < a.length() && p.lines.size() < MAX_LINES; i++) { String t = clean(a.optString(i), MAX_LINE); if (!t.isEmpty()) p.lines.add(t); }
    a = o.optJSONArray("views");
    if (a != null) for (int i = 0; i < a.length() && p.views.size() < MAX_VIEWS; i++) {
      JSONObject v = a.optJSONObject(i); if (v == null) continue;
      int ang = ((v.optInt("angle", angleFor(i, a.length())) % 360) + 360) % 360;
      p.views.add(new View(file(v.opt("file")), ang));
    }
    java.util.Collections.sort(p.views, (x, y) -> x.angle - y.angle);
    a = o.optJSONArray("expressions");
    if (a != null) for (int i = 0; i < a.length() && p.exprs.size() < MAX_EXPR; i++) {
      JSONObject v = a.optJSONObject(i); if (v == null) continue;
      String n = clean(v.optString("name"), 12); if (n.isEmpty()) n = "表情" + (i + 1);
      p.exprs.add(new Expr(n, file(v.opt("file"))));
    }
    a = o.optJSONArray("actions");
    if (a != null) for (int i = 0; i < a.length() && p.actions.size() < MAX_ACTIONS; i++) {
      JSONObject v = a.optJSONObject(i); if (v == null) continue;
      String n = clean(v.optString("name"), 12); if (n.isEmpty()) n = "动作" + (i + 1);
      Action ac = new Action(n); ac.fps = Math.max(1, Math.min(30, v.optInt("fps", 8)));
      JSONArray fr = v.optJSONArray("frames");
      if (fr != null) for (int k = 0; k < fr.length() && ac.frames.size() < MAX_FRAMES; k++) ac.frames.add(file(fr.opt(k)));
      if (v.has("anim") && !v.optString("anim").isEmpty()) ac.anim = file(v.opt("anim"));
      if (ac.frames.isEmpty() && ac.anim.isEmpty()) continue;
      p.actions.add(ac);
    }
    if (!p.hasImage()) throw new Exception("角色包里至少要有一张分镜图或表情图");
    return p;
  }

  public static String toJson(Pack p) throws Exception {
    JSONObject o = new JSONObject().put("format", 1).put("app", "kanban-pet").put("id", p.id).put("name", p.name).put("tag", p.tag);
    JSONArray l = new JSONArray(); for (String s : p.lines) l.put(s); o.put("lines", l);
    JSONArray v = new JSONArray(); for (View x : p.views) v.put(new JSONObject().put("file", x.file).put("angle", x.angle)); o.put("views", v);
    JSONArray e = new JSONArray(); for (Expr x : p.exprs) e.put(new JSONObject().put("name", x.name).put("file", x.file)); o.put("expressions", e);
    JSONArray ac = new JSONArray();
    for (Action x : p.actions) {
      JSONObject j = new JSONObject().put("name", x.name).put("fps", x.fps);
      JSONArray fr = new JSONArray(); for (String f : x.frames) fr.put(f); j.put("frames", fr);
      if (!x.anim.isEmpty()) j.put("anim", x.anim);
      ac.put(j);
    }
    o.put("actions", ac);
    return o.toString(1);
  }

  /** Reads a zip into memory with all safety checks. Throws with a Chinese message on anything suspicious. */
  public static Map<String, byte[]> readZip(InputStream in) throws Exception {
    Map<String, byte[]> out = new LinkedHashMap<>(); long total = 0; int count = 0;
    try (ZipInputStream z = new ZipInputStream(in)) {
      ZipEntry e; byte[] buf = new byte[16384];
      while ((e = z.getNextEntry()) != null) {
        if (++count > MAX_ENTRIES) throw new Exception("角色包文件太多");
        String n = e.getName();
        if (e.isDirectory()) throw new Exception("角色包里不能有文件夹：" + clean(n, 40));
        if (n.contains("/") || n.contains("\\") || n.contains("..") || n.contains(":") || n.startsWith(".")) throw new Exception("不安全的路径：" + clean(n, 40));
        if (!MANIFEST.equals(n) && !safeName(n)) throw new Exception("不支持的文件：" + clean(n, 40));
        if (out.containsKey(n)) throw new Exception("重复的文件：" + n);
        int cap = MANIFEST.equals(n) ? MAX_MANIFEST : MAX_ENTRY;
        ByteArrayOutputStream bo = new ByteArrayOutputStream(); int r;
        while ((r = z.read(buf)) > 0) {
          if (bo.size() + r > cap) throw new Exception("文件太大：" + n);
          total += r; if (total > MAX_TOTAL) throw new Exception("角色包太大（解压后超过 80 MB）");
          bo.write(buf, 0, r);
        }
        out.put(n, bo.toByteArray());
      }
    }
    if (!out.containsKey(MANIFEST)) throw new Exception("角色包里没有 manifest.json");
    return out;
  }

  /** Parses the manifest of a read zip and checks every referenced file is there and really an image. */
  public static Pack fromZip(Map<String, byte[]> files) throws Exception {
    Pack p = parse(new String(files.get(MANIFEST), StandardCharsets.UTF_8));
    for (String f : p.files()) {
      byte[] d = files.get(f); if (d == null) throw new Exception("角色包缺少文件：" + f);
      if (sniff(d) == null) throw new Exception("不是图片：" + f);
    }
    return p;
  }

  public static void writeZip(OutputStream os, Pack p, Map<String, byte[]> files) throws Exception {
    ZipOutputStream z = new ZipOutputStream(os);
    z.putNextEntry(new ZipEntry(MANIFEST)); z.write(toJson(p).getBytes(StandardCharsets.UTF_8)); z.closeEntry();
    java.util.Set<String> done = new java.util.HashSet<>();
    for (String f : p.files()) { if (!done.add(f)) continue; byte[] d = files.get(f); if (d == null) continue; z.putNextEntry(new ZipEntry(f)); z.write(d); z.closeEntry(); }
    z.finish(); z.flush();
  }

  /** "png" / "jpg" / "webp" / "gif" by magic bytes, else null. */
  public static String sniff(byte[] d) {
    if (d == null || d.length < 12) return null;
    if ((d[0] & 0xff) == 0x89 && d[1] == 'P' && d[2] == 'N' && d[3] == 'G') return "png";
    if ((d[0] & 0xff) == 0xFF && (d[1] & 0xff) == 0xD8) return "jpg";
    if (d[0] == 'G' && d[1] == 'I' && d[2] == 'F' && d[3] == '8') return "gif";
    if (d[0] == 'R' && d[1] == 'I' && d[2] == 'F' && d[3] == 'F' && d[8] == 'W' && d[9] == 'E' && d[10] == 'B' && d[11] == 'P') return "webp";
    return null;
  }
  /** Animated GIF (more than one image descriptor is not checked; any GIF counts) or WebP with an ANIM chunk. */
  public static boolean animated(byte[] d) {
    String t = sniff(d); if ("gif".equals(t)) return true;
    if (!"webp".equals(t)) return false;
    for (int i = 12; i + 4 <= Math.min(d.length, 64); i++) if (d[i] == 'A' && d[i + 1] == 'N' && d[i + 2] == 'I' && d[i + 3] == 'M') return true;
    return false;
  }

  /** Lines may start with [表情名] to pick an expression; returns {faceIndex or -1, text}. */
  public static Object[] splitLine(String line, List<String> exprNames) {
    String t = line.trim(); int face = -1;
    if (t.startsWith("[") || t.startsWith("【")) {
      int e = Math.max(t.indexOf(']'), t.indexOf('】'));
      if (e > 0) { String n = t.substring(1, e).trim(); int k = exprNames.indexOf(n); if (k >= 0) { face = k; t = t.substring(e + 1).trim(); } }
    }
    return new Object[]{face, t};
  }
}
