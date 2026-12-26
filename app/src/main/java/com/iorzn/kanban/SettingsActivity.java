package com.iorzn.kanban;

import android.app.Activity;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.provider.Settings;
import android.text.InputType;
import android.view.View;
import android.widget.AdapterView;
import android.widget.Button;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public class SettingsActivity extends Activity {
  private Store st; private Chars.Ch cur;
  private Spinner spChar, spMode, spProv; private EditText etBase, etModel, etKey; private TextView keyState, modeHelp, a11yState;
  private LinearLayout apiBox; private final List<String> modeIds = new ArrayList<>();
  private Switch swMcp, swMcpLan; private EditText etMcpPort; private TextView mcpToken, mcpSnippet, mcpStatus; private TextView tunStatus; private TextView libStatus, syncStatus; private Switch swRemote; private TextView remoteState; private LinearLayout remoteBox; private boolean remoteSyncing; private final Handler tick = new Handler();
  private Spinner spAg; private EditText etAgBase, etAgModel, etAgKey; private Switch swAgVision; private TextView agKeyState; private int agLoaded = -1;
  private static final String[] AG_IDS = {Store.AG_MUSE, Store.AG_MUSE_APP, Store.AG_OPENAI, Store.AG_GEMINI, Store.AG_CUSTOM};
  private static final String[] AG_NAMES = {"Muse（Meta，默认）", "Muse App（免费，模拟操作）", "OpenAI", "Google Gemini", "自定义 OpenAI 兼容（中转站等）"};
  private Spinner spTarget; private TextView targetLabel; private EditText etMusePkg; private final List<String> targetIds = new ArrayList<>();
  private static final String[] PROV_IDS = {Chars.P_OPENAI, Chars.P_GEMINI, Chars.P_ANTHROPIC};
  private static final String[] PROV_NAMES = {"OpenAI 兼容（OpenAI / xAI Grok / DeepSeek / 中转站）", "Google Gemini", "Anthropic Claude"};
  private String page = "home"; private LinearLayout content;
  static final String[] CAT_IDS = {"chars", "interact", "chat", "lock", "update", "sync", "remote", "about"};
  static final String[] CAT_NAMES = {"🎭 角色与外观", "👆 互动", "💬 聊天与语音", "🔒 锁屏", "🔄 更新与内容库", "☁️ 云同步", "🛡 远程助手", "ℹ️ 关于"};
  private static String catTitle(String id) { for (int i = 0; i < CAT_IDS.length; i++) if (CAT_IDS[i].equals(id)) return CAT_NAMES[i]; return "设置"; }

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b); st = new Store(this); Chars.reloadCustom(this); customSig = Chars.ids().toString();
    if (b != null) page = b.getString("page", "home");
    buildUi();
  }
  @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putString("page", page); }
  @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); showPage("home"); }

  /** v1.6.3: settings home (permission quick rows + categories) and one sub-page per category. Every setting keeps its old prefs key. */
  private void buildUi() {
    for (java.lang.reflect.Field f : SettingsActivity.class.getDeclaredFields()) { try { if (android.view.View.class.isAssignableFrom(f.getType())) { f.setAccessible(true); f.set(this, null); } } catch (Exception ignored) {} }
    ScrollView sv = new ScrollView(this); sv.setBackgroundColor(0xFFF6F4FF);
    content = new LinearLayout(this); content.setOrientation(LinearLayout.VERTICAL); int p = Ui.dp(this, 18); content.setPadding(p, p, p, p); sv.addView(content);
    setContentView(sv);

    if ("home".equals(page)) { buildHome(); afterBuild(); return; }
    LinearLayout hd = new LinearLayout(this); hd.setOrientation(LinearLayout.HORIZONTAL); hd.setGravity(android.view.Gravity.CENTER_VERTICAL);
    android.widget.Button back = Ui.btn(this, "‹ 返回", v -> showPage("home"), false); back.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)); hd.addView(back);
    TextView t = Ui.title(this, catTitle(page)); t.setPadding(Ui.dp(this, 12), 0, 0, 0); hd.addView(t); content.addView(hd);
    LinearLayout l = content;

    if ("chat".equals(page)) {
    l.addView(Ui.h2(this, "角色与聊天方式"));
    l.addView(Ui.p(this, "单击她 = 调戏（随机反应加一句台词）；按住她 3 秒 = 语音聊天（对她说话，她回答并朗读）；打字聊天和打开对应 App 在长按菜单里。每个角色可以分别设置聊天方式："));
    l.addView(Ui.p(this, "• 直接打开 App：单击她是调戏（随机反应加一句台词），不再打开 App；长按菜单里的「📱 打开 App」才打开她对应的官方 App（ChatGPT / Gemini / Grok / Claude，没装就打开网页版）。聊天时自动用免费模式，不用 Key。\n• 免费模式（模拟操作）：通过无障碍服务替你在官方 App 里输入、发送并把回复带回气泡（优先小窗打开）。不需要 Key，但需要装好并登录官方 App。实验功能。\n• API：用你自己的 API Key 直接调用模型，最快最稳。Key 只加密保存在本机。\n• 仅桌宠：只换表情说台词，不聊天。"));
    spChar = new Spinner(this); List<String> names = new ArrayList<>(); for (Chars.Ch c : Chars.ALL) names.add(c.name + "（" + c.tag + "）");
    spChar.setAdapter(adapter(names)); l.addView(spChar);
    spMode = new Spinner(this); l.addView(spMode);
    targetLabel = Ui.p(this, "免费模式 / 直接打开 使用的 App"); l.addView(targetLabel);
    spTarget = new Spinner(this); l.addView(spTarget);
    modeHelp = Ui.p(this, ""); l.addView(modeHelp);

    apiBox = new LinearLayout(this); apiBox.setOrientation(LinearLayout.VERTICAL); l.addView(apiBox);
    apiBox.addView(Ui.p(this, "接口类型"));
    spProv = new Spinner(this); spProv.setAdapter(adapter(java.util.Arrays.asList(PROV_NAMES))); apiBox.addView(spProv);
    apiBox.addView(Ui.p(this, "接口地址（留空用默认；可填中转站，如 https://你的中转/v1）"));
    etBase = edit(); apiBox.addView(etBase);
    apiBox.addView(Ui.p(this, "模型名称（留空用默认）"));
    etModel = edit(); apiBox.addView(etModel);
    apiBox.addView(Ui.p(this, "API Key（只保存在本机，用系统密钥库加密）"));
    etKey = edit(); etKey.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD); apiBox.addView(etKey);
    keyState = Ui.p(this, ""); apiBox.addView(keyState);
    apiBox.addView(Ui.btn(this, "清除这个角色的 Key", v -> { st.saveApi(cur.id, PROV_IDS[spProv.getSelectedItemPosition()], etBase.getText().toString(), etModel.getText().toString(), ""); load(); toast("已清除"); }, false));
    apiBox.addView(Ui.p(this, "免费申请 Gemini Key：aistudio.google.com → Get API key。OpenAI：platform.openai.com/api-keys。语音识别不可用的手机，会用这里的 OpenAI 或 Gemini Key 把语音转成文字。"));
    l.addView(Ui.p(this, "Muse App 包名（默认 com.facebook.aura，Google Play「Muse from Meta」；一般不用改）"));
    etMusePkg = edit(); etMusePkg.setText(st.musePkg()); l.addView(etMusePkg);
    l.addView(Ui.btn(this, "💾 保存这个角色的设置", v -> save(), true));
    l.addView(Ui.h2(this, "免费模式 / 代理模式（无障碍服务）说明"));
    l.addView(Ui.p(this, getString(R.string.a11y_desc)));
    l.addView(Ui.p(this, "开启步骤：点下面按钮 → 在「已下载的应用 / 已安装的服务」里找到「看板娘·免费模式（模拟操作）」→ 打开 → 确认。\n• 小米/红米：设置 → 更多设置 → 无障碍 → 已下载的应用；还要在 应用设置 里给看板娘开「后台弹出界面」并把省电策略设为「无限制」，否则服务会被系统关掉。\n• 华为/荣耀：设置 → 辅助功能 → 无障碍 → 看板娘；并在 应用启动管理 里允许后台活动。\n• Android 13+ 如果提示「受限设置」：先到 设置 → 应用 → 看板娘 → 右上角 ⋮ →「允许受限制的设置」，再回来开启。"));
    a11yState = Ui.p(this, ""); l.addView(a11yState);
    l.addView(Ui.btn(this, "打开系统无障碍设置", v -> openA11ySettings(), false));
    l.addView(Ui.btn(this, "🐞 调试：打开当前角色的 App，5 秒后导出界面节点", v -> debugDump(), false));
    l.addView(Ui.btn(this, "📤 分享最近一次导出的节点文件", v -> shareDump(), false));
    l.addView(Ui.h2(this, "语音与免费模式"));
    l.addView(sw("朗读她的回复（系统语音，默认开；没装语音引擎时只显示文字）", "tts", true));
    l.addView(sw("打开聊天时立刻开始听我说话（关掉则只弹出输入框）", "micOnTap", true));
    l.addView(sw("免费模式：小窗优先（不支持小窗的手机会全屏跳转后自动返回）", "freeform", true));
    l.addView(sw("菜单里「打开 App」时尝试进入语音/助手入口（部分 App 会没反应，默认关闭）", "voiceEntry", false));
    l.addView(Ui.p(this, Launch.freeformSupported(this) ? "本机系统报告支持自由窗口（小窗）。" : "本机系统没有报告支持第三方小窗启动，免费模式会全屏打开对方 App，完成后自动切回。"));
    } else if ("chars".equals(page)) {
    buildCharsExtra(l);
    l.addView(Ui.btn(this, "🎨 自定义角色（用自己的图片做看板娘 / 导入导出角色包）", v -> startActivity(new Intent(this, CustomPetsActivity.class)), false));

    } else if ("interact".equals(page)) {
    l.addView(Ui.h2(this, "♥ 好感度"));
    TextView aff = Ui.p(this, Bond.summary(this)); l.addView(aff);
    android.widget.ProgressBar bar = new android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
    bar.setMax(100); bar.setProgress(Bond.progress(Bond.points(this)));
    l.addView(bar, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 18)));
    Switch unlockAll = new Switch(this); unlockAll.setText("提前解锁全部姿势"); unlockAll.setTextSize(14);
    unlockAll.setChecked(Bond.unlockAll(this));
    unlockAll.setOnCheckedChangeListener((bb, on) -> { Bond.setUnlockAll(this, on); refreshPet(); });
    l.addView(unlockAll);
    l.addView(Ui.p(this, "点头部 +2 ♥，点身体或腿部 +1 ♥。Lv.2 解锁「相依」，Lv.3 解锁「依偎」，Lv.4 解锁「眨眼」。打开上面的开关可以立刻看到全部 9 套姿势。"));

    l.addView(Ui.h2(this, "🔀 随机轮换"));
    l.addView(sw("随机轮换表情和动作（每隔 20~60 秒随机换个表情或做个动作，你在和她互动时不会打断）", "idle_on", true));
    l.addView(Ui.p(this, "随机换角色（在自带角色和你做的角色之间轮换）"));
    l.addView(choice("rot_mode", ROT_NAMES, ROT_IDS, "off"));
    l.addView(Ui.btn(this, "☑️ 选择参与轮换的角色（不选 = 全部）", v -> pickPool(), false));

    l.addView(sw("晃动振动：按住她来回晃几下，手机会振动，松手后她会头晕（系统静音或关了触感反馈时不振动）", "shake_vib", true));
    l.addView(Ui.btn(this, "📳 测试振动", v -> { PetService.vibrateStrong(this, 300); toast("如果手机没振动，请检查系统的振动设置或勿扰模式"); }, false));
    } else if ("lock".equals(page)) {
    l.addView(Ui.h2(this, "🔒 锁屏显示（默认关闭）"));
    Switch swWall = sw("锁屏壁纸换成看板娘，定时轮换", "lock_wall", false);
    swWall.setOnCheckedChangeListener((b0, on) -> { st.sp().edit().putBoolean("lock_wall", on).apply(); LockScreen.schedule(this); if (on) wallTask(true); });
    l.addView(swWall);
    l.addView(Ui.p(this, "多久换一张（随机选角色和姿势 / 表情，参与轮换的角色同上）"));
    l.addView(choiceInt("lock_wall_every", new String[]{"每 15 分钟", "每 1 小时", "每 3 小时", "每天"}, new int[]{15, 60, 180, 1440}, 60, () -> LockScreen.schedule(this)));
    wallStatus = Ui.p(this, ""); l.addView(wallStatus);
    l.addView(Ui.btn(this, "🖼 立即换一张锁屏壁纸", v -> wallTask(true), false));
    l.addView(Ui.btn(this, "↩️ 清除 App 设置的锁屏壁纸（恢复成和桌面一样）", v -> wallTask(false), false));
    l.addView(Ui.p(this, "只改锁屏，不动桌面壁纸。部分系统（如小米 HyperOS、华为、OPPO 的主题锁屏 / 杂志锁屏）会忽略 App 设置的锁屏壁纸，需要先在系统里把锁屏换回普通壁纸。"));
    Switch swShow = sw("亮屏时在锁屏上显示看板娘（需要桌宠在运行）", "lock_show", false);
    swShow.setOnCheckedChangeListener((b0, on) -> { st.sp().edit().putBoolean("lock_show", on).apply(); if (on) lockGuide(); });
    l.addView(swShow);
    l.addView(Ui.btn(this, "🔍 测试锁屏显示（检查缺什么权限）", v -> lockTest(), false));
    l.addView(Ui.btn(this, "🛡 锁屏显示权限设置", v -> lockGuide(), false));
    l.addView(Ui.p(this, "按电源键亮屏后，她会出现在锁屏上说一句话；点空白处关闭，几秒后或解锁后自动消失，不会自己点亮屏幕。系统不让直接弹出时，会改成在锁屏上弹一条通知。如果不出现，点上面的「测试锁屏显示」看缺什么。"));

    } else if ("remote".equals(page)) {
    l.addView(Ui.h2(this, "🤖 代理模式大脑"));
    l.addView(Ui.p(this, "代理模式（帮你操作）：长按她 →「🤖 代理模式（帮你操作）」，或在聊天框点 🤖 / 以「/代理」开头，说出要做的事，比如「打开设置把亮度调低」。她会读屏幕、让大模型决定下一步、再用无障碍去点按/输入/滑动，最多 25 步，气泡里随时可以「⏹ 停止代理」。付款、转账、发送消息、删除、安装卸载、输入密码等操作会先停下来请你确认。需要开启下方的无障碍服务。"));
    l.addView(Ui.p(this, "接口类型"));
    spAg = new Spinner(this); spAg.setAdapter(adapter(java.util.Arrays.asList(AG_NAMES))); l.addView(spAg);
    l.addView(Ui.p(this, "接口地址（留空用默认，OpenAI 兼容的 /v1 地址）"));
    etAgBase = edit(); l.addView(etAgBase);
    l.addView(Ui.p(this, "模型名称（留空用默认）"));
    etAgModel = edit(); l.addView(etAgModel);
    l.addView(Ui.p(this, "API Key（只保存在本机，用系统密钥库加密；每种接口类型分开保存）"));
    etAgKey = edit(); etAgKey.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD); l.addView(etAgKey);
    agKeyState = Ui.p(this, ""); l.addView(agKeyState);
    swAgVision = new Switch(this); swAgVision.setText("发送屏幕截图给模型（识图，Android 11+；更准但更费 token）"); swAgVision.setTextSize(14); swAgVision.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8)); l.addView(swAgVision);
    l.addView(Ui.p(this, "Muse Key：打开 dev.meta.ai 登录 → 控制台创建 API Key。默认地址 https://api.meta.ai/v1，模型 muse-ember-1.1（便宜、支持识图）。也可以填 muse-spark-1.3 等。"));
    l.addView(Ui.btn(this, "💾 保存代理模式设置", v -> saveAgent(), true));
    l.addView(Ui.btn(this, "🔌 测试连接", v -> testAgent(), false));
    l.addView(Ui.btn(this, "清除当前接口类型的 Key", v -> { st.saveAgent(AG_IDS[spAg.getSelectedItemPosition()], etAgBase.getText().toString().trim(), etAgModel.getText().toString().trim(), swAgVision.isChecked(), ""); loadAgent(); toast("已清除"); }, false));

    l.addView(Ui.h2(this, "🔌 MCP 服务（给 Muse 等 AI 用）"));
    l.addView(Ui.p(this, "打开后，看板娘会在手机上开一个 MCP 服务（Streamable HTTP），Muse Code 等支持 MCP 的 AI 连上后就能读屏幕、点按、输入、打开应用来替你操作手机。敏感操作（付款、发送、删除、安装、输密码等）仍会在气泡里请你确认。需要开启无障碍服务，并保持桌宠运行（确认弹窗显示在她的气泡里）。"));
    l.addView(Ui.h2(this, "🔒 远程助手（默认关闭）"));
    l.addView(Ui.p(this, "MCP 服务、「连接 Muse」隧道和代理模式都属于远程助手功能，默认全部关闭，重启手机或重新打开看板娘也不会自动开启。打开总开关需要连续确认 3 次。⚠️ 如果是陌生人（自称客服、公检法、领导等）让你打开，请立即停止，谨防诈骗。"));
    swRemote = new Switch(this); swRemote.setText("允许远程助手（默认关闭）"); swRemote.setTextSize(15); swRemote.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8)); l.addView(swRemote);
    remoteState = Ui.p(this, ""); l.addView(remoteState);
    l.addView(Ui.btn(this, "⛔ 关闭所有远程功能", v -> { RemoteGate.turnAllOff(this); syncRemoteUi(); toast("已关闭所有远程功能"); }, false));
    remoteBox = new LinearLayout(this); remoteBox.setOrientation(LinearLayout.VERTICAL); l.addView(remoteBox);

    remoteBox.addView(Ui.h2(this, "🌐 让 Muse App 使用远程助手（免费隧道）"));
    remoteBox.addView(Ui.p(this, "Muse App 的连接器跑在 Meta 的云端，连不到手机的本机端口。点下面的按钮，看板娘会打开 MCP 服务，并用内置的 Cloudflare 免费临时隧道（不用注册账号）生成一个 https 公网网址。然后：①点「复制 Muse 设置」发给 Muse；②Muse 弹出「添加自定义连接器 / 安全凭据」时，点「复制访问密钥」粘贴进去（不要发在聊天里）。"));
    remoteBox.addView(Ui.btn(this, "🌐 连接 Muse（免费隧道）", v -> {
      if (!st.remoteAllowed()) { toast("请先打开「允许远程助手」"); return; }
      if (!Store.a11yOn(this)) toast("提示：还没开无障碍服务，Muse 连上也操作不了手机");
      applyMcpFields(); McpService.connectMuse(this); swMcp.setChecked(true); toast("正在连接，一般 5~20 秒拿到网址"); tick.postDelayed(this::refreshMcp, 800);
    }, true));
    tunStatus = Ui.p(this, ""); tunStatus.setTextIsSelectable(true); remoteBox.addView(tunStatus);
    remoteBox.addView(Ui.btn(this, "📋 复制 Muse 设置", v -> {
      String u = McpService.tunnelUrl();
      if (u.isEmpty()) { toast(McpService.tunnelWanted() ? "隧道还在连接，稍等几秒" : "先点「连接 Muse」"); return; }
      copy("Muse 设置", McpService.museSetup(u));
    }, false));
    remoteBox.addView(Ui.btn(this, "📋 复制访问密钥", v -> copySecret(st.mcpToken()), false));
    remoteBox.addView(Ui.btn(this, "⛔ 断开隧道", v -> { McpService.disconnectTunnel(this); toast("已断开公网隧道（本机 MCP 服务仍在）"); tick.postDelayed(this::refreshMcp, 600); }, false));
    remoteBox.addView(Ui.p(this, "⚠️ 注意：\n• 网址每次重新连接都会变，变了要把新设置重新发给 Muse（在 Muse 里更新连接器地址）。\n• 任何人拿到「网址 + 访问密钥」就能操控这台手机。密钥只放进 Muse 的安全凭据框；怀疑泄露就点下面「重新生成 Token」。\n• 付款、发送、删除、安装、输密码等敏感操作仍会在桌宠气泡里等你点「确认」。\n• 没有密钥的请求一律拒绝；同一来源连续 8 次密钥错误会被封 15 分钟。\n• 隧道由 Cloudflare 免费提供，无保证，偶尔会断；国内网络可能连不上 Cloudflare。"));

    remoteBox.addView(Ui.h2(this, "🔧 MCP 高级设置"));
    swMcp = new Switch(this); swMcp.setText("启用 MCP 服务"); swMcp.setTextSize(15); swMcp.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8)); remoteBox.addView(swMcp);
    remoteBox.addView(Ui.p(this, "端口（默认 8765）"));
    etMcpPort = edit(); etMcpPort.setInputType(InputType.TYPE_CLASS_NUMBER); remoteBox.addView(etMcpPort);
    swMcpLan = new Switch(this); swMcpLan.setText("允许局域网访问（监听 0.0.0.0；仅在可信网络打开）"); swMcpLan.setTextSize(14); swMcpLan.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8)); remoteBox.addView(swMcpLan);
    remoteBox.addView(Ui.p(this, "访问令牌 Token（客户端请求头 Authorization: Bearer <Token>；不要泄露）"));
    mcpToken = Ui.p(this, ""); mcpToken.setTextIsSelectable(true); remoteBox.addView(mcpToken);
    remoteBox.addView(Ui.btn(this, "📋 复制 Token", v -> copy("Token", st.mcpToken()), false));
    remoteBox.addView(Ui.btn(this, "🔄 重新生成 Token", v -> { st.regenMcpToken(); restartMcp(); refreshMcp(); toast("已生成新 Token，旧的立即失效"); }, false));
    remoteBox.addView(Ui.p(this, "Muse Code 配置（写入 ~/.config/muse/settings.json）："));
    mcpSnippet = Ui.p(this, ""); mcpSnippet.setTypeface(android.graphics.Typeface.MONOSPACE); mcpSnippet.setTextSize(12); mcpSnippet.setTextIsSelectable(true); remoteBox.addView(mcpSnippet);
    remoteBox.addView(Ui.btn(this, "📋 复制 settings.json 配置", v -> copy("settings.json", snippet()), false));
    mcpStatus = Ui.p(this, ""); remoteBox.addView(mcpStatus);

    } else if ("update".equals(page)) {
    l.addView(Ui.h2(this, "🔄 更新与内容库"));
    l.addView(sw("启动时自动检查新版本（每天最多一次）", "upd_auto", true));
    l.addView(Ui.btn(this, "🔍 现在检查更新（当前 " + BuildInfo.name(this) + "）", v -> Updater.check(this, true), false));
    l.addView(Ui.p(this, "内容库：新表情图片和新台词放在博客服务器上，看板娘会在后台自动下载（Wi-Fi 下才下图片），校验后缓存在本机；没网时用 App 自带的内容。"));
    libStatus = Ui.p(this, Library.status(this)); l.addView(libStatus);
    l.addView(Ui.btn(this, "⬇️ 立即刷新内容库", v -> {
      libStatus.setText("正在刷新…");
      new Thread(() -> { String msg; try { msg = Library.refresh(this, true); } catch (Exception e) { msg = "刷新失败：" + e.getMessage(); }
        final String fm = msg; runOnUiThread(() -> { libStatus.setText(fm + "\n" + Library.status(this)); refreshPet(); }); }).start();
    }, false));

    } else if ("sync".equals(page)) {
    l.addView(Ui.h2(this, "☁️ 云同步（默认关闭，不用注册登录）"));
    l.addView(Ui.p(this, "打开后会生成一串只属于你的「同步码」，把设置和聊天记忆在手机上加密后备份到博客服务器（服务器看不到内容）。换手机时在新手机输入同步码即可恢复。不会同步 API Key、远程助手开关和访问密钥。同步码就是唯一的钥匙：请自己保存好，丢了就找不回备份，被别人拿到就能读取你的备份。"));
    syncStatus = Ui.p(this, ""); syncStatus.setTextIsSelectable(true); l.addView(syncStatus);
    l.addView(Ui.btn(this, "☁️ 开启云同步并立即备份", v -> syncTask(() -> CloudSync.enable(this)), true));
    l.addView(Ui.btn(this, "📋 复制同步码", v -> { String c = CloudSync.code(this); if (c.isEmpty()) toast("还没有同步码，先开启云同步"); else copySecret(c, "同步码"); }, false));
    l.addView(Ui.btn(this, "⬆️ 立即备份", v -> { if (!CloudSync.enabled(this)) { toast("先开启云同步"); return; } syncTask(() -> CloudSync.backup(this, true)); }, false));
    l.addView(Ui.btn(this, "⬇️ 用同步码恢复（换手机时用）", v -> askRestore(), false));
    l.addView(Ui.btn(this, "⏸ 关闭云同步", v -> { CloudSync.disable(this); refreshSync(); toast("已关闭（服务器上的备份还在，可以点下面删除）"); }, false));
    l.addView(Ui.btn(this, "🗑 删除我的云端备份", v -> new android.app.AlertDialog.Builder(this).setTitle("删除云端备份？")
        .setMessage("服务器上的加密备份会被永久删除，云同步也会关闭。本机的设置和聊天记忆不受影响。")
        .setNegativeButton("取消", null).setPositiveButton("删除", (d, w) -> syncTask(() -> CloudSync.deleteRemote(this))).show(), false));
    l.addView(Ui.btn(this, "🧹 清空本机聊天记忆", v -> { st.clearHistory(); refreshPet(); toast("已清空（云端要下次备份后才更新）"); }, false));

    } else if ("about".equals(page)) {
    buildAbout(l);
    } else {
      page = "home"; buildHome();
    }
    tidy();
    afterBuild();
  }

  // ---------------- home ----------------
  private final List<TextView> catSubs = new ArrayList<>(); private final List<TextView> permStates = new ArrayList<>(); private TextView restrictedHint;
  private LinearLayout card(int color) {
    LinearLayout c = new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL); int p = Ui.dp(this, 14); c.setPadding(p, Ui.dp(this, 10), p, Ui.dp(this, 10));
    android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(); g.setCornerRadius(Ui.dp(this, 14)); g.setColor(color); c.setBackground(g);
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT); lp.setMargins(0, Ui.dp(this, 5), 0, Ui.dp(this, 5)); c.setLayoutParams(lp);
    return c;
  }
  private LinearLayout row(LinearLayout parent, String title, String sub, int bg, Runnable tap) {
    LinearLayout c = card(bg); c.setOrientation(LinearLayout.HORIZONTAL); c.setGravity(android.view.Gravity.CENTER_VERTICAL);
    LinearLayout txt = new LinearLayout(this); txt.setOrientation(LinearLayout.VERTICAL);
    TextView t = new TextView(this); t.setText(title); t.setTextSize(16); t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD); t.setTextColor(0xFF2b2b45); txt.addView(t);
    TextView s = Ui.p(this, sub); txt.addView(s);
    txt.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)); c.addView(txt);
    TextView arrow = new TextView(this); arrow.setText("›"); arrow.setTextSize(24); arrow.setTextColor(0xFF7b6cff); c.addView(arrow);
    c.setClickable(true); c.setOnClickListener(v -> tap.run()); parent.addView(c); return c;
  }
  private void buildHome() {
    catSubs.clear(); permStates.clear();
    content.addView(Ui.title(this, "设置"));
    android.widget.Button wiz = Ui.btn(this, "✨ 一键设置", v -> startActivity(new Intent(this, SetupWizardActivity.class)), true); wiz.setTextSize(18); content.addView(wiz);
    content.addView(Ui.p(this, "第一次用？点上面的按钮，一步一步帮你设置好。"));
    content.addView(Ui.p(this, "常用权限"));
    LinearLayout a = row(content, "♿ 无障碍权限", "", 0xFFFFFFFF, this::openA11ySettings); permStates.add((TextView) ((LinearLayout) a.getChildAt(0)).getChildAt(1));
    restrictedHint = Ui.p(this, "Android 13+ 如果打开时提示「受限设置」：先到 设置 → 应用 → 看板娘 → 右上角 ⋮ →「允许受限制的设置」，再回来开启。"); restrictedHint.setTextColor(0xFFb06000); content.addView(restrictedHint);
    LinearLayout o = row(content, "🪟 悬浮窗权限（显示在其他应用上层）", "", 0xFFFFFFFF, () -> LockScreen.openOverlaySettings(this)); permStates.add((TextView) ((LinearLayout) o.getChildAt(0)).getChildAt(1));
    LinearLayout n = row(content, "🔔 通知权限", "", 0xFFFFFFFF, this::openNotifSettings); permStates.add((TextView) ((LinearLayout) n.getChildAt(0)).getChildAt(1));
    content.addView(Ui.h2(this, "分类"));
    for (int i = 0; i < CAT_IDS.length; i++) { final String id = CAT_IDS[i]; LinearLayout c = row(content, CAT_NAMES[i], "", 0xFFFFFFFF, () -> showPage(id)); catSubs.add((TextView) ((LinearLayout) c.getChildAt(0)).getChildAt(1)); }
    refreshHome();
  }
  private boolean overlayOk() { return Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this); }
  private boolean notifOk() {
    try { if (!((android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE)).areNotificationsEnabled()) return false; } catch (Exception ignored) {}
    return Build.VERSION.SDK_INT < 33 || checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED;
  }
  private void refreshHome() {
    if (!"home".equals(page) || permStates.size() < 3) return;
    boolean a11y = Store.a11yOn(this);
    permStates.get(0).setText(a11y ? "✅ 已开启" : "❌ 未开启（免费模式聊天、代理模式、Muse 操控需要）· 点这里去开启");
    permStates.get(0).setTextColor(a11y ? 0xFF2e7d32 : 0xFFc62828);
    restrictedHint.setVisibility(!a11y && Build.VERSION.SDK_INT >= 33 ? View.VISIBLE : View.GONE);
    boolean ov = overlayOk(); permStates.get(1).setText(ov ? "✅ 已开启" : "❌ 未开启（没有它桌宠显示不出来）· 点这里去开启"); permStates.get(1).setTextColor(ov ? 0xFF2e7d32 : 0xFFc62828);
    boolean nt = notifOk(); permStates.get(2).setText(nt ? "✅ 已开启" : "❌ 未开启（前台服务通知、锁屏后备通知需要）· 点这里去开启"); permStates.get(2).setTextColor(nt ? 0xFF2e7d32 : 0xFFc62828);
    for (int i = 0; i < catSubs.size(); i++) catSubs.get(i).setText(summary(CAT_IDS[i]));
  }
  private String summary(String id) {
    android.content.SharedPreferences sp = st.sp();
    switch (id) {
      case "chars": { Chars.Ch c = Chars.get(st.charId()); int custom = Math.max(0, Chars.ALL.size() - Chars.BUILTIN.size()); return "当前：" + c.name + " · 大小 " + st.sizeDp() + "dp" + (custom > 0 ? " · 自定义 " + custom + " 个" : ""); }
      case "interact": { String rm = sp.getString("rot_mode", "off"); int ri = java.util.Arrays.asList(ROT_IDS).indexOf(rm);
        return "表情动作轮换 " + (sp.getBoolean("idle_on", true) ? "开" : "关") + " · 晃动振动 " + (sp.getBoolean("shake_vib", true) ? "开" : "关") + " · 换角色 " + (ri > 0 ? ROT_NAMES[ri] : "关"); }
      case "chat": { Chars.Ch c = Chars.get(st.charId()); String m = st.mode(c); String mn = Store.M_API.equals(m) ? "API" : Store.M_FREE.equals(m) ? "免费模式" : Store.M_NONE.equals(m) ? "仅桌宠" : "直接打开 App";
        return c.name + "：" + mn + " · 朗读 " + (sp.getBoolean("tts", true) ? "开" : "关"); }
      case "lock": return "锁屏壁纸 " + (sp.getBoolean("lock_wall", false) ? "开" : "关") + " · 亮屏显示 " + (sp.getBoolean("lock_show", false) ? "开" : "关");
      case "update": return "当前 " + BuildInfo.name(this) + " · 自动检查 " + (sp.getBoolean("upd_auto", true) ? "开" : "关");
      case "sync": return CloudSync.enabled(this) ? "已开启" : "已关闭（默认）";
      case "remote": return st.remoteAllowed() ? "⚠️ 已允许" + (McpService.tunnelWanted() ? " · 隧道开着" : "") : "已关闭（默认）";
      default: return "版本 " + BuildInfo.name(this) + " · 协议与制作";
    }
  }
  /** Leaving a sub-page keeps what was typed but not saved yet (API settings need their own 保存 button, as before). */
  private void leavePage() {
    if (etMusePkg != null) st.setMusePkg(etMusePkg.getText().toString());
    // v1.6.4: leaving 聊天与语音 keeps what was chosen / pasted (including a pasted key), so beginners don't lose it
    if (spMode != null && cur != null && etKey != null) {
      try {
        String m = modeIds.get(Math.max(0, spMode.getSelectedItemPosition())); st.setMode(cur.id, m);
        if (!targetIds.isEmpty()) { String t0 = targetIds.get(Math.max(0, Math.min(targetIds.size() - 1, spTarget.getSelectedItemPosition()))); if ("auto".equals(t0)) st.sp().edit().remove("target_" + cur.id).apply(); else st.setTarget(cur.id, t0); }
        String k = etKey.getText().toString().trim();
        st.saveApi(cur.id, PROV_IDS[spProv.getSelectedItemPosition()], etBase.getText().toString().trim(), etModel.getText().toString().trim(), k.isEmpty() ? null : k);
      } catch (Exception ignored) {}
    }
    if (etMcpPort != null && applyMcpFields()) restartMcp();
  }
  private void showPage(String id) { leavePage(); page = id; buildUi(); refreshAll(); }
  @Override @SuppressWarnings("deprecation") public void onBackPressed() { if (!"home".equals(page)) { showPage("home"); return; } super.onBackPressed(); }

  private void openA11ySettings() {
    String cn = new android.content.ComponentName(this, DriveService.class).flattenToString();
    try { startActivity(new Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS").putExtra(Intent.EXTRA_COMPONENT_NAME, cn)); toast("找到「看板娘·免费模式」并打开"); return; } catch (Exception ignored) {}
    try { startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); toast("在「已下载的应用 / 已安装的服务」里找到「看板娘·免费模式」并打开"); } catch (Exception e) { toast("打不开无障碍设置，请手动到 系统设置 → 无障碍"); }
  }
  private void openNotifSettings() {
    try { if (Build.VERSION.SDK_INT >= 26) { startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName())); return; } } catch (Exception ignored) {}
    LockScreen.openAppDetails(this);
  }

  // ---------------- 角色与外观 ----------------
  private void buildCharsExtra(LinearLayout l) {
    l.addView(Ui.p(this, "当前角色"));
    Spinner sp = new Spinner(this); List<String> ns = new ArrayList<>(); for (Chars.Ch c : Chars.ALL) ns.add(c.name + "（" + c.tag + "）"); sp.setAdapter(adapter(ns)); sp.setSelection(Chars.index(Chars.get(st.charId()).id)); l.addView(sp);
    sp.post(() -> sp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
      @Override public void onItemSelected(AdapterView<?> a, View v, int i, long id) { if (i < Chars.ALL.size() && !Chars.ALL.get(i).id.equals(st.charId())) { st.setChar(Chars.ALL.get(i).id); refreshPet(); } }
      @Override public void onNothingSelected(AdapterView<?> a) {}
    }));
    l.addView(Ui.p(this, "大小（长按她 →「📏 大小」也能改）"));
    LinearLayout sz = new LinearLayout(this); sz.setOrientation(LinearLayout.HORIZONTAL); l.addView(sz);
    int[] vals = {110, 150, 200}; String[] nm = {"小", "中", "大"};
    for (int i = 0; i < 3; i++) { final int v0 = vals[i]; android.widget.Button b = Ui.btn(this, nm[i] + (st.sizeDp() == v0 ? " ✓" : ""), v -> { st.setSize(v0); refreshPet(); buildUi(); refreshAll(); }, st.sizeDp() == v0);
      LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f); lp.setMargins(Ui.dp(this, 3), Ui.dp(this, 4), Ui.dp(this, 3), Ui.dp(this, 4)); b.setLayoutParams(lp); sz.addView(b); }
    l.addView(sw("自动轮换姿势（每 9 秒）", "autopose", true));
  }

  // ---------------- 关于 ----------------
  private void buildAbout(LinearLayout l) {
    l.addView(Ui.p(this, "看板娘 " + BuildInfo.name(this) + "（versionCode " + BuildInfo.code(this) + "）"));
    l.addView(Ui.btn(this, "🔍 检查更新", v -> Updater.check(this, true), false));
    l.addView(Ui.btn(this, "🌐 博客 blog.iorzn.com", v -> { try { startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://blog.iorzn.com"))); } catch (Exception e) { toast("没有浏览器"); } }, false));
    l.addView(Ui.h2(this, "协议"));
    l.addView(Ui.p(this, "代码采用 PolyForm Noncommercial 1.0.0，禁止商用；个人学习、修改、非商业分享随意。角色立绘版权归 blog.iorzn.com 所有，不在授权范围内。\n安装包内置 cloudflared（Copyright Cloudflare, Inc.，Apache License 2.0）。"));
    l.addView(Ui.h2(this, "制作"));
    l.addView(Ui.p(this, "代码 by Grok（Grok Bot）· 角色图片 by GPT · 视频 by Gemini"));
  }

  /** Wire listeners and load values for whatever page is showing (widgets of other pages are null). */
  private void afterBuild() {
    if (spChar != null) {
      spChar.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
        @Override public void onItemSelected(AdapterView<?> a, View v, int i, long id) { cur = Chars.ALL.get(i); load(); }
        @Override public void onNothingSelected(AdapterView<?> a) {}
      });
      spMode.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
        @Override public void onItemSelected(AdapterView<?> a, View v, int i, long id) { updateModeUi(); }
        @Override public void onNothingSelected(AdapterView<?> a) {}
      });
      spTarget.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
        @Override public void onItemSelected(AdapterView<?> a, View v, int i, long id) { updateModeUi(); }
        @Override public void onNothingSelected(AdapterView<?> a) {}
      });
      spProv.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
        @Override public void onItemSelected(AdapterView<?> a, View v, int i, long id) { hints(); }
        @Override public void onNothingSelected(AdapterView<?> a) {}
      });
      cur = Chars.get(st.charId()); spChar.setSelection(Chars.index(cur.id)); load();
    }
    if (spAg != null) {
      spAg.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
        @Override public void onItemSelected(AdapterView<?> a, View v, int i, long id) {
          if (agLoaded >= 0 && i != agLoaded) { etAgBase.setText(""); etAgModel.setText(""); agLoaded = i; }
          agHints();
        }
        @Override public void onNothingSelected(AdapterView<?> a) {}
      });
      loadAgent();
    }
    if (swMcp != null) {
      swMcp.setChecked(st.mcpEnabled() && McpService.running); swMcpLan.setChecked(st.mcpLan()); etMcpPort.setText(String.valueOf(st.mcpPort()));
      swMcp.setOnCheckedChangeListener((b0, on) -> { if (on && !st.remoteAllowed()) { swMcp.setChecked(false); toast("请先打开「允许远程助手」"); return; } applyMcpFields(); st.setMcpEnabled(on); if (on) McpService.start(this); else McpService.stop(this); tick.postDelayed(this::refreshMcp, 600); });
      swMcpLan.setOnCheckedChangeListener((b0, on) -> { st.setMcpLan(on); restartMcp(); refreshMcp(); });
      refreshMcp();
    }
    if (swRemote != null) {
      swRemote.setOnCheckedChangeListener((b0, on) -> {
        if (remoteSyncing) return;
        if (!on) { RemoteGate.turnAllOff(this); syncRemoteUi(); toast("已关闭远程助手"); return; }
        remoteSyncing = true; swRemote.setChecked(false); remoteSyncing = false;
        RemoteGate.askEnable(this, ok -> { if (ok) toast("已允许远程助手"); syncRemoteUi(); });
      });
    }
    syncRemoteUi();
  }
  private void refreshAll() {
    syncRemoteUi(); refreshSync(); refreshHome();
    if (a11yState != null) a11yState.setText(Store.a11yOn(this) ? "✅ 无障碍服务已开启" : "⚠️ 无障碍服务未开启（免费模式、代理模式不可用）");
  }
  private void syncRemoteUi() {
    if (swRemote == null) return;
    boolean on = st.remoteAllowed();
    remoteSyncing = true; swRemote.setChecked(on); remoteSyncing = false;
    remoteBox.setVisibility(on ? View.VISIBLE : View.GONE);
    if (!on && McpService.running) McpService.stop(this);
    remoteState.setText(on ? "✅ 远程助手已允许。MCP、连接 Muse、代理模式都可以使用；用完请点「⛔ 关闭所有远程功能」。" : "🔒 远程助手已关闭（默认）。MCP 服务、连接 Muse、代理模式都不可用。");
    if (!on && swMcp != null) swMcp.setChecked(false);
    refreshMcp();
  }
  private final Runnable mcpTick = new Runnable() { @Override public void run() { refreshMcp(); tick.postDelayed(this, 2000); } };
  @Override protected void onPause() { super.onPause(); CloudSync.autoBackup(this, 2 * 60_000L); tick.removeCallbacks(mcpTick); if (etMcpPort != null && applyMcpFields()) restartMcp(); }
  private String customSig = "";
  @Override protected void onResume() { super.onResume(); Chars.reloadCustom(this); if (!customSig.equals(Chars.ids().toString())) { customSig = Chars.ids().toString(); if ("chars".equals(page)) { buildUi(); refreshAll(); } if (spChar != null) { List<String> ns = new ArrayList<>(); for (Chars.Ch c : Chars.ALL) ns.add(c.name + "（" + c.tag + "）"); spChar.setAdapter(adapter(ns)); cur = Chars.get(cur.id); spChar.setSelection(Chars.index(cur.id)); load(); } } refreshAll(); tick.removeCallbacks(mcpTick); tick.post(mcpTick); }

  private TextView wallStatus;
  private static final String[] ROT_IDS = {"off", "unlock", "15", "30", "60", "180", "1440"};
  private static final String[] ROT_NAMES = {"关闭（默认）", "每次解锁换一个", "每 15 分钟", "每 30 分钟", "每 1 小时", "每 3 小时", "每天"};
  private Spinner choice(String key, String[] names, String[] ids, String def) {
    Spinner s = new Spinner(this); s.setAdapter(adapter(java.util.Arrays.asList(names)));
    int sel = java.util.Arrays.asList(ids).indexOf(st.sp().getString(key, def)); s.setSelection(Math.max(0, sel));
    s.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
      @Override public void onItemSelected(AdapterView<?> a, View v, int i, long id) { if (!ids[i].equals(st.sp().getString(key, def))) { st.sp().edit().putString(key, ids[i]).remove("rot_last").apply(); refreshPet(); } }
      @Override public void onNothingSelected(AdapterView<?> a) {}
    });
    return s;
  }
  private Spinner choiceInt(String key, String[] names, int[] vals, int def, Runnable after) {
    Spinner s = new Spinner(this); s.setAdapter(adapter(java.util.Arrays.asList(names)));
    int cur0 = st.sp().getInt(key, def), sel = 0; for (int i = 0; i < vals.length; i++) if (vals[i] == cur0) sel = i; s.setSelection(sel);
    s.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
      @Override public void onItemSelected(AdapterView<?> a, View v, int i, long id) { if (vals[i] != st.sp().getInt(key, def)) { st.sp().edit().putInt(key, vals[i]).apply(); after.run(); } }
      @Override public void onNothingSelected(AdapterView<?> a) {}
    });
    return s;
  }
  private void pickPool() {
    Chars.reloadCustom(this);
    final List<String> ids = Chars.ids(); final String[] names = new String[ids.size()]; final boolean[] on = new boolean[ids.size()];
    java.util.Set<String> cur0 = RotationCore.parseIds(st.sp().getString("rot_pool", ""));
    for (int i = 0; i < ids.size(); i++) { names[i] = Chars.ALL.get(i).name; on[i] = cur0.contains(ids.get(i)); }
    new android.app.AlertDialog.Builder(this).setTitle("参与轮换的角色").setMultiChoiceItems(names, on, (d, i, c) -> on[i] = c)
      .setNegativeButton("取消", null).setNeutralButton("全部", (d, w) -> { st.sp().edit().putString("rot_pool", "").apply(); toast("全部角色参与轮换"); })
      .setPositiveButton("确定", (d, w) -> { List<String> sel = new ArrayList<>(); for (int i = 0; i < ids.size(); i++) if (on[i]) sel.add(ids.get(i));
        st.sp().edit().putString("rot_pool", RotationCore.joinIds(sel)).apply(); toast(sel.isEmpty() ? "没选 = 全部角色参与" : "已选 " + sel.size() + " 个角色"); }).show();
  }
  private void lockGuide() {
    boolean[] ok = new boolean[1]; String rep = LockScreen.diagnose(this, ok);
    LinearLayout box = new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL); int pd = Ui.dp(this, 16); box.setPadding(pd, pd / 2, pd, 0);
    ScrollView sc = new ScrollView(this); LinearLayout in = new LinearLayout(this); in.setOrientation(LinearLayout.VERTICAL); sc.addView(in); box.addView(sc);
    in.addView(Ui.p(this, "要让她出现在锁屏上，需要这些（国产系统最容易卡在这里）：\n\n" + rep));
    final android.app.AlertDialog[] dlg = new android.app.AlertDialog[1];
    in.addView(Ui.btn(this, "① 显示在其他应用上层", v -> LockScreen.openOverlaySettings(this), false));
    in.addView(Ui.btn(this, "② 应用权限页（锁屏显示 / 后台弹出界面）", v -> LockScreen.openRomPermissions(this), false));
    if (Build.VERSION.SDK_INT >= 26) in.addView(Ui.btn(this, "③ 通知 / 全屏通知设置", v -> LockScreen.openFullScreenSettings(this), false));
    in.addView(Ui.btn(this, "回来后点「测试锁屏显示」试一下", v -> { dlg[0].dismiss(); lockTest(); }, true));
    dlg[0] = new android.app.AlertDialog.Builder(this).setTitle("🔒 锁屏显示设置").setView(box).setPositiveButton("知道了", null).show();
  }
  private void lockTest() {
    boolean[] ok = new boolean[1]; String rep = LockScreen.diagnose(this, ok);
    android.app.AlertDialog.Builder b = new android.app.AlertDialog.Builder(this).setTitle(ok[0] ? "检查通过 ✅" : "有东西没准备好").setMessage(rep)
      .setNegativeButton("关闭", null).setNeutralButton("去设置权限", (d, w) -> lockGuide());
    b.setPositiveButton("10 秒后试一次", (d, w) -> {
      toast("现在按电源键锁屏，10 秒后她会亮屏出现在锁屏上；没出现就按上面的提示检查");
      final android.content.Context app = getApplicationContext();
      new Handler(android.os.Looper.getMainLooper()).postDelayed(() -> LockScreen.show(app, true), 10000);
    });
    b.show();
  }
  private void wallTask(boolean set) {
    wallStatus.setText(set ? "正在生成锁屏壁纸…" : "正在清除…"); Toast.makeText(this, set ? "正在换锁屏壁纸…" : "正在清除…", Toast.LENGTH_SHORT).show();
    new Thread(() -> { String m; try { if (set) m = LockScreen.setWallpaper(this); else { LockScreen.clearWallpaper(this); m = "已清除锁屏壁纸"; } } catch (Exception e) { m = "失败：" + e.getMessage(); }
      final String fm = m; runOnUiThread(() -> { wallStatus.setText(fm); Toast.makeText(this, fm, Toast.LENGTH_LONG).show(); }); }, "wall").start();
  }
  private ArrayAdapter<String> adapter(List<String> items) { ArrayAdapter<String> a = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, items); a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item); return a; }
  private EditText edit() { EditText e = new EditText(this); e.setSingleLine(true); e.setTextSize(14); return e; }
  private Switch sw(String text, String key, boolean def) {
    Switch s = new Switch(this); s.setText(text); s.setTextSize(14); s.setChecked(st.sp().getBoolean(key, def)); s.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
    s.setOnCheckedChangeListener((b, c) -> st.sp().edit().putBoolean(key, c).apply()); return s;
  }
  private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

  private void load() {
    if (spMode == null || cur == null) return;
    modeIds.clear(); List<String> labels = new ArrayList<>();
    modeIds.add(Store.M_OPEN); labels.add("默认（不用设置）"); modeIds.add(Store.M_FREE); labels.add("免费模式（借用官方 App）");
    targetIds.clear(); List<String> tl = new ArrayList<>();
    targetIds.add("auto"); tl.add("自动（推荐）：用她自己的 App，没装就用手机上已有的其它 AI App");
    if (!cur.app.isEmpty()) { targetIds.add("own"); tl.add(cur.appName + "（" + cur.app + "）"); }
    targetIds.add("muse"); tl.add("Muse App（Meta，" + st.musePkg() + "）");
    spTarget.setAdapter(adapter(tl)); spTarget.setSelection(st.sp().contains("target_" + cur.id) ? Math.max(0, targetIds.indexOf(st.target(cur))) : 0);
    modeIds.add(Store.M_API); labels.add("接入 AI（免费接口 / 自己的 Key）"); modeIds.add(Store.M_NONE); labels.add("只当桌宠（不聊天）");
    spMode.setAdapter(adapter(labels));
    int mi = modeIds.indexOf(st.mode(cur)); spMode.setSelection(Math.max(0, mi));
    String prov = st.provider(cur); int pi = 0; for (int i = 0; i < PROV_IDS.length; i++) if (PROV_IDS[i].equals(prov)) pi = i;
    spProv.setSelection(pi); etBase.setText(st.rawBase(cur)); etModel.setText(st.rawModel(cur)); etKey.setText("");
    keyState.setText(st.hasKey(cur) ? "✅ 已保存 Key（留空保存则保持不变）" : "还没有 Key");
    hints(); updateModeUi(); syncPresetSelection();
  }
  private void hints() {
    String p = PROV_IDS[spProv.getSelectedItemPosition()];
    etBase.setHint(Store.defBase(p, cur)); etModel.setHint(Store.defModel(p, cur));
    etKey.setHint(Chars.P_GEMINI.equals(p) ? "AIza…" : Chars.P_ANTHROPIC.equals(p) ? "sk-ant-…" : "sk-…");
  }
  private void updateModeUi() {
    String m = modeIds.get(Math.max(0, spMode.getSelectedItemPosition()));
    apiBox.setVisibility(Store.M_API.equals(m) ? View.VISIBLE : View.GONE);
    String help;
    boolean appMode = Store.M_OPEN.equals(m) || Store.M_FREE.equals(m);
    spTarget.setVisibility(appMode ? View.VISIBLE : View.GONE); targetLabel.setVisibility(appMode ? View.VISIBLE : View.GONE);
    String tid = targetIds.get(Math.max(0, Math.min(targetIds.size() - 1, spTarget.getSelectedItemPosition())));
    String tp = "muse".equals(tid) ? st.musePkg() : "auto".equals(tid) ? st.appPkg(cur) : cur.app, tn = "muse".equals(tid) ? "Muse" : "auto".equals(tid) ? st.appName(cur) : cur.appName;
    if (Store.M_OPEN.equals(m) || Store.M_FREE.equals(m)) help = (Launch.installed(this, tp) ? "" : "⚠️ 没检测到 " + tn + "。") + (Store.a11yOn(this) ? "免费聊天，需要装好并登录一个 AI App。" : "免费聊天，需要先开启无障碍。");
    else if (Store.M_API.equals(m)) help = "用下面选的 AI 来聊天。";
    else help = "只当桌宠，不聊天。";
    modeHelp.setText(help);
  }
  private void save() {
    st.setMusePkg(etMusePkg.getText().toString());
    String m = modeIds.get(Math.max(0, spMode.getSelectedItemPosition()));
    st.setMode(cur.id, m);
    if (!targetIds.isEmpty()) { String t0 = targetIds.get(Math.max(0, Math.min(targetIds.size() - 1, spTarget.getSelectedItemPosition()))); if ("auto".equals(t0)) st.sp().edit().remove("target_" + cur.id).apply(); else st.setTarget(cur.id, t0); }
    String k = etKey.getText().toString().trim();
    st.saveApi(cur.id, PROV_IDS[spProv.getSelectedItemPosition()], etBase.getText().toString().trim(), etModel.getText().toString().trim(), k.isEmpty() ? null : k);
    load(); toast("已保存 " + cur.name + " 的设置");
  }
  private boolean applyMcpFields() {
    int p; try { p = Integer.parseInt(etMcpPort.getText().toString().trim()); } catch (Exception e) { p = 8765; }
    if (p < 1024 || p > 65535) { p = 8765; etMcpPort.setText("8765"); toast("端口要在 1024~65535 之间，已改回 8765"); }
    boolean changed = p != st.mcpPort(); st.setMcpPort(p); return changed;
  }
  private void restartMcp() { if (st.mcpEnabled()) { McpService.stop(this); tick.postDelayed(() -> McpService.start(this), 400); tick.postDelayed(this::refreshMcp, 1200); } }
  private String snippet() {
    return "{\n  \"schema_version\": 1,\n  \"mcpServers\": {\n    \"kanban-phone\": {\n      \"type\": \"streamable-http\",\n      \"url\": \"http://127.0.0.1:" + st.mcpPort() + "/mcp\",\n      \"headers\": { \"Authorization\": \"Bearer " + st.mcpToken() + "\" }\n    }\n  }\n}";
  }
  private void refreshMcp() {
    if (mcpStatus == null) return;
    String t = st.mcpToken();
    mcpToken.setText(t.substring(0, Math.min(10, t.length())) + "…（点「复制 Token」获取完整内容）");
    mcpSnippet.setText(snippet().replace(t, t.substring(0, Math.min(10, t.length())) + "…"));
    StringBuilder sb = new StringBuilder();
    if (McpService.running) {
      sb.append("✅ 运行中：http://127.0.0.1:").append(st.mcpPort()).append("/mcp");
      if (st.mcpLan()) { String ip = McpService.lanIp(); sb.append("\n局域网：http://").append(ip == null ? "<手机IP>" : ip).append(':').append(st.mcpPort()).append("/mcp"); }
      McpService m = McpService.instance; if (m != null) sb.append('\n').append(m.status());
    } else sb.append(McpService.error.isEmpty() ? "⏸ 未运行" : "⚠️ " + McpService.error);
    if (!Store.a11yOn(this)) sb.append("\n⚠️ 无障碍服务未开启，AI 连上后也无法操作手机");
    if (!PetService.running) sb.append("\n⚠️ 桌宠没在运行：敏感操作无法弹出确认，会被自动拒绝");
    mcpStatus.setText(sb.toString());
    if (tunStatus != null) { String ts = McpService.tunnelStatus(this); tunStatus.setText(ts.isEmpty() ? "⏸ 隧道未连接" : ts); }
  }
  /** Copy the access key marked sensitive (hidden from clipboard previews) and clear it after 60 s if still there. */
  interface SyncJob { String run() throws Exception; }
  private void syncTask(SyncJob j) {
    syncStatus.setText("☁️ 处理中…");
    new Thread(() -> { String msg; try { msg = j.run(); } catch (Exception e) { msg = "失败：" + e.getMessage(); }
      final String fm = msg; runOnUiThread(() -> { refreshSync(); syncStatus.append("\n" + fm); }); }, "sync-ui").start();
  }
  private void refreshSync() {
    if (syncStatus == null) return;
    String c = CloudSync.code(this);
    syncStatus.setText(CloudSync.status(this) + (c.isEmpty() ? "" : "\n同步码：" + c.substring(0, 4) + "-****-…（点「复制同步码」获取完整内容）"));
  }
  private void askRestore() {
    final EditText et = edit(); et.setHint("例如 ABCD-EFGH-…（32 个字符）"); et.setSingleLine(true);
    new android.app.AlertDialog.Builder(this).setTitle("输入同步码恢复")
      .setMessage("会用备份覆盖本机的设置和聊天记忆（API Key 和远程助手设置不变）。").setView(et)
      .setNegativeButton("取消", null)
      .setPositiveButton("恢复", (d, w) -> { String code = et.getText().toString(); syncTask(() -> { String r = CloudSync.restore(this, code); runOnUiThread(() -> { refreshPet(); recreate(); }); return r; }); }).show();
  }
  private void refreshPet() {
    if (!PetService.running) return;
    Intent i = new Intent(this, PetService.class).setAction(PetService.ACTION_REFRESH);
    if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
  }
  private void copySecret(String text) { copySecret(text, "访问密钥"); }
  private void copySecret(String text, String label) {
    android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
    android.content.ClipData cd = android.content.ClipData.newPlainText(label, text);
    if (android.os.Build.VERSION.SDK_INT >= 24) { android.os.PersistableBundle pb = new android.os.PersistableBundle(); pb.putBoolean("android.content.extra.IS_SENSITIVE", true); cd.getDescription().setExtras(pb); }
    cm.setPrimaryClip(cd);
    toast("访问密钥".equals(label) ? "已复制访问密钥（60 秒后自动清除）。只粘贴到 Muse 的安全凭据框，不要发在聊天里" : "已复制" + label + "（60 秒后自动从剪贴板清除），请抄写或存到安全的地方");
    tick.postDelayed(() -> {
      try { android.content.ClipData c = cm.getPrimaryClip(); if (c != null && c.getItemCount() > 0 && text.contentEquals(c.getItemAt(0).coerceToText(this))) { if (android.os.Build.VERSION.SDK_INT >= 28) cm.clearPrimaryClip(); else cm.setPrimaryClip(android.content.ClipData.newPlainText("", "")); } } catch (Exception ignored) {}
    }, 60000);
  }
  private void copy(String label, String text) {
    android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
    cm.setPrimaryClip(android.content.ClipData.newPlainText(label, text)); toast("已复制 " + label);
  }
  private void loadAgent() {
    String p = st.agProv(); int idx = 0; for (int i = 0; i < AG_IDS.length; i++) if (AG_IDS[i].equals(p)) idx = i;
    agLoaded = -1; spAg.setSelection(idx); etAgBase.setText(st.agRawBase()); etAgModel.setText(st.agRawModel()); etAgKey.setText("");
    swAgVision.setChecked(st.agVision()); agHints();
    spAg.post(() -> agLoaded = spAg.getSelectedItemPosition());
  }
  private void agHints() {
    String p = AG_IDS[spAg.getSelectedItemPosition()];
    etAgBase.setHint(Store.AG_CUSTOM.equals(p) ? "https://你的中转/v1" : Store.agDefBase(p)); etAgModel.setHint(Store.agDefModel(p));
    etAgKey.setHint(Store.AG_GEMINI.equals(p) ? "AIza…" : "粘贴 API Key");
    boolean mApp = Store.AG_MUSE_APP.equals(p);
    etAgBase.setEnabled(!mApp); etAgModel.setEnabled(!mApp); etAgKey.setEnabled(!mApp); swAgVision.setEnabled(!mApp);
    boolean has = !st.sp().getString("agkey_" + p, "").isEmpty();
    if (mApp) agKeyState.setText("⚠️ 实验功能，很慢：每一步都要切到 Muse App 发一条消息、等它回复、再切回原来的 App 执行（每步约 20~60 秒）。不需要 Key，但要先装好并登录 Muse App（包名见上方），并开启无障碍。识别失败时用「🐞 调试」导出 Muse 的界面节点。");
    else agKeyState.setText(has ? "✅ 已保存这个接口类型的 Key（留空保存则保持不变）" : "还没有 Key");
  }
  private void saveAgent() {
    String k = etAgKey.getText().toString().trim();
    st.saveAgent(AG_IDS[spAg.getSelectedItemPosition()], etAgBase.getText().toString().trim(), etAgModel.getText().toString().trim(), swAgVision.isChecked(), k.isEmpty() ? null : k);
    loadAgent(); toast("已保存代理模式设置");
  }
  private void testAgent() {
    saveAgent();
    if (Store.AG_MUSE_APP.equals(st.agProv())) { toast(Launch.installed(this, st.musePkg()) ? "Muse App 模式不走网络接口：已检测到 Muse App，直接去用代理模式试试" : "没检测到 Muse App（" + st.musePkg() + "）"); return; }
    if (!st.agHasKey()) { toast("先填 API Key"); return; }
    toast("正在连接 " + st.agModel() + " …");
    new Thread(() -> {
      String msg;
      try { String r = Agent.ping(st); msg = "✅ 连接成功：" + Agent.clip(r, 40); }
      catch (Exception e) { msg = "😣 连接失败：" + (e.getMessage() == null ? e.toString() : e.getMessage()); }
      final String m = msg; runOnUiThread(() -> Toast.makeText(this, m, Toast.LENGTH_LONG).show());
    }).start();
  }
  private void debugDump() {
    if (DriveService.instance == null) { toast("请先开启无障碍服务「看板娘·免费模式」"); return; }
    String dp = st.appPkg(cur);
    if (!Launch.installed(this, dp)) { toast("没检测到 " + st.appName(cur) + " App（" + dp + "）"); return; }
    Launch.openPkg(this, dp); toast("5 秒后导出当前界面…");
    new Handler().postDelayed(() -> { DriveService d = DriveService.instance; if (d != null) Toast.makeText(getApplicationContext(), "已导出：" + d.dump(), Toast.LENGTH_LONG).show(); }, 5000);
  }
  private void shareDump() {
    try {
      File f = new File(new File(getExternalFilesDir(null), "dumps"), "last.txt");
      byte[] data = new byte[(int) Math.min(f.length(), 95000)]; try (FileInputStream in = new FileInputStream(f)) { int off = 0, n; while (off < data.length && (n = in.read(data, off, data.length - off)) > 0) off += n; }
      Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, new String(data, StandardCharsets.UTF_8)).putExtra(Intent.EXTRA_SUBJECT, "看板娘 节点导出");
      startActivity(Intent.createChooser(i, "分享节点文件"));
    } catch (Exception e) { toast("还没有导出过节点"); }
  }

  // ================= v1.6.4: beginner-friendly tidy-up + free API presets =================
  private LinearLayout adv;
  private Spinner spPreset, spAgPreset; private TextView presetHint, agPresetHint; private Button presetKeyBtn, agPresetKeyBtn;
  private boolean presetSync = false; private final List<ApiPresets.P> chatPresets = ApiPresets.forChat(), agentPresets = ApiPresets.forAgent();

  private static String txt(View v) {
    if (v instanceof TextView) return ((TextView) v).getText().toString();
    if (v instanceof LinearLayout) { StringBuilder sb = new StringBuilder(); LinearLayout g = (LinearLayout) v; for (int i = 0; i < g.getChildCount(); i++) sb.append(txt(g.getChildAt(i))).append(' '); return sb.toString(); }
    return "";
  }
  private static boolean starts(View v, String... ps) { String t = txt(v); for (String p : ps) if (t.startsWith(p)) return true; return false; }
  private static void setText(View v, String s) { if (v instanceof TextView) ((TextView) v).setText(s); }
  private LinearLayout detach(LinearLayout parent, View v) { parent.removeView(v); return parent; }
  private void moveToAdv(LinearLayout parent, View v) { parent.removeView(v); adv.addView(v); }

  private void tidy() {
    if ("home".equals(page) || adv != null) return;
    adv = new LinearLayout(this); adv.setOrientation(LinearLayout.VERTICAL); adv.setVisibility(View.GONE);
    final Button tg = Ui.btn(this, "▸ 高级设置", null, false);
    tg.setOnClickListener(v -> { boolean open = adv.getVisibility() != View.VISIBLE; adv.setVisibility(open ? View.VISIBLE : View.GONE); tg.setText(open ? "▾ 高级设置" : "▸ 高级设置"); });
    List<View> kids = new ArrayList<>(); for (int i = 1; i < content.getChildCount(); i++) kids.add(content.getChildAt(i)); // skip header
    if ("chat".equals(page)) tidyChat(kids);
    else if ("chars".equals(page)) { for (View v : kids) if (starts(v, "自动轮换姿势")) moveToAdv(content, v); else if (starts(v, "大小（")) setText(v, "大小"); }
    else if ("interact".equals(page)) {
      for (View v : kids) {
        if (starts(v, "☑️ 选择参与轮换")) moveToAdv(content, v);
        else if (starts(v, "🔀 随机轮换")) content.removeView(v);
        else if (starts(v, "随机轮换表情和动作")) setText(v, "随机换表情和动作");
        else if (starts(v, "随机换角色")) setText(v, "随机换角色");
        else if (starts(v, "晃动振动")) setText(v, "晃动振动");
      }
    } else if ("lock".equals(page)) {
      for (View v : kids) {
        if (starts(v, "🔒 锁屏显示")) content.removeView(v);
        else if (starts(v, "↩️ 清除") || starts(v, "只改锁屏") || starts(v, "🛡 锁屏显示权限设置") || starts(v, "按电源键亮屏后")) moveToAdv(content, v);
        else if (starts(v, "多久换一张")) setText(v, "多久换一张");
        else if (starts(v, "锁屏壁纸换成看板娘")) setText(v, "锁屏壁纸换成看板娘");
        else if (starts(v, "亮屏时在锁屏上显示")) setText(v, "亮屏时在锁屏上显示她");
      }
    } else if ("update".equals(page)) {
      for (View v : kids) {
        if (starts(v, "🔄 更新与内容库")) content.removeView(v);
        else if (starts(v, "内容库：") || v == libStatus || starts(v, "⬇️ 立即刷新内容库")) moveToAdv(content, v);
      }
    } else if ("sync".equals(page)) {
      for (View v : kids) {
        if (starts(v, "☁️ 云同步（默认关闭")) content.removeView(v);
        else if (starts(v, "打开后会生成")) setText(v, "把设置加密备份到云端，换手机时用同步码恢复。");
        else if (starts(v, "⏸ 关闭云同步") || starts(v, "🗑 删除我的云端备份") || starts(v, "🧹 清空本机聊天记忆") || starts(v, "⬆️ 立即备份")) moveToAdv(content, v);
      }
    } else if ("remote".equals(page)) tidyRemote(kids);
    if (adv.getChildCount() > 0) { content.addView(tg); content.addView(adv); }
  }

  private void tidyChat(List<View> kids) {
    for (View v : kids) {
      if (starts(v, "角色与聊天方式")) setText(v, "选择角色和聊天方式");
      else if (starts(v, "单击她 = 调戏") || starts(v, "• 直接打开 App")) content.removeView(v);
      else if (starts(v, "免费模式 / 直接打开 使用的 App")) { setText(v, "她去哪个 App 帮你问"); moveToAdv(content, v); }
      else if (v == spTarget || v == modeHelp) moveToAdv(content, v);
      else if (starts(v, "Muse App 包名") || v == etMusePkg) moveToAdv(content, v);
      else if (starts(v, "免费模式 / 代理模式（无障碍服务）说明") || starts(v, "开启步骤") || starts(v, "🐞 调试") || starts(v, "📤 分享最近")) moveToAdv(content, v);
      else if (starts(v, "语音与免费模式")) content.removeView(v);
      else if (starts(v, "免费模式：小窗优先") || starts(v, "菜单里「打开 App」时尝试") || starts(v, "本机系统")) moveToAdv(content, v);
      else if (starts(v, "打开聊天时立刻开始听我说话")) moveToAdv(content, v);
      else if (starts(v, "朗读她的回复")) setText(v, "朗读她的回复");
      else if (v instanceof TextView && txt(v).equals(getString(R.string.a11y_desc))) moveToAdv(content, v);
    }
    // API box: beginner path = preset → get key → paste key. Provider / URL / model go to 高级.
    if (apiBox != null) {
      List<View> ak = new ArrayList<>(); for (int i = 0; i < apiBox.getChildCount(); i++) ak.add(apiBox.getChildAt(i));
      for (View v : ak) {
        if (starts(v, "接口类型", "接口地址", "模型名称") || v == spProv || v == etBase || v == etModel) moveToAdv(apiBox, v);
        else if (starts(v, "API Key（")) setText(v, "粘贴 Key");
        else if (starts(v, "清除这个角色的 Key")) moveToAdv(apiBox, v);
        else if (starts(v, "免费申请 Gemini Key")) apiBox.removeView(v);
      }
      spPreset = new Spinner(this); List<String> ns = new ArrayList<>(); ns.add("不使用预设（自己填）"); for (ApiPresets.P p : chatPresets) ns.add(p.name); spPreset.setAdapter(adapter(ns));
      presetHint = Ui.p(this, ""); presetKeyBtn = Ui.btn(this, "🔑 去申请 Key", v -> { int i = spPreset.getSelectedItemPosition(); if (i > 0) openUrl(chatPresets.get(i - 1).keyUrl); }, false);
      apiBox.addView(Ui.p(this, "免费接口预设"), 0); apiBox.addView(spPreset, 1); apiBox.addView(presetHint, 2); apiBox.addView(presetKeyBtn, 3);
      presetHint.setVisibility(View.GONE); presetKeyBtn.setVisibility(View.GONE);
      spPreset.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
        @Override public void onItemSelected(AdapterView<?> a, View v, int i, long id) {
          if (presetSync || i == 0) { if (i == 0) { presetHint.setVisibility(View.GONE); presetKeyBtn.setVisibility(View.GONE); } return; }
          ApiPresets.P p = chatPresets.get(i - 1); applyPreset(p);
        }
        @Override public void onNothingSelected(AdapterView<?> a) {}
      });
    }
  }
  private void applyPreset(ApiPresets.P p) {
    presetSync = true;
    int pi = 0; for (int i = 0; i < PROV_IDS.length; i++) if (PROV_IDS[i].equals(p.provider)) pi = i;
    spProv.setSelection(pi); etBase.setText(p.base); etModel.setText(p.model);
    presetSync = false;
    presetHint.setText(p.hint + (p.keyOptional ? "" : "，然后回来粘贴 Key，点「💾 保存这个角色的设置」")); presetHint.setVisibility(View.VISIBLE);
    presetKeyBtn.setVisibility(p.keyUrl.isEmpty() ? View.GONE : View.VISIBLE);
    hints();
  }
  private void syncPresetSelection() {
    if (spPreset == null || cur == null) return;
    int m = ApiPresets.match(chatPresets, st.provider(cur), st.rawBase(cur));
    presetSync = true; spPreset.setSelection(m + 1); presetSync = false;
    if (m >= 0) { ApiPresets.P p = chatPresets.get(m); presetHint.setText(p.hint); presetHint.setVisibility(View.VISIBLE); presetKeyBtn.setVisibility(p.keyUrl.isEmpty() ? View.GONE : View.VISIBLE); }
    else { presetHint.setVisibility(View.GONE); presetKeyBtn.setVisibility(View.GONE); }
  }

  private void tidyRemote(List<View> kids) {
    for (View v : kids) {
      if (starts(v, "🤖 代理模式大脑")) setText(v, "🤖 让她帮你操作手机（用哪个 AI）");
      else if (starts(v, "代理模式（帮你操作）")) setText(v, "长按她 →「🤖 代理模式」，说出要做的事就行。");
      else if (starts(v, "接口类型", "接口地址", "模型名称") || v == spAg || v == etAgBase || v == etAgModel) moveToAdv(content, v);
      else if (starts(v, "API Key（只保存在本机，用系统密钥库加密；每种")) setText(v, "粘贴 Key");
      else if (v == swAgVision || starts(v, "Muse Key：") || starts(v, "清除当前接口类型的 Key")) moveToAdv(content, v);
      else if (starts(v, "🔌 MCP 服务")) content.removeView(v);
      else if (starts(v, "打开后，看板娘会在手机上开一个 MCP")) moveToAdv(content, v);
      else if (starts(v, "🔒 远程助手")) content.removeView(v);
      else if (starts(v, "MCP 服务、「连接 Muse」隧道")) setText(v, "默认关闭。打开需要连续确认 3 次。陌生人让你打开的话，请拒绝。");
    }
    if (remoteBox != null) {
      List<View> rk = new ArrayList<>(); for (int i = 0; i < remoteBox.getChildCount(); i++) rk.add(remoteBox.getChildAt(i));
      LinearLayout radv = new LinearLayout(this); radv.setOrientation(LinearLayout.VERTICAL); radv.setVisibility(View.GONE);
      for (View v : rk) {
        if (starts(v, "🌐 让 Muse App 使用远程助手")) setText(v, "🌐 让 Muse 控制手机");
        else if (starts(v, "Muse App 的连接器跑在")) setText(v, "点「连接 Muse」，再把设置和密钥填进 Muse。");
        else if (starts(v, "⚠️ 注意") || starts(v, "🔧 MCP 高级设置") || v == swMcp || v == etMcpPort || v == swMcpLan || v == mcpToken || v == mcpSnippet || v == mcpStatus || starts(v, "端口（默认", "访问令牌", "Muse Code 配置", "📋 复制 Token", "🔄 重新生成 Token", "📋 复制 settings.json")) { remoteBox.removeView(v); radv.addView(v); }
      }
      if (radv.getChildCount() > 0) {
        final Button tg = Ui.btn(this, "▸ 高级设置（本机连接）", null, false); final LinearLayout ra = radv;
        tg.setOnClickListener(v -> { boolean open = ra.getVisibility() != View.VISIBLE; ra.setVisibility(open ? View.VISIBLE : View.GONE); tg.setText(open ? "▾ 高级设置（本机连接）" : "▸ 高级设置（本机连接）"); });
        remoteBox.addView(tg); remoteBox.addView(radv);
      }
    }
    // agent preset dropdown, placed before the key field
    if (spAg != null && etAgKey != null) {
      spAgPreset = new Spinner(this); List<String> ns = new ArrayList<>(); ns.add("不使用预设（自己选）"); for (ApiPresets.P p : agentPresets) ns.add(p.name); spAgPreset.setAdapter(adapter(ns));
      agPresetHint = Ui.p(this, ""); agPresetKeyBtn = Ui.btn(this, "🔑 去申请 Key", v -> { int i = spAgPreset.getSelectedItemPosition(); if (i > 0) openUrl(agentPresets.get(i - 1).keyUrl); }, false);
      int at = content.indexOfChild(etAgKey) - 1; // before the "粘贴 Key" label
      content.addView(Ui.p(this, "免费接口预设"), at); content.addView(spAgPreset, at + 1); content.addView(agPresetHint, at + 2); content.addView(agPresetKeyBtn, at + 3);
      agPresetHint.setVisibility(View.GONE); agPresetKeyBtn.setVisibility(View.GONE);
      spAgPreset.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
        @Override public void onItemSelected(AdapterView<?> a, View v, int i, long id) {
          if (presetSync || i == 0) return;
          ApiPresets.P p = agentPresets.get(i - 1);
          presetSync = true;
          spAg.setSelection(Store.AG_GEMINI.equals(p.provider) ? 3 : 4); // Gemini / 自定义 OpenAI 兼容
          etAgBase.setText(p.base); etAgModel.setText(p.model);
          presetSync = false; agHints();
          agPresetHint.setText(p.hint); agPresetHint.setVisibility(View.VISIBLE); agPresetKeyBtn.setVisibility(p.keyUrl.isEmpty() ? View.GONE : View.VISIBLE);
        }
        @Override public void onNothingSelected(AdapterView<?> a) {}
      });
      int m = ApiPresets.match(agentPresets, Store.AG_GEMINI.equals(st.agProv()) ? "openai" : "openai", st.agRawBase());
      presetSync = true; spAgPreset.setSelection(m + 1); presetSync = false;
    }
  }
  private void openUrl(String u) { try { startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(u))); } catch (Exception e) { toast("没有浏览器"); } }
}
