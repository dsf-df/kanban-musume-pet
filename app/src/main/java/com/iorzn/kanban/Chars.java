package com.iorzn.kanban;

import java.util.ArrayList;
import java.util.List;

/** Character data, taken from the blog widget dafeiyu-widget.js v7.7. */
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
    public String body(int i) { return "c/" + id + "_b" + i + ".webp"; }
    public String turn(int i) { return "c/" + id + "_t" + i + ".webp"; }
    public String face(int i) { return "c/" + id + "_f" + i + ".webp"; }
  }

  public static final List<Ch> ALL = new ArrayList<>();
  static {
    String[] gptFaces = {"害羞","日常","开心","开心","惊讶","害羞","日常","生气","日常"};
    ALL.add(new Ch("gpt", "GPT 娘", "白龙礼服版", 14, 6, 9, gptFaces, "com.openai.chatgpt", "ChatGPT",
        P_OPENAI, "https://api.openai.com/v1", "gpt-4o-mini")
      .l(2, "开心", "Hi～我是 GPT 娘，有什么想问的尽管说！").l(3, "开心", "今天也要好好写代码，写完我帮你 review～")
      .l(0, "害羞", "白龙礼服好看吗？尾巴不许摸哦……").l(4, "惊讶", "哇！这个 bug 居然自己修好了？")
      .l(7, "生气", "谁动了我的龙尾巴！").l(1, "日常", "灵感卡住了？我陪你头脑风暴！")
      .q("{P}，快看我的白龙尾巴，漂亮吧！", "{P}～陪我头脑风暴一下嘛！", "别抢我的点心啦，{P}！", "写完代码就带你去玩～"));
    ALL.add(new Ch("gemini", "Gemini 娘", "星空猫耳版", 1, 0, 1, new String[]{"日常"}, "com.google.android.apps.bard", "Gemini",
        P_GEMINI, "https://generativelanguage.googleapis.com/v1beta", "gemini-2.5-flash")
      .l(0, "开心", "喵～我是 Gemini，双子星守护你的博客！", "粉金异瞳可是限定款哦 ✨").l(0, "害羞", "喵呜……耳朵不要摸，会痒的……")
      .l(0, "惊讶", "喵？！那边有星星掉下来了！").l(0, "生气", "哈！再追我就挠你，喵！").l(0, "日常", "要不要一起去看星星？我知道最亮的那颗在哪～")
      .q("喵～{P}，要不要一起去看星星？", "{P}，你的眼睛里有银河哦。", "双子星要贴贴才有力量，喵！", "我才不是黏人，只是想蹭蹭你，喵～"));
    ALL.add(new Ch("grok", "Grok 娘", "360° 黑金礼服版", 3, 4, 6, new String[]{"从容","浅笑","大笑","惊讶","嘟嘴","闭眼微笑"}, "ai.x.grok", "Grok",
        P_OPENAI, "https://api.x.ai/v1", "grok-3-mini")
      .l(0, "从容", "我是 Grok，宇宙的终极答案是 42——不过你的问题我也照样能答。", "想听点不那么官方的真话？问我就对了。")
      .l(1, "浅笑", "黑金礼服可是定稿版，好看吧？", "今天的你，比热搜还值得关注～")
      .l(2, "大笑", "哈哈哈！这个梗我给满分！", "冷笑话时间：为什么 AI 不怕冷？因为它有很多层～")
      .l(3, "惊讶", "诶？！你居然把我转到背面了？", "等等——这篇文章是你写的？有点东西！")
      .l(4, "嘟嘴", "敲我？胆子不小嘛，主人。", "哼，再戳就把你的问题全部用冷笑话回答。")
      .l(5, "闭眼微笑", "嗯……就这样安静地陪你写博客也不错。", "实时消息、硬核推理，我全包了，你放心休息～")
      .q("{P}，你今天的发型又被我记下来了。", "别闹……好吧，抱一下可以，就一下。", "{P}，要不要听冷笑话？我讲的可是满分。", "哼，再蹭我就把你的尾巴系成蝴蝶结。"));
    ALL.add(new Ch("claude", "Claude 娘", "学院礼服版", 1, 0, 1, new String[]{"日常"}, "com.anthropic.claude", "Claude",
        P_ANTHROPIC, "https://api.anthropic.com", "claude-sonnet-4-5")
      .l(0, "开心", "你好，我是 Claude。今天想一起读点什么吗？📖", "认真写博客的人，最值得被温柔对待。")
      .l(0, "害羞", "诶……突然靠这么近，书都拿不稳了。").l(0, "惊讶", "咦？这一页上居然写着你的名字！")
      .l(0, "生气", "安静一点！图书馆里不许追逐打闹！").l(0, "日常", "慢慢来，把问题拆开，我们一步步想清楚。")
      .q("{P}，来，我给你讲个小故事好不好？", "别着急，{P}，我们一步一步来。", "你们一个比一个吵，不过……我喜欢。", "{P}，借我靠一下，我读书读累了。"));
    ALL.add(new Ch("feiyu", "大肥鱼", "360° 女仆版", 3, 6, 6, new String[]{"日常","微笑","害羞","惊讶","委屈","生气"}, "", "",
        P_OPENAI, "https://api.openai.com/v1", "gpt-4o-mini")
      .l(0, "日常", "主人好～我是大肥鱼，今天也要元气满满哦！", "长按我选「转一圈」，可以 360° 看我的女仆裙～")
      .l(1, "微笑", "嘿嘿，被你夸了，尾巴都要摇起来啦～✨", "今天的博客也超好看，奖励你一个微笑！")
      .l(2, "害羞", "诶、诶？不要一直盯着人家看啦……", "呜…脸好烫，都怪你突然戳我！")
      .l(3, "惊讶", "哇！吓我一跳——你什么时候来的？", "诶？！刚才那篇文章是你写的吗？好厉害！")
      .l(4, "委屈", "呜呜……你是不是好久没来看博客了……", "鲸鱼也会难过的，多来陪陪我嘛……")
      .l(5, "生气", "哼！再戳我就用鲸鱼尾巴拍你！", "不许摸头！女仆也是有脾气的！💢")
      .q("{P}～你的礼服好帅，借我转一圈嘛！", "{P}别板着脸啦，笑一个嘛～", "我的鲸鱼尾巴给你摸一下，就一下哦！", "{P}追我呀～追到就给你抱抱！"));
  }
  /** The five built-in characters (fixed list, safe to read from any thread). */
  public static final List<Ch> BUILTIN = java.util.Collections.unmodifiableList(new ArrayList<>(ALL));

  /** Re-reads user-made characters from app storage and appends them after the built-in ones. */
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
    sb.append("你是「").append(c.name).append("」（").append(c.tag).append("），一个住在主人手机桌面上的二次元看板娘桌宠，来自博客 blog.iorzn.com。");
    sb.append("说话风格参考这些台词：");
    for (Line l : c.lines) sb.append("「").append(l.text).append("」");
    sb.append("。用简短、口语化、可爱的简体中文回答（一般 1~3 句，除非主人要详细内容），不要用 Markdown。");
    return sb.toString();
  }
  public static String jsonRule(Ch c) {
    StringBuilder sb = new StringBuilder("只输出一个 JSON 对象，不要任何其他文字，格式：{\"text\":\"回复内容\",\"face\":表情编号,\"pose\":姿势编号或null}。表情编号：");
    for (int i = 0; i < c.faces; i++) sb.append(i).append("=").append(c.faceNames[i]).append(i < c.faces - 1 ? "，" : "。");
    sb.append("姿势编号 0~").append(c.bodies - 1).append("，不需要换姿势就填 null。");
    return sb.toString();
  }
}
