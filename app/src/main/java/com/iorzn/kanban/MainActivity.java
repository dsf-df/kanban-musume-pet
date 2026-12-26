package com.iorzn.kanban;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.Switch;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.InputStream;

public class MainActivity extends Activity {
  private TextView status; private TextView affectionText; private ProgressBar affectionBar; private Button bOverlay, bNotif, bMic, bA11y;

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    if (Build.VERSION.SDK_INT >= 21) getWindow().setStatusBarColor(0xFFF6F4FF);
    ScrollView sv = new ScrollView(this); sv.setBackgroundColor(0xFFF6F4FF);
    LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); int p = Ui.dp(this, 20); l.setPadding(p, p, p, p); sv.addView(l);
    ImageView iv = new ImageView(this);
    if (Build.VERSION.SDK_INT >= 28) { try { android.graphics.drawable.Drawable d = android.graphics.ImageDecoder.decodeDrawable(android.graphics.ImageDecoder.createSource(getAssets(), "c/blue_anim_front.webp")); iv.setImageDrawable(d); if (d instanceof android.graphics.drawable.AnimatedImageDrawable) ((android.graphics.drawable.AnimatedImageDrawable) d).start(); } catch (Exception e) { try (InputStream in = Library.open(this, "c/blue_idle.webp")) { iv.setImageBitmap(BitmapFactory.decodeStream(in)); } catch (Exception ignored) {} } } else { try (InputStream in = Library.open(this, "c/blue_idle.webp")) { iv.setImageBitmap(BitmapFactory.decodeStream(in)); } catch (Exception ignored) {} }
    iv.setAdjustViewBounds(true); l.addView(iv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 200)));
    l.addView(Ui.title(this, "看板娘 · 桌面宠物"));
    l.addView(Ui.h2(this, "♥ 好感度"));
    affectionText = Ui.p(this, ""); l.addView(affectionText);
    affectionBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
    affectionBar.setMax(100); l.addView(affectionBar, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 18)));
    Switch unlock = new Switch(this); unlock.setText("提前解锁全部姿势"); unlock.setTextSize(14);
    unlock.setChecked(Bond.unlockAll(this));
    unlock.setOnCheckedChangeListener((b0, on) -> {
      Bond.setUnlockAll(this, on);
      if (PetService.running) {
        Intent i = new Intent(this, PetService.class).setAction(PetService.ACTION_REFRESH);
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
      }
    });
    l.addView(unlock);
    l.addView(Ui.p(this, "Lv.1 初见 0–9 · Lv.2 熟络 10–24 解锁「相依」 · Lv.3 亲近 25–49 解锁「依偎」 · Lv.4 心仪 50–89 解锁「眨眼」 · Lv.5 羁绊 90+。高等级会说更亲近的台词。"));
    l.addView(Ui.p(this, "博客 blog.iorzn.com 的全新看板娘（清冷女仙）搬到手机桌面上啦，自带 9 套透明背景姿势，其中正面、侧颜、眨眼三套是会眨眼呼吸的动态循环。点头部、身体、腿部会有不同反应，互动会积累好感度。\n\n• 拖动她到任意位置，松手会自动贴边；按住来回晃几下，手机会振动，她会晕（设置里可关）\n• 单击分区：点头（上约 30%）摸头，害羞并 +2 ♥；点身体（中间）俏皮互动并 +1 ♥；点腿（下约 35%）傲娇并 +1 ♥。拖动和长按菜单不受影响\n• 双击：换表情和姿势\n• 按住 3 秒不松手：语音聊天（对她说话，她会回答并朗读）\n• 长按：菜单（聊天、代理模式、换角色、大小、动作、设置、隐藏）\n• 长按菜单里的「📱 打开 App」：打开她对应的官方 App（没装就打开网页版）\n\n🤖 新：代理模式（操控手机）——说一句「打开设置把亮度调低」，她会自己读屏幕、点按、输入、滑动帮你完成，大脑默认用 Meta 的 Muse 模型（需要你自己的 API Key）。代理模式需要开启无障碍服务（下面第 ④ 步）。付款、发消息、删除等操作会先问你。\n\n🔌 新：MCP 服务——在 设置 里打开后，Muse Code 等 AI 可以通过本机端口操控手机（同样需要无障碍服务）。\n\n🆕 v1.3：免费模式可以选 Muse App（Meta）聊天；代理模式大脑也可以选「Muse App（免费，模拟操作）」，不用 Key（比较慢，实验功能）。\n\n🆕 v1.6：🎨 自定义角色（用自己的 360° 分镜、表情、动作图片做看板娘，可导入导出角色包）、🔒 锁屏显示、🔀 随机轮换角色 / 表情 / 动作。入口在 设置 里。"));
    l.addView(Ui.h2(this, "第一步：授权"));
    bOverlay = Ui.btn(this, "", v -> startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()))), false); l.addView(bOverlay);
    bNotif = Ui.btn(this, "", v -> { if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 2); }, false); l.addView(bNotif);
    bMic = Ui.btn(this, "", v -> askMic(), false); l.addView(bMic);
    bA11y = Ui.btn(this, "", v -> startActivity(new Intent(this, SettingsActivity.class).putExtra("a11y", true)), false); l.addView(bA11y);
    l.addView(Ui.h2(this, "第二步：启动"));
    l.addView(Ui.btn(this, "▶ 启动桌宠", v -> start(), true));
    l.addView(Ui.btn(this, "■ 停止", v -> { stopService(new Intent(this, PetService.class)); refresh(); }, false));
    l.addView(Ui.btn(this, "⚙️ 设置（聊天方式 / API Key / 语音）", v -> startActivity(new Intent(this, SettingsActivity.class)), false));
    status = Ui.p(this, ""); l.addView(status);
    l.addView(Ui.h2(this, "小米 / 华为 / OPPO / vivo 用户注意"));
    l.addView(Ui.p(this, "国产系统常会在后台杀掉桌宠，或默认不让显示悬浮窗：\n• 小米/红米（MIUI/HyperOS）：设置 → 应用设置 → 看板娘 → 权限 → 打开「显示悬浮窗」「后台弹出界面」；省电策略选「无限制」；最近任务里下拉锁定。\n• 华为/荣耀（HarmonyOS/MagicOS）：设置 → 应用 → 看板娘 → 悬浮窗 打开；应用启动管理 → 关闭自动管理，打开「允许后台活动」。\n• OPPO/一加/realme（ColorOS）：设置 → 应用管理 → 看板娘 → 悬浮窗、耗电管理 → 允许后台运行。\n• vivo/iQOO（OriginOS）：i管家 → 应用管理 → 权限 → 悬浮窗；后台高耗电 → 允许。"));
    TextView ver = Ui.p(this, "\n版本 " + BuildInfo.name(this) + " · 开源：github.com/dsf-df/kanban-musume-pet"); l.addView(ver);
    setContentView(sv); Updater.checkOnLaunch(this); Library.autoRefresh(this); LockScreen.schedule(this);
    if (getIntent().getBooleanExtra("askMic", false)) askMic();
  }
  private void askMic() {
    if (Build.VERSION.SDK_INT < 23) return;
    if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) { Toast.makeText(this, "麦克风已经允许了", Toast.LENGTH_SHORT).show(); return; }
    new android.app.AlertDialog.Builder(this).setTitle("允许使用麦克风？")
      .setMessage("按住看板娘 3 秒（或点聊天框的 🎤）时，她需要用麦克风听你说话，再转成文字和她聊天。\n\n只在你按住她或点 🎤 的时候才会听，说完就停，不会在后台偷偷录音，录音也不会保存。")
      .setNegativeButton("暂不", null).setPositiveButton("去允许", (d, w) -> requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 3)).show();
  }
  @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); if (i.getBooleanExtra("askMic", false)) askMic(); }
  private boolean wizardOffered = false;
  @Override protected void onResume() {
    super.onResume(); refresh();
    if (affectionText != null) {
      affectionText.setText(Bond.summary(this));
      affectionBar.setProgress(Bond.progress(Bond.points(this)));
    }
    // v1.6.4: offer 「一键设置」 once, the first time the app is opened
    android.content.SharedPreferences sp = new Store(this).sp();
    if (!wizardOffered && !sp.getBoolean("wizard_offered", false)) {
      wizardOffered = true; sp.edit().putBoolean("wizard_offered", true).apply();
      new android.app.AlertDialog.Builder(this).setTitle("✨ 一键设置")
        .setMessage("第一次用？跟着一步一步设置，大约 1 分钟。")
        .setNegativeButton("以后再说", null)
        .setPositiveButton("开始", (d, w) -> startActivity(new Intent(this, SetupWizardActivity.class))).show();
    }
  }
  @Override public void onRequestPermissionsResult(int r, String[] p, int[] g) {
    refresh();
    if (r == 3 && g.length > 0 && g[0] == PackageManager.PERMISSION_GRANTED && PetService.running) {
      Intent i = new Intent(this, PetService.class).setAction(PetService.ACTION_REFRESH);
      if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
      Toast.makeText(this, "麦克风已允许，回到桌面按住她 3 秒就能语音聊天啦", Toast.LENGTH_LONG).show();
    } else if (r == 3 && g.length > 0 && g[0] != PackageManager.PERMISSION_GRANTED) {
      Toast.makeText(this, "没有允许麦克风，语音聊天用不了；可以到 系统设置 → 应用 → 看板娘 → 权限 里打开", Toast.LENGTH_LONG).show();
      if (Build.VERSION.SDK_INT >= 23 && !shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)) LockScreen.openAppDetails(this);
    }
  }
  private boolean overlayOk() { return Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this); }
  private void refresh() {
    bOverlay.setText((overlayOk() ? "✅ " : "① ") + "允许「显示在其他应用上层」（悬浮窗，必需）");
    boolean n = Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    bNotif.setText((n ? "✅ " : "② ") + "允许通知（用来显示常驻通知和「停止」按钮）");
    boolean m = Build.VERSION.SDK_INT < 23 || checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    bMic.setText((m ? "✅ " : "③ ") + "允许麦克风（可选，用来语音聊天）");
    bA11y.setText((Store.a11yOn(this) ? "✅ " : "④ ") + "开启无障碍服务（免费模式、代理模式需要）");
    status.setText(PetService.running ? "状态：桌宠运行中 ✨" : "状态：未启动");
  }
  private void start() {
    if (!overlayOk()) { Toast.makeText(this, "请先允许「显示在其他应用上层」", Toast.LENGTH_LONG).show();
      startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()))); return; }
    Intent i = new Intent(this, PetService.class);
    if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
    status.postDelayed(this::refresh, 500);
    Toast.makeText(this, "看板娘出现啦～回桌面看看", Toast.LENGTH_SHORT).show();
  }
}
