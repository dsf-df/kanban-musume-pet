package com.iorzn.kanban;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/** Pure-Java rules for random character rotation, idle expression/action rotation and turnaround facing. */
public final class RotationCore {
  private RotationCore() {}
  public static final int IDLE_NONE = 0, IDLE_FACE = 1, IDLE_ACTION = 2;

  public static Set<String> parseIds(String csv) {
    Set<String> s = new LinkedHashSet<>(); if (csv == null) return s;
    for (String x : csv.split(",")) { x = x.trim(); if (!x.isEmpty()) s.add(x); }
    return s;
  }
  public static String joinIds(Collection<String> ids) { StringBuilder b = new StringBuilder(); for (String i : ids) { if (b.length() > 0) b.append(','); b.append(i); } return b.toString(); }

  /** Ticked characters that still exist; nothing ticked (or none left) means everyone. */
  public static List<String> pool(List<String> all, Set<String> ticked) {
    List<String> p = new ArrayList<>();
    if (ticked != null) for (String id : all) if (ticked.contains(id)) p.add(id);
    return p.isEmpty() ? new ArrayList<>(all) : p;
  }
  /** Random character from the pool, different from the current one whenever the pool has two or more. */
  public static String next(List<String> all, Set<String> ticked, String current, Random r) {
    List<String> p = pool(all, ticked); if (p.isEmpty()) return current;
    if (p.size() > 1) p.remove(current);
    return p.get(r.nextInt(p.size()));
  }
  /** everyMs <= 0 = off. A clock that went backwards counts as due. */
  public static boolean due(long last, long now, long everyMs) { return everyMs > 0 && (now < last || now - last >= everyMs); }

  /** Random index in [0,n) different from cur when n > 1. */
  public static int nextIndex(int cur, int n, Random r) {
    if (n <= 1) return 0;
    int k = r.nextInt(n - 1); return k >= cur ? k + 1 : k;
  }

  /** Idle rotation never interrupts: nothing while busy (chat, bubble, drag, agent, action) or within a reaction window. */
  public static boolean canIdle(boolean busy, long now, long reactUntil) { return !busy && now >= reactUntil; }

  /** Idle rotation is always on: an expression or an action, picked at random among what the character has. */
  public static int idlePick(int faces, int actions, Random r) {
    boolean f = faces > 1, a = actions > 0;
    if (f && a) return r.nextBoolean() ? IDLE_FACE : IDLE_ACTION;
    return f ? IDLE_FACE : a ? IDLE_ACTION : IDLE_NONE;
  }
  public static final long IDLE_MIN_MS = 20_000L, IDLE_MAX_MS = 60_000L;
  /** Random wait before the next idle expression/action: 20~60 s. */
  public static long idleDelayMs(Random r) { return IDLE_MIN_MS + (long) (r.nextDouble() * (IDLE_MAX_MS - IDLE_MIN_MS)); }

  /**
   * Single tap: one random expression (0..exprs-1) or action (exprs..exprs+actions-1), never the same as last time.
   * Returns -1 when the character has neither.
   */
  public static int tapPick(int exprs, int actions, int last, Random r) {
    int n = Math.max(0, exprs) + Math.max(0, actions);
    if (n <= 0) return -1; if (n == 1) return 0;
    if (last < 0 || last >= n) return r.nextInt(n);
    return nextIndex(last, n, r);
  }

  static int dist(int a, int b) { int d = Math.abs(((a - b) % 360 + 360) % 360); return Math.min(d, 360 - d); }
  /**
   * Turnaround view to show for a movement (screen dx, dy). Angles: 0 正面, 90 朝右, 180 背面, 270 朝左.
   * Returns {index, mirror}: mirror = 1 when only the opposite side exists and it should be flipped. null if no views.
   */
  public static int[] facing(int[] angles, float dx, float dy) {
    if (angles == null || angles.length == 0) return null;
    int want = Math.abs(dx) >= Math.abs(dy) ? (dx >= 0 ? 90 : 270) : (dy < 0 ? 180 : 0);
    int best = 0; for (int i = 1; i < angles.length; i++) if (dist(angles[i], want) < dist(angles[best], want)) best = i;
    if (dist(angles[best], want) > 45 && (want == 90 || want == 270)) {
      int mirrorWant = 360 - want; int mb = 0;
      for (int i = 1; i < angles.length; i++) if (dist(angles[i], mirrorWant) < dist(angles[mb], mirrorWant)) mb = i;
      if (dist(angles[mb], mirrorWant) <= 45) return new int[]{mb, 1};
    }
    return new int[]{best, 0};
  }

  /** Character rotation modes stored in prefs "rot_mode": off / unlock / minutes. */
  public static long rotEveryMs(String mode) {
    if (mode == null || "off".equals(mode) || "unlock".equals(mode)) return 0;
    try { long m = Long.parseLong(mode); return m > 0 ? m * 60_000L : 0; } catch (Exception e) { return 0; }
  }
}
