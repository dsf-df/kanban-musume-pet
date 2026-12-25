package com.iorzn.kanban;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Tap-to-tease lines and dizzy lines for the built-in 看板娘 + generic fallback for custom pets.
 * Pure Java — no Android imports.
 */
public final class Tease {
  private Tease() {}

  public static final class Line {
    public final String mood, text;
    public Line(String mood, String text) { this.mood = mood; this.text = text; }
  }

  private static final String[][] BLUE = {
    {"冷漠", "……无事莫要轻碰本座衣袖。"},
    {"娇羞", "放肆，这般盯着我看作甚……"},
    {"微笑", "难得见你如此执着，便允你多留片刻。"},
    {"专注", "我正静修推演，莫要这般胡闹。"},
    {"施法", "再闹，便凝一道冰雾将你隔在屏外。"},
    {"闭眼", "嗯……轻轻碰一下尚可，再无礼我便闭目不理了。"},
    {"娇羞", "别、别靠这般近……真是失了体统。"},
    {"冷漠", "你这人，倒是比山间顽童还要闹腾。"},
    {"沉思", "这般屡次唤我，可是尘世间又遇烦忧？"},
    {"娇羞", "……哼，真是拿你无可奈何。"}
  };

  private static final String[][] RAPID_BLUE = {
    {"娇羞", "放肆……再这般轻佻，休怪本座拂袖而去。"},
    {"娇羞", "你这人怎如此不知分寸……耳根都被你气热了。"},
    {"冷漠", "够了，莫要再戳了，本座要静心片刻。"}
  };

  private static final String[][] GENERIC = {
    {"娇羞", "诶、别突然戳我啦……"},
    {"微笑", "怎么啦，找我玩吗？"},
    {"冷漠", "再戳我就要躲起来了。"}
  };

  private static final String[][] DIZZY_BLUE = {
    {"娇羞", "住手……青玉发簪都要被你晃松了……"},
    {"娇羞", "天旋地转的……快停下，成何体统……"},
    {"冷漠", "莫再晃了，容本座回屏边定定神……"}
  };

  private static final String[][] DIZZY_GENERIC = {
    {"娇羞", "别晃了，头好晕……"},
    {"娇羞", "停下，天旋地转的……"}
  };

  public static Line dizzy(String id, String lastText, Random r) {
    String[][] p = "blue".equals(id) ? DIZZY_BLUE : DIZZY_GENERIC;
    return pickFrom(p, lastText, r);
  }

  public static Line pick(String id, boolean rapid, String lastText, Random r) {
    if ("blue".equals(id) && rapid) return pickFrom(RAPID_BLUE, lastText, r);
    String[][] p = "blue".equals(id) ? BLUE : GENERIC;
    return pickFrom(p, lastText, r);
  }

  private static Line pickFrom(String[][] p, String lastText, Random r) {
    List<String[]> c = new ArrayList<>();
    for (String[] x : p) if (!x[1].equals(lastText)) c.add(x);
    if (c.isEmpty()) for (String[] x : p) c.add(x);
    String[] x = c.get(r.nextInt(c.size()));
    return new Line(x[0], x[1]);
  }

  public static boolean rapid(List<Long> times, long now, long windowMs, int threshold) {
    int n = 0;
    for (long t : times) if (now - t <= windowMs) n++;
    return n >= threshold;
  }
}
