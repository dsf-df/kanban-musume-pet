package com.iorzn.kanban;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityNodeInfo;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Phone tools behind the MCP server. Reuses the v1.1 agent executor in DriveService and the same safety checks. */
public final class PhoneTools implements McpCore.Tools {
  private final Context ctx; private final Store st; private final Handler main = new Handler(Looper.getMainLooper());
  private DriveService.Screen last; public volatile McpCore core;

  public PhoneTools(Context c) { ctx = c.getApplicationContext(); st = new Store(ctx); }

  @Override public JSONArray list() throws JSONException { return PhoneToolsSchema.tools(); }

  private static JSONObject text(String s) { return McpCore.textResult(s, false); }
  private static JSONObject err(String s) { return McpCore.textResult(s, true); }
  private String client() { McpCore c = core; String n = c == null ? "" : c.clientName; return n == null || n.isEmpty() ? "AI" : n; }
  private static void sleep(long ms) { try { Thread.sleep(ms); } catch (InterruptedException ignored) {} }

  @Override public synchronized JSONObject call(String name, JSONObject a) throws Exception {
    if (name.equals("list_apps")) return text(listApps(a.optString("query", "")));
    PetService p = PetService.instance;
    if (name.equals("say")) {
      if (p == null) return text("桌宠没有在运行，消息没有显示出来。");
      p.remoteSay("💬 " + a.optString("text"), a.optString("expression", "")); return text("已在气泡里显示。");
    }
    if (name.equals("wait")) { sleep(Math.max(100, Math.min(10000, a.optInt("ms", 1000)))); return text("已等待。"); }
    DriveService d = DriveService.instance;
    if (d == null) return err("手机上的无障碍服务「看板娘·免费模式」没有开启，无法操作手机。请用户在 设置 → 无障碍 里打开。");
    if (p != null && p.agentRunning()) return err("看板娘正在执行手机里的代理模式任务，请稍后再试。");

    switch (name) {
      case "get_screen": {
        if (p != null) p.remoteActivity(client(), "读取屏幕");
        DriveService.Screen sc = d.screen(); last = sc;
        String head = "屏幕 " + sc.w + "×" + sc.h + "，前台应用：" + sc.pkg + "\n元素（[id] 类型 \"文字\" @中心坐标 属性）：\n";
        JSONArray content = new JSONArray().put(new JSONObject().put("type", "text").put("text", head + sc.text));
        if (a.optBoolean("include_screenshot", false)) {
          String b64 = Build.VERSION.SDK_INT >= 30 ? d.screenshotB64(720) : null;
          if (b64 != null) content.put(new JSONObject().put("type", "image").put("data", b64).put("mimeType", "image/jpeg"));
          else content.put(new JSONObject().put("type", "text").put("text", "（截图失败或系统低于 Android 11，只有元素列表）"));
        }
        return new JSONObject().put("content", content).put("isError", false);
      }
      case "tap": case "long_press": {
        boolean lp = name.equals("long_press");
        JSONObject act = new JSONObject().put("action", a.has("id") ? (lp ? "long_press" : "tap") : (lp ? "long_press" : "tap_xy"));
        DriveService.Screen sc;
        AccessibilityNodeInfo node = null;
        if (a.has("id")) {
          if (last == null) return err("请先调用 get_screen，再用它返回的元素编号。");
          int id = a.optInt("id", -1); if (id < 0 || id >= last.nodes.size()) return err("元素编号 " + id + " 不存在（以最近一次 get_screen 为准）。");
          act.put("id", id); sc = last; node = sc.nodes.get(id);
        } else if (a.has("x") && a.has("y")) { act.put("x", a.optInt("x")).put("y", a.optInt("y")); sc = last != null ? last : d.screen(); }
        else return err("需要 id，或者 x 和 y。");
        JSONObject gate = gate(p, act, sc); if (gate != null) return gate;
        if (p != null) p.remoteActivity(client(), (lp ? "长按 " : "点 ") + Agent.describe(act, sc));
        boolean ok = node != null ? (lp ? d.longClick(node) : d.click(node)) : d.tap(a.optInt("x"), a.optInt("y"), lp ? 900 : 60);
        d.waitSettle();
        return ok ? text("成功。界面可能已变化，需要时请再 get_screen。") : err("操作失败。");
      }
      case "type_text": {
        String t = a.optString("text", "");
        if (Agent.leaksKey(st, t)) return err("已拒绝：不允许把保存在手机里的 API Key 输入到任何地方。");
        JSONObject act = new JSONObject().put("action", "type").put("text", t).put("enter", a.optBoolean("submit", false));
        AccessibilityNodeInfo node = null; DriveService.Screen sc = last != null ? last : d.screen();
        if (a.has("id")) {
          if (last == null) return err("请先调用 get_screen。");
          int id = a.optInt("id", -1); if (id < 0 || id >= last.nodes.size()) return err("元素编号 " + id + " 不存在。");
          act.put("id", id); node = last.nodes.get(id);
        }
        JSONObject gate = gate(p, act, sc); if (gate != null) return gate;
        if (p != null) p.remoteActivity(client(), Agent.describe(act, sc));
        if (!d.setText(node, t)) return err("输入失败：找不到可输入的输入框（先点一下输入框或传 id）。");
        String res = "已输入。";
        if (a.optBoolean("submit", false)) { sleep(300); res = d.enter(node) ? "已输入并提交。" : "已输入，但回车提交失败（可以点发送/搜索按钮）。"; }
        d.waitSettle();
        return text(res);
      }
      case "scroll": {
        String dir = a.optString("direction", "down");
        DriveService.Screen sc = last != null ? last : d.screen();
        AccessibilityNodeInfo n = null;
        if (a.has("id") && last != null) { int id = a.optInt("id", -1); if (id >= 0 && id < last.nodes.size()) n = last.nodes.get(id); }
        if (p != null) p.remoteActivity(client(), "滚动 " + dir);
        boolean ok = d.scroll(n, dir, sc); d.waitSettle();
        return ok ? text("已滚动。") : err("滚动失败。");
      }
      case "swipe": {
        if (p != null) p.remoteActivity(client(), "滑动");
        boolean ok = d.swipe(a.optInt("x1"), a.optInt("y1"), a.optInt("x2"), a.optInt("y2"), Math.max(80, Math.min(3000, a.optInt("duration_ms", 300))));
        d.waitSettle(); return ok ? text("已滑动。") : err("滑动失败。");
      }
      case "global_action": {
        String ac = a.optString("action", "");
        int g = ac.equals("back") ? AccessibilityService.GLOBAL_ACTION_BACK : ac.equals("home") ? AccessibilityService.GLOBAL_ACTION_HOME
            : ac.equals("recents") ? AccessibilityService.GLOBAL_ACTION_RECENTS : ac.equals("notifications") ? AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS
            : ac.equals("quick_settings") ? AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS : -1;
        if (g < 0) return err("未知 action：" + ac);
        if (p != null) p.remoteActivity(client(), "系统操作 " + ac);
        boolean ok = d.global(g); d.waitSettle(); return ok ? text("成功。") : err("失败。");
      }
      case "open_app": {
        String q = a.optString("name", "");
        JSONObject act = new JSONObject().put("action", "open_app").put("app", q);
        JSONObject gate = gate(p, act, last != null ? last : d.screen()); if (gate != null) return gate;
        String pkg = Launch.findPkg(ctx, q);
        if (pkg == null) return err("没找到应用「" + q + "」。可以先用 list_apps 查看。");
        if (p != null) p.remoteActivity(client(), "打开 " + q);
        main.post(() -> Launch.openPkg(ctx, pkg)); sleep(1500); d.waitSettle();
        return text("已打开 " + pkg + "。");
      }
      default: return err("未知工具：" + name);
    }
  }

