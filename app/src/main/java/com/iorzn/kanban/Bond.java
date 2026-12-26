package com.iorzn.kanban;

import android.content.Context;

/** Affection / bonding for the built-in 看板娘. Points persist in SharedPreferences. */
public final class Bond {
  private Bond() {}
  public static final String KEY_PTS = "affection_pts";
  public static final String KEY_UNLOCK_ALL = "unlock_all_poses";
  public static final String[] LEVEL_NAMES = {"", "初见", "熟络", "亲近", "心仪", "羁绊"};
  /** Inclusive start of each level. Lv.1 0, Lv.2 10, Lv.3 25, Lv.4 50, Lv.5 90. */
  public static final int[] LEVEL_START = {0, 0, 10, 25, 50, 90};

  public static int points(Context c) {
    return Math.max(0, new Store(c).sp().getInt(KEY_PTS, 0));
  }

  public static int add(Context c, int delta) {
    int p = points(c) + Math.max(0, delta);
    new Store(c).sp().edit().putInt(KEY_PTS, p).apply();
    return p;
  }

  public static int levelOf(int pts) {
    if (pts >= 90) return 5;
    if (pts >= 50) return 4;
    if (pts >= 25) return 3;
    if (pts >= 10) return 2;
    return 1;
  }

  public static int level(Context c) { return levelOf(points(c)); }

  public static String levelName(int lv) {
    if (lv < 1) lv = 1;
    if (lv > 5) lv = 5;
    return LEVEL_NAMES[lv];
  }

  /** Progress within the current level, 0..100. Lv.5 is full. */
  public static int progress(int pts) {
    int lv = levelOf(pts);
    if (lv >= 5) return 100;
    int a = LEVEL_START[lv], b = LEVEL_START[lv + 1];
    return Math.max(0, Math.min(100, (pts - a) * 100 / Math.max(1, b - a)));
  }

  public static String summary(Context c) {
    int pts = points(c);
    int lv = levelOf(pts);
    if (lv >= 5) return "好感度 Lv.5 羁绊 · " + pts + " ♥（已满级）";
    int next = LEVEL_START[lv + 1];
    return "好感度 Lv." + lv + " " + levelName(lv) + " · " + pts + " ♥ · 距 Lv." + (lv + 1) + " " + levelName(lv + 1) + " 还差 " + (next - pts);
  }

  public static boolean unlockAll(Context c) {
    return new Store(c).sp().getBoolean(KEY_UNLOCK_ALL, false);
  }

  public static void setUnlockAll(Context c, boolean on) {
    new Store(c).sp().edit().putBoolean(KEY_UNLOCK_ALL, on).apply();
  }

  /**
   * Special poses gated by affection:
   * pose 4 相依 unlocks at Lv.2, pose 7 依偎 at Lv.3, pose 8 眨眼 at Lv.4.
   */
  public static int unlockLevel(int pose) {
    if (pose == 4) return 2;
    if (pose == 7) return 3;
    if (pose == 8) return 4;
    return 1;
  }

  public static boolean poseUnlocked(Context c, int pose) {
    if (unlockAll(c)) return true;
    return level(c) >= unlockLevel(pose);
  }

  public static int idlePose() { return 3; } // front folded arms
}
