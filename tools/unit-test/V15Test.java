package com.iorzn.kanban;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.*;

/** Desktop tests for v1.5 logic: sync code/crypto/payload, library manifest, update check, plus a live server roundtrip. */
public class V15Test {
  static int pass = 0, fail = 0;
  static void check(String name, boolean ok) { if (ok) pass++; else fail++; System.out.println((ok ? "PASS " : "FAIL ") + name); }

  public static void main(String[] a) throws Exception {
    SecureRandom r = new SecureRandom();
    String code = SyncCrypto.newCode(r);
    byte[] raw = SyncCrypto.parse(code);
    check("code is 160-bit, 8 groups of 4 base32", raw != null && raw.length == 20 && code.matches("^([A-Z2-7]{4}-){7}[A-Z2-7]{4}$"));
    check("code parse is forgiving (lowercase, spaces, no dashes)", Arrays.equals(raw, SyncCrypto.parse(code.toLowerCase().replace("-", " "))));
    check("format(parse(code)) == code", SyncCrypto.format(raw).equals(code));
    check("bad code rejected", SyncCrypto.parse("ABCD-EFGH") == null && SyncCrypto.parse(code + "A") == null && SyncCrypto.parse(code.replace(code.charAt(0), '!')) == null);
    check("two codes differ", !SyncCrypto.newCode(r).equals(code));
    String id = SyncCrypto.id(raw);
    check("id = sha256(raw) hex", id.matches("^[0-9a-f]{64}$") && id.equals(SyncCrypto.hex(SyncCrypto.sha256(raw))));
    check("key != id material", !SyncCrypto.hex(SyncCrypto.key(raw)).equals(id) && SyncCrypto.key(raw).length == 32);

    Map<String, Object> prefs = new HashMap<>();
    prefs.put("char", "feiyu"); prefs.put("tts", false); prefs.put("size", 170); prefs.put("mode_gpt", "api"); prefs.put("model_gpt", "gpt-4o-mini");
    prefs.put("hist_feiyu", "[{\"r\":\"user\",\"t\":\"你好\"}]"); prefs.put("upd_auto", true);
    prefs.put("key_gpt", "ENCRYPTED_API_KEY"); prefs.put("agkey_muse", "SECRET"); prefs.put("mcp_token", "kb_xxx"); prefs.put("remote_ok", true);
    prefs.put("mcp_on", true); prefs.put("mcp_tunnel", true); prefs.put("remote_policy", 141); prefs.put("upd_skip", 9); prefs.put("px", 10); prefs.put("random_new_key", "x");
    String json = SyncPayload.build(prefs, 123);
    check("payload keeps settings + chat memory", json.contains("feiyu") && json.contains("mode_gpt") && json.contains("hist_feiyu") && json.contains("upd_auto"));
    check("payload drops API keys, MCP/remote secrets, unknown keys", !json.contains("key_gpt") && !json.contains("SECRET") && !json.contains("kb_xxx") && !json.contains("remote_ok") && !json.contains("mcp_") && !json.contains("random_new_key") && !json.contains("\"px\""));
    byte[] blob = SyncCrypto.encrypt(raw, json.getBytes(StandardCharsets.UTF_8), r);
    check("blob is KB1|nonce|ct and hides plaintext", blob[0] == 'K' && blob[1] == 'B' && blob[2] == '1' && !new String(blob, StandardCharsets.ISO_8859_1).contains("feiyu"));
    Map<String, Object> back = SyncPayload.parse(new String(SyncCrypto.decrypt(raw, blob), StandardCharsets.UTF_8));
    check("decrypt+parse restores typed values", "feiyu".equals(back.get("char")) && Boolean.FALSE.equals(back.get("tts")) && Integer.valueOf(170).equals(back.get("size")) && back.containsKey("hist_feiyu"));
    boolean wrongKey = false; try { SyncCrypto.decrypt(SyncCrypto.parse(SyncCrypto.newCode(r)), blob); } catch (Exception e) { wrongKey = true; }
    check("wrong code cannot decrypt", wrongKey);
    byte[] tampered = blob.clone(); tampered[tampered.length - 1] ^= 1; boolean tam = false; try { SyncCrypto.decrypt(raw, tampered); } catch (Exception e) { tam = true; }
    check("tampered blob rejected (GCM tag)", tam);
    String evil = "{\"app\":\"kanban\",\"format\":1,\"prefs\":{\"remote_ok\":{\"t\":\"b\",\"v\":true},\"mcp_on\":{\"t\":\"b\",\"v\":true},\"key_gpt\":{\"t\":\"s\",\"v\":\"x\"},\"tts\":{\"t\":\"b\",\"v\":true}}}";
    Map<String, Object> ev = SyncPayload.parse(evil);
    check("restore ignores remote/mcp/key entries even if a blob has them", ev.size() == 1 && ev.containsKey("tts"));

    // library
    String sha = SyncCrypto.hex(SyncCrypto.sha256("hello".getBytes(StandardCharsets.UTF_8)));
    String man = "{\"schema\":1,\"items\":[" +
      "{\"id\":\"a\",\"type\":\"image\",\"path\":\"c/gpt_f0.webp\",\"sha256\":\"" + sha + "\",\"size\":5}," +
      "{\"id\":\"b\",\"type\":\"lines\",\"path\":\"lines/x-feiyu.json\",\"sha256\":\"" + sha + "\",\"size\":5}," +
      "{\"id\":\"evil1\",\"type\":\"image\",\"path\":\"../../shared_prefs/kanban.xml\",\"sha256\":\"" + sha + "\",\"size\":5}," +
      "{\"id\":\"evil2\",\"type\":\"lines\",\"path\":\"c/gpt_f0.webp\",\"sha256\":\"" + sha + "\",\"size\":5}," +
      "{\"id\":\"big\",\"type\":\"image\",\"path\":\"c/big.webp\",\"sha256\":\"" + sha + "\",\"size\":99999999}," +
      "{\"id\":\"future\",\"type\":\"character\",\"path\":\"c/new.webp\",\"sha256\":\"" + sha + "\",\"size\":5}]}";
    List<LibraryCore.Item> items = LibraryCore.parse(man);
    check("manifest: unsafe paths, wrong types, oversized and unknown items dropped", items.size() == 2);
    Map<String, String> have = new HashMap<>(), bundled = new HashMap<>();
    check("plan downloads new items", LibraryCore.plan(items, have, bundled, false, false).size() == 2);
    bundled.put("c/gpt_f0.webp", sha);
    check("plan skips image identical to bundled asset", LibraryCore.plan(items, have, bundled, false, false).size() == 1);
    have.put("lines/x-feiyu.json", sha);
    check("plan skips already cached", LibraryCore.plan(items, have, bundled, false, false).isEmpty());
    check("sha256 verify ok / mismatch", LibraryCore.verify(items.get(0), "hello".getBytes(StandardCharsets.UTF_8)) && !LibraryCore.verify(items.get(0), "hellO".getBytes(StandardCharsets.UTF_8)));

    // update
    UpdateCore u = UpdateCore.parse("{\"versionCode\":8,\"versionName\":\"1.5.1\",\"apk\":\"https://blog.iorzn.com/downloads/kanbanmusume-pet.apk?v=9\",\"changelog\":\"x\"}");
    check("update newer / same / skipped", u.newerThan(7, -1) && !u.newerThan(8, -1) && !u.newerThan(7, 8));
    boolean badUrl = false; try { UpdateCore.parse("{\"versionCode\":9,\"apk\":\"http://evil.example/x.apk\"}"); } catch (Exception e) { badUrl = true; }
    check("update rejects foreign/plain-http APK url", badUrl);
    check("update due once a day", UpdateCore.due(0, UpdateCore.DAY) && !UpdateCore.due(1000, 1000 + UpdateCore.DAY - 1));

    if (a.length > 0 && a[0].equals("live")) live(r);
    System.out.println(pass + " passed, " + fail + " failed");
    if (fail > 0) System.exit(1);
  }

