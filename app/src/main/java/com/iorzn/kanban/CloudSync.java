package com.iorzn.kanban;

import android.content.Context;
import android.content.SharedPreferences;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Map;

/**
 * Optional cloud backup (default off, no account). The sync code lives only on this phone (encrypted like API keys);
 * the server gets sha256(code) and an AES-GCM blob it cannot read.
 */
public final class CloudSync {
  public static final String API = "https://blog.iorzn.com/kanban/api/backup/";
  private static final long AUTO_EVERY = 6L * 3600 * 1000;
  private CloudSync() {}

  private static SharedPreferences sp(Context c) { return c.getSharedPreferences("sync", Context.MODE_PRIVATE); }
  public static boolean enabled(Context c) { return sp(c).getBoolean("on", false); }
  public static String code(Context c) { String s = sp(c).getString("code", ""); return s.isEmpty() ? "" : Store.dec(s); }
  private static void setCode(Context c, String code) { sp(c).edit().putString("code", code.isEmpty() ? "" : Store.enc(code)).apply(); }

  /** Turn on: makes a new code (unless one exists) and uploads right away. Worker thread. */
  public static String enable(Context c) throws Exception {
    if (code(c).isEmpty()) setCode(c, SyncCrypto.newCode(new SecureRandom()));
    sp(c).edit().putBoolean("on", true).apply();
    return backup(c, true);
  }
  public static void disable(Context c) { sp(c).edit().putBoolean("on", false).apply(); }

  public static String backup(Context c, boolean force) throws Exception {
    byte[] raw = SyncCrypto.parse(code(c)); if (raw == null) throw new Exception("没有同步码");
    Map<String, ?> prefs = new Store(c).sp().getAll();
    String fp = SyncCrypto.hex(SyncCrypto.sha256(SyncPayload.build(prefs, 0).getBytes(StandardCharsets.UTF_8)));
    if (!force && fp.equals(sp(c).getString("fp", ""))) return "没有变化，不用备份";
    byte[] plain = SyncPayload.build(prefs, System.currentTimeMillis()).getBytes(StandardCharsets.UTF_8);
    byte[] blob = SyncCrypto.encrypt(raw, plain, new SecureRandom());
    if (blob.length > 1024 * 1024) throw new Exception("备份超过 1 MB");
    Net.Resp r = Net.req("PUT", API + SyncCrypto.id(raw), blob, 64 * 1024);
    if (r.code == 429) throw new Exception("太频繁了，过几分钟再试");
    if (r.code != 200) throw new Exception("服务器返回 " + r.code);
    sp(c).edit().putString("fp", fp).putLong("last", System.currentTimeMillis()).apply();
    return "已加密备份（" + blob.length + " 字节）";
  }

  /** Background backup if something changed: from the pet at most every 6 h, after leaving settings at most every 2 min. */
  public static void autoBackup(Context c) { autoBackup(c, AUTO_EVERY); }
  public static void autoBackup(Context c, long minGap) {
    if (!enabled(c)) return;
    long last = sp(c).getLong("last", 0), now = System.currentTimeMillis();
    if (now - last < minGap && now >= last) return;
    new Thread(() -> { try { backup(c, false); } catch (Exception ignored) {} }, "sync").start();
  }

  /** Restore from a code typed on a new phone; keeps that code and turns sync on. Worker thread. */
  public static String restore(Context c, String typed) throws Exception {
    byte[] raw = SyncCrypto.parse(typed); if (raw == null) throw new Exception("同步码格式不对（32 个字母数字，可以带横线）");
    Net.Resp r = Net.req("GET", API + SyncCrypto.id(raw), null, 1024 * 1024 + 64);
    if (r.code == 404) throw new Exception("服务器上没有这个同步码的备份");
    if (r.code == 429) throw new Exception("太频繁了，过几分钟再试");
    if (r.code != 200) throw new Exception("服务器返回 " + r.code);
    Map<String, Object> m = SyncPayload.parse(new String(SyncCrypto.decrypt(raw, r.body), StandardCharsets.UTF_8));
    SharedPreferences.Editor e = new Store(c).sp().edit();
    for (Map.Entry<String, Object> x : m.entrySet()) {
      Object v = x.getValue();
      if (v instanceof String) e.putString(x.getKey(), (String) v); else if (v instanceof Boolean) e.putBoolean(x.getKey(), (Boolean) v);
      else if (v instanceof Integer) e.putInt(x.getKey(), (Integer) v); else if (v instanceof Long) e.putLong(x.getKey(), (Long) v);
      else if (v instanceof Float) e.putFloat(x.getKey(), (Float) v);
    }
    e.apply();
    setCode(c, SyncCrypto.format(raw)); sp(c).edit().putBoolean("on", true).putString("fp", "").apply();
    return "已恢复 " + m.size() + " 项设置和聊天记忆";
  }

  /** Deletes the server copy and turns sync off. The code stays on this phone in case you turn it on again. */
  public static String deleteRemote(Context c) throws Exception {
    byte[] raw = SyncCrypto.parse(code(c)); if (raw == null) throw new Exception("没有同步码");
    Net.Resp r = Net.req("DELETE", API + SyncCrypto.id(raw), null, 64 * 1024);
    if (r.code != 200) throw new Exception("服务器返回 " + r.code);
    sp(c).edit().putBoolean("on", false).putString("fp", "").apply();
    return "已删除服务器上的备份，并关闭云同步";
  }

  public static String status(Context c) {
    if (!enabled(c)) return "☁️ 云同步：关闭（默认）";
    long last = sp(c).getLong("last", 0);
    return "☁️ 云同步：已开启" + (last > 0 ? "，上次备份 " + android.text.format.DateFormat.format("MM-dd HH:mm", last) : "");
  }
}
