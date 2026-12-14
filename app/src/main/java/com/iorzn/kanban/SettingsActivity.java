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
  private static final String[] PROV_IDS = {Chars.P_OPENAI, Chars.P_GEMINI, Chars.P_ANTHROPIC};
  private static final String[] PROV_NAMES = {"OpenAI 兼容（OpenAI / xAI Grok / DeepSeek / 中转站）", "Google Gemini", "Anthropic Claude"};

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b); st = new Store(this);
    ScrollView sv = new ScrollView(this); sv.setBackgroundColor(0xFFF6F4FF);
    LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); int p = Ui.dp(this, 18); l.setPadding(p, p, p, p); sv.addView(l);
    l.addView(Ui.title(this, "设置"));

    l.addView(Ui.h2(this, "角色与聊天方式"));
    l.addView(Ui.p(this, "每个角色可以分别设置单击她时做什么："));
    l.addView(Ui.p(this, "• 直接打开 App：点她就打开对应的官方 App（ChatGPT / Gemini / Grok / Claude），尽量直接进语音入口。最简单，不需要 Key。\n• 免费模式（模拟操作）：通过无障碍服务替你在官方 App 里输入、发送并把回复带回气泡（优先小窗打开）。不需要 Key，但需要装好并登录官方 App。实验功能。\n• API：用你自己的 API Key 直接调用模型，最快最稳。Key 只加密保存在本机。\n• 仅桌宠：只换表情说台词，不聊天。"));
    spChar = new Spinner(this); List<String> names = new ArrayList<>(); for (Chars.Ch c : Chars.ALL) names.add(c.name + "（" + c.tag + "）");
    spChar.setAdapter(adapter(names)); l.addView(spChar);
    spMode = new Spinner(this); l.addView(spMode);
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
    l.addView(Ui.btn(this, "💾 保存这个角色的设置", v -> save(), true));

    l.addView(Ui.h2(this, "通用"));
    l.addView(sw("语音朗读她的回复（系统 TTS）", "tts", true));
    l.addView(sw("单击她时立刻开始听我说话（关掉则只弹出输入框）", "micOnTap", true));
    l.addView(sw("免费模式：小窗优先（不支持小窗的手机会全屏跳转后自动返回）", "freeform", true));
    l.addView(sw("直接打开 App 时尝试进入语音/助手入口", "voiceEntry", true));
    l.addView(sw("自动轮换姿势（每 9 秒）", "autopose", true));
    l.addView(Ui.p(this, Launch.freeformSupported(this) ? "本机系统报告支持自由窗口（小窗）。" : "本机系统没有报告支持第三方小窗启动，免费模式会全屏打开对方 App，完成后自动切回。"));

    l.addView(Ui.h2(this, "免费模式（无障碍服务）说明"));
    l.addView(Ui.p(this, getString(R.string.a11y_desc)));
    l.addView(Ui.p(this, "开启步骤：点下面按钮 → 在「已下载的应用 / 已安装的服务」里找到「看板娘·免费模式（模拟操作）」→ 打开 → 确认。\n• 小米/红米：设置 → 更多设置 → 无障碍 → 已下载的应用；还要在 应用设置 里给看板娘开「后台弹出界面」并把省电策略设为「无限制」，否则服务会被系统关掉。\n• 华为/荣耀：设置 → 辅助功能 → 无障碍 → 看板娘；并在 应用启动管理 里允许后台活动。\n• Android 13+ 如果提示「受限设置」：先到 设置 → 应用 → 看板娘 → 右上角 ⋮ →「允许受限制的设置」，再回来开启。"));
    a11yState = Ui.p(this, ""); l.addView(a11yState);
    l.addView(Ui.btn(this, "打开系统无障碍设置", v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)), false));
    l.addView(Ui.btn(this, "🐞 调试：打开当前角色的 App，5 秒后导出界面节点", v -> debugDump(), false));
    l.addView(Ui.btn(this, "📤 分享最近一次导出的节点文件", v -> shareDump(), false));
    setContentView(sv);

    spChar.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
      @Override public void onItemSelected(AdapterView<?> a, View v, int i, long id) { cur = Chars.ALL.get(i); load(); }
      @Override public void onNothingSelected(AdapterView<?> a) {}
    });
    spMode.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
      @Override public void onItemSelected(AdapterView<?> a, View v, int i, long id) { updateModeUi(); }
      @Override public void onNothingSelected(AdapterView<?> a) {}
    });
    spProv.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
      @Override public void onItemSelected(AdapterView<?> a, View v, int i, long id) { hints(); }
      @Override public void onNothingSelected(AdapterView<?> a) {}
    });
    cur = Chars.get(st.charId()); spChar.setSelection(Chars.index(cur.id)); load();
  }
  @Override protected void onResume() { super.onResume(); if (a11yState != null) a11yState.setText(Store.a11yOn(this) ? "✅ 无障碍服务已开启" : "⚠️ 无障碍服务未开启（免费模式不可用）"); }

  private ArrayAdapter<String> adapter(List<String> items) { ArrayAdapter<String> a = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, items); a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item); return a; }
  private EditText edit() { EditText e = new EditText(this); e.setSingleLine(true); e.setTextSize(14); return e; }
  private Switch sw(String text, String key, boolean def) {
    Switch s = new Switch(this); s.setText(text); s.setTextSize(14); s.setChecked(st.sp().getBoolean(key, def)); s.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
    s.setOnCheckedChangeListener((b, c) -> st.sp().edit().putBoolean(key, c).apply()); return s;
  }
  private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

  private void load() {
    modeIds.clear(); List<String> labels = new ArrayList<>();
    if (!cur.app.isEmpty()) { modeIds.add(Store.M_OPEN); labels.add("直接打开 " + cur.appName + " App"); modeIds.add(Store.M_FREE); labels.add("免费模式（模拟操作 " + cur.appName + "）"); }
    modeIds.add(Store.M_API); labels.add("API（自己的 Key）"); modeIds.add(Store.M_NONE); labels.add("仅桌宠（不聊天）");
    spMode.setAdapter(adapter(labels));
    int mi = modeIds.indexOf(st.mode(cur)); spMode.setSelection(Math.max(0, mi));
    String prov = st.provider(cur); int pi = 0; for (int i = 0; i < PROV_IDS.length; i++) if (PROV_IDS[i].equals(prov)) pi = i;
    spProv.setSelection(pi); etBase.setText(st.rawBase(cur)); etModel.setText(st.rawModel(cur)); etKey.setText("");
    keyState.setText(st.hasKey(cur) ? "✅ 已保存 Key（留空保存则保持不变）" : "还没有 Key");
    hints(); updateModeUi();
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
    if (Store.M_OPEN.equals(m)) help = Launch.installed(this, cur.app) ? "单击她 → 打开 " + cur.appName + "。" : "⚠️ 没检测到 " + cur.appName + " App，请先安装。";
    else if (Store.M_FREE.equals(m)) help = (Launch.installed(this, cur.app) ? "" : "⚠️ 没检测到 " + cur.appName + " App。") + (Store.a11yOn(this) ? "无障碍已开启。单击她说话或打字，她会去 " + cur.appName + " 里帮你问。" : "⚠️ 还没开启无障碍服务，见下方说明。");
    else if (Store.M_API.equals(m)) help = "单击她说话或打字，直接调用 API 回复，AI 会自己挑表情和姿势。";
    else help = "单击/双击只会换表情说台词。";
    modeHelp.setText(help);
  }
  private void save() {
    String m = modeIds.get(Math.max(0, spMode.getSelectedItemPosition()));
    st.setMode(cur.id, m);
    String k = etKey.getText().toString().trim();
    st.saveApi(cur.id, PROV_IDS[spProv.getSelectedItemPosition()], etBase.getText().toString().trim(), etModel.getText().toString().trim(), k.isEmpty() ? null : k);
    load(); toast("已保存 " + cur.name + " 的设置");
  }
  private void debugDump() {
    if (DriveService.instance == null) { toast("请先开启无障碍服务「看板娘·免费模式」"); return; }
    if (cur.app.isEmpty() || !Launch.installed(this, cur.app)) { toast("没检测到 " + (cur.app.isEmpty() ? "对应" : cur.appName) + " App"); return; }
    Launch.openPkg(this, cur.app); toast("5 秒后导出当前界面…");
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
}
