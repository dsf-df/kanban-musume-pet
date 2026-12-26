package com.iorzn.kanban;

import android.content.Context;

/** Affection / bonding for the built-in 看板娘. Points persist in SharedPreferences. */
public final class Bond {
  private Bond() {}
  public static final String KEY_PTS = "affection_pts";
  public static final String[] LEVEL_NAMES = {"", "初见", "熟络", "亲近", "心仪", "羁绊"};
  public static final int HIDDEN_AT = 100;

  public static int points(Context c) {
    return Math.max(0, new Store(c).sp().getInt(KEY_PTS, 0));
  }

  public static int add(Context c, int delta) {
    int p = points(c) + Math.max(0, delta);
    new Store(c).sp().edit().putInt(KEY_PTS, p).apply();
    return p;
  }

  public static int levelOf(int pts) {
    if (pts >= 100) return 5;
    if (pts >= 70) return 4;
    if (pts >= 45) return 3;
    if (pts >= 20) return 2;
    return 1;
  }

  public static int level(Context c) { return levelOf(points(c)); }

  public static String levelName(int lv) {
    if (lv < 1) lv = 1;
    if (lv > 5) lv = 5;
    return LEVEL_NAMES[lv];
  }

  public static int progress(int pts) {
    return Math.max(0, Math.min(100, pts));
  }

  public static String summary(Context c) {
    int pts = points(c);
    int lv = levelOf(pts);
    String head = "好感度 " + Math.min(pts, 100) + "/100（满 100 解锁隐藏换装与姿势）";
    if (pts >= 100) return head + " · Lv.5 羁绊 · 已解锁";
    return head + " · Lv." + lv + " " + levelName(lv);
  }

  public static boolean hiddenUnlocked(Context c) {
    return points(c) >= HIDDEN_AT;
  }

  public static boolean poseUnlocked(Context c, int pose) {
    if (pose == 1 || pose == 3 || pose == 5) return true;
    return hiddenUnlocked(c);
  }

  public static int idlePose() { return 3; }

  public static int[] visiblePoses(Context c) {
    if (hiddenUnlocked(c)) return new int[]{0, 1, 2, 3, 4, 5, 6, 7, 8};
    return new int[]{1, 3, 5};
  }
}
