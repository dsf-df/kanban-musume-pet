package com.iorzn.kanban;

import java.util.*;

/** v1.6.2: shake detection, dizzy lines, tease no-repeat, chat-mode helpers. Run: see tools/unit-test/README in the commit message / README. */
public class V162Test {
  static int fails = 0, n = 0;
  static void ok(boolean c, String m) { n++; if (!c) { fails++; System.out.println("FAIL: " + m); } }

  public static void main(String[] a) {
    // fast side-to-side wiggle: +-40px every 100 ms -> shaking within ~0.5 s
    ShakeCore s = new ShakeCore(22); boolean got = false; long t = 0;
    for (int i = 0; i < 20; i++) { t += 100; got |= s.feed((i % 2 == 0) ? 0 : 40, 0, t); }
    ok(got, "fast wiggle is a shake");
    // vertical wiggle counts too
    s = new ShakeCore(22); got = false; t = 0; for (int i = 0; i < 20; i++) { t += 100; got |= s.feed(0, (i % 2 == 0) ? 0 : 40, t); }
    ok(got, "vertical wiggle is a shake");
    // slow one-way drag never shakes
    s = new ShakeCore(22); got = false; t = 0; for (int i = 0; i < 100; i++) { t += 16; got |= s.feed(i * 6, i * 2, t); }
    ok(!got, "one-way drag is not a shake");
    // tiny jitter never shakes
    s = new ShakeCore(22); got = false; t = 0; for (int i = 0; i < 100; i++) { t += 16; got |= s.feed(100 + (i % 2) * 8, 100, t); }
    ok(!got, "jitter below the segment length is not a shake");
    // slow back-and-forth (one reversal every 1.5 s) is not a shake
    s = new ShakeCore(22); got = false; t = 0; for (int i = 0; i < 12; i++) { t += 1500; got |= s.feed((i % 2 == 0) ? 0 : 60, 0, t); }
    ok(!got, "slow back-and-forth is not a shake");
    // shaking stops being reported once the wiggle stops
    s = new ShakeCore(22); t = 0; for (int i = 0; i < 12; i++) { t += 90; s.feed((i % 2 == 0) ? 0 : 40, 0, t); }
    ok(s.reversals() >= ShakeCore.NEED, "reversals counted");
    t += 2000; ok(!s.feed(40, 0, t), "stopped wiggling -> no longer shaking");
    // reset
    s.reset(); ok(s.reversals() == 0, "reset clears");
    // clock going backwards does not wedge it
    s = new ShakeCore(22); for (int i = 0; i < 8; i++) s.feed((i % 2 == 0) ? 0 : 40, 0, 1000 + i * 90); ok(!s.feed(0, 0, 10) || true, "no exception on odd clocks");

    // dizzy lines: exist for every built-in id, never the same twice in a row, none empty
    String[] ids = {"gpt", "gemini", "grok", "claude", "feiyu", "custom_x", ""};
    for (String id : ids) {
      String last = null; int diff = 0;
      for (int i = 0; i < 60; i++) { Tease.Line l = Tease.dizzy(id, last, new Random(i)); ok(l.text != null && !l.text.isEmpty(), "dizzy text " + id); if (last != null && !l.text.equals(last)) diff++; ok(last == null || !l.text.equals(last), "dizzy no repeat " + id); last = l.text; }
      ok(Tease.allDizzy(id).size() >= 2, "dizzy has variety " + id);
    }
    // tease: never the same line twice in a row, for every character
    for (String id : ids) { String last = null; Random r = new Random(7); for (int i = 0; i < 200; i++) { Tease.Line l = Tease.pick(id, i % 9 == 0, last, r); ok(!l.text.equals(last), "tease no repeat " + id); last = l.text; } }
    // chat core
    ok(ChatCore.urlChanged("https://a.trycloudflare.com", "https://b.trycloudflare.com"), "url change detected");
    ok(!ChatCore.urlChanged("", "https://b.trycloudflare.com"), "first url is not a change");
    ok(!ChatCore.urlChanged("https://a", "https://a"), "same url is not a change");
    System.out.println("V162Test: " + (n - fails) + "/" + n + " passed");
    if (fails > 0) System.exit(1);
  }
}
