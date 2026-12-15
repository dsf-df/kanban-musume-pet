package com.iorzn.kanban;

import java.util.*;

/** Desktop tests for v1.6.1: 调戏 lines (tap reaction). */
public class V161Test {
  static int pass = 0, fail = 0;
  static void check(String name, boolean ok) { if (ok) pass++; else fail++; System.out.println((ok ? "PASS " : "FAIL ") + name); }
  public static void main(String[] a) {
    String[] ids = {"gpt", "gemini", "grok", "claude", "feiyu", "u1234abcd", ""};
    Random r = new Random(3);
    Set<String> moods = new HashSet<>(Arrays.asList("害羞", "生气", "开心", "日常", "惊讶", "嘟嘴", "浅笑", "大笑", "闭眼微笑", "委屈", "微笑"));
    boolean allOk = true, lenOk = true, moodOk = true, noApp = true;
    for (String id : ids) {
      List<Tease.Line> all = Tease.all(id); if (all.size() < 8) allOk = false;
      Set<String> seen = new HashSet<>();
      for (Tease.Line l : all) { if (l.text.isEmpty() || l.text.length() > 60) lenOk = false; if (!moods.contains(l.mood)) moodOk = false; if (!seen.add(l.text)) allOk = false;
        if (l.text.contains("打开") && l.text.contains("App")) noApp = false; }
    }
    check("every character (incl. custom / unknown id) has >= 8 distinct teasing lines", allOk);
    check("lines are short and use known expression names", lenOk && moodOk);
    check("tease lines never claim to open an app", noApp);
    Set<String> got = new HashSet<>(); for (int i = 0; i < 600; i++) got.add(Tease.pick("gpt", false, r).text);
    check("pick varies (at least 6 different lines for GPT 娘 in 600 taps)", got.size() >= 6);
    boolean rapidSet = true; for (int i = 0; i < 100; i++) { String t = Tease.pick("gpt", true, r).text; boolean in = false; for (String[] s : Tease.pool("gpt", true)) if (s[1].equals(t)) in = true; if (!in) rapidSet = false; }
    check("rapid taps use the 'stop poking me' set", rapidSet);
    List<Long> taps = new ArrayList<>(Arrays.asList(1000L, 2000L, 3000L, 4000L));
    check("rapid(): 4 taps in 5 s yes, spread out no, 3 taps no", Tease.rapid(taps, 4500, 5000, 4) && !Tease.rapid(taps, 20000, 5000, 4) && !Tease.rapid(taps.subList(0, 3), 3500, 5000, 4));
    System.out.println("\n" + pass + " passed, " + fail + " failed"); if (fail > 0) System.exit(1);
  }
}
