package com.iorzn.kanban;

import android.graphics.Rect;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityNodeInfo;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/**
 * 代理模式（操控手机）: an OpenClaw-style loop. Read the screen through the accessibility service,
 * ask the LLM for ONE next action as JSON, run it, wait for the UI to settle, repeat.
 */
public final class Agent implements Runnable {
  public interface Ui {
    void step(String text, String mood);          // mood: think / act / happy / sad / ask
    void confirm(String question);                // answer with Agent.confirm(boolean)
    void ask(String question);                    // answer with Agent.answer(String)
    void finished(String summary, boolean ok);
  }
  public static final int MAX_STEPS = 25;
  private static final Object CANCEL = new Object();
  private static final Pattern RISK = Pattern.compile("(支付|付款|转账|汇款|购买|下单|结算|提交订单|红包|充值|发送|发布|发表|发帖|转发|回复|评论|提交|删除|清空|卸载|安装|格式化|恢复出厂|注销|退出登录|密码|验证码|pay|send|post|publish|tweet|reply|submit|delete|remove|uninstall|install|buy|purchase|checkout|transfer|password)", Pattern.CASE_INSENSITIVE);
  private static final Pattern SECRET_FIELD = Pattern.compile("(密码|验证码|口令|password|passcode|pin|otp)", Pattern.CASE_INSENSITIVE);
  private static final Pattern SEARCH_FIELD = Pattern.compile("(搜索|search|网址|url|地址|查找)", Pattern.CASE_INSENSITIVE);

  private final Store st; private final Chars.Ch ch; private final String goal; private final Ui ui;
  private final Handler main = new Handler(Looper.getMainLooper());
  private final LinkedBlockingQueue<Object> answers = new LinkedBlockingQueue<>();
  private final List<String> steps = new ArrayList<>();
  private volatile boolean cancelled = false; private boolean vision, museApp;

  public Agent(Store st, Chars.Ch ch, String goal, Ui ui) { this.st = st; this.ch = ch; this.goal = goal; this.ui = ui; vision = st.agVision(); }

  public void cancel() { cancelled = true; answers.offer(CANCEL); }
  public boolean isCancelled() { return cancelled; }
  public void confirm(boolean ok) { answers.offer(ok); }
  public void answer(String s) { answers.offer(s == null ? "" : s); }

  private void post(Runnable r) { if (!cancelled) main.post(r); }
  private void step(String t, String mood) { post(() -> ui.step(t, mood)); }
  private static void sleep(long ms) { try { Thread.sleep(ms); } catch (InterruptedException ignored) {} }

  private Object waitAnswer() throws Exception {
    long t0 = System.currentTimeMillis();
    while (!cancelled && System.currentTimeMillis() - t0 < 10 * 60_000L) {
      Object o = answers.poll(500, TimeUnit.MILLISECONDS);
      if (o == CANCEL) break; if (o != null) return o;
    }
    throw new InterruptedException("cancel");
  }

