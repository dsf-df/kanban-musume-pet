package com.iorzn.kanban;

import android.app.Activity;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/** v1.6.4 「✨ 一键设置」: beginner wizard. Permissions one by one → character → optional free AI → done. */
public class SetupWizardActivity extends Activity {
  static final int S_OVERLAY = 0, S_NOTIF = 1, S_A11Y = 2, S_CHAR = 3, S_AI = 4, S_DONE = 5;
  private Store st; private int step = -1; private boolean leftForSettings = false; private boolean notifAsked = false;
  private LinearLayout l; private TextView progress;
  private Spinner spPreset; private EditText etKey; private TextView aiState; private Button testBtn;
  private final List<ApiPresets.P> presets = ApiPresets.forChat();
  private Chars.Ch target;

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b); st = new Store(this); Chars.reloadCustom(this);
    if (b != null) { step = b.getInt("step", -1); notifAsked = b.getBoolean("notifAsked"); }
    applyDefaults();
    if (step < 0) step = firstMissing(S_OVERLAY);
    render();
  }
  @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putInt("step", step); b.putBoolean("notifAsked", notifAsked); }

  /** Sensible defaults: random expression/action rotation on, shake vibration on. Remote features are left untouched (they stay OFF by default). */
  private void applyDefaults() {
    android.content.SharedPreferences sp = st.sp(); android.content.SharedPreferences.Editor e = sp.edit();
    if (!sp.contains("idle_on")) e.putBoolean("idle_on", true);
    if (!sp.contains("shake_vib")) e.putBoolean("shake_vib", true);
    e.apply();
  }

  private boolean overlayOk() { return Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this); }
  private boolean notifOk() {
    try { if (!((android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE)).areNotificationsEnabled()) return false; } catch (Exception ignored) {}
    return Build.VERSION.SDK_INT < 33 || checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED;
  }
  private boolean granted(int s) { return s == S_OVERLAY ? overlayOk() : s == S_NOTIF ? notifOk() : s == S_A11Y ? Store.a11yOn(this) : true; }
  private int firstMissing(int from) { for (int s = from; s <= S_A11Y; s++) if (!granted(s)) return s; return S_CHAR; }

  @Override protected void onResume() {
    super.onResume();
    if (step <= S_A11Y && granted(step)) { step = firstMissing(step + 1); render(); }
    else if (leftForSettings) { leftForSettings = false; render(); }
    else if (step == S_A11Y) render();
  }
  @Override public void onRequestPermissionsResult(int r, String[] p, int[] g) { if (step == S_NOTIF && granted(S_NOTIF)) { step = firstMissing(S_NOTIF + 1); render(); } else render(); }

  private void next() { step = step <= S_A11Y ? firstMissing(step + 1) : step + 1; render(); }

  private TextView line(String s) { TextView t = Ui.p(this, s); t.setTextSize(16); return t; }
  private void render() {
    ScrollView sv = new ScrollView(this); sv.setBackgroundColor(0xFFF6F4FF);
    l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); int p = Ui.dp(this, 20); l.setPadding(p, p, p, p); sv.addView(l);
    l.addView(Ui.title(this, "✨ 一键设置"));
    progress = Ui.p(this, ""); l.addView(progress);
    switch (step) {
      case S_OVERLAY: progress.setText("第 1 步 / 共 5 步"); permStep("让看板娘显示在屏幕上", "需要允许「显示在其他应用上层」。", "去开启", () -> { leftForSettings = true; LockScreen.openOverlaySettings(this); }); break;
      case S_NOTIF: progress.setText("第 2 步 / 共 5 步"); permStep("允许通知", "用来显示她在运行，锁屏显示也会用到。", "去允许", this::askNotif); break;
      case S_A11Y: progress.setText("第 3 步 / 共 5 步"); permStep("开启无障碍（免费聊天要用）", "在列表里找到「看板娘·免费模式」并打开。", "去开启", () -> { leftForSettings = true; openA11y(); });
        if (Build.VERSION.SDK_INT >= 33) l.addView(Ui.p(this, "如果提示「受限设置」：到 设置 → 应用 → 看板娘 → 右上角 ⋮ →「允许受限制的设置」，再回来。"));
        break;
      case S_CHAR: progress.setText("第 4 步 / 共 5 步"); charStep(); break;
      case S_AI: progress.setText("第 5 步 / 共 5 步"); aiStep(); break;
      default: progress.setText("完成"); doneStep(); break;
    }
    setContentView(sv);
  }
  private void permStep(String title, String desc, String action, Runnable go) {
    l.addView(Ui.h2(this, title)); l.addView(line(desc));
    boolean ok = granted(step);
    if (ok) l.addView(line("✅ 已经开好了"));
    l.addView(Ui.btn(this, ok ? "下一步" : action, v -> { if (granted(step)) next(); else go.run(); }, true));
    if (!ok) l.addView(Ui.btn(this, "先跳过", v -> next(), false));
  }
  private void askNotif() {
    if (Build.VERSION.SDK_INT >= 33 && !notifAsked) { notifAsked = true; requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 7); return; }
    leftForSettings = true;
    try { if (Build.VERSION.SDK_INT >= 26) { startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName())); return; } } catch (Exception ignored) {}
    LockScreen.openAppDetails(this);
  }
  private void openA11y() {
    String cn = new android.content.ComponentName(this, DriveService.class).flattenToString();
    try { startActivity(new Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS").putExtra(Intent.EXTRA_COMPONENT_NAME, cn)); return; } catch (Exception ignored) {}
    try { startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); } catch (Exception e) { toast("请手动到 系统设置 → 无障碍"); }
  }

  private void charStep() {
    l.addView(Ui.h2(this, "选一个看板娘"));
    final String curId = st.charId();
    for (Chars.Ch c : Chars.ALL) {
      final Chars.Ch cc = c;
      l.addView(Ui.btn(this, (c.id.equals(curId) ? "✓ " : "") + c.name, v -> { st.setChar(cc.id); refreshPet(); next(); }, c.id.equals(curId)));
    }
  }

  private void aiStep() {
    target = Chars.get(st.charId());
    l.addView(Ui.h2(this, "接入免费 AI（可选）"));
    l.addView(line("不设置也能聊：用「免费模式」，让她去官方 App 里帮你问。"));
    l.addView(Ui.p(this, "想让她更聪明：选一个免费 AI，申请 Key，粘贴进来。填了 Key，没有语音识别的手机也能语音聊天。"));
    spPreset = new Spinner(this); List<String> ns = new ArrayList<>(); for (ApiPresets.P p : presets) ns.add(p.name); spPreset.setAdapter(adapter(ns)); l.addView(spPreset);
    final TextView hint = Ui.p(this, ""); l.addView(hint);
    final Button getKey = Ui.btn(this, "🔑 去申请 Key", v -> { ApiPresets.P p = presets.get(spPreset.getSelectedItemPosition()); openUrl(p.keyUrl); }, false); l.addView(getKey);
    etKey = new EditText(this); etKey.setSingleLine(true); etKey.setHint("在这里粘贴 Key"); etKey.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD); l.addView(etKey);
    spPreset.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
      @Override public void onItemSelected(AdapterView<?> a, View v, int i, long id) { ApiPresets.P p = presets.get(i); hint.setText(p.hint); getKey.setVisibility(p.keyUrl.isEmpty() ? View.GONE : View.VISIBLE); etKey.setVisibility(p.keyOptional ? View.GONE : View.VISIBLE); }
      @Override public void onNothingSelected(AdapterView<?> a) {}
    });
    testBtn = Ui.btn(this, "✅ 保存并测试", v -> saveAndTest(), true); l.addView(testBtn);
    aiState = Ui.p(this, ""); l.addView(aiState);
    l.addView(Ui.btn(this, "先用免费模式（跳过）", v -> next(), false));
  }
  private void saveAndTest() {
    final ApiPresets.P p = presets.get(spPreset.getSelectedItemPosition());
    String key = etKey.getText().toString().trim();
    if (!p.keyOptional && key.isEmpty() && !st.hasKey(target)) { toast("先粘贴 Key"); return; }
    st.setMode(target.id, Store.M_API);
    st.saveApi(target.id, p.provider, p.base, p.model, key.isEmpty() ? null : key);
    aiState.setText("正在测试…");
    final Chars.Ch c = target;
    new Thread(() -> {
      String msg; boolean ok;
      try { List<Ai.Msg> h = new ArrayList<>(); h.add(new Ai.Msg("user", "你好，请只回复：好的")); Ai.Reply r = Ai.chat(st, c, c, h); ok = true; msg = "✅ 连接成功！她说：" + r.text; }
      catch (Exception e) { ok = false; msg = "😣 没连上：" + (e.getMessage() == null ? e.toString() : e.getMessage()); }
      final String m = msg; final boolean fok = ok;
      runOnUiThread(() -> { aiState.setText(m); if (fok) { testBtn.setText("下一步"); testBtn.setOnClickListener(v -> next()); } });
    }).start();
  }

  private void doneStep() {
    l.addView(Ui.h2(this, "🎉 设置完成"));
    l.addView(line(overlayOk() ? "回到桌面就能看到她。没看到的话，回上一页点「启动看板娘」。" : "还没允许「显示在其他应用上层」，她暂时显示不出来。"));
    l.addView(line("单击她是调戏，按住 3 秒可以语音聊天。"));
    if (!PetService.running && overlayOk()) l.addView(Ui.btn(this, "▶ 启动看板娘", v -> {
      Intent i = new Intent(this, PetService.class); if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i); toast("看板娘已启动"); finish();
    }, true));
    l.addView(Ui.btn(this, "完成", v -> finish(), !overlayOk() || PetService.running));
    st.sp().edit().putBoolean("wizard_done", true).apply();
  }

  private void refreshPet() {
    if (!PetService.running) return;
    Intent i = new Intent(this, PetService.class).setAction(PetService.ACTION_REFRESH);
    if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
  }
  private void openUrl(String u) { try { startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(u))); } catch (Exception e) { toast("没有浏览器"); } }
  private ArrayAdapter<String> adapter(List<String> items) { ArrayAdapter<String> a = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, items); a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item); return a; }
  private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
}
