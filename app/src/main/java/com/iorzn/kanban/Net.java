package com.iorzn.kanban;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** Small HTTPS helper for the update check, library and sync. */
final class Net {
  static final class Resp { final int code; final byte[] body; Resp(int c, byte[] b) { code = c; body = b; } }
  private Net() {}

  static Resp req(String method, String url, byte[] body, int max) throws Exception {
    HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
    h.setConnectTimeout(15000); h.setReadTimeout(30000); h.setRequestMethod(method); h.setUseCaches(false);
    h.setRequestProperty("User-Agent", "kanban-musume-android");
    if (body != null) { h.setDoOutput(true); h.setRequestProperty("Content-Type", "application/octet-stream"); h.setFixedLengthStreamingMode(body.length);
      try (OutputStream o = h.getOutputStream()) { o.write(body); } }
    int code = h.getResponseCode();
    InputStream in = code < 400 ? h.getInputStream() : h.getErrorStream();
    byte[] data = new byte[0];
    if (in != null) try (InputStream i = in) {
      ByteArrayOutputStream b = new ByteArrayOutputStream(); byte[] buf = new byte[8192]; int n;
      while ((n = i.read(buf)) > 0) { b.write(buf, 0, n); if (b.size() > max) throw new Exception("响应太大"); }
      data = b.toByteArray();
    }
    h.disconnect();
    return new Resp(code, data);
  }
  static byte[] get(String url, int max) throws Exception {
    Resp r = req("GET", url, null, max); if (r.code != 200) throw new Exception("HTTP " + r.code); return r.body;
  }
}