  @Override public void run() {
    String summary; boolean ok = false;
    try {
      DriveService d = DriveService.instance;
      if (d == null) throw new Exception("代理模式需要先开启无障碍服务「看板娘·免费模式」。");
      museApp = Store.AG_MUSE_APP.equals(st.agProv());
      if (museApp) { vision = false; if (!Launch.installed(d, st.musePkg())) throw new Exception("没检测到 Muse App（包名 " + st.musePkg() + "）。请先安装并登录，或在 设置 里改「Muse App 包名」。"); }
      else if (!st.agHasKey()) throw new Exception("还没填代理模式大脑的 API Key：长按我 → 设置 →「代理模式大脑」。");
      int badJson = 0; summary = null;
      for (int i = 1; i <= MAX_STEPS && !cancelled; i++) {
        d = DriveService.instance; if (d == null) throw new Exception("无障碍服务被系统关掉了。");
        step("第 " + i + " 步：看看屏幕…", "think");
        DriveService.Screen sc = d.screen();
        String shot = vision && Build.VERSION.SDK_INT >= 30 ? d.screenshotB64(720) : null;
        if (cancelled) break;
        step("第 " + i + " 步：" + (museApp ? "去 Muse App 问下一步（比较慢）…" : "思考中…"), "think");
        JSONObject act;
        try { act = callLlm(sc, shot, i); badJson = 0; }
        catch (org.json.JSONException je) { if (++badJson >= 3) throw new Exception("大脑连续返回了看不懂的内容，先停下来。"); steps.add(i + ". （模型输出不是合法 JSON，已忽略）"); continue; }
        if (cancelled) break;
        if (museApp) { // we went to the Muse app and came back: refresh element handles if the screen is unchanged
          d.waitSettle(); DriveService.Screen sc2 = d.screen();
          if (sc2.sig.equals(sc.sig)) sc = sc2; else if (!sc2.pkg.equals(sc.pkg)) steps.add(i + ". （从 Muse 切回后前台是 " + sc2.pkg + "，不是 " + sc.pkg + "）");
        }
        String a = act.optString("action", "").trim().toLowerCase(java.util.Locale.ROOT);
        String desc = describe(act, sc), thought = act.optString("thought", "");
        if (a.equals("done")) { summary = act.optString("summary", "搞定啦～"); ok = true; break; }
        if (a.equals("ask_user")) {
          String q = act.optString("question", "需要你告诉我点什么～");
          post(() -> ui.ask(q));
          String ans = String.valueOf(waitAnswer());
          steps.add(i + ". ask_user「" + q + "」→ 主人回答：「" + ans + "」");
          continue;
        }
        step("第 " + i + " 步：" + desc + (thought.isEmpty() ? "" : "\n💭 " + clip(thought, 80)), "act");
        if (a.equals("type") && leaksKey(act.optString("text"))) { steps.add(i + ". " + desc + " → 已拒绝：不允许输入保存的 API Key"); continue; }
        String risk = risk(a, act, sc);
        if (risk != null) {
          final String q = "⚠️ " + risk + "\n要我继续这一步吗？";
          post(() -> ui.confirm(q));
          Object o = waitAnswer();
          if (!(o instanceof Boolean) || !((Boolean) o)) { steps.add(i + ". " + desc + " → 主人取消了这一步，不要再尝试，换个办法或用 done 结束"); step("好，这步不做了…", "sad"); continue; }
        }
        String res;
        try { res = exec(d, a, act, sc); } catch (Exception ex) { res = "失败：" + ex.getMessage(); }
        steps.add(i + ". " + desc + " → " + res);
        if (!a.equals("wait")) d.waitSettle();
      }
      if (cancelled) return;
      if (summary == null) summary = "已经做了 " + MAX_STEPS + " 步还没完成，先停下来啦，你看看现在的屏幕～";
    } catch (InterruptedException ie) { return; }
    catch (Exception e) {
      String m = e.getMessage() == null ? e.toString() : e.getMessage();
      if (e instanceof java.net.UnknownHostException) m = "网络不通或域名无法解析";
      else if (e instanceof java.net.SocketTimeoutException) m = "大脑响应超时，稍后再试";
      summary = "😣 " + m;
    }
    final String s = summary; final boolean fok = ok;
    if (!cancelled) main.post(() -> ui.finished(s, fok));
  }