  /** Real server: encrypt here, PUT, GET, decrypt, DELETE. */
  static void live(SecureRandom r) throws Exception {
    byte[] raw = SyncCrypto.parse(SyncCrypto.newCode(r)); String url = CloudSync_API + SyncCrypto.id(raw);
    Map<String, Object> prefs = new HashMap<>(); prefs.put("char", "grok"); prefs.put("hist_grok", "[{\"r\":\"user\",\"t\":\"live test\"}]");
    byte[] blob = SyncCrypto.encrypt(raw, SyncPayload.build(prefs, System.currentTimeMillis()).getBytes(StandardCharsets.UTF_8), r);
    Net.Resp p = Net.req("PUT", url, blob, 65536);
    check("live PUT 200", p.code == 200);
    Net.Resp g = Net.req("GET", url, null, 2 << 20);
    Map<String, Object> back = SyncPayload.parse(new String(SyncCrypto.decrypt(raw, g.body), StandardCharsets.UTF_8));
    check("live GET + decrypt roundtrip", g.code == 200 && "grok".equals(back.get("char")));
    check("live DELETE", Net.req("DELETE", url, null, 65536).code == 200 && Net.req("GET", url, null, 65536).code == 404);
    String m = new String(Net.get(LibraryCore.BASE + "manifest.json?v=" + System.currentTimeMillis(), LibraryCore.MAX_MANIFEST), StandardCharsets.UTF_8);
    List<LibraryCore.Item> items = LibraryCore.parse(m); int ok = 0, lines = 0;
    for (LibraryCore.Item it : items) { if (!it.type.equals("lines")) continue; lines++; byte[] d = Net.get(it.url(), LibraryCore.MAX_ITEM + 1); if (LibraryCore.verify(it, d) && LibraryCore.parseLines(d) != null) ok++; }
    LibraryCore.Item img = null; for (LibraryCore.Item it : items) if (it.type.equals("image")) { img = it; break; }
    check("live manifest parses (" + items.size() + " items) and every lines file verifies (" + ok + "/" + lines + ")", items.size() > 0 && lines > 0 && ok == lines);
    check("live image verifies", img != null && LibraryCore.verify(img, Net.get(img.url(), LibraryCore.MAX_ITEM + 1)));
    UpdateCore u = UpdateCore.parse(new String(Net.get(UpdateCore.URL + "?v=" + System.currentTimeMillis(), 16384), StandardCharsets.UTF_8));
    check("live version.json: versionCode " + u.versionCode + " " + u.apk, u.versionCode == 7 && u.apk.endsWith("?v=8"));
  }
  static final String CloudSync_API = "https://blog.iorzn.com/kanban/api/backup/";
}
