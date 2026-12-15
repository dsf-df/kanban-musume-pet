package com.iorzn.kanban;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** 调戏：单击她时的反应台词（害羞 / 傲娇 / 俏皮，全年龄）。Pure Java. */
public final class Tease {
  private Tease() {}
  public static final class Line { public final String mood, text; Line(String m, String t) { mood = m; text = t; } }

  private static final String[][] GENERIC = {
    {"害羞", "诶、诶？突然戳我干嘛啦……"}, {"生气", "哼，才、才不是在意你呢！"}, {"开心", "嘿嘿，被你发现我在偷看你啦～"},
    {"害羞", "脸、脸有点烫……不许一直盯着我看！"}, {"日常", "再戳我就要收费了哦～一次一颗糖！"}, {"惊讶", "呀！吓我一跳！你什么时候来的？"},
    {"生气", "哼！人家才没有在等你呢……只是刚好在这里而已。"}, {"开心", "今天也是元气满满的一天！主人也要加油哦～"},
  };
  private static final String[][] GPT = {
    {"害羞", "尾、尾巴不许碰！那里很敏感的……"}, {"生气", "谁让你戳我的？哼，罚你陪我头脑风暴一小时！"}, {"开心", "嘿嘿～龙娘的角也不是随便给人摸的哦。"},
    {"害羞", "白龙礼服刚熨好的，别把我弄皱啦……"}, {"惊讶", "呀！我的灵感差点被你戳没了！"}, {"日常", "才不是特意等你来的，只是刚好在线而已～"},
  };
  private static final String[][] GEMINI = {
    {"日常", "喵？被戳到耳朵了……会痒的啦！"}, {"害羞", "喵呜……再摸就要挠你了哦，只是轻轻挠！"}, {"开心", "喵～被主人注意到了，尾巴都翘起来了！"},
    {"生气", "哈！才不是在撒娇，我只是想蹭蹭而已，喵！"}, {"惊讶", "喵！？别突然从后面戳我啦！"},
  };
  private static final String[][] GROK = {
    {"嘟嘴", "敲我？胆子不小嘛，主人。"}, {"浅笑", "哼，戳一下就想让我笑？……好吧，成功了一点点。"}, {"大笑", "哈哈哈！你的手比你的问题还闲嘛！"},
    {"惊讶", "诶？！你居然敢戳黑金礼服？"}, {"嘟嘴", "再戳我就用冷笑话回答你所有问题，说到做到。"}, {"闭眼微笑", "……就一下哦，下不为例。（偷偷开心）"},
  };
  private static final String[][] CLAUDE = {
    {"害羞", "诶……突然靠这么近，书都拿不稳了。"}, {"生气", "图书馆里请保持安静！……不过是你的话，就原谅一次。"}, {"开心", "被主人戳了一下……心跳好像比书页翻得还快。"},
    {"惊讶", "咦？这一页上怎么多了一个指印！"}, {"日常", "嗯……我刚读到好看的地方呢，再给我一分钟好不好？"},
  };
  private static final String[][] FEIYU = {
    {"害羞", "不、不许一直盯着人家看啦……"}, {"生气", "哼！再戳我就用鲸鱼尾巴拍你！"}, {"委屈", "呜……你是不是只有无聊的时候才想起我？"},
    {"微笑", "嘿嘿，被你戳到啦～奖励你一个笑脸！"}, {"惊讶", "哇！吓我一跳——你什么时候来的？"}, {"害羞", "脸好烫……都怪你突然戳我！"},
  };
  private static final String[][] RAPID = {
    {"生气", "够、够了哦！再戳我真的要生气了！"}, {"生气", "喂喂喂，手别这么快！我的头都晕啦！"}, {"委屈", "呜……戳这么多下，是不是欺负我？"},
    {"惊讶", "等等等等！你是不是在玩我？"},
  };

