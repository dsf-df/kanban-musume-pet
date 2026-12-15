package com.iorzn.kanban;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Desktop tests for v1.6: pack zip safety, manifest parsing, character / expression / action rotation, facing, sync allow-list. */
public class V16Test {
  static int pass = 0, fail = 0;
  static void check(String name, boolean ok) { if (ok) pass++; else fail++; System.out.println((ok ? "PASS " : "FAIL ") + name); }
  interface T { void run() throws Exception; }
  static boolean throwsMsg(T t, String part) { try { t.run(); return false; } catch (Exception e) { return part == null || String.valueOf(e.getMessage()).contains(part); } }

  static final byte[] PNG = png();
  static byte[] png() { byte[] b = new byte[64]; byte[] h = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10}; System.arraycopy(h, 0, b, 0, 8); return b; }
  static byte[] zip(Object... nameData) throws Exception {
    ByteArrayOutputStream bo = new ByteArrayOutputStream(); ZipOutputStream z = new ZipOutputStream(bo);
    for (int i = 0; i < nameData.length; i += 2) { z.putNextEntry(new ZipEntry((String) nameData[i])); if (nameData[i + 1] != null) z.write((byte[]) nameData[i + 1]); z.closeEntry(); }
    z.finish(); return bo.toByteArray();
  }
  static final String MAN = "{\"format\":1,\"name\":\"小星\",\"lines\":[\"[开心] 你好\",\"晚安\"],\"views\":[{\"file\":\"v1.png\",\"angle\":90},{\"file\":\"v0.png\",\"angle\":0}],"
      + "\"expressions\":[{\"name\":\"日常\",\"file\":\"e0.png\"},{\"name\":\"开心\",\"file\":\"e1.png\"}],\"actions\":[{\"name\":\"挥手\",\"fps\":99,\"frames\":[\"a0.png\",\"a1.png\"]}]}";

  public static void main(String[] a) throws Exception {
    // ---- safe names ----
    check("safeName accepts plain image names", PackCore.safeName("v0.png") && PackCore.safeName("i12.webp") && PackCore.safeName("A-b_c.JPG") && PackCore.safeName("x.gif"));
    check("safeName rejects traversal / paths / absolute / backslash", !PackCore.safeName("../v.png") && !PackCore.safeName("a/b.png") && !PackCore.safeName("/abs.png") && !PackCore.safeName("..\\x.png") && !PackCore.safeName("a..png"));
    check("safeName rejects hidden, non-image, unicode, too long", !PackCore.safeName(".h.png") && !PackCore.safeName("a.exe") && !PackCore.safeName("图.png") && !PackCore.safeName(new String(new char[70]).replace('\0', 'a') + ".png") && !PackCore.safeName(null));
    check("validId", PackCore.validId("u0a1b2c3d") && !PackCore.validId("gpt") && !PackCore.validId("u../../x") && PackCore.validId(PackCore.newId(new Random())));

    // ---- zip import safety ----
    check("zip: ../ traversal rejected", throwsMsg(() -> PackCore.readZip(new ByteArrayInputStream(zip("manifest.json", MAN.getBytes(), "../evil.png", PNG))), "不安全"));
    check("zip: absolute path rejected", throwsMsg(() -> PackCore.readZip(new ByteArrayInputStream(zip("manifest.json", MAN.getBytes(), "/etc/evil.png", PNG))), "不安全"));
    check("zip: sub-folder path rejected", throwsMsg(() -> PackCore.readZip(new ByteArrayInputStream(zip("img/v0.png", PNG))), "不安全"));
    check("zip: backslash path rejected", throwsMsg(() -> PackCore.readZip(new ByteArrayInputStream(zip("..\\..\\evil.png", PNG))), "不安全"));
    check("zip: directory entry rejected", throwsMsg(() -> PackCore.readZip(new ByteArrayInputStream(zip("dir/", null))), "文件夹"));
    check("zip: non-image file rejected", throwsMsg(() -> PackCore.readZip(new ByteArrayInputStream(zip("manifest.json", MAN.getBytes(), "run.sh", "x".getBytes()))), "不支持"));
    check("zip: missing manifest rejected", throwsMsg(() -> PackCore.readZip(new ByteArrayInputStream(zip("v0.png", PNG))), "manifest"));
    byte[] bomb = zip("manifest.json", MAN.getBytes(), "big.png", new byte[PackCore.MAX_ENTRY + 1]);
    check("zip: oversized entry (zip bomb, " + bomb.length + " B compressed) rejected while inflating", bomb.length < 100_000 && throwsMsg(() -> PackCore.readZip(new ByteArrayInputStream(bomb)), "太大"));
    Object[] many = new Object[2 * 8]; for (int i = 0; i < 8; i++) { many[2 * i] = "f" + i + ".png"; many[2 * i + 1] = new byte[PackCore.MAX_ENTRY - 10]; }
    check("zip: total uncompressed size cap", throwsMsg(() -> PackCore.readZip(new ByteArrayInputStream(zip(many))), "80 MB"));
    Object[] lots = new Object[2 * (PackCore.MAX_ENTRIES + 1)]; for (int i = 0; i < PackCore.MAX_ENTRIES + 1; i++) { lots[2 * i] = "f" + i + ".png"; lots[2 * i + 1] = PNG; }
    check("zip: entry count cap", throwsMsg(() -> PackCore.readZip(new ByteArrayInputStream(zip(lots))), "太多"));
    byte[] bigMan = new byte[PackCore.MAX_MANIFEST + 1]; Arrays.fill(bigMan, (byte) ' ');
    check("zip: oversized manifest rejected", throwsMsg(() -> PackCore.readZip(new ByteArrayInputStream(zip("manifest.json", bigMan))), "太大"));

    // ---- manifest parsing ----
    PackCore.Pack p = PackCore.parse(MAN);
    check("parse: name, lines, counts", p.name.equals("小星") && p.lines.size() == 2 && p.views.size() == 2 && p.exprs.size() == 2 && p.actions.size() == 1);
    check("parse: views sorted by angle", p.views.get(0).file.equals("v0.png") && p.views.get(0).angle == 0 && p.views.get(1).angle == 90);
    check("parse: fps clamped to 1..30", p.actions.get(0).fps == 30);
    check("parse: files() lists every image", p.files().containsAll(Arrays.asList("v0.png", "v1.png", "e0.png", "e1.png", "a0.png", "a1.png")));
    check("parse: missing name rejected", throwsMsg(() -> PackCore.parse("{\"views\":[{\"file\":\"v.png\"}]}"), "名字"));
    check("parse: no image rejected", throwsMsg(() -> PackCore.parse("{\"name\":\"x\"}"), "至少"));
    check("parse: unsafe file in manifest rejected", throwsMsg(() -> PackCore.parse("{\"name\":\"x\",\"views\":[{\"file\":\"../../shared_prefs/kanban.xml\"}]}"), "不安全"));
    check("parse: unsafe action frame rejected", throwsMsg(() -> PackCore.parse("{\"name\":\"x\",\"expressions\":[{\"file\":\"e.png\"}],\"actions\":[{\"frames\":[\"/data/x.png\"]}]}"), "不安全"));
    check("parse: newer format rejected", throwsMsg(() -> PackCore.parse("{\"format\":2,\"name\":\"x\",\"views\":[{\"file\":\"v.png\"}]}"), "升级"));
    PackCore.Pack q = PackCore.parse("{\"name\":\"" + "超长名字超长名字超长名字超长名字超长名字超长名字超长名字" + "\\u0007\",\"expressions\":[{\"file\":\"e.png\"}],\"lines\":[\"\",\" a \"]}");
    check("parse: name capped, control chars removed, blank lines dropped, default expr name", q.name.length() <= PackCore.MAX_NAME && !q.name.contains("\u0007") && q.lines.size() == 1 && q.lines.get(0).equals("a") && q.exprs.get(0).name.equals("表情1"));
    check("parse: missing angles spread evenly", PackCore.parse("{\"name\":\"x\",\"views\":[{\"file\":\"a.png\"},{\"file\":\"b.png\"},{\"file\":\"c.png\"},{\"file\":\"d.png\"}]}").views.get(3).angle == 270);
    PackCore.Pack rt = PackCore.parse(PackCore.toJson(p));
    check("toJson -> parse roundtrip", rt.name.equals(p.name) && rt.files().equals(p.files()) && rt.actions.get(0).fps == 30 && rt.exprs.get(1).name.equals("开心"));

    // ---- full pack roundtrip through zip ----
    Map<String, byte[]> files = new HashMap<>(); for (String f : p.files()) files.put(f, PNG);
    ByteArrayOutputStream bo = new ByteArrayOutputStream(); PackCore.writeZip(bo, p, files);
    PackCore.Pack back = PackCore.fromZip(PackCore.readZip(new ByteArrayInputStream(bo.toByteArray())));
    check("export zip -> import zip roundtrip", back.name.equals("小星") && back.files().size() == 6);
    check("fromZip: referenced file missing rejected", throwsMsg(() -> PackCore.fromZip(PackCore.readZip(new ByteArrayInputStream(zip("manifest.json", MAN.getBytes(), "v0.png", PNG)))), "缺少"));
    Map<String, byte[]> fake = new HashMap<>(files); fake.put("manifest.json", MAN.getBytes(StandardCharsets.UTF_8)); fake.put("e1.png", "<?php echo 1; ?>   ".getBytes());
    check("fromZip: non-image bytes behind .png rejected", throwsMsg(() -> PackCore.fromZip(fake), "不是图片"));

    // ---- sniff / animation ----
    byte[] gif = "GIF89a......".getBytes(), jpg = new byte[16], webpA = new byte[40], webpS = new byte[40];
    jpg[0] = (byte) 0xFF; jpg[1] = (byte) 0xD8;
    byte[] riff = "RIFF____WEBPVP8X__________ANIM".getBytes(); System.arraycopy(riff, 0, webpA, 0, riff.length);
    byte[] riff2 = "RIFF____WEBPVP8 ".getBytes(); System.arraycopy(riff2, 0, webpS, 0, riff2.length);
    check("sniff png/jpg/gif/webp, unknown -> null", "png".equals(PackCore.sniff(PNG)) && "jpg".equals(PackCore.sniff(jpg)) && "gif".equals(PackCore.sniff(gif)) && "webp".equals(PackCore.sniff(webpA)) && PackCore.sniff("hello world!!".getBytes()) == null);
    check("animated: GIF and ANIM WebP yes, still WebP / PNG no", PackCore.animated(gif) && PackCore.animated(webpA) && !PackCore.animated(webpS) && !PackCore.animated(PNG));
    List<String> en = Arrays.asList("日常", "开心");
    Object[] s1 = PackCore.splitLine("[开心] 你好", en), s2 = PackCore.splitLine("【生气】哼", en), s3 = PackCore.splitLine("普通", en);
    check("splitLine: [表情名] prefix picks expression; unknown keeps text", (Integer) s1[0] == 1 && s1[1].equals("你好") && (Integer) s2[0] == -1 && s2[1].equals("【生气】哼") && (Integer) s3[0] == -1);

    // ---- character rotation ----
    List<String> all = Arrays.asList("gpt", "gemini", "grok", "claude", "feiyu", "u0000abcd");
    Random r = new Random(7); boolean neverSame = true; Set<String> seen = new HashSet<>();
    for (int i = 0; i < 2000; i++) { String n = RotationCore.next(all, Collections.emptySet(), "grok", r); if (n.equals("grok")) neverSame = false; seen.add(n); }
    check("rotation: never repeats current, reaches every other character incl. custom", neverSame && seen.size() == 5 && seen.contains("u0000abcd"));
    Set<String> tick = new HashSet<>(Arrays.asList("feiyu", "u0000abcd")); boolean onlyTicked = true;
    for (int i = 0; i < 500; i++) { String n = RotationCore.next(all, tick, "gpt", r); if (!tick.contains(n)) onlyTicked = false; }
    check("rotation: only ticked characters when some are ticked", onlyTicked);
    check("rotation: ticked ids that no longer exist fall back to everyone", RotationCore.pool(all, new HashSet<>(Collections.singletonList("u_deleted"))).size() == all.size());
    check("rotation: single ticked character stays", RotationCore.next(all, Collections.singleton("feiyu"), "feiyu", r).equals("feiyu"));
    check("rotation: csv parse/join", RotationCore.joinIds(RotationCore.parseIds(" a, b,,c ")).equals("a,b,c") && RotationCore.parseIds(null).isEmpty());
    check("rotation: due logic (off / not yet / due / clock back)", !RotationCore.due(0, 10_000, 0) && !RotationCore.due(1000, 1000 + 59_000, 60_000) && RotationCore.due(1000, 61_000, 60_000) && RotationCore.due(5000, 1000, 60_000));
    check("rotation: modes", RotationCore.rotEveryMs("off") == 0 && RotationCore.rotEveryMs("unlock") == 0 && RotationCore.rotEveryMs("15") == 900_000 && RotationCore.rotEveryMs("junk") == 0 && RotationCore.rotEveryMs(null) == 0);

    // ---- idle expression / action rotation ----
    boolean inRange = true; for (int i = 0; i < 1000; i++) { long d = RotationCore.idleDelayMs(r); if (d < 20_000 || d > 60_000) inRange = false; }
    check("idle: delay always 20~60 s", inRange);
    Set<Integer> kinds = new HashSet<>(); for (int i = 0; i < 200; i++) kinds.add(RotationCore.idlePick(6, 3, r));
    check("idle: picks both expressions and actions", kinds.contains(RotationCore.IDLE_FACE) && kinds.contains(RotationCore.IDLE_ACTION) && kinds.size() == 2);
    check("idle: one expression only -> actions; nothing -> none", RotationCore.idlePick(1, 3, r) == RotationCore.IDLE_ACTION && RotationCore.idlePick(4, 0, r) == RotationCore.IDLE_FACE && RotationCore.idlePick(1, 0, r) == RotationCore.IDLE_NONE);
    check("idle: never interrupts (busy or within reaction window)", !RotationCore.canIdle(true, 100, 0) && !RotationCore.canIdle(false, 100, 200) && RotationCore.canIdle(false, 300, 200));
    boolean diff = true; for (int i = 0; i < 500; i++) { int k = RotationCore.nextIndex(2, 5, r); if (k == 2 || k < 0 || k >= 5) diff = false; }
    check("idle: next expression index differs from current", diff && RotationCore.nextIndex(0, 1, r) == 0);

    // ---- single tap: random expression / action, never the same twice ----
    boolean noRepeat = true, inR = true; int last = -1; Set<Integer> hit = new HashSet<>();
    for (int i = 0; i < 3000; i++) { int k = RotationCore.tapPick(6, 4, last, r); if (k == last) noRepeat = false; if (k < 0 || k >= 10) inR = false; hit.add(k); last = k; }
    check("tap: never the same expression/action twice in a row, covers all 10 (6 expressions + 4 actions)", noRepeat && inR && hit.size() == 10);
    check("tap: both an expression and an action get picked", hit.stream().anyMatch(x -> x < 6) && hit.stream().anyMatch(x -> x >= 6));
    check("tap: actions only / expressions only / nothing / single option", RotationCore.tapPick(0, 3, -1, r) >= 0 && RotationCore.tapPick(0, 3, -1, r) < 3 && RotationCore.tapPick(4, 0, 9, r) < 4 && RotationCore.tapPick(0, 0, -1, r) == -1 && RotationCore.tapPick(1, 0, 0, r) == 0);

    // ---- turnaround facing ----
    int[] eight = {0, 45, 90, 135, 180, 225, 270, 315};
    check("facing: right / left / up(back) / down(front) with 8 views", RotationCore.facing(eight, 10, 1)[0] == 2 && RotationCore.facing(eight, -10, 1)[0] == 6 && RotationCore.facing(eight, 1, -10)[0] == 4 && RotationCore.facing(eight, 1, 10)[0] == 0 && RotationCore.facing(eight, 10, 0)[1] == 0);
    int[] two = {0, 90};
    int[] lf = RotationCore.facing(two, -10, 0);
    check("facing: only a right view -> mirrored for moving left", lf[0] == 1 && lf[1] == 1);
    check("facing: no views -> null", RotationCore.facing(new int[0], 1, 1) == null);

    // ---- cloud sync allow-list ----
    Map<String, Object> prefs = new HashMap<>();
    prefs.put("rot_mode", "60"); prefs.put("rot_pool", "gpt,u0000abcd"); prefs.put("idle_on", false); prefs.put("cpet_u0000abcd", "{\"name\":\"小星\"}");
    prefs.put("lock_wall", true); prefs.put("lock_show", true); prefs.put("rot_last", 5L); prefs.put("lock_wall_last", "gpt");
    String js = SyncPayload.build(prefs, 1);
    check("sync: rotation settings, idle switch and custom-pet name/lines are backed up", js.contains("rot_mode") && js.contains("rot_pool") && js.contains("idle_on") && js.contains("cpet_u0000abcd"));
    check("sync: lock-screen (device-only) settings and timers are not", !js.contains("lock_") && !js.contains("rot_last"));

    System.out.println("\n" + pass + " passed, " + fail + " failed");
    if (fail > 0) System.exit(1);
  }
}
