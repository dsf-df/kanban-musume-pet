package com.iorzn.kanban;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Tool definitions for the phone MCP server (pure Java so the desktop test can use the real list). */
public final class PhoneToolsSchema {
  public static final String INSTRUCTIONS =
      "这是用户安卓手机上的「看板娘」桌宠提供的手机操作工具（通过无障碍服务执行）。用法：先调用 get_screen 获取当前界面元素列表，"
    + "元素编号 id 只对最近一次 get_screen 有效；操作后界面会变，需要时再次 get_screen。优先用 id 操作，找不到再用坐标（真实屏幕像素）。"
    + "打开应用用 open_app。付款、转账、发送消息/发帖、删除、安装卸载、输入密码等敏感操作会在手机上弹出确认，用户拒绝时工具会返回拒绝结果，不要反复重试。"
    + "绝不要尝试输入 API Key 或密码。可以用 say 在桌宠气泡里给用户留言。";

  private static JSONObject prop(String type, String desc) throws JSONException { return new JSONObject().put("type", type).put("description", desc); }
  private static JSONObject tool(String name, String title, String desc, JSONObject props, String... required) throws JSONException {
    JSONObject schema = new JSONObject().put("type", "object").put("properties", props == null ? new JSONObject() : props);
    if (required.length > 0) { JSONArray r = new JSONArray(); for (String s : required) r.put(s); schema.put("required", r); }
    return new JSONObject().put("name", name).put("title", title).put("description", desc).put("inputSchema", schema);
  }
  public static JSONArray tools() throws JSONException {
    JSONArray t = new JSONArray();
    t.put(tool("get_screen", "读取屏幕", "读取手机当前界面：返回可见元素列表（[id] 类型 \"文字\" @中心坐标 属性：click/long/edit/scroll/checked/password），以及屏幕尺寸和前台应用包名。include_screenshot=true 时附带一张缩小的 JPEG 截图（Android 11+）。",
        new JSONObject().put("include_screenshot", prop("boolean", "是否附带截图，默认 false"))));
    t.put(tool("tap", "点击", "点击一个元素（用 get_screen 里的 id），或点击屏幕坐标 x,y（真实像素）。",
        new JSONObject().put("id", prop("integer", "元素编号")).put("x", prop("integer", "横坐标")).put("y", prop("integer", "纵坐标"))));
    t.put(tool("long_press", "长按", "长按一个元素（id）或坐标（x,y）。",
        new JSONObject().put("id", prop("integer", "元素编号")).put("x", prop("integer", "横坐标")).put("y", prop("integer", "纵坐标"))));
    t.put(tool("type_text", "输入文字", "在输入框里输入文字（替换原有内容）。id 省略时输入到当前获得焦点的输入框。submit=true 时输完按回车/搜索（Android 11+）。",
        new JSONObject().put("id", prop("integer", "输入框编号，可省略")).put("text", prop("string", "要输入的文字")).put("submit", prop("boolean", "输完是否回车提交，默认 false")), "text"));
    JSONObject dir = prop("string", "方向：down=看下面的内容，up，left，right"); dir.put("enum", new JSONArray().put("down").put("up").put("left").put("right"));
    t.put(tool("scroll", "滚动", "滚动列表或页面。id 可指定要滚动的元素，省略时滚动最大的可滚动区域。",
        new JSONObject().put("direction", dir).put("id", prop("integer", "可滚动元素编号，可省略")), "direction"));
    t.put(tool("swipe", "滑动", "从 (x1,y1) 滑动到 (x2,y2)，真实屏幕像素。",
        new JSONObject().put("x1", prop("integer", "")).put("y1", prop("integer", "")).put("x2", prop("integer", "")).put("y2", prop("integer", "")).put("duration_ms", prop("integer", "持续时间，默认 300")), "x1", "y1", "x2", "y2"));
    JSONObject act = prop("string", "back=返回，home=回桌面，recents=最近任务，notifications=下拉通知栏，quick_settings=快捷设置");
    act.put("enum", new JSONArray().put("back").put("home").put("recents").put("notifications").put("quick_settings"));
    t.put(tool("global_action", "系统按键", "执行系统全局操作。", new JSONObject().put("action", act), "action"));
    t.put(tool("open_app", "打开应用", "按应用名（如「设置」「Chrome」「微信」）或包名打开应用。", new JSONObject().put("name", prop("string", "应用名或包名")), "name"));
    t.put(tool("list_apps", "列出应用", "列出手机上可启动的应用（名称 — 包名），query 可按名称/包名过滤。", new JSONObject().put("query", prop("string", "过滤关键字，可省略"))));
    t.put(tool("wait", "等待", "等待界面加载，ms 毫秒（100~10000）。", new JSONObject().put("ms", prop("integer", "毫秒")), "ms"));
    t.put(tool("say", "桌宠说话", "让看板娘在桌宠气泡里显示一句话给用户看。expression 可选：happy / sad / ask / think。",
        new JSONObject().put("text", prop("string", "要显示的话")).put("expression", prop("string", "表情：happy/sad/ask/think，可省略")), "text"));
    return t;
  }
}