  private static final String[][] DIZZY_GENERIC = {{"惊讶", "晕、晕了～别再晃啦……"}, {"委屈", "呜……眼前全是小星星，转圈圈……"}, {"惊讶", "哇啊～天旋地转，让我缓一缓……"}};
  private static final String[][] DIZZY_GPT = {{"惊讶", "晕、晕了～我的灵感全被晃成乱码了……"}, {"委屈", "龙尾巴都打结了啦……先、先让我缓缓……"}};
  private static final String[][] DIZZY_GEMINI = {{"惊讶", "喵呜～晕了晕了，星星都在转圈圈……"}, {"惊讶", "喵！？耳朵晃得嗡嗡的……"}};
  private static final String[][] DIZZY_GROK = {{"惊讶", "唔……世界在转，连冷笑话都想不出来了……"}, {"嘟嘴", "晃够了没有，主人……我可是会头晕的。"}};
  private static final String[][] DIZZY_CLAUDE = {{"惊讶", "书、书都拿不稳了……头好晕……"}, {"委屈", "字都在跳舞……让我先坐下来缓一缓……"}};
  private static final String[][] DIZZY_FEIYU = {{"惊讶", "呜哇～鲸鱼晕船了啦……"}, {"委屈", "头晕晕的，要主人抱抱才会好……"}};
  /** Dizzy line after being shaken, in the character's own voice; never the same as last. */
  public static Line dizzy(String id, String last, Random r) {
    String[][] p; switch (id == null ? "" : id) { case "gpt": p = DIZZY_GPT; break; case "gemini": p = DIZZY_GEMINI; break; case "grok": p = DIZZY_GROK; break; case "claude": p = DIZZY_CLAUDE; break; case "feiyu": p = DIZZY_FEIYU; break; default: p = DIZZY_GENERIC; }
    List<String[]> c = new ArrayList<>(); for (String[] s : p) if (!s[1].equals(last)) c.add(s); if (c.isEmpty()) for (String[] s : p) c.add(s);
    String[] s = c.get(r.nextInt(c.size())); return new Line(s[0], s[1]);
  }
  public static List<Line> allDizzy(String id) { List<Line> l = new ArrayList<>(); String last = null; Random rr = new Random(12345); for (int i = 0; i < 40; i++) { Line x = dizzy(id, null, rr); boolean dup = false; for (Line y : l) if (y.text.equals(x.text)) dup = true; if (!dup) l.add(x); } return l; }

  static String[][] pool(String id, boolean rapid) {
    if (rapid) return RAPID;
    switch (id == null ? "" : id) { case "gpt": return GPT; case "gemini": return GEMINI; case "grok": return GROK; case "claude": return CLAUDE; case "feiyu": return FEIYU; default: return GENERIC; }
  }
  /** All lines a character can say (for tests). */
  public static List<Line> all(String id) {
    List<Line> l = new ArrayList<>(); for (String[] s : pool(id, false)) l.add(new Line(s[0], s[1])); for (String[] s : RAPID) l.add(new Line(s[0], s[1])); return l;
  }
  /** Random line; many quick taps in a row switch to the "stop poking me" set. Mixes in generic lines for built-ins so it stays fresh. */
  public static Line pick(String id, boolean rapid, Random r) { return pick(id, rapid, null, r); }
  /** Never returns the same text as last (when there is any other line to pick). */
  public static Line pick(String id, boolean rapid, String last, Random r) {
    for (int t = 0; t < 12; t++) {
      String[][] p = pool(id, rapid);
      if (!rapid && p != GENERIC && r.nextInt(4) == 0) p = GENERIC;
      String[] s = p[r.nextInt(p.length)];
      if (last == null || !last.equals(s[1])) return new Line(s[0], s[1]);
    }
    for (Line l : all(id)) if (!l.text.equals(last)) return l;
    return all(id).get(0);
  }
  /** Taps in the last windowMs (including now) >= need. */
  public static boolean rapid(List<Long> taps, long now, long windowMs, int need) {
    int n = 0; for (long t : taps) if (now - t <= windowMs && now >= t) n++; return n >= need;
  }
}
