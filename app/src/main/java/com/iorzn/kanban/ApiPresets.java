package com.iorzn.kanban;

/** v1.6.4: free-API presets. Pure Java. provider is "gemini" or "openai" (OpenAI-compatible). */
public final class ApiPresets {
  private ApiPresets() {}
  public static final class P {
    public final String id, name, provider, base, model, keyUrl, hint; public final boolean keyOptional, agentOk;
    P(String id, String name, String provider, String base, String model, String keyUrl, String hint, boolean keyOptional, boolean agentOk) {
      this.id = id; this.name = name; this.provider = provider; this.base = base; this.model = model; this.keyUrl = keyUrl; this.hint = hint; this.keyOptional = keyOptional; this.agentOk = agentOk;
    }
  }
  public static final P[] ALL = {
    new P("gemini", "Google Gemini（免费额度大，推荐）", "gemini", "https://generativelanguage.googleapis.com/v1beta", "gemini-2.5-flash", "https://aistudio.google.com/apikey", "在 aistudio.google.com 登录 Google 账号，点 Create API key", false, false),
    new P("gemini_oai", "Google Gemini（免费额度大，推荐）", "openai", "https://generativelanguage.googleapis.com/v1beta/openai", "gemini-2.5-flash", "https://aistudio.google.com/apikey", "在 aistudio.google.com 登录 Google 账号，点 Create API key", false, true),
    new P("github", "GitHub Models（已停服，仅保留）", "openai", "https://models.github.ai/inference", "openai/gpt-4.1-mini", "https://github.com/settings/tokens", "GitHub 已于 2026-07-30 关闭 GitHub Models，建议换别的", false, true),
    new P("openrouter", "OpenRouter 免费模型", "openai", "https://openrouter.ai/api/v1", "google/gemma-4-31b-it:free", "https://openrouter.ai/settings/keys", "在 openrouter.ai 登录后创建 Key；模型名以 :free 结尾的免费", false, true),
    new P("siliconflow", "硅基流动（国内直连，有免费模型）", "openai", "https://api.siliconflow.cn/v1", "Qwen/Qwen2.5-7B-Instruct", "https://cloud.siliconflow.cn/account/ak", "在 cloud.siliconflow.cn 注册后创建 API Key", false, true),
    new P("groq", "Groq（速度快）", "openai", "https://api.groq.com/openai/v1", "openai/gpt-oss-20b", "https://console.groq.com/keys", "在 console.groq.com 登录后创建 API Key", false, true),
    new P("ollama", "Ollama 本地（电脑上运行，不用 Key）", "openai", "http://192.168.1.100:11434/v1", "qwen2.5", "", "把地址里的 IP 换成电脑的局域网 IP（高级设置里改）；电脑和手机要在同一 Wi-Fi", true, true),
  };
  /** Presets offered for chat (native Gemini) — index 0 of the dropdown is "不使用预设". */
  public static java.util.List<P> forChat() { java.util.List<P> l = new java.util.ArrayList<>(); for (P p : ALL) if (!"gemini_oai".equals(p.id)) l.add(p); return l; }
  /** Presets for the agent brain: OpenAI-compatible ones + Gemini through its OpenAI-compatible endpoint. */
  public static java.util.List<P> forAgent() { java.util.List<P> l = new java.util.ArrayList<>(); for (P p : ALL) if (p.agentOk) l.add(p); return l; }

  static String norm(String s) { s = s == null ? "" : s.trim(); while (s.endsWith("/")) s = s.substring(0, s.length() - 1); return s; }
  /** Which preset matches the saved provider + base (-1 = none / custom). base empty = provider default, treated as custom. */
  public static int match(java.util.List<P> list, String provider, String base) {
    String b = norm(base); if (b.isEmpty()) return -1;
    for (int i = 0; i < list.size(); i++) { P p = list.get(i); if (p.provider.equals(provider) && (norm(p.base).equals(b) || "ollama".equals(p.id) && b.startsWith("http://") && b.contains(":11434"))) return i; }
    return -1;
  }
  /** Local / LAN http endpoints usually need no key. */
  public static boolean localNoKey(String base) {
    String b = norm(base).toLowerCase(java.util.Locale.US);
    if (!b.startsWith("http://")) return false;
    String h = b.substring(7); int sl = h.indexOf('/'); if (sl >= 0) h = h.substring(0, sl); int c = h.indexOf(':'); if (c >= 0) h = h.substring(0, c);
    if (h.equals("localhost") || h.startsWith("127.") || h.startsWith("10.") || h.startsWith("192.168.") || h.endsWith(".local")) return true;
    if (h.startsWith("172.")) { try { int n = Integer.parseInt(h.split("\\.")[1]); return n >= 16 && n <= 31; } catch (Exception e) { return false; } }
    return false;
  }
}
