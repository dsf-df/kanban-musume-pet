package com.iorzn.kanban;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Minimal MCP (Model Context Protocol) server core: JSON-RPC 2.0 over the Streamable HTTP transport,
 * plain JSON responses (no SSE). Pure Java + org.json so it can be unit-tested on a desktop JVM.
 */
public final class McpCore {
  public interface Tools {
    JSONArray list() throws JSONException;
    /** Returns an MCP CallToolResult ({content:[...], isError}). */
    JSONObject call(String name, JSONObject args) throws Exception;
  }
  public static final String[] VERSIONS = {"2025-11-25", "2025-06-18", "2025-03-26", "2024-11-05"};
  private final Tools tools; private final String name, title, version, instructions;
  public volatile String clientName = ""; public volatile long lastCallAt = 0; public volatile String lastTool = "";

  public McpCore(Tools tools, String name, String title, String version, String instructions) {
    this.tools = tools; this.name = name; this.title = title; this.version = version; this.instructions = instructions;
  }

  /** Handle one HTTP POST body. Returns the JSON response text, or null when nothing should be returned (HTTP 202). */
  public String handle(String body) {
    Object parsed;
    try {
      String b = body == null ? "" : body.trim();
      if (b.startsWith("[")) parsed = new JSONArray(b); else parsed = new JSONObject(b);
    } catch (Exception e) { return error(null, -32700, "Parse error").toString(); }
    if (parsed instanceof JSONArray) {
      JSONArray in = (JSONArray) parsed, out = new JSONArray();
      if (in.length() == 0) return error(null, -32600, "Invalid Request: empty batch").toString();
      for (int i = 0; i < in.length(); i++) {
        Object o = in.opt(i);
        JSONObject r = o instanceof JSONObject ? one((JSONObject) o) : error(null, -32600, "Invalid Request");
        if (r != null) out.put(r);
      }
      return out.length() == 0 ? null : out.toString();
    }
    JSONObject r = one((JSONObject) parsed);
    return r == null ? null : r.toString();
  }

  private JSONObject one(JSONObject m) {
    Object id = m.opt("id");
    boolean isRequest = m.has("id") && id != JSONObject.NULL;
    String method = m.optString("method", "");
    if (method.isEmpty()) {
      if (m.has("result") || m.has("error")) return null; // a response from the client: ignore
      return error(isRequest ? id : null, -32600, "Invalid Request");
    }
    if (!"2.0".equals(m.optString("jsonrpc"))) return isRequest ? error(id, -32600, "Invalid Request: jsonrpc must be 2.0") : null;
    if (!isRequest) return null; // notifications (notifications/initialized, cancelled, ...) need no reply
    JSONObject params = m.optJSONObject("params"); if (params == null) params = new JSONObject();
    try {
      switch (method) {
        case "initialize": {
          String want = params.optString("protocolVersion", VERSIONS[0]), use = VERSIONS[0];
          for (String v : VERSIONS) if (v.equals(want)) use = v;
          JSONObject ci = params.optJSONObject("clientInfo");
          if (ci != null) clientName = ci.optString("title", ci.optString("name", ""));
          JSONObject res = new JSONObject().put("protocolVersion", use)
              .put("capabilities", new JSONObject().put("tools", new JSONObject().put("listChanged", false)))
              .put("serverInfo", new JSONObject().put("name", name).put("title", title).put("version", version))
              .put("instructions", instructions);
          return ok(id, res);
        }
        case "ping": return ok(id, new JSONObject());
        case "tools/list": return ok(id, new JSONObject().put("tools", tools.list()));
        case "tools/call": {
          String tn = params.optString("name", "");
          if (tn.isEmpty()) return error(id, -32602, "Invalid params: missing tool name");
          boolean known = false; JSONArray l = tools.list();
          for (int i = 0; i < l.length(); i++) if (tn.equals(l.getJSONObject(i).optString("name"))) known = true;
          if (!known) return error(id, -32602, "Unknown tool: " + tn);
          JSONObject args = params.optJSONObject("arguments"); if (args == null) args = new JSONObject();
          lastCallAt = System.currentTimeMillis(); lastTool = tn;
          JSONObject res;
          try { res = tools.call(tn, args); }
          catch (Exception e) { res = textResult("出错了：" + (e.getMessage() == null ? e.toString() : e.getMessage()), true); }
          return ok(id, res);
        }
        case "resources/list": return ok(id, new JSONObject().put("resources", new JSONArray()));
        case "prompts/list": return ok(id, new JSONObject().put("prompts", new JSONArray()));
        default: return error(id, -32601, "Method not found: " + method);
      }
    } catch (JSONException e) { return error(id, -32603, "Internal error: " + e.getMessage()); }
  }

  public static JSONObject textResult(String text, boolean isError) {
    try { return new JSONObject().put("content", new JSONArray().put(new JSONObject().put("type", "text").put("text", text))).put("isError", isError); }
    catch (JSONException e) { throw new RuntimeException(e); }
  }
  private static JSONObject ok(Object id, JSONObject result) throws JSONException { return new JSONObject().put("jsonrpc", "2.0").put("id", id).put("result", result); }
  private static JSONObject error(Object id, int code, String msg) {
    try { return new JSONObject().put("jsonrpc", "2.0").put("id", id == null ? JSONObject.NULL : id).put("error", new JSONObject().put("code", code).put("message", msg)); }
    catch (JSONException e) { throw new RuntimeException(e); }
  }
}