  // ---------------- LLM ----------------
  static String system(Chars.Ch c) {
    return "你是安卓手机上的操作代理，名字叫「" + c.name + "」，通过无障碍服务一步一步操作手机来完成主人的目标。\n"
      + "每轮我会给你：目标、之前的步骤和结果、当前屏幕的可见元素列表（有时还有截图）。\n"
      + "你每次只输出一个 JSON 对象，不要 Markdown、不要任何其他文字：\n"
      + "{\"thought\":\"一句中文：看到了什么、为什么这样做\",\"action\":\"动作名\",...参数...,\"risky\":false}\n"
      + "可用动作：\n"
      + "- open_app {\"app\":\"应用名或包名\"}\n"
      + "- tap {\"id\":元素编号}\n"
      + "- tap_xy {\"x\":横坐标,\"y\":纵坐标}（真实屏幕像素；只在列表里没有对应元素时用）\n"
      + "- long_press {\"id\":编号} 或 {\"x\":..,\"y\":..}\n"
      + "- type {\"id\":输入框编号,\"text\":\"文字\",\"enter\":false}（替换原有内容；enter=true 表示输完按回车/搜索）\n"
      + "- scroll {\"dir\":\"down|up|left|right\",\"id\":可选的可滚动元素编号}（down=看下面的内容）\n"
      + "- swipe {\"x\":..,\"y\":..,\"x2\":..,\"y2\":..,\"ms\":300}\n"
      + "- back / home / recents {}\n"
      + "- wait {\"ms\":1000}\n"
      + "- ask_user {\"question\":\"问主人的问题\"}（缺信息、要主人做选择、需要登录/密码/验证码时）\n"
      + "- done {\"summary\":\"给主人的简短中文总结\"}（完成了，或确定做不到时）\n"
      + "规则：\n"
      + "1. 优先用元素编号，不要猜坐标。打开应用用 open_app，不要在桌面找图标。\n"
      + "2. 付款、转账、购买下单、发送消息/发帖/发邮件、删除、安装或卸载应用、输入密码或验证码的操作，risky 必须为 true（会先请主人确认）。\n"
      + "3. 绝不输入任何 API Key 或密码；需要密码时用 ask_user 让主人自己输入。\n"
      + "4. 同一个动作失败或屏幕没变化时换办法，不要原样重复。\n"
      + "5. 目标达成立刻 done。最多 " + MAX_STEPS + " 步。";
  }

  private JSONObject callLlm(DriveService.Screen sc, String shot, int i) throws Exception {
    StringBuilder u = new StringBuilder();
    u.append("目标：").append(goal).append("\n第 ").append(i).append(" 步（最多 ").append(MAX_STEPS).append("）\n");
    u.append("屏幕尺寸：").append(sc.w).append("×").append(sc.h).append("，当前前台应用：").append(sc.pkg).append('\n');
    u.append("之前的步骤：\n");
    if (steps.isEmpty()) u.append("（无）\n");
    else for (int k = Math.max(0, steps.size() - 15); k < steps.size(); k++) u.append(steps.get(k)).append('\n');
    u.append("当前屏幕元素（[编号] 类型 \"文字\" @中心坐标 属性）：\n").append(sc.text);
    if (shot != null) u.append("\n（附截图，已缩小；坐标请用上面的真实屏幕像素）");
    u.append("\n请输出下一步 JSON。");
    String raw;
    if (museApp) return AgentText.parseAction(askMuseApp(sc, i));
    try { raw = llm(st, system(ch), u.toString(), shot); }
    catch (Exception e) {
      if (shot != null && String.valueOf(e.getMessage()).startsWith("HTTP 4")) { vision = false; raw = llm(st, system(ch), u.toString(), null); }
      else throw e;
    }
    String s = raw == null ? "" : raw.trim();
    int a = s.indexOf('{'), b = s.lastIndexOf('}');
    if (a < 0 || b <= a) throw new org.json.JSONException("no json");
    return new JSONObject(s.substring(a, b + 1));
  }

  private String askMuseApp(DriveService.Screen sc, int i) throws Exception {
    DriveService d = DriveService.instance; if (d == null) throw new Exception("无障碍服务被关掉了。");
    String prompt = AgentText.compactPrompt(goal, i, MAX_STEPS, sc.w, sc.h, sc.pkg, steps, sc.text, 3500);
    final int si = i;
    return d.askBlocking(st.musePkg(), prompt, st.freeform(), sc.pkg, new DriveService.Cb() {
      @Override public void progress(String s) { step("第 " + si + " 步（Muse App）：" + s, "think"); }
      @Override public void done(String reply) {}
      @Override public void fail(String msg) {}
    });
  }

