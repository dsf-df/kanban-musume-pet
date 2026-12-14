package com.iorzn.kanban;

import android.accessibilityservice.AccessibilityService;
import android.content.ContentValues;
import android.graphics.Rect;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.provider.MediaStore;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Experimental "免费模式（模拟操作）": drives the official ChatGPT / Gemini / Grok / Claude apps through accessibility.
 * Only acts when the user sends a message from the pet. Selectors live in assets/selectors.json.
 */
public class DriveService extends AccessibilityService {
  public interface Cb { void progress(String s); void done(String reply); void fail(String msg); }
  public static volatile DriveService instance;
  private Handler bg, main;
  private volatile String lastPkg = null;
  private volatile boolean busy = false;
  private JSONObject cfg;

  @Override protected void onServiceConnected() {
    instance = this;
    HandlerThread t = new HandlerThread("drive"); t.start(); bg = new Handler(t.getLooper()); main = new Handler(Looper.getMainLooper());
    try (InputStream in = getAssets().open("selectors.json")) { cfg = new JSONObject(new String(Ai.readAll(in), StandardCharsets.UTF_8)); }
    catch (Exception e) { cfg = new JSONObject(); }
  }
  @Override public void onDestroy() { instance = null; super.onDestroy(); }
  @Override public void onInterrupt() {}
  @Override public void onAccessibilityEvent(AccessibilityEvent e) {
    if (e.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || e.getPackageName() == null) return;
    String p = e.getPackageName().toString();
    if (busy || p.equals(getPackageName()) || p.equals("com.android.systemui") || p.contains("inputmethod") || p.contains(".ime")) return;
    lastPkg = p;
  }
  public boolean isBusy() { return busy; }

  public void ask(String pkg, String prompt, boolean small, Cb cb) {
    if (busy) { cb.fail("上一条还在处理中，稍等一下～"); return; }
    busy = true;
    final String prev = lastPkg;
    bg.post(() -> {
      try {
        String r = run(pkg, prompt, small, prev, cb);
        main.post(() -> cb.done(r));
      } catch (Exception ex) {
        String m = ex.getMessage() == null ? ex.toString() : ex.getMessage();
        main.post(() -> cb.fail(m));
      } finally { busy = false; }
    });
  }

  private JSONObject sel(String pkg) {
    JSONObject apps = cfg.optJSONObject("apps"); JSONObject s = apps == null ? null : apps.optJSONObject(pkg);
    return s != null ? s : cfg.optJSONObject("default") != null ? cfg.optJSONObject("default") : new JSONObject();
  }
  private static List<String> arr(JSONObject o, String k) {
    List<String> l = new ArrayList<>(); JSONArray a = o.optJSONArray(k);
    if (a != null) for (int i = 0; i < a.length(); i++) l.add(a.optString(i)); return l;
  }
  private void progress(Cb cb, String s) { main.post(() -> cb.progress(s)); }
  private static void sleep(long ms) { try { Thread.sleep(ms); } catch (InterruptedException ignored) {} }

