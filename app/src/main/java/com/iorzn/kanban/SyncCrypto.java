package com.iorzn.kanban;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Locale;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Sync code + client-side encryption. Pure Java (works on the desktop JVM for tests).
 * Code: 20 random bytes (160 bit), base32 (RFC 4648, no padding), shown in groups of 4: "ABCD-EFGH-...".
 * Server id = hex(sha256(raw code bytes)). Key = HKDF-SHA256(raw, salt "kanban-sync", info "kanban-sync-v1 aes-256-gcm").
 * Blob = "KB1" | 12-byte nonce | AES-256-GCM(ciphertext + 16-byte tag), AAD = the id, so a blob can't be moved to another id.
 */
public final class SyncCrypto {
  public static final int CODE_BYTES = 20;
  private static final String B32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
  private static final byte[] MAGIC = {'K', 'B', '1'};
  private SyncCrypto() {}

  public static String newCode(SecureRandom r) { byte[] b = new byte[CODE_BYTES]; r.nextBytes(b); return format(b); }

  public static String format(byte[] raw) {
    StringBuilder s = new StringBuilder(); int buf = 0, bits = 0;
    for (byte x : raw) { buf = (buf << 8) | (x & 0xff); bits += 8; while (bits >= 5) { s.append(B32.charAt((buf >> (bits - 5)) & 31)); bits -= 5; } }
    if (bits > 0) s.append(B32.charAt((buf << (5 - bits)) & 31));
    StringBuilder g = new StringBuilder();
    for (int i = 0; i < s.length(); i++) { if (i > 0 && i % 4 == 0) g.append('-'); g.append(s.charAt(i)); }
    return g.toString();
  }

  /** Parses what the user typed: case, spaces and dashes don't matter; 0→O, 1→I, 8→B are forgiven. Returns null if invalid. */
  public static byte[] parse(String code) {
    if (code == null) return null;
    String c = code.toUpperCase(Locale.ROOT).replaceAll("[\\s\\-_]", "").replace('0', 'O').replace('1', 'I').replace('8', 'B');
    if (c.length() != (CODE_BYTES * 8 + 4) / 5) return null;
    byte[] out = new byte[CODE_BYTES]; int buf = 0, bits = 0, n = 0;
    for (int i = 0; i < c.length(); i++) {
      int v = B32.indexOf(c.charAt(i)); if (v < 0) return null;
      buf = (buf << 5) | v; bits += 5;
      if (bits >= 8) { if (n >= CODE_BYTES) return null; out[n++] = (byte) (buf >> (bits - 8)); bits -= 8; }
    }
    return n == CODE_BYTES ? out : null;
  }

  public static String id(byte[] raw) { return hex(sha256(raw)); }

  public static byte[] key(byte[] raw) {
    try {
      Mac m = Mac.getInstance("HmacSHA256");
      m.init(new SecretKeySpec("kanban-sync".getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
      byte[] prk = m.doFinal(raw);
      m.init(new SecretKeySpec(prk, "HmacSHA256"));
      m.update("kanban-sync-v1 aes-256-gcm".getBytes(StandardCharsets.UTF_8)); m.update((byte) 1);
      return m.doFinal(); // 32 bytes = one HKDF-Expand block
    } catch (Exception e) { throw new RuntimeException(e); }
  }

  public static byte[] encrypt(byte[] raw, byte[] plain, SecureRandom r) throws Exception {
    byte[] nonce = new byte[12]; r.nextBytes(nonce);
    Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
    c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key(raw), "AES"), new GCMParameterSpec(128, nonce));
    c.updateAAD(id(raw).getBytes(StandardCharsets.US_ASCII));
    byte[] ct = c.doFinal(plain);
    byte[] out = new byte[3 + 12 + ct.length];
    System.arraycopy(MAGIC, 0, out, 0, 3); System.arraycopy(nonce, 0, out, 3, 12); System.arraycopy(ct, 0, out, 15, ct.length);
    return out;
  }

  /** Throws if the blob is not ours or was changed (GCM tag check). */
  public static byte[] decrypt(byte[] raw, byte[] blob) throws Exception {
    if (blob == null || blob.length < 3 + 12 + 16 || !Arrays.equals(Arrays.copyOf(blob, 3), MAGIC)) throw new Exception("不是看板娘的加密备份");
    Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
    c.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key(raw), "AES"), new GCMParameterSpec(128, blob, 3, 12));
    c.updateAAD(id(raw).getBytes(StandardCharsets.US_ASCII));
    return c.doFinal(blob, 15, blob.length - 15);
  }

  public static byte[] sha256(byte[] b) { try { return MessageDigest.getInstance("SHA-256").digest(b); } catch (Exception e) { throw new RuntimeException(e); } }
  public static String hex(byte[] b) { StringBuilder s = new StringBuilder(); for (byte x : b) s.append(String.format(Locale.ROOT, "%02x", x & 0xff)); return s.toString(); }
}