  /** One OpenAI-compatible chat completion (Muse / OpenAI / Gemini OpenAI-endpoint / custom). */
  static String llm(Store st, String sys, String user, String jpegB64) throws Exception {
    String base = Ai.trimSlash(st.agBase()), model = st.agModel(), key = st.agKey();
    JSONObject body = new JSONObject().put("model", model);
    if (Store.AG_MUSE.equals(st.agProv()) || base.contains("api.meta.ai")) body.put("reasoning_effort", "low");
    Object content = user;
    if (jpegB64 != null) content = new JSONArray().put(new JSONObject().put("type", "text").put("text", user))
        .put(new JSONObject().put("type", "image_url").put("image_url", new JSONObject().put("url", "data:image/jpeg;base64," + jpegB64)));
    body.put("messages", new JSONArray().put(new JSONObject().put("role", "system").put("content", sys))
        .put(new JSONObject().put("role", "user").put("content", content)));
    JSONObject r = Ai.post(base + "/chat/completions", body, new String[]{"Authorization", "Bearer " + key});
    JSONObject msg = r.getJSONArray("choices").getJSONObject(0).getJSONObject("message");
    Object c = msg.opt("content");
    if (c instanceof JSONArray) { StringBuilder sb = new StringBuilder(); JSONArray arr = (JSONArray) c; for (int k = 0; k < arr.length(); k++) sb.append(arr.optJSONObject(k) == null ? "" : arr.optJSONObject(k).optString("text")); return sb.toString(); }
    return c == null || c == JSONObject.NULL ? "" : c.toString();
  }

  /** 设置页「测试连接」. */
  public static String ping(Store st) throws Exception { return llm(st, "你是连通性测试。", "只回复两个字：好的", null); }

  // ---------------- safety ----------------
  private boolean leaksKey(String text) { return leaksKey(st, text); }
  static boolean leaksKey(Store st, String text) {
    if (text == null || text.isEmpty()) return false;
    for (String k : st.allKeys()) {
      if (k.length() < 8) continue;
      if (text.contains(k) || (text.length() >= 12 && k.contains(text))) return true;
    }
    return false;
  }
  static String risk(String a, JSONObject act, DriveService.Screen sc) {
    boolean flagged = act.optBoolean("risky", false);
    String label = "";
    AccessibilityNodeInfo n = null;
    int id = act.optInt("id", -1);
    if (id >= 0 && id < sc.nodes.size()) { n = sc.nodes.get(id); label = sc.labels.get(id); }
    else if (act.has("x") && act.has("y")) { int k = sc.at(act.optInt("x"), act.optInt("y")); if (k >= 0) { n = sc.nodes.get(k); label = sc.labels.get(k); } }
    if (a.equals("tap") || a.equals("tap_xy") || a.equals("long_press")) {
      if (RISK.matcher(label).find()) return "要点「" + clip(label, 30) + "」，可能会付款/发送/删除/安装。";
    }
    if (a.equals("type")) {
      boolean pw = n != null && n.isPassword();
      if (pw || SECRET_FIELD.matcher(label).find()) return "要往密码/验证码框里输入内容。";
      if (act.optBoolean("enter", false) && !SEARCH_FIELD.matcher(label).find()) return "输入「" + clip(act.optString("text"), 30) + "」后要按回车，可能会直接发送出去。";
    }
    if (a.equals("open_app") && RISK.matcher(act.optString("app")).find()) flagged = true;
    if (flagged) return "这一步可能有风险：" + describe(act, sc);
    return null;
  }