  private String run(String pkg, String prompt, boolean small, String prev, Cb cb) throws Exception {
    JSONObject s = sel(pkg);
    long launchWait = cfg.optLong("launchWaitMs", 12000), timeout = cfg.optLong("timeoutMs", 60000), stable = cfg.optLong("stableMs", 1600), poll = cfg.optLong("pollMs", 500);
    progress(cb, "正在打开对应 App…");
    final boolean[] smallUsed = {false};
    main.post(() -> { try { smallUsed[0] = Launch.openForDrive(this, pkg, small); } catch (Exception ignored) {} });
    AccessibilityNodeInfo input = null; long t0 = System.currentTimeMillis();
    sleep(900);
    while (System.currentTimeMillis() - t0 < launchWait) {
      AccessibilityNodeInfo root = rootOf(pkg);
      if (root != null) input = findInput(root, s);
      if (input != null) break;
      sleep(400);
    }
    if (input == null) { goBack(pkg, prev, smallUsed[0]); throw new Exception("没找到输入框（可能未登录、界面改版或被其他窗口挡住）。可在 App 里用『调试：导出当前界面节点』把界面发给开发者。"); }
    Set<String> before = new HashSet<>(); collectTexts(rootOf(pkg), before, null);
    progress(cb, "正在输入…");
    input.performAction(AccessibilityNodeInfo.ACTION_CLICK);
    input.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
    sleep(300);
    Bundle b = new Bundle(); b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, prompt);
    if (!input.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b)) {
      AccessibilityNodeInfo again = findInput(rootOf(pkg), s);
      if (again == null || !again.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b)) { goBack(pkg, prev, smallUsed[0]); throw new Exception("无法往输入框里填字。"); }
      input = again;
    }
    sleep(600);
    AccessibilityNodeInfo root = rootOf(pkg);
    AccessibilityNodeInfo send = root == null ? null : findSend(root, s, input);
    boolean sent = false;
    if (send != null) sent = send.performAction(AccessibilityNodeInfo.ACTION_CLICK);
    if (!sent && Build.VERSION.SDK_INT >= 30) {
      input.refresh();
      sent = input.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.getId());
    }
    if (!sent) { goBack(pkg, prev, smallUsed[0]); throw new Exception("没找到发送按钮。"); }
    progress(cb, "等待回复…");
    String head = prompt.length() > 24 ? prompt.substring(prompt.length() - 24) : prompt;
    List<String> ignore = arr(s, "ignoreTexts"), busyD = arr(s, "busyDescs");
    String last = "", reply = ""; long lastChange = System.currentTimeMillis(); t0 = System.currentTimeMillis();
    sleep(1200);
    while (System.currentTimeMillis() - t0 < timeout) {
      AccessibilityNodeInfo r = rootOf(pkg);
      if (r != null) {
        List<String> ordered = new ArrayList<>(); collectTexts(r, null, ordered);
        int after = -1;
        for (int i = 0; i < ordered.size(); i++) { String x = ordered.get(i); if (x.contains(head) || prompt.contains(x) && x.length() > 6) after = i; }
        StringBuilder sb = new StringBuilder();
        for (int i = after + 1; i < ordered.size(); i++) {
          String x = ordered.get(i).trim();
          if (x.isEmpty() || before.contains(x) || ignore.contains(x) || prompt.contains(x)) continue;
          if (sb.length() > 0) sb.append('\n'); sb.append(x);
        }
        String cur = sb.toString().trim();
        boolean working = hasDesc(r, busyD);
        if (!cur.equals(last)) { last = cur; lastChange = System.currentTimeMillis(); }
        else if (!cur.isEmpty() && !working && System.currentTimeMillis() - lastChange >= stable) { reply = cur; break; }
      }
      sleep(poll);
    }
    if (reply.isEmpty()) reply = last;
    goBack(pkg, prev, smallUsed[0]);
    if (reply.isEmpty()) throw new Exception("等了很久没读到回复，可能网络慢或界面识别失败。");
    return reply;
  }

  private void goBack(String pkg, String prev, boolean small) {
    for (int i = 0; i < 3; i++) {
      AccessibilityNodeInfo r = rootOf(pkg);
      if (r == null) break;
      AccessibilityNodeInfo a = getRootInActiveWindow();
      if (a != null && a.getPackageName() != null && !pkg.contentEquals(a.getPackageName()) && small) break;
      performGlobalAction(GLOBAL_ACTION_BACK); sleep(450);
    }
    if (!small) {
      sleep(250);
      AccessibilityNodeInfo a = getRootInActiveWindow();
      String cur = a == null || a.getPackageName() == null ? "" : a.getPackageName().toString();
      if (prev != null && !prev.equals(pkg) && !cur.equals(prev)) main.post(() -> Launch.openPkg(this, prev));
      else if (cur.equals(pkg)) performGlobalAction(GLOBAL_ACTION_HOME);
    }
  }

  private AccessibilityNodeInfo rootOf(String pkg) {
    try {
      if (Build.VERSION.SDK_INT >= 21) {
        for (AccessibilityWindowInfo w : getWindows()) {
          AccessibilityNodeInfo r = w.getRoot();
          if (r != null && r.getPackageName() != null && pkg.contentEquals(r.getPackageName())) return r;
        }
      }
      AccessibilityNodeInfo r = getRootInActiveWindow();
      if (r != null && r.getPackageName() != null && pkg.contentEquals(r.getPackageName())) return r;
    } catch (Exception ignored) {}
    return null;
  }

  private static String hint(AccessibilityNodeInfo n) {
    CharSequence h = Build.VERSION.SDK_INT >= 26 ? n.getHintText() : null;
    if (h == null) h = n.getText(); return h == null ? "" : h.toString();
  }
  private AccessibilityNodeInfo findInput(AccessibilityNodeInfo root, JSONObject s) {
    if (root == null) return null;
    List<AccessibilityNodeInfo> eds = new ArrayList<>(); walk(root, n -> { if (n.isEditable() && n.isVisibleToUser()) eds.add(n); });
    if (eds.isEmpty()) return null;
    for (String id : arr(s, "inputIds")) for (AccessibilityNodeInfo n : eds) { String v = n.getViewIdResourceName(); if (v != null && (v.equals(id) || v.endsWith("/" + id) || v.endsWith(id))) return n; }
    for (String h : arr(s, "inputHints")) for (AccessibilityNodeInfo n : eds) if (hint(n).toLowerCase(Locale.ROOT).contains(h.toLowerCase(Locale.ROOT))) return n;
    AccessibilityNodeInfo best = null; int by = -1; Rect r = new Rect();
    for (AccessibilityNodeInfo n : eds) { n.getBoundsInScreen(r); if (r.bottom > by) { by = r.bottom; best = n; } }
    return best;
  }
  private static boolean matches(AccessibilityNodeInfo n, List<String> labels) {
    String d = n.getContentDescription() == null ? "" : n.getContentDescription().toString().toLowerCase(Locale.ROOT);
    String t = n.getText() == null ? "" : n.getText().toString().toLowerCase(Locale.ROOT);
    String id = n.getViewIdResourceName() == null ? "" : n.getViewIdResourceName().toLowerCase(Locale.ROOT);
    for (String l : labels) { String x = l.toLowerCase(Locale.ROOT); if (d.equals(x) || d.startsWith(x) || t.equals(x)) return true; }
    return id.contains("send") || id.contains("submit");
  }
  private static AccessibilityNodeInfo clickable(AccessibilityNodeInfo n) {
    for (int i = 0; n != null && i < 4; i++) { if (n.isClickable() && n.isEnabled()) return n; n = n.getParent(); } return null;
  }
  private AccessibilityNodeInfo findSend(AccessibilityNodeInfo root, JSONObject s, AccessibilityNodeInfo input) {
    List<String> labels = arr(s, "sendDescs");
    List<AccessibilityNodeInfo> hits = new ArrayList<>(); walk(root, n -> { if (n.isVisibleToUser() && matches(n, labels)) hits.add(n); });
    for (AccessibilityNodeInfo h : hits) { AccessibilityNodeInfo c = clickable(h); if (c != null) return c; }
    Rect ir = new Rect(); input.getBoundsInScreen(ir);
    List<AccessibilityNodeInfo> cands = new ArrayList<>();
    walk(root, n -> { if (n.isClickable() && n.isEnabled() && n.isVisibleToUser() && !n.isEditable()) cands.add(n); });
    AccessibilityNodeInfo best = null; int bestX = -1; Rect r = new Rect();
    for (AccessibilityNodeInfo n : cands) {
      n.getBoundsInScreen(r);
      boolean band = r.centerY() > ir.top - ir.height() && r.centerY() < ir.bottom + ir.height();
      if (band && r.left >= ir.centerX() && r.width() < ir.width() && r.centerX() > bestX) { bestX = r.centerX(); best = n; }
    }
    return best;
  }
  private static boolean hasDesc(AccessibilityNodeInfo root, List<String> labels) {
    final boolean[] f = {false};
    walk(root, n -> { if (f[0] || n.getContentDescription() == null || !n.isVisibleToUser()) return;
      String d = n.getContentDescription().toString().toLowerCase(Locale.ROOT);
      for (String l : labels) if (d.startsWith(l.toLowerCase(Locale.ROOT))) { f[0] = true; return; } });
    return f[0];
  }
  private static void collectTexts(AccessibilityNodeInfo root, Set<String> set, List<String> list) {
    if (root == null) return;
    walk(root, n -> { if (n.isEditable() || n.getText() == null) return; String t = n.getText().toString().trim(); if (t.isEmpty()) return;
      if (set != null) set.add(t); if (list != null) list.add(t); });
  }
  interface V { void v(AccessibilityNodeInfo n); }
  private static void walk(AccessibilityNodeInfo n, V v) { walk(n, v, 0); }
  private static void walk(AccessibilityNodeInfo n, V v, int depth) {
    if (n == null || depth > 60) return; v.v(n);
    for (int i = 0; i < n.getChildCount(); i++) { AccessibilityNodeInfo c = null; try { c = n.getChild(i); } catch (Exception ignored) {} if (c != null) walk(c, v, depth + 1); }
  }

  /** 调试：导出当前界面所有窗口的节点树，保存到 下载/ 目录。返回保存位置。 */
  public String dump() {
    StringBuilder sb = new StringBuilder("# 看板娘 节点导出 " + new java.util.Date() + "\n# Android " + Build.VERSION.RELEASE + " / " + Build.MANUFACTURER + " " + Build.MODEL + "\n");
    try {
      for (AccessibilityWindowInfo w : getWindows()) {
        AccessibilityNodeInfo r = w.getRoot(); Rect wb = new Rect(); w.getBoundsInScreen(wb);
        sb.append("\n== window type=").append(w.getType()).append(" active=").append(w.isActive()).append(" bounds=").append(wb.toShortString())
          .append(" pkg=").append(r == null ? "?" : r.getPackageName()).append('\n');
        if (r != null) dumpNode(r, sb, 0);
      }
    } catch (Exception e) { sb.append("error: ").append(e); }
    String name = "kanban-nodes-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new java.util.Date()) + ".txt";
    byte[] data = sb.toString().getBytes(StandardCharsets.UTF_8);
    try {
      File dir = new File(getExternalFilesDir(null), "dumps"); dir.mkdirs();
      try (FileOutputStream fo = new FileOutputStream(new File(dir, "last.txt"))) { fo.write(data); }
    } catch (Exception ignored) {}
    if (Build.VERSION.SDK_INT >= 29) {
      try {
        ContentValues cv = new ContentValues(); cv.put(MediaStore.Downloads.DISPLAY_NAME, name); cv.put(MediaStore.Downloads.MIME_TYPE, "text/plain");
        cv.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
        android.net.Uri u = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
        if (u != null) try (OutputStream os = getContentResolver().openOutputStream(u)) { os.write(data); return "下载/" + name; }
      } catch (Exception ignored) {}
    }
    return "Android/data/" + getPackageName() + "/files/dumps/last.txt";
  }
  private static void dumpNode(AccessibilityNodeInfo n, StringBuilder sb, int d) {
    if (d > 60 || sb.length() > 400000) return;
    Rect r = new Rect(); n.getBoundsInScreen(r);
    for (int i = 0; i < d; i++) sb.append("  ");
    sb.append(n.getClassName());
    if (n.getViewIdResourceName() != null) sb.append(" id=").append(n.getViewIdResourceName());
    if (n.getText() != null) sb.append(" text=\"").append(n.getText().toString().replace('\n', ' ')).append('"');
    if (n.getContentDescription() != null) sb.append(" desc=\"").append(n.getContentDescription()).append('"');
    if (Build.VERSION.SDK_INT >= 26 && n.getHintText() != null) sb.append(" hint=\"").append(n.getHintText()).append('"');
    if (n.isEditable()) sb.append(" [editable]"); if (n.isClickable()) sb.append(" [clickable]"); if (n.isScrollable()) sb.append(" [scroll]");
    if (!n.isVisibleToUser()) sb.append(" [hidden]");
    sb.append(' ').append(r.toShortString()).append('\n');
    for (int i = 0; i < n.getChildCount(); i++) { AccessibilityNodeInfo c = n.getChild(i); if (c != null) dumpNode(c, sb, d + 1); }
  }
}
