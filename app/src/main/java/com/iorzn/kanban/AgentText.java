package com.iorzn.kanban;

import org.json.JSONObject;

import java.util.List;

/** Pure-Java helpers for the agent: compact prompt for chat apps (Muse App) and lenient JSON action parsing. */
public final class AgentText {
  private AgentText() {}

  /** Compact one-message prompt sent into the Muse app each step (it has no system prompt). */
  public static String compactPrompt(String goal, int step, int max, int w, int h, String pkg, List<String> steps, String screen, int screenLimit) {
    StringBuilder u = new StringBuilder();
    u.append("【看板娘手机代理 第").append(step).append("/").append(max).append("步】你只负责决定下一步，我会在手机上执行。")
     .append("只回复一个JSON对象，不要解释，不要使用任何工具，不要自己去操作或搜索。\n");
    u.append("目标：").append(goal).append('\n');
    u.append("动作：open_app{app} tap{id} tap_xy{x,y} long_press{id} type{id,text,enter} scroll{dir:down|up|left|right} swipe{x,y,x2,y2} back home recents wait{ms} ask_user{question} done{summary}\n");
    u.append("规则：优先用元素id；付款/转账/发送/发帖/删除/安装卸载/输密码时加\"risky\":true；不要输入密码或Key；完成就done。\n");
    u.append("格式（step 必须写 ").append(step).append("）：{\"step\":").append(step).append(",\"thought\":\"一句话\",\"action\":\"tap\",\"id\":0}\n");
    u.append("已做：");
    if (steps == null || steps.isEmpty()) u.append("无\n");
    else { u.append('\n'); for (int k = Math.max(0, steps.size() - 8); k < steps.size(); k++) u.append(clip(steps.get(k), 120)).append('\n'); }
    u.append("屏幕").append(w).append("x").append(h).append(" 前台").append(pkg).append("：\n");
    String s = screen == null ? "" : screen;
    if (s.length() > screenLimit) s = s.substring(0, screenLimit) + "\n…(截断)";
    u.append(s);
    return u.toString();
  }

  static String clip(String s, int n) { if (s == null) return ""; s = s.replace('\n', ' '); return s.length() > n ? s.substring(0, n) + "…" : s; }

  /**
   * Find the action JSON in a model reply that may contain markdown fences, chatter, or several objects
   * (e.g. an echoed example). Returns the LAST balanced {...} that parses and has a real "action".
   */
  public static JSONObject parseAction(String raw) throws org.json.JSONException {
    if (raw == null) throw new org.json.JSONException("empty");
    String s = raw.replace('\u201c', '"').replace('\u201d', '"');
    JSONObject best = null;
    for (int start = s.indexOf('{'); start >= 0; start = s.indexOf('{', start + 1)) {
      int depth = 0; boolean inStr = false, esc = false; int end = -1;
      for (int i = start; i < s.length(); i++) {
        char c = s.charAt(i);
        if (inStr) { if (esc) esc = false; else if (c == '\\') esc = true; else if (c == '"') inStr = false; continue; }
        if (c == '"') inStr = true; else if (c == '{') depth++; else if (c == '}') { depth--; if (depth == 0) { end = i; break; } }
      }
      if (end < 0) continue;
      try {
        JSONObject o = new JSONObject(s.substring(start, end + 1));
        String a = o.optString("action", "").trim();
        if (!a.isEmpty() && !a.contains("…") && !a.contains("|")) best = o;
      } catch (Exception ignored) {}
    }
    if (best == null) throw new org.json.JSONException("no action json");
    return best;
  }
}
