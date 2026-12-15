package com.iorzn.kanban;

import java.util.*;

public class V164Test {
  static int fails = 0, n = 0;
  static void ok(boolean c, String m) { n++; if (!c) { fails++; System.out.println("FAIL: " + m); } }
  public static void main(String[] a) {
    List<ApiPresets.P> chat = ApiPresets.forChat(), ag = ApiPresets.forAgent();
    ok(chat.size() == 6, "chat presets 6, got " + chat.size());
    ok(ag.size() == 6, "agent presets 6, got " + ag.size());
    for (ApiPresets.P p : chat) { ok(!p.base.isEmpty() && !p.model.isEmpty(), "preset filled " + p.id); ok(p.base.startsWith("https://") || p.id.equals("ollama"), "https except ollama " + p.id); }
    for (ApiPresets.P p : ag) ok(p.provider.equals("openai"), "agent presets are OpenAI-compatible " + p.id);
    ok(ApiPresets.match(chat, "openai", "https://api.siliconflow.cn/v1/") == 3, "match siliconflow with trailing slash");
    ok(ApiPresets.match(chat, "gemini", "https://generativelanguage.googleapis.com/v1beta") == 0, "match gemini");
    ok(ApiPresets.match(chat, "openai", "http://192.168.0.8:11434/v1") == 5, "match ollama other ip");
    ok(ApiPresets.match(chat, "openai", "") == -1, "empty base = custom");
    ok(ApiPresets.match(chat, "openai", "https://example.com/v1") == -1, "unknown = custom");
    ok(ApiPresets.localNoKey("http://192.168.1.5:11434/v1"), "lan http no key");
    ok(ApiPresets.localNoKey("http://10.0.0.2:11434/v1") && ApiPresets.localNoKey("http://172.20.1.1:11434/v1") && ApiPresets.localNoKey("http://localhost:11434/v1"), "private ranges");
    ok(!ApiPresets.localNoKey("http://8.8.8.8/v1"), "public http not assumed keyless");
    ok(!ApiPresets.localNoKey("https://api.openai.com/v1"), "https not local");
    ok("FunAudioLLM/SenseVoiceSmall".equals(Ai.sttModel("https://api.siliconflow.cn/v1")), "siliconflow stt model");
    ok("whisper-large-v3-turbo".equals(Ai.sttModel("https://api.groq.com/openai/v1")), "groq stt model");
    ok("whisper-1".equals(Ai.sttModel("https://api.openai.com/v1")), "openai stt model");
    ok(Ai.sttModel("https://openrouter.ai/api/v1") == null, "openrouter not used for stt");
    ok(Ai.sttModel("http://192.168.1.5:11434/v1") == null, "ollama not used for stt");
    ok(ShakeCore.NEED == 2, "shake needs 2 reversals");
    ShakeCore s = new ShakeCore(12); boolean got = false; long t = 0;
    for (int i = 0; i < 4; i++) { t += 150; got |= s.feed((i % 2 == 0) ? 0 : 16, 0, t); }
    ok(got, "small quick wiggle (16px) is a shake");
    s = new ShakeCore(12); got = false; t = 0; for (int i = 0; i < 100; i++) { t += 16; got |= s.feed(i * 6, i * 2, t); }
    ok(!got, "one-way drag still not a shake");
    System.out.println("V164Test: " + (n - fails) + "/" + n + " passed");
    if (fails > 0) System.exit(1);
  }
}
