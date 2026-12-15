package com.iorzn.kanban;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Shared content library: manifest parsing, safety checks and "what to download". Pure Java. */
public final class LibraryCore {
  public static final String BASE = "https://blog.iorzn.com/kanban/library/";
  public static final int MAX_MANIFEST = 256 * 1024, MAX_ITEM = 2 * 1024 * 1024, MAX_ITEMS = 500, SMALL = 64 * 1024;

  public static final class Item {
    public final String id, type, path, sha256, character; public final int version, size;
    Item(String id, String type, String path, String sha, String ch, int v, int size) { this.id = id; this.type = type; this.path = path; this.sha256 = sha; character = ch; version = v; this.size = size; }
    public String url() { return BASE + path + "?v=" + sha256.substring(0, 12); }
  }
  private LibraryCore() {}

  /** Only plain relative paths under the library: c/name.webp or lines/name.json. */
  public static boolean safePath(String p) {
    return p != null && p.length() < 120 && p.matches("^(c/[a-z0-9_]+\\.webp|lines/[a-z0-9_\\-]+\\.json)$");
  }

  public static List<Item> parse(String json) throws Exception {
    JSONObject m = new JSONObject(json);
    if (m.optInt("schema") != 1) throw new Exception("manifest schema");
    JSONArray a = m.getJSONArray("items"); List<Item> out = new ArrayList<>();
    for (int i = 0; i < a.length() && out.size() < MAX_ITEMS; i++) {
      JSONObject o = a.getJSONObject(i);
      String type = o.optString("type"), path = o.optString("path"), sha = o.optString("sha256").toLowerCase(Locale.ROOT);
      if (!("image".equals(type) || "lines".equals(type))) continue;          // unknown types: ignore (forward compatible)
      if (!safePath(path) || !sha.matches("^[0-9a-f]{64}$")) continue;
      if ("image".equals(type) != path.startsWith("c/")) continue;
      int size = o.optInt("size", 0); if (size <= 0 || size > MAX_ITEM) continue;
      out.add(new Item(o.optString("id", path), type, path, sha, o.optString("character", ""), o.optInt("version", 1), size));
    }
    return out;
  }

  /**
   * Items to fetch. have: path -> sha256 already cached; bundled: path -> sha256 of the asset in the APK (null if none).
   * On a metered network only small items are fetched unless the user pressed refresh.
   */
  public static List<Item> plan(List<Item> items, Map<String, String> have, Map<String, String> bundled, boolean metered, boolean manual) {
    List<Item> out = new ArrayList<>();
    for (Item it : items) {
      if (it.sha256.equals(have.get(it.path))) continue;
      if (it.sha256.equals(bundled.get(it.path))) continue;
      if (metered && !manual && it.size > SMALL) continue;
      out.add(it);
    }
    return out;
  }

  public static boolean verify(Item it, byte[] data) {
    return data != null && data.length == it.size && SyncCrypto.hex(SyncCrypto.sha256(data)).equals(it.sha256);
  }

  /** Lines file: {"character":"feiyu","lines":[{"face":1,"mood":"微笑","text":"…"}],"q":["…"]}. Returns null if invalid. */
  public static JSONObject parseLines(byte[] data) {
    try {
      JSONObject o = new JSONObject(new String(data, "UTF-8"));
      if (o.optString("character").isEmpty() || (o.optJSONArray("lines") == null && o.optJSONArray("q") == null)) return null;
      return o;
    } catch (Exception e) { return null; }
  }
}
