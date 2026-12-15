package com.iorzn.kanban;

import java.util.ArrayDeque;

/** Pure-Java shake detector for a drag: counts quick back-and-forth direction reversals (each at least minSeg px long) inside a time window. */
public final class ShakeCore {
  public static final long WINDOW_MS = 1200; public static final int NEED = 3;
  private final float minSeg;
  private final ArrayDeque<Long> rev = new ArrayDeque<>();
  private final float[] ext = new float[2], dir = new float[2]; private final boolean[] has = new boolean[2];
  public ShakeCore(float minSegPx) { minSeg = minSegPx; }

  public void reset() { rev.clear(); has[0] = has[1] = false; dir[0] = dir[1] = 0; }
  /** Feed one pointer sample; returns true while the movement counts as shaking. */
  public boolean feed(float x, float y, long t) { axis(0, x, t); axis(1, y, t); prune(t); return rev.size() >= NEED; }
  public int reversals() { return rev.size(); }
  private void prune(long t) { while (!rev.isEmpty() && (t - rev.peekFirst() > WINDOW_MS || t < rev.peekFirst())) rev.pollFirst(); }

  private void axis(int a, float v, long t) {
    if (!has[a]) { has[a] = true; ext[a] = v; dir[a] = 0; return; }
    if (dir[a] == 0) { if (Math.abs(v - ext[a]) >= minSeg) { dir[a] = v > ext[a] ? 1 : -1; ext[a] = v; } return; }
    if ((v - ext[a]) * dir[a] > 0) { ext[a] = v; return; }            // still going the same way: extend the extreme
    if (Math.abs(v - ext[a]) >= minSeg) { dir[a] = -dir[a]; ext[a] = v; rev.addLast(t); } // came back far enough: one reversal
  }
}
