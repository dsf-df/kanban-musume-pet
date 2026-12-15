package com.iorzn.kanban;

import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** Minimal HTTP clients for OpenAI-compatible, Gemini and Anthropic APIs. Runs on a worker thread. */
public final class Ai {
  public static final class Reply { public String text; public int face = -1, pose = -1; }
  public static final class Msg { public final String role, text; public Msg(String r, String t) { role = r; text = t; } }

  static String trimSlash(String s) { while (s.endsWith("/")) s = s.substring(0, s.length() - 1); return s; }

  public static Reply chat(Store st, Chars.Ch c, List<Msg> history) throws Exception { return chat(st, c, c, history); }
  /** persona = who is talking; cfg = whose API settings / key to use (so a character without a key can borrow another's). */
  public static Reply chat(Store st, Chars.Ch c, Chars.Ch cfg, List<Msg> history) throws Exception {
    String prov = st.provider(cfg), base = trimSlash(st.base(cfg)), model = st.model(cfg), key = st.key(cfg);
    String sys = Chars.persona(c) + Chars.jsonRule(c);
    String raw;
    if (Chars.P_GEMINI.equals(prov)) {
      JSONObject body = new JSONObject();
      body.put("systemInstruction", new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", sys))));
      JSONArray contents = new JSONArray();
      for (Msg m : history) contents.put(new JSONObject().put("role", m.role.equals("user") ? "user" : "model")
          .put("parts", new JSONArray().put(new JSONObject().put("text", m.text))));
      body.put("contents", contents);
      body.put("generationConfig", new JSONObject().put("responseMimeType", "application/json").put("temperature", 0.9));
      JSONObject r = post(base + "/models/" + model + ":generateContent", body, new String[]{"x-goog-api-key", key});
      JSONArray parts = r.getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts");
      StringBuilder sb = new StringBuilder(); for (int i = 0; i < parts.length(); i++) sb.append(parts.getJSONObject(i).optString("text"));
      raw = sb.toString();
    } else if (Chars.P_ANTHROPIC.equals(prov)) {
      JSONObject body = new JSONObject().put("model", model).put("max_tokens", 600).put("system", sys);
      JSONArray msgs = new JSONArray();
      for (Msg m : history) msgs.put(new JSONObject().put("role", m.role.equals("user") ? "user" : "assistant").put("content", m.text));
      body.put("messages", msgs);
      String url = base.endsWith("/v1") ? base + "/messages" : base + "/v1/messages";
      JSONObject r = post(url, body, new String[]{"x-api-key", key, "anthropic-version", "2023-06-01"});
      JSONArray parts = r.getJSONArray("content"); StringBuilder sb = new StringBuilder();
      for (int i = 0; i < parts.length(); i++) sb.append(parts.getJSONObject(i).optString("text"));
      raw = sb.toString();
    } else {
      JSONObject body = new JSONObject().put("model", model).put("temperature", 0.9);
      JSONArray msgs = new JSONArray().put(new JSONObject().put("role", "system").put("content", sys));
      for (Msg m : history) msgs.put(new JSONObject().put("role", m.role.equals("user") ? "user" : "assistant").put("content", m.text));
      body.put("messages", msgs);
      JSONObject r = post(base + "/chat/completions", body, new String[]{"Authorization", "Bearer " + key});
      raw = r.getJSONArray("choices").getJSONObject(0).getJSONObject("message").optString("content");
    }
    return parse(raw, c);
  }

  /** Robustly parse {"text","face","pose"}; fall back to plain text. */
  public static Reply parse(String raw, Chars.Ch c) {
    Reply rp = new Reply();
    String s = raw == null ? "" : raw.trim();
    int a = s.indexOf('{'), b = s.lastIndexOf('}');
    if (a >= 0 && b > a) {
      try {
        JSONObject o = new JSONObject(s.substring(a, b + 1));
        String t = o.optString("text", o.optString("reply", o.optString("content", "")));
        if (!t.isEmpty()) {
          rp.text = t;
          rp.face = o.isNull("face") ? -1 : o.optInt("face", -1);
          rp.pose = o.isNull("pose") ? -1 : o.optInt("pose", -1);
          if (rp.face >= c.faces) rp.face = -1; if (rp.pose >= c.bodies) rp.pose = -1;
          return rp;
        }
      } catch (Exception ignored) {}
    }
    s = s.replaceAll("^```[a-zA-Z]*", "").replaceAll("```$", "").trim();
    rp.text = s.isEmpty() ? "……（她好像没想好说什么）" : s;
    return rp;
  }

  /** v1.6.4: which transcription model an OpenAI-compatible base supports (null = not usable for speech-to-text). */
  public static String sttModel(String base) {
    String b = base == null ? "" : base.toLowerCase(java.util.Locale.US);
    if (b.contains("siliconflow")) return "FunAudioLLM/SenseVoiceSmall";
    if (b.contains("groq.com")) return "whisper-large-v3-turbo";
    if (b.contains("api.openai.com") || b.isEmpty()) return "whisper-1";
    if (b.contains("openrouter") || b.contains("github.ai") || b.contains(":11434") || ApiPresets.localNoKey(b)) return null;
    return "whisper-1"; // other OpenAI-compatible relays: try the standard model
  }
  public static boolean sttCapable(Store st, Chars.Ch c) {
    if (!st.hasKey(c)) return false;
    String p = st.provider(c);
    if (Chars.P_ANTHROPIC.equals(p)) return false;
    if (Chars.P_GEMINI.equals(p)) return true;
    return sttModel(st.base(c)) != null;
  }

  /** Speech-to-text using the user's own key: OpenAI-compatible /audio/transcriptions or Gemini inline audio. */
  public static String transcribe(Store st, Chars.Ch c, File audio) throws Exception {
    String prov = st.provider(c), base = trimSlash(st.base(c)), key = st.key(c);
    if (Chars.P_GEMINI.equals(prov)) {
      byte[] data = readAll(new FileInputStream(audio));
      JSONObject body = new JSONObject().put("contents", new JSONArray().put(new JSONObject().put("role", "user").put("parts", new JSONArray()
          .put(new JSONObject().put("inline_data", new JSONObject().put("mime_type", "audio/mp4").put("data", Base64.encodeToString(data, Base64.NO_WRAP))))
          .put(new JSONObject().put("text", "把这段语音逐字转写成文字（通常是中文），只输出转写结果，不要解释。")))));
      JSONObject r = post(base + "/models/" + st.model(c) + ":generateContent", body, new String[]{"x-goog-api-key", key});
      JSONArray parts = r.getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts");
      StringBuilder sb = new StringBuilder(); for (int i = 0; i < parts.length(); i++) sb.append(parts.getJSONObject(i).optString("text"));
      return sb.toString().trim();
    }
    if (Chars.P_ANTHROPIC.equals(prov)) throw new Exception("Claude 接口不支持语音转文字，请改用打字，或给任一角色配置 OpenAI / Gemini Key");
    String boundary = "----kanban" + System.currentTimeMillis();
    HttpURLConnection h = (HttpURLConnection) new URL(base + "/audio/transcriptions").openConnection();
    h.setConnectTimeout(20000); h.setReadTimeout(60000); h.setDoOutput(true); h.setRequestMethod("POST");
    if (key != null && !key.trim().isEmpty()) h.setRequestProperty("Authorization", "Bearer " + key);
    h.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);
    try (OutputStream os = h.getOutputStream()) {
      String head = "--" + boundary + "\r\nContent-Disposition: form-data; name=\"model\"\r\n\r\n" + sttModel(base) + "\r\n"
          + "--" + boundary + "\r\nContent-Disposition: form-data; name=\"language\"\r\n\r\nzh\r\n"
          + "--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"voice.m4a\"\r\nContent-Type: audio/mp4\r\n\r\n";
      os.write(head.getBytes(StandardCharsets.UTF_8));
      os.write(readAll(new FileInputStream(audio)));
      os.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
    }
    return new JSONObject(readResp(h)).optString("text").trim();
  }

