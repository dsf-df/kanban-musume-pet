package com.iorzn.kanban;

import org.json.JSONObject;

/** version.json: {"versionCode":8,"versionName":"1.5.1","apk":"https://…?v=9","changelog":"…"}. Pure Java. */
public final class UpdateCore {
  public static final String URL = "https://blog.iorzn.com/kanban/version.json";
  public static final long DAY = 24L * 3600 * 1000;
  public final int versionCode; public final String versionName, apk, changelog;
  private UpdateCore(int c, String n, String a, String l) { versionCode = c; versionName = n; apk = a; changelog = l; }

  public static UpdateCore parse(String json) throws Exception {
    JSONObject o = new JSONObject(json);
    int c = o.getInt("versionCode"); String apk = o.getString("apk");
    // only ever send people to our own HTTPS download
    if (!apk.startsWith("https://blog.iorzn.com/") && !apk.startsWith("https://github.com/dsf-df/")) throw new Exception("bad apk url");
    String log = o.optString("changelog", ""); if (log.length() > 2000) log = log.substring(0, 2000);
    return new UpdateCore(c, o.optString("versionName", String.valueOf(c)), apk, log);
  }
  public boolean newerThan(int installed, int skipped) { return versionCode > installed && versionCode != skipped; }
  public static boolean due(long last, long now) { return now - last >= DAY || now < last; }
}
