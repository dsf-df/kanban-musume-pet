package com.iorzn.kanban;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.Collections;

/** Foreground service hosting the local MCP server (127.0.0.1 by default) so Muse Code etc. can control the phone. */
public class McpService extends Service {
  public static final String ACTION_STOP = "com.iorzn.kanban.MCP_STOP", ACTION_SYNC = "com.iorzn.kanban.MCP_SYNC";
  public static volatile boolean running = false; public static volatile String error = "";
  public static volatile McpService instance;
  public static final int NOTIF_URL = 9; static final String CH_URL = "mcpurl";
  private McpHttp http; private McpCore core; private CfTunnel tunnel; private int port;

  public static void start(Context c) {
    if (!new Store(c).remoteAllowed()) return; // 远程助手总开关关闭时不启动
    Intent i = new Intent(c, McpService.class);
    if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
  }
  public static void stop(Context c) { c.stopService(new Intent(c, McpService.class)); }
  /** One tap: MCP on + public Quick Tunnel on. */
  public static void connectMuse(Context c) {
    Store st = new Store(c); if (!st.remoteAllowed()) return;
    st.setMcpEnabled(true); st.setMcpTunnel(true);
    if (running) { Intent i = new Intent(c, McpService.class).setAction(ACTION_SYNC); if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i); }
    else start(c);
  }
  /** Turn the public tunnel off; the local MCP server keeps running. */
  public static void disconnectTunnel(Context c) {
    new Store(c).setMcpTunnel(false);
    if (running) { Intent i = new Intent(c, McpService.class).setAction(ACTION_SYNC); if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i); }
  }
  /** Public tunnel with no request for this long is closed automatically. */
  public static final long IDLE_OFF_MS = 30 * 60_000L;
  private final android.os.Handler idleH = new android.os.Handler(android.os.Looper.getMainLooper());
  private long tunnelSince;
  private final Runnable idleCheck = new Runnable() { @Override public void run() {
    if (http == null) return;
    if (tunnel != null) {
      long last = Math.max(http.lastRequestAt, tunnelSince);
      if (System.currentTimeMillis() - last >= IDLE_OFF_MS) {
        new Store(McpService.this).setMcpTunnel(false);
        syncTunnel(new Store(McpService.this));
        PetService p = PetService.instance;
        if (p != null) p.remoteSay("🌐 隧道 30 分钟没有使用，已自动断开。需要时再点「🌐 连接 Muse」。", "normal");
      }
    }
    if (tunnel != null) tunnel.watchdog();
    idleH.postDelayed(this, 60_000L);
  } };

  public static boolean tunnelWanted() { McpService m = instance; return m != null && m.tunnel != null && m.tunnel.wanted(); }
  public static String tunnelUrl() { McpService m = instance; return m != null && m.tunnel != null && m.tunnel.ready ? m.tunnel.url : ""; }
  public static String tunnelStatus(Context c) {
    McpService m = instance;
    if (m == null || m.tunnel == null) return "";
    CfTunnel t = m.tunnel;
    if (t.ready) return "🌐 公网地址：" + t.url + "/mcp";
    String s = t.state.isEmpty() ? "" : "⏳ " + t.state;
    if (!t.error.isEmpty()) s += (s.isEmpty() ? "" : "\n") + "⚠️ " + t.error;
    return s;
  }

  /** The ready-to-paste message for the Muse app (Chinese + English). Contains no secret. */
  public static String museSetup(String url) {
    String mcp = url + "/mcp";
    return "请把我的安卓手机添加为一个自定义 MCP 连接器（custom connector），名字叫「看板娘手机」。\n"
      + "Add my Android phone as a custom MCP connector named \"Kanban Phone\".\n\n"
      + "MCP 服务器地址 / Server URL（Streamable HTTP）：" + mcp + "\n"
      + "认证 / Authentication：Bearer token（请求头 Authorization: Bearer <访问密钥>）。请通过 Muse 的安全凭据流程（Secure credentials / Add custom connector）向我要访问密钥，不要让我把密钥贴在聊天里。\n"
      + "Ask me for the access key through Muse's secure credentials flow; do not ask me to paste the key into chat.\n\n"
      + "工具 / Tools：get_screen, tap, long_press, type_text, scroll, swipe, global_action, open_app, list_apps, wait, say\n\n"
      + "使用规则 / Rules:\n"
      + "- 先用 get_screen 看屏幕，再按元素编号 [id] 或坐标操作，每一步之后再看一次确认结果。\n"
      + "  Call get_screen first, act on element [id]s or coordinates, then look again after each step.\n"
      + "- 付款、发送、删除、安装、输入密码等敏感操作会在我手机上弹出确认，要等我点「确认」；被拒绝就停下并告诉我。\n"
      + "  Risky steps (pay, send, delete, install, passwords) wait for my OK on the phone; if declined, stop and tell me.\n"
      + "- 只有我明确让你操作手机时才使用这个连接器。Use it only when I explicitly ask you to use my phone.\n"
      + "- 这个网址每次重新连接都会变。连不上时，提醒我在看板娘里重新点「连接 Muse」并把新设置发给你，然后更新连接器地址。\n"
      + "  The URL changes on every reconnect; if it stops working, ask me for the new setup and update the connector URL.";
  }

  @Override public IBinder onBind(Intent i) { return null; }

  @Override public int onStartCommand(Intent i, int f, int id) {
    Store gate = new Store(this);
    if (!gate.remoteAllowed() || (i == null && !gate.mcpEnabled())) { // 总开关关闭，或系统重启了服务：一律不开
      gate.setMcpEnabled(false); gate.setMcpTunnel(false); stopSelf(); return START_NOT_STICKY;
    }
    if (i != null && ACTION_STOP.equals(i.getAction())) { Store s = new Store(this); s.setMcpEnabled(false); s.setMcpTunnel(false); stopSelf(); return START_NOT_STICKY; }
    goForeground();
    Store st = new Store(this);
    if (http == null) {
      PhoneTools tools = new PhoneTools(this);
      core = new McpCore(tools, "kanban-phone", "看板娘远程助手", "1.4.1", PhoneToolsSchema.INSTRUCTIONS);
      tools.core = core;
      port = st.mcpPort();
      http = new McpHttp(st.mcpLan(), port, st.mcpToken(), core);
      try { http.start(); running = true; error = ""; instance = this; }
      catch (Exception e) { error = "启动失败：" + e.getMessage() + "（端口可能被占用）"; running = false; http = null; stopSelf(); return START_NOT_STICKY; }
    }
    syncTunnel(st);
    idleH.removeCallbacks(idleCheck); idleH.postDelayed(idleCheck, 60_000L);
    return START_NOT_STICKY;
  }

  private void syncTunnel(Store st) {
    boolean want = st.mcpTunnel();
    if (want && tunnel == null) {
      tunnel = new CfTunnel(this, port, (url, changed0) -> {
        goForeground();
        SharedPreferences sp = st.sp(); String old = sp.getString("mcp_lasturl", ""); sp.edit().putString("mcp_lasturl", url).apply();
        boolean changed = ChatCore.urlChanged(old, url); // also true when the tunnel was restarted with a new address
        if (changed) { notifyUrlChanged(); PetService p = PetService.instance; if (p != null) p.remoteSay("🌐 隧道地址变了！Muse 里还是旧地址，所以会显示「连接错误」。点通知栏的「隧道地址变了」复制新的 Muse 设置，发给 Muse 并更新连接器地址。", "sad"); }
      });
      http.publicMode = true; tunnelSince = System.currentTimeMillis(); tunnel.start();
    } else if (!want && tunnel != null) {
      CfTunnel t = tunnel; tunnel = null; http.publicMode = false;
      new Thread(t::stop, "cf-stop").start();
    }
    goForeground();
  }

  private void notifyUrlChanged() {
    NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE); if (nm == null) return;
    if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(new NotificationChannel(CH_URL, "Muse 隧道地址变化", NotificationManager.IMPORTANCE_HIGH));
    int fl = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
    PendingIntent copy = PendingIntent.getBroadcast(this, 12, new Intent(this, MuseCopyReceiver.class).setAction(MuseCopyReceiver.ACTION), fl);
    Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CH_URL) : new Notification.Builder(this);
    b.setSmallIcon(R.drawable.ic_stat).setContentTitle("隧道地址变了").setContentText("点一下复制新的 Muse 设置，发给 Muse 并更新连接器地址")
      .setContentIntent(copy).setAutoCancel(true).addAction(new Notification.Action.Builder(null, "复制新设置", copy).build());
    if (Build.VERSION.SDK_INT < 26) b.setPriority(Notification.PRIORITY_HIGH);
    try { nm.notify(NOTIF_URL, b.build()); } catch (Exception ignored) {}
  }

  @Override public void onDestroy() {
    running = false; instance = null; idleH.removeCallbacks(idleCheck);
    if (tunnel != null) { CfTunnel t = tunnel; tunnel = null; t.stop(); }
    if (http != null) http.stop(); http = null;
    super.onDestroy();
  }

  public String status() {
    if (core == null) return "";
    StringBuilder sb = new StringBuilder();
    String c = core.clientName;
    sb.append("最近客户端：").append(c == null || c.isEmpty() ? "（还没有连接）" : c);
    if (http != null && !http.lastRemote.isEmpty()) sb.append(" @").append(http.lastRemote);
    if (http != null && http.rejected > 0) sb.append("\n已拒绝无密钥/错误密钥请求：").append(http.rejected).append(" 次").append(http.lockouts > 0 ? "（封禁 " + http.lockouts + " 个来源 15 分钟）" : "");
    if (core.lastCallAt > 0) sb.append("\n最近调用：").append(core.lastTool).append("，")
        .append((System.currentTimeMillis() - core.lastCallAt) / 1000).append(" 秒前");
    return sb.toString();
  }

  public static String lanIp() {
    try {
      for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
        if (!ni.isUp() || ni.isLoopback()) continue;
        for (InetAddress a : Collections.list(ni.getInetAddresses())) if (a instanceof Inet4Address && !a.isLoopbackAddress()) return a.getHostAddress();
      }
    } catch (Exception ignored) {}
    return null;
  }

  private void goForeground() {
    NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
    if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(new NotificationChannel("mcp", "远程助手", NotificationManager.IMPORTANCE_LOW));
    int fl = Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0;
    PendingIntent open = PendingIntent.getActivity(this, 10, new Intent(this, SettingsActivity.class), fl);
    PendingIntent stop = PendingIntent.getService(this, 11, new Intent(this, McpService.class).setAction(ACTION_STOP), fl);
    Store st = new Store(this);
    Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, "mcp") : new Notification.Builder(this);
    boolean tun = tunnel != null;
    String tt = tun ? (tunnel.ready ? "Muse 隧道已连接 · " + tunnel.url.replace("https://", "") : "Muse 隧道连接中…") : (st.mcpLan() ? "局域网 " : "仅本机 ") + "端口 " + st.mcpPort() + " · 远程助手已由你开启，用完请点「断开」";
    b.setSmallIcon(R.drawable.ic_stat).setContentTitle(tun ? "看板娘：远程助手（Muse）已开启" : "看板娘：远程助手（MCP）已开启")
      .setContentText(tt)
      .setContentIntent(open).setOngoing(true).addAction(new Notification.Action.Builder(null, "断开", stop).build());
    Notification n = b.build();
    if (Build.VERSION.SDK_INT >= 34) startForeground(8, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
    else startForeground(8, n);
  }
}