  static JSONObject post(String url, JSONObject body, String[] headers) throws Exception {
    HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
    h.setConnectTimeout(20000); h.setReadTimeout(90000); h.setDoOutput(true); h.setRequestMethod("POST");
    h.setRequestProperty("Content-Type", "application/json; charset=utf-8");
    for (int i = 0; i + 1 < headers.length; i += 2) { if ("Authorization".equals(headers[i]) && "Bearer".equals(headers[i + 1].trim())) continue; h.setRequestProperty(headers[i], headers[i + 1]); } // v1.6.4: no key (local Ollama) -> no Authorization header
    try (OutputStream os = h.getOutputStream()) { os.write(body.toString().getBytes(StandardCharsets.UTF_8)); }
    return new JSONObject(readResp(h));
  }
  static String readResp(HttpURLConnection h) throws Exception {
    int code = h.getResponseCode();
    InputStream in = code >= 400 ? h.getErrorStream() : h.getInputStream();
    String s = in == null ? "" : new String(readAll(in), StandardCharsets.UTF_8);
    if (code >= 400) {
      String msg = s;
      try { JSONObject o = new JSONObject(s); Object e = o.opt("error"); msg = e instanceof JSONObject ? ((JSONObject) e).optString("message", s) : String.valueOf(e); } catch (Exception ignored) {}
      if (msg.length() > 160) msg = msg.substring(0, 160) + "…";
      throw new Exception("HTTP " + code + (code == 401 || code == 403 ? "（Key 无效或无权限）" : code == 429 ? "（额度用完或请求太频繁）" : "") + "：" + msg);
    }
    return s;
  }
  static byte[] readAll(InputStream in) throws Exception {
    ByteArrayOutputStream bo = new ByteArrayOutputStream(); byte[] buf = new byte[8192]; int n;
    while ((n = in.read(buf)) > 0) bo.write(buf, 0, n); in.close(); return bo.toByteArray();
  }
}
