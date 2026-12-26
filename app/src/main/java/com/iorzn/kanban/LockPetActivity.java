package com.iorzn.kanban;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.InputStream;
import java.util.Random;

/** Shown over the lock screen when the screen turns on (option, default off). Closes on tap, after a few seconds, or on unlock. */
public class LockPetActivity extends Activity {
  private final Handler h = new Handler();
  private final BroadcastReceiver unlocked = new BroadcastReceiver() { @Override public void onReceive(Context c, Intent i) { finish(); } };

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b); LockScreen.lastShown = System.currentTimeMillis(); LockScreen.cancelFallback(this);
    boolean test = getIntent().getBooleanExtra("test", false);
    if (test) { if (Build.VERSION.SDK_INT >= 27) setTurnScreenOn(true); else getWindow().addFlags(WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON); }
    if (Build.VERSION.SDK_INT >= 27) setShowWhenLocked(true);
    else getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED);
    Store st = new Store(this); Chars.reloadCustom(this); Chars.Ch ch = Chars.get(st.charId()); Random r = new Random();
    FrameLayout root = new FrameLayout(this); root.setBackgroundColor(0x99000000); root.setOnClickListener(v -> finish());
    LinearLayout col = new LinearLayout(this); col.setOrientation(LinearLayout.VERTICAL); col.setGravity(Gravity.CENTER_HORIZONTAL);
    int p = Ui.dp(this, 20); col.setPadding(p, p, p, p);
    Chars.Line l = ch.lines.isEmpty() ? null : ch.lines.get(r.nextInt(ch.lines.size()));
    TextView bubble = new TextView(this); bubble.setText(l == null ? "早上好～" : l.text); bubble.setTextSize(16); bubble.setTextColor(Color.parseColor("#222233"));
    GradientDrawable g = new GradientDrawable(); g.setColor(Color.WHITE); g.setCornerRadius(Ui.dp(this, 16)); bubble.setBackground(g);
    bubble.setPadding(p, Ui.dp(this, 12), p, Ui.dp(this, 12)); col.addView(bubble);
    ImageView iv = new ImageView(this); iv.setAdjustViewBounds(true); iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
    String img;
    if (ch instanceof CustomPets.CustomCh && ((CustomPets.CustomCh) ch).hasExprArt() && l != null) img = ch.face(l.face);
    else if (!(ch instanceof CustomPets.CustomCh) && "blue".equals(ch.id)) {
      int[] vis = Bond.visiblePoses(this);
      int pose = vis[r.nextInt(vis.length)];
      img = pose == 3 ? "c/blue_anim_front.webp" : pose == 1 ? "c/blue_anim_side.webp" : ch.body(pose);
    } else img = ch.body(ch.bodies > 1 ? r.nextInt(ch.bodies) : 0);
    boolean loadedAnim = false; if (Build.VERSION.SDK_INT >= 28 && !(ch instanceof CustomPets.CustomCh)) { try { android.graphics.drawable.Drawable d = android.graphics.ImageDecoder.decodeDrawable(android.graphics.ImageDecoder.createSource(getAssets(), img)); iv.setImageDrawable(d); if (d instanceof android.graphics.drawable.AnimatedImageDrawable) ((android.graphics.drawable.AnimatedImageDrawable) d).start(); loadedAnim = true; } catch (Exception ignored) {} } if (!loadedAnim) { try (InputStream in = Library.open(this, img)) { iv.setImageBitmap(BitmapFactory.decodeStream(in)); } catch (Exception ignored) {} }
    LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, Ui.dp(this, 360)); ip.topMargin = Ui.dp(this, 12);
    col.addView(iv, ip);
    TextView hint = new TextView(this); hint.setText("点空白处关闭 · 解锁后自动消失"); hint.setTextColor(0xCCFFFFFF); hint.setTextSize(13); hint.setPadding(0, Ui.dp(this, 10), 0, 0); col.addView(hint);
    Button un = Ui.btn(this, "🔓 解锁", v -> unlock(), true); col.addView(un);
    root.addView(col, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
    setContentView(root);
    registerReceiver(unlocked, new IntentFilter(Intent.ACTION_USER_PRESENT));
    h.postDelayed(this::finish, Math.max(3, LockScreen.showSecs(this)) * 1000L);
  }
  private void unlock() {
    KeyguardManager km = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
    if (Build.VERSION.SDK_INT >= 26 && km != null) km.requestDismissKeyguard(this, new KeyguardManager.KeyguardDismissCallback() {
      @Override public void onDismissSucceeded() { finish(); } @Override public void onDismissCancelled() { finish(); } @Override public void onDismissError() { finish(); } });
    else finish();
  }
  @Override protected void onDestroy() { h.removeCallbacksAndMessages(null); try { unregisterReceiver(unlocked); } catch (Exception ignored) {} super.onDestroy(); }
}