  // ---------------- execution ----------------
  private String exec(DriveService d, String a, JSONObject act, DriveService.Screen sc) throws Exception {
    switch (a) {
      case "open_app": {
        String q = act.optString("app", act.optString("package", act.optString("name", "")));
        String pkg = Launch.findPkg(d, q);
        if (pkg == null) return "没找到应用「" + q + "」";
        main.post(() -> Launch.openPkg(d, pkg)); sleep(1500); return "已打开 " + pkg;
      }
      case "tap": { AccessibilityNodeInfo n = node(act, sc); return d.click(n) ? "成功" : "点击失败"; }
      case "tap_xy": return d.tap(act.optInt("x"), act.optInt("y"), 60) ? "成功" : "手势失败";
      case "long_press": {
        int id = act.optInt("id", -1);
        if (id >= 0) return d.longClick(node(act, sc)) ? "成功" : "长按失败";
        return d.tap(act.optInt("x"), act.optInt("y"), 900) ? "成功" : "手势失败";
      }
      case "type": {
        int id = act.optInt("id", -1);
        AccessibilityNodeInfo n = id >= 0 ? node(act, sc) : null;
        boolean okT = d.setText(n, act.optString("text", ""));
        if (!okT) return "输入失败（这个元素可能不能输入）";
        if (act.optBoolean("enter", false)) { sleep(300); return d.enter(n) ? "已输入并回车" : "已输入，但回车失败（试试点搜索/发送按钮）"; }
        return "已输入";
      }
      case "scroll": {
        int id = act.optInt("id", -1);
        return d.scroll(id >= 0 && id < sc.nodes.size() ? sc.nodes.get(id) : null, act.optString("dir", "down"), sc) ? "已滚动" : "滚动失败";
      }
      case "swipe": return d.swipe(act.optInt("x"), act.optInt("y"), act.optInt("x2"), act.optInt("y2"), Math.max(80, Math.min(2000, act.optInt("ms", 300)))) ? "成功" : "手势失败";
      case "back": return d.global(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK) ? "成功" : "失败";
      case "home": return d.global(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME) ? "成功" : "失败";
      case "recents": return d.global(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_RECENTS) ? "成功" : "失败";
      case "wait": sleep(Math.max(300, Math.min(8000, act.optInt("ms", 1500)))); return "已等待";
      default: return "未知动作「" + a + "」，请只用规定的动作";
    }
  }
  private AccessibilityNodeInfo node(JSONObject act, DriveService.Screen sc) throws Exception {
    int id = act.optInt("id", -1);
    if (id < 0 || id >= sc.nodes.size()) throw new Exception("元素编号 " + id + " 不存在");
    return sc.nodes.get(id);
  }
  static String clip(String s, int n) { if (s == null) return ""; s = s.replace('\n', ' '); return s.length() > n ? s.substring(0, n) + "…" : s; }
  static String describe(JSONObject act, DriveService.Screen sc) {
    String a = act.optString("action", "");
    int id = act.optInt("id", -1);
    String label = id >= 0 && id < sc.labels.size() ? sc.labels.get(id) : "";
    String tgt = label.isEmpty() ? (id >= 0 ? "#" + id : "") : "「" + clip(label, 24) + "」";
    switch (a) {
      case "open_app": return "打开 " + act.optString("app", act.optString("package", ""));
      case "tap": return "点 " + tgt;
      case "tap_xy": return "点坐标 (" + act.optInt("x") + "," + act.optInt("y") + ")";
      case "long_press": return "长按 " + (tgt.isEmpty() ? "(" + act.optInt("x") + "," + act.optInt("y") + ")" : tgt);
      case "type": return "在 " + tgt + " 输入「" + clip(act.optString("text"), 30) + "」" + (act.optBoolean("enter") ? " 并回车" : "");
      case "scroll": return "滚动 " + act.optString("dir", "down");
      case "swipe": return "滑动";
      case "back": return "返回"; case "home": return "回桌面"; case "recents": return "最近任务";
      case "wait": return "等一下";
      case "ask_user": return "问你：" + act.optString("question");
      case "done": return "完成";
      default: return a;
    }
  }
  @SuppressWarnings("unused") private static Rect r(AccessibilityNodeInfo n) { Rect x = new Rect(); n.getBoundsInScreen(x); return x; }
}
