package com.iorzn.kanban;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Pure-Java rules for which chat mode / which official app a character uses. */
public final class ChatCore {
  private ChatCore() {}
  public static final String API = "api", FREE = "free", NONE = "none", LEGACY_OPEN = "open";
  public static final String[][] APPS = {
    {"com.google.android.apps.bard", "Gemini"}, {"com.openai.chatgpt", "ChatGPT"}, {"com.anthropic.claude", "Claude"}, {"MUSE", "Muse"}, {"ai.x.grok", "Grok"}};

  /** Saved mode -> effective mode. Nothing saved, or the removed 「直接打开 App」 mode, means free mode (works with no key). */
  public static String normalizeMode(String saved) {
    if (saved == null || saved.isEmpty() || LEGACY_OPEN.equals(saved)) return FREE;
    if (API.equals(saved) || FREE.equals(saved) || NONE.equals(saved)) return saved;
    return FREE;
  }

  /** Which app free mode talks to when the user hasn't chosen one: her own app if installed, else the first installed of Gemini, ChatGPT, Claude, Muse, Grok. Returns {pkg, name}. */
  public static String[] pickApp(String ownPkg, String ownName, String musePkg, Set<String> installed) {
    if (ownPkg != null && !ownPkg.isEmpty() && installed.contains(ownPkg)) return new String[]{ownPkg, ownName};
    for (String[] a : APPS) { String p = "MUSE".equals(a[0]) ? musePkg : a[0]; if (installed.contains(p)) return new String[]{p, a[1]}; }
    if (ownPkg != null && !ownPkg.isEmpty()) return new String[]{ownPkg, ownName};
    return new String[]{musePkg, "Muse"};
  }
  /** Store links for the first-run "go install one" button, best first. */
  public static List<String> installUrls(String pkg) {
    List<String> l = new ArrayList<>(); l.add("market://details?id=" + pkg); l.add("https://play.google.com/store/apps/details?id=" + pkg); return l;
  }

  /** Tunnel URL changed since the one the Muse connector was given? Empty old URL = first connection, nothing to warn about. */
  public static boolean urlChanged(String old, String now) { return old != null && !old.isEmpty() && now != null && !now.isEmpty() && !old.equals(now); }
}
