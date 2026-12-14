package com.iorzn.kanban;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Tiny HTTP/1.1 server for the MCP Streamable HTTP transport (POST /mcp, JSON only). Pure Java. */
public final class McpHttp {
  private static final int MAX_HEADER = 32 * 1024, MAX_BODY = 4 * 1024 * 1024;
  private final String host; private final int port; private final String token; private final McpCore core; private final boolean lan;
  private ServerSocket ss; private ExecutorService pool; private volatile boolean running;
  public volatile String lastRemote = ""; public volatile long lastRequestAt = 0;
  /** True while the public Cloudflare tunnel is on: requests then arrive from cloudflared on 127.0.0.1 with any Origin. */
  public volatile boolean publicMode = false;
  // Abuse limits, per client (the tunnel's Cf-Connecting-Ip when the socket is loopback, else the socket address).
  private static final int RATE_PER_MIN = 240, FAILS_TO_LOCK = 8; private static final long FAIL_WINDOW = 10 * 60_000L, LOCK_MS = 15 * 60_000L;
  private final Map<String, long[]> limits = new HashMap<>(); // client -> {windowStart, count, failWindowStart, fails, lockedUntil}
  public volatile int rejected = 0, lockouts = 0;

  public McpHttp(boolean lan, int port, String token, McpCore core) { this.lan = lan; this.host = lan ? "0.0.0.0" : "127.0.0.1"; this.port = port; this.token = token; this.core = core; }

  public void start() throws IOException {
    ss = new ServerSocket(); ss.setReuseAddress(true);
    ss.bind(new InetSocketAddress(InetAddress.getByName(host), port), 16);
    pool = Executors.newFixedThreadPool(8); running = true;
    Thread t = new Thread(() -> {
      while (running) {
        try { Socket s = ss.accept(); pool.execute(() -> serve(s)); }
        catch (IOException e) { if (!running) break; }
      }
    }, "mcp-accept");
    t.setDaemon(true); t.start();
  }
  public void stop() { running = false; try { if (ss != null) ss.close(); } catch (IOException ignored) {} if (pool != null) pool.shutdownNow(); }
  public boolean isRunning() { return running; }
  public int port() { return ss == null ? port : ss.getLocalPort(); }

  private void serve(Socket s) {
    try (Socket sock = s) {
      sock.setSoTimeout(30000);
      InputStream in = new BufferedInputStream(sock.getInputStream()); OutputStream out = sock.getOutputStream();
      String head = readHead(in);
      if (head == null) return;
      String[] lines = head.split("\r\n");
      String[] rl = lines[0].split(" ");
      if (rl.length < 2) { send(out, 400, "text/plain", "bad request", null); return; }
      String method = rl[0].toUpperCase(Locale.ROOT), path = rl[1]; int q = path.indexOf('?'); if (q >= 0) path = path.substring(0, q);
      Map<String, String> h = new HashMap<>();
      for (int i = 1; i < lines.length; i++) { int c = lines[i].indexOf(':'); if (c > 0) h.put(lines[i].substring(0, c).trim().toLowerCase(Locale.ROOT), lines[i].substring(c + 1).trim()); }
      String sockIp = sock.getInetAddress().getHostAddress();
      String client = sockIp;
      if (sock.getInetAddress().isLoopbackAddress()) { String cf = h.get("cf-connecting-ip"); if (cf != null && !cf.isEmpty() && cf.length() < 64) client = cf; }
      client = bucket(client);
      int gate = gate(client);
      if (gate == 1) { send(out, 429, "application/json", "{\"error\":\"too many failed attempts, try later\"}", "Retry-After: 900\r\n"); return; }
      if (gate == 2) { send(out, 429, "application/json", "{\"error\":\"rate limited\"}", "Retry-After: 30\r\n"); return; }
      // Token first, on every path, so scanners learn nothing about the server.
      if (!authorized(h.get("authorization"))) {
        fail(client); rejected++;
        send(out, 401, "application/json", "{\"error\":\"unauthorized\"}", "WWW-Authenticate: Bearer realm=\"kanban-mcp\"\r\n"); return;
      }
      lastRemote = client; lastRequestAt = System.currentTimeMillis();
      String origin = h.get("origin");
      if (origin != null && !lan && !publicMode && !origin.matches("(?i)^(https?://)?(localhost|127\\.0\\.0\\.1|\\[::1\\])(:\\d+)?/?$") && !origin.equals("null")) {
        send(out, 403, "application/json", "{\"error\":\"origin not allowed\"}", null); return; // DNS-rebinding protection (local mode)
      }
      if (path.equals("/health") && method.equals("GET")) { send(out, 200, "application/json", "{\"ok\":true,\"server\":\"kanban-phone\",\"mcp\":\"/mcp\"}", null); return; }
      if (!path.equals("/mcp") && !path.equals("/mcp/") && !path.equals("/")) { send(out, 404, "application/json", "{\"error\":\"not found, use /mcp\"}", null); return; }
      if (method.equals("GET") || method.equals("DELETE") || method.equals("PUT")) { send(out, 405, "application/json", "{\"error\":\"method not allowed (no SSE stream; use POST)\"}", "Allow: POST\r\n"); return; }
      if (!method.equals("POST")) { send(out, 405, "application/json", "{\"error\":\"method not allowed\"}", "Allow: POST\r\n"); return; }
      byte[] body;
      String te = h.get("transfer-encoding");
      if (te != null && te.toLowerCase(Locale.ROOT).contains("chunked")) body = readChunked(in);
      else {
        int len; try { len = Integer.parseInt(h.getOrDefault("content-length", "0")); } catch (NumberFormatException e) { len = -1; }
        if (len < 0 || len > MAX_BODY) { send(out, 413, "application/json", "{\"error\":\"body too large\"}", null); return; }
        body = readN(in, len);
      }
      if (body == null) { send(out, 400, "application/json", "{\"error\":\"bad body\"}", null); return; }
      String resp = core.handle(new String(body, StandardCharsets.UTF_8));
      if (resp == null) send(out, 202, null, "", null); else send(out, 200, "application/json", resp, null);
    } catch (Exception ignored) {}
  }

