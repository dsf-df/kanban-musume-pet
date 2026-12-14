package com.iorzn.kanban;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.Collections;

/** Foreground service hosting the local MCP server (127.0.0.1 by default) so Muse Code etc. can control the phone. */
public class McpService extends Service {
  public static final String ACTION_STOP = "com.iorzn.kanban.MCP_STOP";
  public static volatile boolean running = false; public static volatile String error = "";
  public static volatile McpService instance;
  private McpHttp http; private McpCore core;

  public static void start(Context c) {
    Intent i = new Intent(c, McpService.class);
    if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
  }
  public static void stop(Context c) { c.stopService(new Intent(c, McpService.class)); }

  @Override public IBinder onBind(Intent i) { return null; }

  @Override public int onStartCommand(Intent i, int f, int id) {
    if (i != null && ACTION_STOP.equals(i.getAction())) { new Store(this).setMcpEnabled(false); stopSelf(); return START_NOT_STICKY; }
    goForeground();
    if (http == null) {
      Store st = new Store(this);
      PhoneTools tools = new PhoneTools(this);
      core = new McpCore(tools, "kanban-phone", "看板娘手机控制", "1.2.0", PhoneToolsSchema.INSTRUCTIONS);
      tools.core = core;
      http = new McpHttp(st.mcpLan(), st.mcpPort(), st.mcpToken(), core);
      try { http.start(); running = true; error = ""; instance = this; }
      catch (Exception e) { error = "启动失败：" + e.getMessage() + "（端口可能被占用）"; running = false; http = null; stopSelf(); return START_NOT_STICKY; }
    }
    return START_STICKY;
  }

  @Override public void onDestroy() {
    running = false; instance = null;
    if (http != null) http.stop(); http = null;
    super.onDestroy();
  }

  public String status() {
    if (core == null) return "";
    StringBuilder sb = new StringBuilder();
    String c = core.clientName;
    sb.append("最近客户端：").append(c == null || c.isEmpty() ? "（还没有连接）" : c);
    if (http != null && !http.lastRemote.isEmpty()) sb.append(" @").append(http.lastRemote);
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
    if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(new NotificationChannel("mcp", "MCP 服务", NotificationManager.IMPORTANCE_LOW));
    int fl = Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0;
    PendingIntent open = PendingIntent.getActivity(this, 10, new Intent(this, SettingsActivity.class), fl);
    PendingIntent stop = PendingIntent.getService(this, 11, new Intent(this, McpService.class).setAction(ACTION_STOP), fl);
    Store st = new Store(this);
    Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, "mcp") : new Notification.Builder(this);
    b.setSmallIcon(R.drawable.ic_stat).setContentTitle("看板娘 MCP 服务运行中")
      .setContentText((st.mcpLan() ? "局域网 " : "仅本机 ") + "端口 " + st.mcpPort() + " · AI 可以通过它操控手机")
      .setContentIntent(open).setOngoing(true).addAction(new Notification.Action.Builder(null, "断开", stop).build());
    Notification n = b.build();
    if (Build.VERSION.SDK_INT >= 34) startForeground(8, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
    else startForeground(8, n);
  }
}
