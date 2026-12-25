package com.iorzn.kanban;

import java.util.ArrayList;
import java.util.List;

/** Built-in character data (v1.7.0 — 陆嘉静, 360° turnaround + 7 animated clips). */
public final class Chars {
  public static final String P_OPENAI = "openai", P_GEMINI = "gemini", P_ANTHROPIC = "anthropic";

  public static final class Line { public final int face; public final String mood, text;
    Line(int f, String m, String t) { face = f; mood = m; text = t; } }

  public static class Ch {
    public final String id, name, tag, app, appName, provider, baseUrl, model;
    public final int bodies, turns, faces;
    public final List<Line> lines = new ArrayList<>();
    public final List<String> q = new ArrayList<>();
    public final String[] faceNames;
    Ch(String id, String name, String tag, int bodies, int turns, int faces, String[] faceNames,
       String app, String appName, String provider, String baseUrl, String model) {
      this.id = id; this.name = name; this.tag = tag; this.bodies = bodies; this.turns = turns; this.faces = faces;
      this.faceNames = faceNames; this.app = app; this.appName = appName; this.provider = provider; this.baseUrl = baseUrl; this.model = model;
    }
    Ch l(int face, String mood, String... t) { for (String s : t) lines.add(new Line(face, mood, s)); return this; }
    Ch q(String... t) { for (String s : t) q.add(s.replace("{P}", "主人")); return this; }
    public String body(int i) { return "c/" + id + "_a" + i + ".webp"; }
    public String turn(int i) { return "c/" + id + "_t" + i + ".webp"; }
    public String face(int i) { return "c/" + id + "_f" + i + ".webp"; }
  }

  public static final List<Ch> ALL = new ArrayList<>();
  static {
    String[] blueFaces = {"冷漠", "沉思", "微笑", "施法", "专注", "闭眼", "娇羞"};
    ALL.add(new Ch("blue", "陆嘉静", "清冷仙姿 · 360°动态版", 7, 8, 7, blueFaces, "", "",
        P_OPENAI, "https://api.openai.com/v1", "gpt-4o-mini")
      .l(0, "冷漠", "凡尘喧嚣，难得此处尚算清静。", "既已唤我，便直言何事吧。")
      .l(1, "沉思", "世事如雾，唯有本心不可轻移。", "莫急，容我静思片刻。")
      .l(2, "微笑", "此乃玄冰凝华……既合你眼缘，便多看片刻吧。", "难得见你这般用心，这抹微光便赠予你 ✨")
      .l(3, "施法", "水镜映心，灵息自成。", "莫要靠太近，灵力外溢可会沾湿衣袖。")
      .l(4, "专注", "我正在推演此间法理，莫要无故惊扰。", "……待我写完这一段，再理会你。")
      .l(5, "闭眼", "清风拂面，正好小憩片刻。", "尘世纷扰，闭目便不闻其声。")
      .l(6, "娇羞", "……放肆，这般盯着我看作甚。", "别、别靠这般近……真是失了体统。")
      .q("{P}，今日修行可曾懈怠？", "凡尘多扰，{P}若累了便歇息片刻吧。", "青莲微绽，看来今日运道尚佳。", "……{P}，莫要再盯着本座看了。"));
  }
  /** Built-in character list (fixed list, safe to read from any thread). */
  public static final List<Ch> BUILTIN = java.util.Collections.unmodifiableList(new ArrayList<>(ALL));

  /** Re-reads user-made characters from app storage and appends them after the built-in one. */
  public static synchronized void reloadCustom(android.content.Context c) {
    CustomPets.applySynced(c);
    java.util.Iterator<Ch> it = ALL.iterator(); while (it.hasNext()) if (it.next() instanceof CustomPets.CustomCh) it.remove();
    for (PackCore.Pack p : CustomPets.list(c)) ALL.add(CustomPets.toChar(p));
  }
  public static List<String> ids() { List<String> l = new ArrayList<>(); for (Ch c : ALL) l.add(c.id); return l; }
  public static Ch get(String id) { for (Ch c : ALL) if (c.id.equals(id)) return c; return ALL.get(0); }
  public static int index(String id) { for (int i = 0; i < ALL.size(); i++) if (ALL.get(i).id.equals(id)) return i; return 0; }

  public static String persona(Ch c) {
    StringBuilder sb = new StringBuilder();
    sb.append("你是「").append(c.name).append("」（").append(c.tag).append("），一位清冷出尘、高贵淡漠的深青蓝发女仙，身着青碧色仙裙，住在主人手机桌面上的看板娘桌宠，来自博客 blog.iorzn.com。");
    sb.append("说话风格清冷雅致、惜字如金，被调戏时偶尔微微娇羞，参考台词：");
    for (Line l : c.lines) sb.append("「").append(l.text).append("」");
    sb.append("。用简短、清冷雅致的简体中文回答（一般 1~3 句，除非主人要详细内容），不要用 Markdown。");
    return sb.toString();
  }
  public static String jsonRule(Ch c) {
    StringBuilder sb = new StringBuilder("只输出一个 JSON 对象，不要任何其他文字，格式：{\"text\":\"回复内容\",\"face\":表情编号,\"pose\":姿势编号或null}。表情编号：");
    for (int i = 0; i < c.faces; i++) sb.append(i).append("=").append(c.faceNames[i]).append(i < c.faces - 1 ? "，" : "。");
    sb.append("姿势编号 0~").append(c.bodies - 1).append("，不需要换姿势就填 null。");
    return sb.toString();
  }
}
