package com.iorzn.kanban;

import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.provider.Settings;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Local-only settings. API keys are encrypted with an Android Keystore AES key (never leave the phone). */
public final class Store {
  public static final String M_API = "api", M_FREE = "free", M_OPEN = "open", M_NONE = "none";
  private final SharedPreferences sp; private final Context ctx;
  public Store(Context c) { ctx = c.getApplicationContext(); sp = ctx.getSharedPreferences("kanban", Context.MODE_PRIVATE); applyRemotePolicy(); }
  public SharedPreferences sp() { return sp; }

  public String charId() { return sp.getString("char", "blue"); }
  public void setChar(String id) { sp.edit().putString("char", id).apply(); }
  public int sizeDp() { return sp.getInt("size", 150); }
  public void setSize(int dp) { sp.edit().putInt("size", dp).apply(); }
  public boolean tts() { return sp.getBoolean("tts", true); }
  public boolean freeform() { return sp.getBoolean("freeform", true); }
  public boolean autoPose() { return sp.getBoolean("autopose", true); }
  public boolean micOnTap() { return sp.getBoolean("micOnTap", true); }

  public String mode(Chars.Ch c) {
    String m = sp.getString("mode_" + c.id, null);
    if (m != null) return m;
    if (c.app.isEmpty()) return M_NONE;
    return a11yOn(ctx) ? M_FREE : M_OPEN;
  }
  public void setMode(String id, String m) { sp.edit().putString("mode_" + id, m).apply(); }
  public String provider(Chars.Ch c) { return sp.getString("prov_" + c.id, c.provider); }
  public String base(Chars.Ch c) { String s = sp.getString("base_" + c.id, ""); return s.trim().isEmpty() ? defBase(provider(c), c) : s.trim(); }
  public String rawBase(Chars.Ch c) { return sp.getString("base_" + c.id, ""); }
  public String model(Chars.Ch c) { String s = sp.getString("model_" + c.id, ""); return s.trim().isEmpty() ? defModel(provider(c), c) : s.trim(); }
  public String rawModel(Chars.Ch c) { return sp.getString("model_" + c.id, ""); }
  public static String defBase(String p, Chars.Ch c) {
    if (p.equals(c.provider)) return c.baseUrl;
    if (Chars.P_GEMINI.equals(p)) return "https://generativelanguage.googleapis.com/v1beta";
    if (Chars.P_ANTHROPIC.equals(p)) return "https://api.anthropic.com";
    return "https://api.openai.com/v1";
  }
  public static String defModel(String p, Chars.Ch c) {
    if (p.equals(c.provider)) return c.model;
    if (Chars.P_GEMINI.equals(p)) return "gemini-2.5-flash";
    if (Chars.P_ANTHROPIC.equals(p)) return "claude-sonnet-4-5";
    return "gpt-4o-mini";
  }
  public void saveApi(String id, String prov, String base, String model, String key) {
    SharedPreferences.Editor e = sp.edit().putString("prov_" + id, prov).putString("base_" + id, base).putString("model_" + id, model);
    if (key != null) e.putString("key_" + id, key.isEmpty() ? "" : enc(key));
    e.apply();
  }
  public String key(Chars.Ch c) { String s = sp.getString("key_" + c.id, ""); return s.isEmpty() ? "" : dec(s); }
  public boolean hasKey(Chars.Ch c) { return !sp.getString("key_" + c.id, "").isEmpty(); }
  /** v1.6.4: can chat through the API: has a key, or uses a local http (LAN / Ollama) OpenAI-compatible endpoint that needs none. */
  public boolean apiReady(Chars.Ch c) { return hasKey(c) || Chars.P_OPENAI.equals(provider(c)) && ApiPresets.localNoKey(base(c)); }

  public static boolean a11yOn(Context c) {
    try {
      String s = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
      if (s == null) return false;
      String me = new ComponentName(c, DriveService.class).flattenToString();
      String me2 = new ComponentName(c, DriveService.class).flattenToShortString();
      for (String p : s.split(":")) if (p.equalsIgnoreCase(me) || p.equalsIgnoreCase(me2)) return true;
    } catch (Exception ignored) {}
    return false;
  }

