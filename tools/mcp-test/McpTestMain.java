package com.iorzn.kanban;
import org.json.*;
/** Desktop harness: java McpTestMain <port> <ms> [public]. Token from env KB_TOKEN (default testtoken123). */
public class McpTestMain {
  public static void main(String[] a) throws Exception {
    McpCore.Tools tools = new McpCore.Tools() {
      public JSONArray list() throws JSONException { return PhoneToolsSchema.tools(); }
      public JSONObject call(String n, JSONObject args) throws Exception {
        if (n.equals("say")) return McpCore.textResult("（测试）她说：" + args.optString("text"), false);
        if (n.equals("tap")) throw new Exception("fake failure for id " + args.optInt("id"));
        return McpCore.textResult("fake " + n + " " + args, false);
      }
    };
    McpCore core = new McpCore(tools, "kanban-phone", "看板娘手机控制", "1.4.0", PhoneToolsSchema.INSTRUCTIONS);
    String tok = System.getenv("KB_TOKEN"); if (tok == null || tok.isEmpty()) tok = "testtoken123";
    McpHttp h = new McpHttp(false, Integer.parseInt(a[0]), tok, core);
    h.publicMode = a.length > 2 && a[2].equals("public");
    h.start(); System.out.println("listening " + h.port() + (h.publicMode ? " (public mode)" : ""));
    Thread.sleep(Long.parseLong(a[1]));
    System.out.println("rejected=" + h.rejected + " lockouts=" + h.lockouts);
    h.stop();
  }
}
