package com.iorzn.kanban;

import org.json.JSONObject;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * What cloud sync carries: settings and chat memory only, by allow-list. API keys, the remote-assistant switch,
 * MCP token/port/tunnel, the sync code itself and device-only state never leave the phone. Pure Java.
 */
public final class SyncPayload {
  private static final String[] EXACT = {"char", "size", "tts", "micOnTap", "freeform", "voiceEntry", "autopose", "voice", "mic",
      "muse_pkg", "ag_prov", "ag_base", "ag_model", "ag_vision", "upd_auto",
      "rot_mode", "rot_pool", "idle_on", "shake_vib"};
  private static final String[] PREFIX = {"mode_", "target_", "base_", "model_", "prov_", "hist_", "cpet_"};
  private static final String[] DENY = {"key_", "agkey_", "mcp_", "remote_", "sync_", "kanban_k", "lib_", "upd_last", "upd_skip", "lock_", "rot_last"};
  private SyncPayload() {}

  public static boolean allowed(String k) {
    for (String d : DENY) if (k.startsWith(d)) return false;
    for (String e : EXACT) if (e.equals(k)) return true;
    for (String p : PREFIX) if (k.startsWith(p)) return true;
    return false;
  }

  public static String build(Map<String, ?> prefs, long now) throws Exception {
    JSONObject s = new JSONObject();
    for (Map.Entry<String, ?> e : prefs.entrySet()) {
      Object v = e.getValue();
      if (!allowed(e.getKey()) || v == null) continue;
      if (v instanceof String || v instanceof Boolean || v instanceof Integer || v instanceof Long || v instanceof Float) {
        JSONObject t = new JSONObject().put("t", v instanceof String ? "s" : v instanceof Boolean ? "b" : v instanceof Integer ? "i" : v instanceof Long ? "l" : "f").put("v", v);
        s.put(e.getKey(), t);
      }
    }
    return new JSONObject().put("app", "kanban").put("format", 1).put("saved", now).put("prefs", s).toString();
  }

  /** Typed values to write back; anything not on the allow-list is dropped even if a blob contains it. */
  public static Map<String, Object> parse(String json) throws Exception {
    JSONObject o = new JSONObject(json);
    if (!"kanban".equals(o.optString("app")) || o.optInt("format") != 1) throw new Exception("备份格式不认识");
    JSONObject s = o.getJSONObject("prefs"); Map<String, Object> out = new HashMap<>();
    for (Iterator<String> it = s.keys(); it.hasNext(); ) {
      String k = it.next(); if (!allowed(k)) continue;
      JSONObject t = s.optJSONObject(k); if (t == null) continue;
      switch (t.optString("t")) {
        case "s": out.put(k, t.optString("v")); break;
        case "b": out.put(k, t.optBoolean("v")); break;
        case "i": out.put(k, t.optInt("v")); break;
        case "l": out.put(k, t.optLong("v")); break;
        case "f": out.put(k, (float) t.optDouble("v")); break;
        default: break;
      }
    }
    return out;
  }
}
