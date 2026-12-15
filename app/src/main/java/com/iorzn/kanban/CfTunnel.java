package com.iorzn.kanban;

import android.content.Context;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Runs the bundled cloudflared (Apache-2.0, packaged as lib/&lt;abi&gt;/libcloudflared.so so Android extracts it
 * into nativeLibraryDir, the only app location it may exec from) as a Cloudflare Quick Tunnel:
 * "cloudflared tunnel --url http://127.0.0.1:PORT". No Cloudflare account. The public URL is random and changes
 * every time the tunnel restarts. Restarts with backoff if the process dies while wanted.
 */
public final class CfTunnel {
  public interface Listener { void onUrl(String url, boolean changed); }
  private static final Pattern URL_RE = Pattern.compile("https://[a-zA-Z0-9-]+\\.trycloudflare\\.com");

  private final Context ctx; private final int port; private final Listener listener;
  private volatile Process proc; private volatile boolean wanted; private Thread loop;
  public volatile String url = "", state = "", error = ""; public volatile boolean ready = false;
  private final ArrayDeque<String> log = new ArrayDeque<>();
  private String lastUrl = ""; private volatile long notReadySince = System.currentTimeMillis();

  public CfTunnel(Context c, int port, Listener l) { ctx = c.getApplicationContext(); this.port = port; listener = l; }

  public static File binary(Context c) { return new File(c.getApplicationInfo().nativeLibraryDir, "libcloudflared.so"); }
  public static boolean available(Context c) { File f = binary(c); return f.isFile() && f.canExecute(); }

  public synchronized void start() {
    if (wanted) return;
    wanted = true; error = ""; state = "启动中…"; notReadySince = System.currentTimeMillis();
    loop = new Thread(this::run, "cf-tunnel"); loop.setDaemon(true); loop.start();
  }

  public synchronized void stop() {
    wanted = false; ready = false; url = ""; state = "";
    Process p = proc; proc = null;
    if (p != null) { p.destroy(); try { Thread.sleep(300); } catch (InterruptedException ignored) {} killHard(p); }
    if (loop != null) loop.interrupt();
  }
  public boolean wanted() { return wanted; }
  /** Watchdog (called every minute while the user has the tunnel on): restart it if the worker died or it has been down too long. */
  public synchronized void watchdog() {
    if (!wanted) return;
    if (loop == null || !loop.isAlive()) { error = ""; state = "隧道线程停了，重新启动…"; notReadySince = System.currentTimeMillis(); loop = new Thread(this::run, "cf-tunnel"); loop.setDaemon(true); loop.start(); return; }
    if (!ready && System.currentTimeMillis() - notReadySince > 150_000L) { Process p = proc; notReadySince = System.currentTimeMillis(); if (p != null) { state = "连不上，重启 cloudflared…"; p.destroy(); } }
  }

  private void run() {
    long backoff = 3000; int quickFails = 0;
    while (wanted) {
      long started = System.currentTimeMillis();
      try {
        File bin = binary(ctx);
        if (!bin.isFile()) { error = "这个安装包里没有本机 CPU 架构的 cloudflared（" + android.os.Build.SUPPORTED_ABIS[0] + "）"; state = ""; wanted = false; return; }
        ProcessBuilder pb = new ProcessBuilder(bin.getAbsolutePath(), "tunnel", "--no-autoupdate", "--protocol", "http2",
            "--url", "http://127.0.0.1:" + port);
        Map<String, String> env = pb.environment();
        env.put("HOME", ctx.getFilesDir().getAbsolutePath());
        env.put("TMPDIR", ctx.getCacheDir().getAbsolutePath());
        env.put("NO_AUTOUPDATE", "true");
        pb.directory(ctx.getFilesDir()); pb.redirectErrorStream(true);
        ready = false; url = ""; notReadySince = System.currentTimeMillis(); state = "正在向 Cloudflare 申请临时网址…";
        Process p = pb.start(); proc = p;
        BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8));
        String line;
        while ((line = r.readLine()) != null) {
          remember(line);
          Matcher m = URL_RE.matcher(line);
          if (m.find() && !m.group().startsWith("https://api.")) {
            url = m.group(); state = "已拿到网址，正在建立连接…";
          }
          if (line.contains("Registered tunnel connection") && !url.isEmpty() && !ready) {
            ready = true; notReadySince = 0; state = "已连接"; error = ""; backoff = 3000; quickFails = 0;
            boolean changed = !lastUrl.isEmpty() && !lastUrl.equals(url); lastUrl = url;
            if (listener != null) try { listener.onUrl(url, changed); } catch (Exception ignored) {}
          }
          if (line.contains("TLS handshake with edge") || line.contains("connection is blocked or unreachable"))
            error = "连不上 Cloudflare 隧道服务器（端口 7844 可能被网络拦截），换个网络或开代理试试";
          if (line.contains("failed to request quick Tunnel") || line.contains("failed to unmarshal quick Tunnel") || line.contains("provisioning failed"))
            error = "申请临时网址失败（Cloudflare 限流或网络不通），稍后自动重试";
        }
        int code = p.waitFor(); proc = null;
        if (!wanted) break;
        ready = false; notReadySince = System.currentTimeMillis();
        if (error.isEmpty()) error = "cloudflared 退出（代码 " + code + "）：" + tail();
      } catch (InterruptedException e) { break; }
      catch (Exception e) { error = "无法启动 cloudflared：" + e.getMessage(); }
      if (!wanted) break;
      if (System.currentTimeMillis() - started < 20000) quickFails++;
      state = "隧道断了，" + (backoff / 1000) + " 秒后重连…（重连后网址会变）";
      try { Thread.sleep(backoff); } catch (InterruptedException e) { break; }
      backoff = Math.min(backoff * 2, quickFails > 6 ? 120000 : 60000);
    }
    ready = false;
  }

  private void remember(String line) {
    synchronized (log) { log.addLast(line.length() > 300 ? line.substring(0, 300) : line); while (log.size() > 40) log.removeFirst(); }
  }
  /** Last few error-ish lines, for the status text. cloudflared never sees our access key, so nothing secret is in here. */
  public String tail() {
    StringBuilder sb = new StringBuilder();
    synchronized (log) {
      for (String l : log) if (l.contains(" ERR ") || l.contains("error") || l.contains("failed")) { if (sb.length() > 0) sb.append('\n'); sb.append(l); }
    }
    String s = sb.toString(); return s.length() > 600 ? s.substring(s.length() - 600) : s;
  }

  private static void killHard(Process p) {
    try { if (android.os.Build.VERSION.SDK_INT >= 26) p.destroyForcibly(); } catch (Exception ignored) {}
  }
}