  // ---- encryption ----
  private static SecretKey secret() throws Exception {
    KeyStore ks = KeyStore.getInstance("AndroidKeyStore"); ks.load(null);
    if (ks.containsAlias("kanban_k")) return ((KeyStore.SecretKeyEntry) ks.getEntry("kanban_k", null)).getSecretKey();
    KeyGenerator g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
    g.init(new KeyGenParameterSpec.Builder("kanban_k", KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
    return g.generateKey();
  }
  static String enc(String s) {
    try {
      Cipher c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE, secret());
      byte[] iv = c.getIV(), ct = c.doFinal(s.getBytes(StandardCharsets.UTF_8));
      byte[] all = new byte[iv.length + ct.length]; System.arraycopy(iv, 0, all, 0, iv.length); System.arraycopy(ct, 0, all, iv.length, ct.length);
      return "e1:" + Base64.encodeToString(all, Base64.NO_WRAP);
    } catch (Exception e) { return "p1:" + Base64.encodeToString(s.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP); }
  }
  static String dec(String s) {
    try {
      if (s.startsWith("p1:")) return new String(Base64.decode(s.substring(3), Base64.NO_WRAP), StandardCharsets.UTF_8);
      byte[] all = Base64.decode(s.substring(3), Base64.NO_WRAP);
      Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
      c.init(Cipher.DECRYPT_MODE, secret(), new GCMParameterSpec(128, all, 0, 12));
      return new String(c.doFinal(all, 12, all.length - 12), StandardCharsets.UTF_8);
    } catch (Exception e) { return ""; }
  }

  // ---- 代理模式大脑 ----
  public static final String AG_MUSE = "muse", AG_OPENAI = "openai", AG_GEMINI = "gemini", AG_CUSTOM = "custom", AG_MUSE_APP = "museapp";
  public static final String DEF_MUSE_PKG = "com.facebook.aura";
  public String musePkg() { String s = sp.getString("muse_pkg", "").trim(); return s.isEmpty() ? DEF_MUSE_PKG : s; }
  public void setMusePkg(String p) { sp.edit().putString("muse_pkg", p == null ? "" : p.trim()).apply(); }
  /** 免费模式 / 直接打开 的目标 App：own = 角色自己的官方 App，muse = Meta 的 Muse App。 */
  public String target(Chars.Ch c) { if (c.app.isEmpty()) return "muse"; return sp.getString("target_" + c.id, "own"); }
  public void setTarget(String id, String t) { sp.edit().putString("target_" + id, t).apply(); }
  /** App that free mode / voice chat talks to: the user's explicit choice, else her own app, else any installed AI app. {pkg, name} */
  public String[] freeApp(Chars.Ch c) {
    if (sp.contains("target_" + c.id)) return "muse".equals(target(c)) ? new String[]{musePkg(), "Muse"} : new String[]{c.app, c.appName};
    java.util.Set<String> inst = new java.util.HashSet<>();
    for (String[] a : ChatCore.APPS) { String p = "MUSE".equals(a[0]) ? musePkg() : a[0]; if (Launch.installed(ctx, p)) inst.add(p); }
    if (!c.app.isEmpty() && Launch.installed(ctx, c.app)) inst.add(c.app);
    return ChatCore.pickApp(c.app, c.appName, musePkg(), inst);
  }
  public String appPkg(Chars.Ch c) { return freeApp(c)[0]; }
  public String appName(Chars.Ch c) { return freeApp(c)[1]; }
  /**
   * Mode used for CHAT (menu 💬, voice chat). 「直接打开 App」 and a never-chosen 「仅桌宠」 answer through free mode, so chat works with no key.
   * Only an explicitly chosen 「仅桌宠」 stays silent (and then the bubble offers a button to switch).
   */
  public String chatMode(Chars.Ch c) {
    String m = mode(c);
    if (M_OPEN.equals(m)) return M_FREE;
    if (M_NONE.equals(m) && !sp.contains("mode_" + c.id)) return M_FREE;
    return m;
  }
  public String agProv() { return sp.getString("ag_prov", AG_MUSE); }
  public String agRawBase() { return sp.getString("ag_base", ""); }
  public String agRawModel() { return sp.getString("ag_model", ""); }
  public String agBase() { String s = agRawBase().trim(); return s.isEmpty() ? agDefBase(agProv()) : s; }
  public String agModel() { String s = agRawModel().trim(); return s.isEmpty() ? agDefModel(agProv()) : s; }
  public static String agDefBase(String p) {
    if (AG_OPENAI.equals(p)) return "https://api.openai.com/v1";
    if (AG_GEMINI.equals(p)) return "https://generativelanguage.googleapis.com/v1beta/openai";
    if (AG_CUSTOM.equals(p)) return "https://api.openai.com/v1";
    if (AG_MUSE_APP.equals(p)) return "（Muse App 模式不需要）";
    return "https://api.meta.ai/v1";
  }
  public static String agDefModel(String p) {
    if (AG_OPENAI.equals(p) || AG_CUSTOM.equals(p)) return "gpt-4o-mini";
    if (AG_GEMINI.equals(p)) return "gemini-2.5-flash";
    if (AG_MUSE_APP.equals(p)) return "（不需要）";
    return "muse-ember-1.1";
  }
  public boolean agVision() { return !AG_MUSE_APP.equals(agProv()) && sp.getBoolean("ag_vision", true); }
  public String agKey() { String s = sp.getString("agkey_" + agProv(), ""); return s.isEmpty() ? "" : dec(s); }
  public boolean agHasKey() { return AG_MUSE_APP.equals(agProv()) || !sp.getString("agkey_" + agProv(), "").isEmpty() || !AG_MUSE_APP.equals(agProv()) && ApiPresets.localNoKey(agBase()); }
  public void saveAgent(String prov, String base, String model, boolean vision, String key) {
    SharedPreferences.Editor e = sp.edit().putString("ag_prov", prov).putString("ag_base", base).putString("ag_model", model).putBoolean("ag_vision", vision);
    if (key != null) e.putString("agkey_" + prov, key.isEmpty() ? "" : enc(key));
    e.apply();
  }
  /** Every stored key (decrypted), so the agent can refuse to type them anywhere. */
  public java.util.List<String> allKeys() {
    java.util.List<String> l = new java.util.ArrayList<>();
    for (String k : sp.getAll().keySet()) if (k.startsWith("key_") || k.startsWith("agkey_")) { String v = sp.getString(k, ""); if (!v.isEmpty()) { String d = dec(v); if (!d.isEmpty()) l.add(d); } }
    return l;
  }

  // ---- 远程助手总开关（v1.4.1 起默认关闭） ----
  private static final int REMOTE_POLICY = 141;
  /** One-time on upgrade to v1.4.1: everything remote is switched off, whatever older versions had saved. */
  public void applyRemotePolicy() {
    if (sp.getInt("remote_policy", 0) >= REMOTE_POLICY) return;
    sp.edit().putInt("remote_policy", REMOTE_POLICY).putBoolean("remote_ok", false).putBoolean("mcp_on", false).putBoolean("mcp_tunnel", false).apply();
  }
  public boolean remoteAllowed() { return sp.getBoolean("remote_ok", false); }
  public void setRemoteAllowed(boolean b) {
    android.content.SharedPreferences.Editor e = sp.edit().putBoolean("remote_ok", b);
    if (!b) e.putBoolean("mcp_on", false).putBoolean("mcp_tunnel", false);
    e.apply();
  }

  // ---- 聊天记忆（每个角色最近 10 条，可随云同步备份） ----
  public java.util.List<Ai.Msg> loadHistory(String charId) {
    java.util.List<Ai.Msg> l = new java.util.ArrayList<>();
    try { org.json.JSONArray a = new org.json.JSONArray(sp.getString("hist_" + charId, "[]"));
      for (int i = 0; i < a.length(); i++) { org.json.JSONObject o = a.getJSONObject(i); l.add(new Ai.Msg(o.getString("r"), o.getString("t"))); } } catch (Exception ignored) {}
    return l;
  }
  public void saveHistory(String charId, java.util.List<Ai.Msg> l) {
    org.json.JSONArray a = new org.json.JSONArray();
    try { for (Ai.Msg m : l) a.put(new org.json.JSONObject().put("r", m.role).put("t", m.text.length() > 2000 ? m.text.substring(0, 2000) : m.text)); } catch (Exception ignored) {}
    sp.edit().putString("hist_" + charId, a.toString()).apply();
  }
  public void clearHistory() { android.content.SharedPreferences.Editor e = sp.edit(); for (String k : sp.getAll().keySet()) if (k.startsWith("hist_")) e.remove(k); e.apply(); }

  // ---- MCP 服务 ----
  public boolean mcpEnabled() { return sp.getBoolean("mcp_on", false); }
  public void setMcpEnabled(boolean b) { sp.edit().putBoolean("mcp_on", b).apply(); }
  public int mcpPort() { return sp.getInt("mcp_port", 8765); }
  public void setMcpPort(int p) { sp.edit().putInt("mcp_port", p).apply(); }
  public boolean mcpTunnel() { return sp.getBoolean("mcp_tunnel", false); }
  public void setMcpTunnel(boolean b) { sp.edit().putBoolean("mcp_tunnel", b).apply(); }
  public boolean mcpLan() { return sp.getBoolean("mcp_lan", false); }
  public void setMcpLan(boolean b) { sp.edit().putBoolean("mcp_lan", b).apply(); }
  public String mcpToken() {
    String s = sp.getString("mcp_token", ""); String t = s.isEmpty() ? "" : dec(s);
    if (t.isEmpty()) t = regenMcpToken();
    return t;
  }
  public String regenMcpToken() {
    byte[] b = new byte[24]; new java.security.SecureRandom().nextBytes(b);
    StringBuilder sb = new StringBuilder("kb_"); for (byte x : b) sb.append(String.format(java.util.Locale.US, "%02x", x & 0xff));
    String t = sb.toString(); sp.edit().putString("mcp_token", enc(t)).apply(); return t;
  }
}