  /** Same safety as v1.1: risky steps need an on-phone 确认. Returns a result to send back if the step must not run. */
  private JSONObject gate(PetService p, JSONObject act, DriveService.Screen sc) {
    String risk = Agent.risk(act.optString("action"), act, sc);
    if (risk == null) return null;
    if (p == null) return text("此操作需要用户在手机上确认，但桌宠没有在运行，已拒绝（未执行）。风险说明：" + risk);
    boolean ok = p.remoteConfirm("⚠️ " + client() + " 想要：" + risk + "\n允许吗？（60 秒内不点就算拒绝）", 60000);
    return ok ? null : text("用户在手机上拒绝了（或超时未确认），此操作没有执行。请不要重复尝试，可以问用户怎么做。");
  }

  private String listApps(String q) {
    PackageManager pm = ctx.getPackageManager();
    List<ResolveInfo> l = pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0);
    List<String> out = new ArrayList<>(); String ql = q.toLowerCase(Locale.ROOT);
    for (ResolveInfo r : l) {
      String lab = String.valueOf(r.loadLabel(pm)), pkg = r.activityInfo.packageName, line = lab + " — " + pkg;
      if (ql.isEmpty() || line.toLowerCase(Locale.ROOT).contains(ql)) if (!out.contains(line)) out.add(line);
    }
    Collections.sort(out);
    if (out.size() > 300) out = out.subList(0, 300);
    return out.isEmpty() ? "没有匹配的应用。" : android.text.TextUtils.join("\n", out);
  }
}
