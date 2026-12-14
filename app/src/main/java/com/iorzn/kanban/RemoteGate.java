package com.iorzn.kanban;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;

/** Master switch for all remote-assistant features (MCP, Muse tunnel, agent mode). Default off; turning it on takes 3 confirmations. */
public final class RemoteGate {
  public interface Done { void done(boolean enabled); }
  public static final String PHRASE = "我确认";
  private RemoteGate() {}

  public static boolean on(Context c) { return new Store(c).remoteAllowed(); }

  /** Turns everything remote off: master switch, MCP server, tunnel, running agent. */
  public static void turnAllOff(Context c) {
    Store st = new Store(c);
    st.setRemoteAllowed(false); st.setMcpEnabled(false); st.setMcpTunnel(false);
    McpService.stop(c);
    PetService p = PetService.instance;
    if (p != null) p.stopAgentForGate();
  }

  public static void askEnable(final Activity a, final Done done) {
    new AlertDialog.Builder(a).setTitle("第 1/3 步：开启「允许远程助手」？")
      .setMessage("开启后，你可以使用这些功能：\n• MCP 服务：让你自己的 AI（如 Muse Code）通过看板娘的无障碍服务替你操作手机\n• 连接 Muse：通过免费临时隧道，让 Muse App 从云端连接这台手机\n• 代理模式：由你选择的大模型按你说的目标替你操作手机\n\n这些功能会读取屏幕内容并替你点按、输入。付款、发送、删除、安装、输密码等敏感操作仍会请你确认。\n\n只有你本人需要、并且了解风险时才开启。用完请关闭。")
      .setCancelable(false)
      .setNegativeButton("取消", (d, w) -> done.done(false))
      .setPositiveButton("我了解，继续", (d, w) -> step2(a, done)).show();
  }

  private static void step2(final Activity a, final Done done) {
    new AlertDialog.Builder(a).setTitle("第 2/3 步：防骗提醒 ⚠️")
      .setMessage("任何人拿到「公网网址 + 访问密钥」，都能通过远程助手操作这台手机，看到屏幕上的内容。\n\n骗子常常冒充客服、公检法或「领导」，让人安装或打开远程控制类应用，再诱导转账、提供验证码。\n\n如果是陌生人让你打开，请立即停止！\n\n国家反诈中心提醒：不轻信、不透露、不转账。")
      .setCancelable(false)
      .setNegativeButton("停止", (d, w) -> done.done(false))
      .setPositiveButton("是我本人需要，继续", (d, w) -> step3(a, done)).show();
  }

  private static void step3(final Activity a, final Done done) {
    final EditText et = new EditText(a);
    et.setSingleLine(true); et.setHint("请输入：" + PHRASE); et.setInputType(InputType.TYPE_CLASS_TEXT);
    LinearLayout box = new LinearLayout(a); box.setOrientation(LinearLayout.VERTICAL);
    int pad = (int) (20 * a.getResources().getDisplayMetrics().density); box.setPadding(pad, pad / 2, pad, 0); box.addView(et);
    final AlertDialog dlg = new AlertDialog.Builder(a).setTitle("第 3/3 步：输入「" + PHRASE + "」")
      .setMessage("输入「" + PHRASE + "」并等待 5 秒后，「确认开启」才能点。")
      .setView(box).setCancelable(false)
      .setNegativeButton("取消", (d, w) -> done.done(false))
      .setPositiveButton("确认开启（5）", null).create();
    final long start = System.currentTimeMillis();
    final Handler h = new Handler(Looper.getMainLooper());
    final Runnable[] tick = new Runnable[1];
    tick[0] = () -> {
      if (!dlg.isShowing()) return;
      Button ok = dlg.getButton(AlertDialog.BUTTON_POSITIVE);
      long left = 5 - (System.currentTimeMillis() - start) / 1000;
      boolean phrase = PHRASE.equals(et.getText().toString().trim());
      if (ok != null) { ok.setEnabled(left <= 0 && phrase); ok.setText(left > 0 ? "确认开启（" + left + "）" : "确认开启"); }
      h.postDelayed(tick[0], 300);
    };
    dlg.setOnShowListener(d -> {
      Button ok = dlg.getButton(AlertDialog.BUTTON_POSITIVE); ok.setEnabled(false);
      ok.setOnClickListener(v -> {
        if (!PHRASE.equals(et.getText().toString().trim()) || System.currentTimeMillis() - start < 5000) return;
        new Store(a).setRemoteAllowed(true); dlg.dismiss(); done.done(true);
      });
      h.post(tick[0]);
    });
    dlg.show();
  }
}
