package com.iorzn.kanban;
import org.json.*;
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
    McpCore core = new McpCore(tools, "kanban-phone", "看板娘手机控制", "1.2.0", PhoneToolsSchema.INSTRUCTIONS);
    McpHttp h = new McpHttp(false, Integer.parseInt(a[0]), "testtoken123", core);
    h.start(); System.out.println("listening " + h.port());
    Thread.sleep(Long.parseLong(a[1]));
    h.stop();
  }
}
