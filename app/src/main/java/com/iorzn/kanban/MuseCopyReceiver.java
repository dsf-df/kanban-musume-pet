package com.iorzn.kanban;

import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

/** Tapped from the 「隧道地址变了」 notification: copies the new Muse setup (URL only, no access key) to the clipboard. */
public class MuseCopyReceiver extends BroadcastReceiver {
  public static final String ACTION = "com.iorzn.kanban.COPY_MUSE";
  @Override public void onReceive(Context c, Intent i) {
    if (i == null || !ACTION.equals(i.getAction())) return;
    String u = McpService.tunnelUrl();
    if (u.isEmpty() || !new Store(c).remoteAllowed()) { Toast.makeText(c, "隧道还没连好或已断开，稍后到看板娘里再复制", Toast.LENGTH_LONG).show(); return; }
    ClipboardManager cm = (ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
    cm.setPrimaryClip(ClipData.newPlainText("Muse 设置", McpService.museSetup(u)));
    Toast.makeText(c, "已复制新的 Muse 设置：打开 Muse App 粘贴发送，并更新连接器地址", Toast.LENGTH_LONG).show();
    try { ((android.app.NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).cancel(McpService.NOTIF_URL); } catch (Exception ignored) {}
  }
}
