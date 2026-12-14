package com.iorzn.kanban;
import org.json.*; import java.util.*;
public class AgentTextTest {
  static int fail = 0;
  static void check(String name, boolean ok) { System.out.println((ok ? "PASS " : "FAIL ") + name); if (!ok) fail++; }
  public static void main(String[] a) throws Exception {
    check("plain", AgentText.parseAction("{\"action\":\"tap\",\"id\":3}").optInt("id") == 3);
    check("fenced", AgentText.parseAction("好的：\n\u0060\u0060\u0060json\n{\"thought\":\"点设置\",\"action\":\"open_app\",\"app\":\"设置\"}\n\u0060\u0060\u0060").optString("app").equals("设置"));
    check("echoed example then real", AgentText.parseAction("格式：{\"thought\":\"一句话\",\"action\":\"tap|type\"}\n{\"action\":\"back\"}").optString("action").equals("back"));
    check("braces in string", AgentText.parseAction("{\"action\":\"type\",\"id\":1,\"text\":\"a{b}c\"}").optString("text").equals("a{b}c"));
    check("smart quotes", AgentText.parseAction("{\u201caction\u201d:\u201cdone\u201d,\u201csummary\u201d:\u201cok\u201d}").optString("summary").equals("ok"));
    check("nested", AgentText.parseAction("{\"action\":\"swipe\",\"meta\":{\"x\":1},\"x\":5}").optInt("x") == 5);
    boolean threw = false; try { AgentText.parseAction("我不知道"); } catch (JSONException e) { threw = true; } check("no json throws", threw);
    threw = false; try { AgentText.parseAction("{\"thought\":\"x\"}"); } catch (JSONException e) { threw = true; } check("no action throws", threw);
    List<String> steps = new ArrayList<>(); for (int i = 1; i <= 12; i++) steps.add(i + ". tap → 成功");
    StringBuilder scr = new StringBuilder(); for (int i = 0; i < 400; i++) scr.append("[").append(i).append("] Button \"按钮").append(i).append("\" @10,20 click\n");
    String p = AgentText.compactPrompt("打开设置把亮度调低", 3, 25, 1080, 2400, "com.android.settings", steps, scr.toString(), 3000);
    check("prompt has goal", p.contains("打开设置把亮度调低"));
    check("prompt keeps last 8 steps", p.contains("12. tap") && p.contains("5. tap") && !p.contains("\n4. tap"));
    check("prompt truncated screen", p.contains("(截断)"));
    System.out.println("prompt length = " + p.length());
    System.out.println(p.substring(0, Math.min(700, p.length())));
    System.exit(fail == 0 ? 0 : 1);
  }
}