  /** IPv6 clients are grouped by /64 (one host usually owns a whole /64 and can rotate inside it). */
  static String bucket(String ip) {
    if (ip.indexOf(':') < 0 || !ip.matches("[0-9a-fA-F:.]{2,45}")) return ip;
    try {
      byte[] b = InetAddress.getByName(ip).getAddress(); if (b.length != 16) return ip;
      StringBuilder sb = new StringBuilder(); for (int i = 0; i < 8; i++) sb.append(String.format(Locale.ROOT, "%02x", b[i] & 0xff));
      return sb.append("::/64").toString();
    } catch (Exception e) { return ip; }
  }
  /** 0 = ok, 1 = locked out after repeated bad tokens, 2 = over the per-minute rate. */
  private int gate(String c) {
    long now = System.currentTimeMillis();
    synchronized (limits) {
      if (limits.size() > 4096) limits.clear();
      long[] s = limits.get(c); if (s == null) { s = new long[]{now, 0, now, 0, 0}; limits.put(c, s); }
      if (s[4] > now) return 1;
      if (now - s[0] > 60_000L) { s[0] = now; s[1] = 0; }
      return ++s[1] > RATE_PER_MIN ? 2 : 0;
    }
  }
  private void fail(String c) {
    long now = System.currentTimeMillis();
    synchronized (limits) {
      long[] s = limits.get(c); if (s == null) return;
      if (now - s[2] > FAIL_WINDOW) { s[2] = now; s[3] = 0; }
      if (++s[3] >= FAILS_TO_LOCK) { s[4] = now + LOCK_MS; s[3] = 0; lockouts++; }
    }
  }
  public void resetLimits() { synchronized (limits) { limits.clear(); } }

  private boolean authorized(String a) {
    if (token == null || token.isEmpty()) return false;
    if (a == null) return false;
    a = a.trim(); if (!a.regionMatches(true, 0, "Bearer ", 0, 7)) return false;
    byte[] got = a.substring(7).trim().getBytes(StandardCharsets.UTF_8), want = token.getBytes(StandardCharsets.UTF_8);
    return MessageDigest.isEqual(got, want);
  }
  private static String readHead(InputStream in) throws IOException {
    ByteArrayOutputStream b = new ByteArrayOutputStream(); int st = 0, c;
    while ((c = in.read()) >= 0) {
      b.write(c); if (b.size() > MAX_HEADER) return null;
      st = (c == '\r' && (st == 0 || st == 2)) ? st + 1 : (c == '\n' && (st == 1 || st == 3)) ? st + 1 : (c == '\r' ? 1 : 0);
      if (st == 4) { String s = new String(b.toByteArray(), StandardCharsets.ISO_8859_1); return s.substring(0, s.length() - 4); }
    }
    return null;
  }
  private static byte[] readN(InputStream in, int n) throws IOException {
    byte[] buf = new byte[n]; int off = 0, r;
    while (off < n && (r = in.read(buf, off, n - off)) > 0) off += r;
    return off == n ? buf : null;
  }
  private static byte[] readChunked(InputStream in) throws IOException {
    ByteArrayOutputStream b = new ByteArrayOutputStream();
    while (true) {
      StringBuilder line = new StringBuilder(); int c;
      while ((c = in.read()) >= 0 && c != '\n') if (c != '\r') line.append((char) c);
      if (c < 0) return null;
      String sz = line.toString().split(";")[0].trim(); if (sz.isEmpty()) continue;
      int n = Integer.parseInt(sz, 16); if (n == 0) { while ((c = in.read()) >= 0 && c != '\n') {} return b.toByteArray(); }
      if (b.size() + n > MAX_BODY) return null;
      byte[] chunk = readN(in, n); if (chunk == null) return null; b.write(chunk);
      in.read(); in.read(); // CRLF
    }
  }
  private static void send(OutputStream out, int code, String type, String body, String extra) throws IOException {
    byte[] data = body.getBytes(StandardCharsets.UTF_8);
    String reason = code == 200 ? "OK" : code == 202 ? "Accepted" : code == 400 ? "Bad Request" : code == 401 ? "Unauthorized" : code == 403 ? "Forbidden" : code == 404 ? "Not Found" : code == 405 ? "Method Not Allowed" : code == 413 ? "Payload Too Large" : code == 429 ? "Too Many Requests" : "Error";
    StringBuilder sb = new StringBuilder("HTTP/1.1 ").append(code).append(' ').append(reason).append("\r\n");
    if (type != null) sb.append("Content-Type: ").append(type).append("; charset=utf-8\r\n");
    sb.append("Content-Length: ").append(data.length).append("\r\nConnection: close\r\nCache-Control: no-store\r\n");
    if (extra != null) sb.append(extra);
    sb.append("\r\n");
    out.write(sb.toString().getBytes(StandardCharsets.ISO_8859_1)); out.write(data); out.flush();
  }
}
