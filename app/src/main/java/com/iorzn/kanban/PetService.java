package com.iorzn.kanban;

import android.Manifest;
import android.animation.ValueAnimator;
import android.app.KeyguardManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.media.AudioManager;
import android.content.IntentFilter;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.text.InputType;
import android.util.DisplayMetrics;
import android.util.LruCache;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Foreground service that hosts the floating pet (TYPE_APPLICATION_OVERLAY). */
public class PetService extends Service {
  public static final String ACTION_STOP = "com.iorzn.kanban.STOP", ACTION_REFRESH = "com.iorzn.kanban.REFRESH";
  public static volatile boolean running = false;
  public static volatile PetService instance;
  private static final String CH_ID = "pet";

  private WindowManager wm; private Store st; private final Handler h = new Handler(Looper.getMainLooper());
  private final Random rnd = new Random(); private final ExecutorService io = Executors.newSingleThreadExecutor();
  private FrameLayout petRoot; private ImageView pet; private WindowManager.LayoutParams petLp;
  private LinearLayout panel; private WindowManager.LayoutParams panelLp; private boolean panelAdded = false;
  private LinearLayout bubbleBox, chatRow, menuBox; private ImageView avatar; private TextView bubName, bubText; private ScrollView bubScroll;
  private EditText input; private Button mic, agentToggle, actBtn;
  private LinearLayout agentRow; private Button agYes, agNo, agStop;
  private volatile Agent agent; private boolean agentInput = false, agentAsking = false;
  interface ConfirmCb { void done(boolean ok); }
  private ConfirmCb pendingRemote; private boolean remoteActive = false;
  private final Runnable remoteIdle = this::remoteIdleNow;
  private Chars.Ch ch; private int body = 0, face = 0; private boolean onRight = true, turning = false;
  private final LruCache<String, Bitmap> cache = new LruCache<>(12);
  private final Map<String, List<Ai.Msg>> history = new HashMap<>(); private final Set<String> personaSent = new HashSet<>();
  private TextToSpeech tts; private boolean ttsReady = false;
  private SpeechRecognizer sr; private boolean listening = false, recording = false, srBroken = false;
  private MediaRecorder rec; private File recFile;
  private final Runnable hideBubble = this::hideBubbleNow, faceTick = this::faceTick, poseTick = this::poseTick, recLimit = () -> { if (recording) stopRecording(true); };

  @Override public IBinder onBind(Intent i) { return null; }

  int dp(float v) { return (int) (v * getResources().getDisplayMetrics().density + 0.5f); }
  DisplayMetrics screen() { DisplayMetrics dm = new DisplayMetrics(); wm.getDefaultDisplay().getRealMetrics(dm); return dm; }
  int overlayType() { return Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY : WindowManager.LayoutParams.TYPE_PHONE; }

  @Override public void onCreate() {
    super.onCreate(); running = true; Chars.reloadCustom(this); Library.apply(this); Library.autoRefresh(this); CloudSync.autoBackup(this);
    st = new Store(this); wm = (WindowManager) getSystemService(WINDOW_SERVICE); ch = Chars.get(st.charId());
    goForeground();
    buildPet(); buildPanel();
    DriveService.overlayHook = this::overlayModeSync; instance = this;
    tts = new TextToSpeech(this, s -> { if (s == TextToSpeech.SUCCESS) { int r = tts.setLanguage(Locale.SIMPLIFIED_CHINESE); ttsReady = r >= 0; } });
    h.postDelayed(() -> greet(), 600); h.postDelayed(this::firstRunGuide, 6000); h.postDelayed(this::museStaleNotice, 10000);
    schedulePose(); registerScreen(); scheduleIdle(); scheduleRot(); LockScreen.schedule(this);
  }

  @Override public int onStartCommand(Intent i, int f, int id) {
    if (i != null && ACTION_STOP.equals(i.getAction())) { stopSelf(); return START_NOT_STICKY; }
    if (i != null && ACTION_REFRESH.equals(i.getAction())) { goForeground(); cache.evictAll(); history.clear(); Chars.reloadCustom(this); Library.apply(this); ch = Chars.get(st.charId()); stopAction(); body = (ch instanceof CustomPets.CustomCh) ? 0 : Bond.idlePose(); setBody(body); setFace(0); applySize(); schedulePose(); scheduleIdle(); scheduleRot(); }
    return START_STICKY;
  }

  @Override public void onDestroy() {
    running = false; stopBreath(); stopBodyAnim(); h.removeCallbacksAndMessages(null); try { unregisterReceiver(screenRx); } catch (Exception ignored) {}
    if (agent != null) agent.cancel(); agent = null; DriveService.overlayHook = null; instance = null;
    ConfirmCb pc = pendingRemote; pendingRemote = null; if (pc != null) pc.done(false);
    try { if (petRoot != null) wm.removeView(petRoot); } catch (Exception ignored) {}
    try { if (panelAdded) wm.removeView(panel); } catch (Exception ignored) {}
    try { if (heartAdded) wm.removeView(heartView); } catch (Exception ignored) {}
    if (sr != null) sr.destroy(); if (tts != null) tts.shutdown(); if (recording) stopRecording(false);
    io.shutdownNow(); super.onDestroy();
  }

  // ---------------- notification ----------------
  private void goForeground() {
    NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
    if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(new NotificationChannel(CH_ID, "桌宠运行中", NotificationManager.IMPORTANCE_MIN));
    int fl = Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0;
    PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), fl);
    PendingIntent stop = PendingIntent.getService(this, 1, new Intent(this, PetService.class).setAction(ACTION_STOP), fl);
    Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CH_ID) : new Notification.Builder(this);
    b.setSmallIcon(R.drawable.ic_stat).setContentTitle("看板娘在桌面陪你").setContentText("点这里打开设置")
      .setContentIntent(open).setOngoing(true).addAction(new Notification.Action.Builder(null, "停止", stop).build());
    Notification n = b.build();
    if (Build.VERSION.SDK_INT >= 34) {
      int type = ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE;
      if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) type |= ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE;
      try { startForeground(7, n, type); } catch (Exception e) { startForeground(7, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE); }
    } else startForeground(7, n);
  }

  // ---------------- pet window ----------------
  private Bitmap bmp(String path) {
    Bitmap b = cache.get(path); if (b != null) return b;
    try (InputStream in = Library.open(this, path)) { b = BitmapFactory.decodeStream(in); if (b != null) cache.put(path, b); } catch (Exception ignored) {}
    return b;
  }

  private void buildPet() {
    petRoot = new FrameLayout(this);
    pet = new ImageView(this); pet.setAdjustViewBounds(true); pet.setScaleType(ImageView.ScaleType.FIT_CENTER);
    petRoot.addView(pet, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, dp(st.sizeDp())));
    ring = new HoldRing(this); petRoot.addView(ring, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
    body = (ch instanceof CustomPets.CustomCh) ? 0 : Bond.idlePose();
    showBodyAsset(displayPath(body));
    startBreath();
    petLp = new WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, overlayType(),
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT);
    petLp.gravity = Gravity.TOP | Gravity.START;
    DisplayMetrics dm = screen();
    petLp.x = st.sp().getInt("px", dm.widthPixels - dp(st.sizeDp() * 0.8f)); petLp.y = st.sp().getInt("py", dm.heightPixels / 2);
    onRight = st.sp().getBoolean("pright", true);
    wm.addView(petRoot, petLp);
    petRoot.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> { if (r - l != or - ol) h.post(() -> snap(false)); });

    final int slop = ViewConfiguration.get(this).getScaledTouchSlop();
    final GestureDetector gd = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
      @Override public boolean onDown(MotionEvent e) { return true; }
      @Override public boolean onSingleTapConfirmed(MotionEvent e) { onTap(tapZone); return true; }
      @Override public boolean onDoubleTap(MotionEvent e) { nextExpression(); return true; }
      @Override public void onLongPress(MotionEvent e) { if (!dragging) showMenu(); }
    });
    petRoot.setOnTouchListener(new View.OnTouchListener() {
      float dx, dy; int sx, sy;
      @Override public boolean onTouch(View v, MotionEvent e) {
        switch (e.getActionMasked()) {
          case MotionEvent.ACTION_DOWN: dragging = false; holdStart(); dx = e.getRawX(); dy = e.getRawY(); sx = petLp.x; sy = petLp.y; lastMoveX = dx; lastMoveY = dy; tapZone = zoneOf(e); break;
          case MotionEvent.ACTION_MOVE:
            if (!dragging && (Math.abs(e.getRawX() - dx) > slop * 1.5f || Math.abs(e.getRawY() - dy) > slop * 1.5f)) {
              dragging = true; holdCancel(); if (shake != null) shake.reset(); shaking = false; MotionEvent c = MotionEvent.obtain(e); c.setAction(MotionEvent.ACTION_CANCEL); gd.onTouchEvent(c); c.recycle();
            }
            if (dragging) { shakeFeed(e); faceMove(e); petLp.x = (int) (sx + e.getRawX() - dx); petLp.y = (int) (sy + e.getRawY() - dy); wm.updateViewLayout(petRoot, petLp); placePanel(); return true; }
            break;
          case MotionEvent.ACTION_UP: case MotionEvent.ACTION_CANCEL:
            holdCancel(); if (holdFired) { holdFired = false; gd.onTouchEvent(e); return true; }
            if (dragging) { dragging = false; if (shaking) shakeEndNow(); else if (shake != null) shake.reset(); snap(true); h.removeCallbacks(faceFront); h.postDelayed(faceFront, 700); return true; }
        }
        if (!dragging) gd.onTouchEvent(e);
        return true;
      }
    });
  }
  private boolean dragging = false;

  private void snap(boolean animate) {
    DisplayMetrics dm = screen(); int w = petRoot.getWidth() > 0 ? petRoot.getWidth() : dp(st.sizeDp() * 0.7f), hh = petRoot.getHeight() > 0 ? petRoot.getHeight() : dp(st.sizeDp());
    if (animate) onRight = petLp.x + w / 2 > dm.widthPixels / 2;
    final int target = onRight ? dm.widthPixels - w : 0;
    petLp.y = Math.max(0, Math.min(petLp.y, dm.heightPixels - hh));
    if (!animate) { petLp.x = target; try { wm.updateViewLayout(petRoot, petLp); } catch (Exception ignored) {} placePanel(); savePos(); return; }
    ValueAnimator va = ValueAnimator.ofInt(petLp.x, target); va.setDuration(260);
    va.addUpdateListener(a -> { petLp.x = (int) a.getAnimatedValue(); try { wm.updateViewLayout(petRoot, petLp); } catch (Exception ignored) {} placePanel(); });
    va.addListener(new android.animation.AnimatorListenerAdapter() { @Override public void onAnimationEnd(android.animation.Animator a) { savePos(); } });
    va.start();
  }
  private void savePos() { st.sp().edit().putInt("px", petLp.x).putInt("py", petLp.y).putBoolean("pright", onRight).apply(); }

  @Override public void onConfigurationChanged(Configuration c) { super.onConfigurationChanged(c); h.postDelayed(() -> snap(false), 300); }

  private void applySize() {
    FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) pet.getLayoutParams(); lp.height = dp(st.sizeDp()); pet.setLayoutParams(lp);
    h.postDelayed(() -> snap(false), 150);
  }
  private Object bodyAnimDrawable;
  
  private android.animation.ObjectAnimator breathAnim;
  private void startBreath() {
    if (pet == null) return;
    stopBreath();
    pet.post(() -> {
      if (pet == null) return;
      pet.setPivotX(pet.getWidth() / 2f);
      pet.setPivotY(pet.getHeight());
      breathAnim = android.animation.ObjectAnimator.ofFloat(pet, "scaleY", 1f, 1.022f, 1f);
      breathAnim.setDuration(2600);
      breathAnim.setRepeatCount(android.animation.ValueAnimator.INFINITE);
      breathAnim.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
      breathAnim.start();
    });
  }
  private void stopBreath() {
    if (breathAnim != null) { breathAnim.cancel(); breathAnim = null; }
    if (pet != null) pet.setScaleY(1f);
  }

  private void stopBodyAnim() {
    if (bodyAnimDrawable != null && Build.VERSION.SDK_INT >= 28) {
      try { ((android.graphics.drawable.AnimatedImageDrawable) bodyAnimDrawable).stop(); } catch (Exception ignored) {}
    }
    bodyAnimDrawable = null;
  }
  private void showBodyAsset(String path) {
    stopBodyAnim();
    if (Build.VERSION.SDK_INT >= 28 && !(ch instanceof CustomPets.CustomCh) && path != null && path.endsWith(".webp")) {
      try {
        android.graphics.drawable.Drawable d = android.graphics.ImageDecoder.decodeDrawable(android.graphics.ImageDecoder.createSource(getAssets(), path));
        pet.setImageDrawable(d);
        if (d instanceof android.graphics.drawable.AnimatedImageDrawable) {
          ((android.graphics.drawable.AnimatedImageDrawable) d).start();
          bodyAnimDrawable = d;
        }
        return;
      } catch (Exception ignored) {}
    }
    Bitmap b = bmp(path);
    if (b == null && path != null && path.contains("blue_anim_")) b = bmp(ch.body(body));
    if (b != null) pet.setImageBitmap(b);
  }
  private void setBody(int i) { if (ch.bodies == 0) return; body = ((i % ch.bodies) + ch.bodies) % ch.bodies; if (!(ch instanceof CustomPets.CustomCh) && !Bond.poseUnlocked(this, body)) body = Bond.idlePose(); h.removeCallbacks(bodyBack); pet.setScaleX(1f); showBodyAsset(displayPath(body)); }
  private String displayPath(int i) {
    if (!(ch instanceof CustomPets.CustomCh) && "blue".equals(ch.id)) {
      if (i == 3) return "c/blue_anim_front.webp";
      if (i == 1) return "c/blue_anim_side.webp";
      if (i == 8) return "c/blue_anim_wink.webp";
    }
    return ch.body(i);
  }
  private int nextUnlockedBody(int from) {
    if (ch.bodies <= 1) return from;
    for (int k = 1; k <= ch.bodies; k++) {
      int n = (from + k) % ch.bodies;
      if (ch instanceof CustomPets.CustomCh || Bond.poseUnlocked(this, n)) return n;
    }
    return Bond.idlePose();
  }
  private int pickUnlocked(int[] cand, int fallback) {
    java.util.ArrayList<Integer> ok = new java.util.ArrayList<>();
    for (int c : cand) if (c >= 0 && c < ch.bodies && (ch instanceof CustomPets.CustomCh || Bond.poseUnlocked(this, c))) ok.add(c);
    if (ok.isEmpty()) return fallback;
    return ok.get(rnd.nextInt(ok.size()));
  }
  private void setFace(int i) { face = ((i % ch.faces) + ch.faces) % ch.faces; avatar.setImageBitmap(bmp(ch.face(face))); }

  private void schedulePose() { h.removeCallbacks(poseTick); if (st.autoPose() && ch.bodies > 1) h.postDelayed(poseTick, 9000); }
  private void poseTick() { if (!turning && !dragging && !acting && !(ch instanceof CustomPets.CustomCh)) setBody(nextUnlockedBody(body)); schedulePose(); }
  private void faceTick() { if (bubbleBox.getVisibility() == View.VISIBLE && ch.faces > 1) { setFace(face + 1); h.postDelayed(faceTick, 6000); } }


  // ---------------- v1.6: facing, expressions on body, actions, idle rotation, character rotation, lock screen ----------------
  private long reactUntil = 0; private boolean acting = false; private Object animDrawable;
  private final Runnable bodyBack = () -> { if (!acting && !turning) { pet.setScaleX(1f); showBodyAsset(displayPath(body)); } };
  private final Runnable faceFront = () -> { if (!dragging && !acting && ch instanceof CustomPets.CustomCh) setBody(0); };
  private final Runnable idleTick = this::idleTickNow, rotTick = this::rotTickNow;
  private BroadcastReceiver screenRx;

  /** While dragging a custom pet with turnaround art, face the direction of movement (0 正面 / 90 右 / 180 背 / 270 左). */
  private void faceMove(MotionEvent e) {
    float ddx = e.getRawX() - lastMoveX, ddy = e.getRawY() - lastMoveY;
    if (!(ch instanceof CustomPets.CustomCh) || acting || turning) return;
    if (Math.abs(ddx) < dp(8) && Math.abs(ddy) < dp(8)) return;
    int[] f = RotationCore.facing(((CustomPets.CustomCh) ch).angles, ddx, ddy);
    if (f != null && ch.bodies > 1) { h.removeCallbacks(bodyBack); body = f[0]; pet.setImageBitmap(bmp(ch.body(f[0]))); pet.setScaleX(f[1] == 1 ? -1f : 1f); }
    // direction follows recent movement
    lastMoveX = e.getRawX(); lastMoveY = e.getRawY();
  }
  private float lastMoveX, lastMoveY;

  /** Custom characters with expression art show the expression as the pet itself for a while, then go back. */
  private void exprOnBody(int f, long ms) {
    if (!(ch instanceof CustomPets.CustomCh) || !((CustomPets.CustomCh) ch).hasExprArt() || acting) return;
    h.removeCallbacks(bodyBack); pet.setScaleX(1f); pet.setImageBitmap(bmp(ch.face(f))); h.postDelayed(bodyBack, ms);
  }

  private static final String[] MOTIONS = {"转一圈", "跳一跳", "摇一摇"};
  private List<String> actionNames() {
    List<String> l = new ArrayList<>(java.util.Arrays.asList(MOTIONS));
    if (ch instanceof CustomPets.CustomCh) for (PackCore.Action a : ((CustomPets.CustomCh) ch).pack.actions) l.add(a.name);
    return l;
  }
  private void actionMenu() {
    menuBox.removeAllViews(); List<String> names = actionNames(); List<View> row = new ArrayList<>();
    for (int i = 0; i < names.size(); i++) { final int k = i;
      row.add(btn(names.get(i), v -> { menuBox.setVisibility(View.GONE); refreshPanel(); reactUntil = System.currentTimeMillis() + 4000; playAction(k); }));
      if (row.size() == 3) { addRow(row.toArray(new View[0])); row.clear(); } }
    if (!row.isEmpty()) addRow(row.toArray(new View[0]));
    refreshPanel();
  }
  private void playAction(int k) {
    stopAction();
    if (k == 0) { spin(); return; }
    if (k == 1) { pet.animate().translationY(-dp(28)).setDuration(180).withEndAction(() -> pet.animate().translationY(0).setDuration(220).start()).start(); return; }
    if (k == 2) { pet.animate().rotation(8).setDuration(120).withEndAction(() -> pet.animate().rotation(-8).setDuration(160).withEndAction(() -> pet.animate().rotation(0).setDuration(120).start()).start()).start(); return; }
    if (!(ch instanceof CustomPets.CustomCh)) return;
    final CustomPets.CustomCh cc = (CustomPets.CustomCh) ch; int idx = k - MOTIONS.length;
    if (idx < 0 || idx >= cc.pack.actions.size()) return;
    final PackCore.Action a = cc.pack.actions.get(idx); acting = true; final int g = ++actGen; pet.setScaleX(1f); h.removeCallbacks(bodyBack);
    if (!a.anim.isEmpty() && Build.VERSION.SDK_INT >= 28) { stopBodyAnim();
      try {
        java.io.File f = CustomPets.file(this, cc.path(a.anim));
        android.graphics.drawable.Drawable d = android.graphics.ImageDecoder.decodeDrawable(android.graphics.ImageDecoder.createSource(f));
        pet.setImageDrawable(d);
        if (d instanceof android.graphics.drawable.AnimatedImageDrawable) { ((android.graphics.drawable.AnimatedImageDrawable) d).start(); animDrawable = d; }
        h.postDelayed(() -> { if (g == actGen) stopAction(); }, 4000); return;
      } catch (Exception e) { acting = false; return; }
    }
    final List<String> frames = new ArrayList<>(a.frames);
    if (frames.isEmpty() && !a.anim.isEmpty()) frames.add(a.anim); // old Android: first frame of the animation
    final long step = 1000L / Math.max(1, a.fps); int loops = Math.max(1, (int) Math.ceil(2000.0 / Math.max(1, frames.size() * step)));
    final int total = Math.min(frames.size() * loops, 240);
    for (int i = 0; i < total; i++) { final String fr = cc.path(frames.get(i % frames.size()));
      h.postDelayed(() -> { if (acting && g == actGen) pet.setImageBitmap(bmpNoCache(fr)); }, i * step); }
    h.postDelayed(() -> { if (g == actGen) stopAction(); }, total * step + 50);
  }
  private Bitmap bmpNoCache(String path) { try (InputStream in = Library.open(this, path)) { return BitmapFactory.decodeStream(in); } catch (Exception e) { return null; } }
  private int actGen = 0;
  private void stopAction() {
    if (!acting) return; acting = false;
    if (animDrawable != null && Build.VERSION.SDK_INT >= 28) try { ((android.graphics.drawable.AnimatedImageDrawable) animDrawable).stop(); } catch (Exception ignored) {}
    animDrawable = null; actGen++; setBody(body);
  }

  /** Random expression or action every 20~60 s (switch "随机轮换表情和动作", default on). Never while she is busy or reacting. */
  private void scheduleIdle() { h.removeCallbacks(idleTick); h.postDelayed(idleTick, RotationCore.idleDelayMs(rnd)); }
  private void idleTickNow() {
    boolean busy = dragging || turning || acting || agent != null || pendingRemote != null || listening || recording
        || bubbleBox.getVisibility() == View.VISIBLE || chatRow.getVisibility() == View.VISIBLE || menuBox.getVisibility() == View.VISIBLE;
    if (st.sp().getBoolean("idle_on", true) && RotationCore.canIdle(busy, System.currentTimeMillis(), reactUntil)) {
      boolean custom = ch instanceof CustomPets.CustomCh;
      int faces = custom ? (((CustomPets.CustomCh) ch).hasExprArt() ? ch.faces : 0) : Math.max(ch.faces, ch.bodies);
      int kind = RotationCore.idlePick(faces, actionNames().size(), rnd);
      if (kind == RotationCore.IDLE_FACE) {
        if (custom) { int f = RotationCore.nextIndex(face, ch.faces, rnd); setFace(f); exprOnBody(f, 6000); }
        else { if (ch.faces > 1) setFace(RotationCore.nextIndex(face, ch.faces, rnd)); if (ch.bodies > 1) setBody(nextUnlockedBody(body)); }
      } else if (kind == RotationCore.IDLE_ACTION) playAction(rnd.nextInt(actionNames().size()));
    }
    scheduleIdle();
  }

  /** Random character rotation ("rot_mode": off / unlock / minutes; "rot_pool": ticked ids, empty = all). Default off. */
  private void scheduleRot() {
    h.removeCallbacks(rotTick);
    if (RotationCore.rotEveryMs(st.sp().getString("rot_mode", "off")) > 0) h.postDelayed(rotTick, 60_000L);
  }
  private void rotTickNow() {
    long every = RotationCore.rotEveryMs(st.sp().getString("rot_mode", "off")), now = System.currentTimeMillis();
    if (every > 0 && RotationCore.due(st.sp().getLong("rot_last", now), now, every) || every > 0 && !st.sp().contains("rot_last")) {
      if (!st.sp().contains("rot_last")) st.sp().edit().putLong("rot_last", now).apply(); else rotateNow();
    }
    scheduleRot();
  }
  private void rotateNow() {
    if (agent != null || chatRow.getVisibility() == View.VISIBLE || dragging || pendingRemote != null) return; // try again next time
    String id = RotationCore.next(Chars.ids(), RotationCore.parseIds(st.sp().getString("rot_pool", "")), ch.id, rnd);
    st.sp().edit().putLong("rot_last", System.currentTimeMillis()).apply();
    if (!id.equals(ch.id)) switchChar(Chars.get(id));
  }

  private void registerScreen() {
    screenRx = new BroadcastReceiver() { @Override public void onReceive(Context c, Intent i) {
      String a = i == null ? "" : String.valueOf(i.getAction());
      if (Intent.ACTION_SCREEN_ON.equals(a) && LockScreen.showOn(PetService.this)) {
        KeyguardManager km = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
        h.postDelayed(() -> { KeyguardManager k2 = (KeyguardManager) getSystemService(KEYGUARD_SERVICE); if (k2 != null && k2.isKeyguardLocked()) LockScreen.show(PetService.this, false); }, 350);
      } else if (Intent.ACTION_USER_PRESENT.equals(a) && "unlock".equals(st.sp().getString("rot_mode", "off"))) rotateNow();
    } };
    IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_ON); f.addAction(Intent.ACTION_USER_PRESENT);
    try { registerReceiver(screenRx, f); } catch (Exception ignored) {}
  }

  // ---------------- panel (bubble + chat + menu) ----------------
  private GradientDrawable round(int color, float r) { GradientDrawable g = new GradientDrawable(); g.setColor(color); g.setCornerRadius(dp(r)); return g; }
  private Button btn(String t, View.OnClickListener l) {
    Button b = new Button(this); b.setText(t); b.setAllCaps(false); b.setTextSize(13); b.setTextColor(Color.parseColor("#33334d"));
    b.setBackground(round(Color.parseColor("#eef0ff"), 14)); b.setMinHeight(0); b.setMinimumHeight(0); b.setMinWidth(0); b.setMinimumWidth(0);
    b.setPadding(dp(10), dp(6), dp(10), dp(6)); b.setOnClickListener(l); return b;
  }

  private void buildPanel() {
    panel = new LinearLayout(this); panel.setOrientation(LinearLayout.VERTICAL);
    panel.setPadding(dp(10), dp(8), dp(10), dp(8)); panel.setBackground(round(Color.argb(245, 255, 255, 255), 16));
    if (Build.VERSION.SDK_INT >= 21) panel.setElevation(dp(6));

    bubbleBox = new LinearLayout(this); bubbleBox.setOrientation(LinearLayout.HORIZONTAL);
    avatar = new ImageView(this); avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
    if (Build.VERSION.SDK_INT >= 21) { avatar.setClipToOutline(true); avatar.setBackground(round(Color.WHITE, 21)); }
    bubbleBox.addView(avatar, new LinearLayout.LayoutParams(dp(42), dp(42)));
    LinearLayout col = new LinearLayout(this); col.setOrientation(LinearLayout.VERTICAL); col.setPadding(dp(8), 0, 0, 0);
    bubName = new TextView(this); bubName.setTextSize(11); bubName.setTextColor(Color.parseColor("#7b6cff"));
    bubText = new TextView(this); bubText.setTextSize(14); bubText.setTextColor(Color.parseColor("#222233")); bubText.setLineSpacing(0, 1.15f);
    bubScroll = new ScrollView(this) { @Override protected void onMeasure(int w, int hs) { super.onMeasure(w, MeasureSpec.makeMeasureSpec(dp(190), MeasureSpec.AT_MOST)); } };
    bubScroll.addView(bubText);
    col.addView(bubName); col.addView(bubScroll);
    bubbleBox.addView(col, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
    bubbleBox.setOnClickListener(v -> { if (chatRow.getVisibility() != View.VISIBLE && aiMode()) openChat(false); });
    panel.addView(bubbleBox);
    actBtn = btn("", v -> {}); actBtn.setVisibility(View.GONE); actBtn.setTextSize(14);
    LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT); alp.topMargin = dp(8); panel.addView(actBtn, alp);

    chatRow = new LinearLayout(this); chatRow.setOrientation(LinearLayout.HORIZONTAL); chatRow.setGravity(Gravity.CENTER_VERTICAL); chatRow.setPadding(0, dp(8), 0, 0);
    mic = btn("🎤", v -> toggleMic());
    input = new EditText(this); input.setHint("说点什么或打字…"); input.setTextSize(14); input.setSingleLine(true);
    input.setImeOptions(EditorInfo.IME_ACTION_SEND); input.setInputType(InputType.TYPE_CLASS_TEXT);
    input.setBackground(round(Color.parseColor("#f4f4fa"), 12)); input.setPadding(dp(8), dp(6), dp(8), dp(6));
    input.setOnEditorActionListener((v, a, e) -> { if (a == EditorInfo.IME_ACTION_SEND || (e != null && e.getKeyCode() == KeyEvent.KEYCODE_ENTER)) { sendInput(); return true; } return false; });
    Button send = btn("发送", v -> sendInput()); Button close = btn("✕", v -> closeChat());
    LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1); ip.setMargins(dp(6), 0, dp(6), 0);
    agentToggle = btn("🤖", v -> setAgentInput(!agentInput));
    chatRow.addView(mic); chatRow.addView(agentToggle); chatRow.addView(input, ip); chatRow.addView(send);
    LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT); cp.setMargins(dp(4), 0, 0, 0);
    chatRow.addView(close, cp);
    chatRow.setVisibility(View.GONE); panel.addView(chatRow);

    agentRow = new LinearLayout(this); agentRow.setOrientation(LinearLayout.HORIZONTAL); agentRow.setPadding(0, dp(8), 0, 0);
    agYes = btn("✅ 确认", v -> answerConfirm(true)); agNo = btn("❌ 取消", v -> answerConfirm(false)); agStop = btn("⏹ 停止代理", v -> { if (agent != null) stopAgent(); else if (remoteActive || McpService.running) disconnectMcp(); else endAgent(); });
    for (Button b0 : new Button[]{agYes, agNo, agStop}) { LinearLayout.LayoutParams lp0 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1); lp0.setMargins(dp(3), 0, dp(3), 0); agentRow.addView(b0, lp0); }
    agentRow.setVisibility(View.GONE); panel.addView(agentRow);

    menuBox = new LinearLayout(this); menuBox.setOrientation(LinearLayout.VERTICAL); menuBox.setVisibility(View.GONE); panel.addView(menuBox);

    panelLp = new WindowManager.LayoutParams(dp(250), WindowManager.LayoutParams.WRAP_CONTENT, overlayType(), 0, PixelFormat.TRANSLUCENT);
    panelLp.gravity = Gravity.TOP | Gravity.START; setPanelFocusable(false);
    panel.setOnTouchListener((v, e) -> { if (e.getActionMasked() == MotionEvent.ACTION_OUTSIDE && menuBox.getVisibility() == View.VISIBLE) { menuBox.setVisibility(View.GONE); refreshPanel(); } return false; });
    setFace(0);
  }

  private void setPanelFocusable(boolean f) {
    int fl = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS;
    if (!f) fl |= WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
    panelLp.flags = fl; panelLp.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING;
    if (panelAdded) try { wm.updateViewLayout(panel, panelLp); } catch (Exception ignored) {}
  }

  private void placePanel() {
    if (!panelAdded) return;
    DisplayMetrics dm = screen(); int pw = petRoot.getWidth(), sw = dm.widthPixels;
    int w = Math.max(dp(190), Math.min(dp(260), sw - pw - dp(8))); panelLp.width = w;
    boolean right = petLp.x + pw / 2 > sw / 2;
    panelLp.x = right ? Math.max(0, petLp.x - w - dp(2)) : Math.min(sw - w, petLp.x + pw + dp(2));
    int ph = panel.getHeight() > 0 ? panel.getHeight() : dp(120);
    panelLp.y = Math.max(dp(24), Math.min(petLp.y + dp(10), dm.heightPixels - ph - dp(40)));
    try { wm.updateViewLayout(panel, panelLp); } catch (Exception ignored) {}
  }
  private void refreshPanel() {
    boolean any = bubbleBox.getVisibility() == View.VISIBLE || chatRow.getVisibility() == View.VISIBLE || menuBox.getVisibility() == View.VISIBLE || agentRow.getVisibility() == View.VISIBLE;
    if (any && !panelAdded) { try { wm.addView(panel, panelLp); panelAdded = true; } catch (Exception ignored) {} h.post(this::placePanel); }
    else if (!any && panelAdded) { try { wm.removeView(panel); } catch (Exception ignored) {} panelAdded = false; }
    else h.post(this::placePanel);
  }

  private void say(String text, int faceIdx, long ms) {
    if (actBtn != null) actBtn.setVisibility(View.GONE);
    if (faceIdx >= 0) setFace(faceIdx);
    bubName.setText(ch.name + (ch.faceNames.length > face ? " · " + ch.faceNames[face] : ""));
    bubText.setText(text); bubScroll.scrollTo(0, 0);
    bubbleBox.setVisibility(View.VISIBLE); refreshPanel();
    h.removeCallbacks(hideBubble); if (ms > 0) h.postDelayed(hideBubble, ms);
    h.removeCallbacks(faceTick); h.postDelayed(faceTick, 6000);
  }
  private void hideBubbleNow() {
    if (chatRow.getVisibility() == View.VISIBLE || listening || recording || agent != null || pendingRemote != null) return;
    bubbleBox.setVisibility(View.GONE); if (actBtn != null) actBtn.setVisibility(View.GONE); refreshPanel();
  }

  private void greet() { Chars.Line l = pick(ch.lines); say(l.text, l.face, 3500); }
  private Chars.Line pick(List<Chars.Line> l) { return l.get(rnd.nextInt(l.size())); }

  // ---------------- gestures ----------------
  private boolean aiMode() { String m = st.chatMode(ch); return Store.M_API.equals(m) || Store.M_FREE.equals(m); }

  private int tapZone = 1;
  private int zoneOf(MotionEvent e) {
    int hh = petRoot != null && petRoot.getHeight() > 0 ? petRoot.getHeight() : dp(st.sizeDp());
    float y = e.getY();
    float r = hh <= 0 ? 0.5f : y / hh;
    if (r < 0.30f) return 0;
    if (r < 0.65f) return 1;
    return 2;
  }

  private void onTap() { onTap(1); }
  private void onTap(int zone) {
    reactUntil = System.currentTimeMillis() + 8000;
    if (listening || recording) { toggleMic(); say("好，不听了～", -1, 1800); return; }
    menuBox.setVisibility(View.GONE);
    if (agent != null) { bubbleBox.setVisibility(View.VISIBLE); agentRow.setVisibility(View.VISIBLE); refreshPanel(); if (!agentAsking) Toast.makeText(this, "代理模式进行中，点「⏹ 停止代理」可以随时停下", Toast.LENGTH_SHORT).show(); else openChat(false); return; }
    if (ch instanceof CustomPets.CustomCh) randomReact(); else zoneReact(zone);
  }

  // ---------------- 聊天前检查：缺什么就说清楚，并给一个能点的按钮 ----------------
  private static final class Problem { final String text, label; final Runnable act; Problem(String t, String l, Runnable a) { text = t; label = l; act = a; } }
  private void sayAction(String text, String label, final Runnable act) {
    say(text, -1, 16000); actBtn.setText(label);
    actBtn.setOnClickListener(v -> { actBtn.setVisibility(View.GONE); try { act.run(); } catch (Exception e) { say("没能打开：" + e.getMessage() + "，请手动到 系统设置 里操作。", -1, 5000); } });
    actBtn.setVisibility(View.VISIBLE); refreshPanel();
  }
  private void sayProblem(Problem p) { sayAction(p.text, p.label, p.act); }
  private void go(Intent i) { try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception e) { say("打不开这个设置页，请手动到 系统设置 里操作。", -1, 4500); } }
  private void installApp(String pkg) {
    for (String u : ChatCore.installUrls(pkg)) { try { startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(u)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return; } catch (Exception ignored) {} }
    String w = Launch.webUrl(pkg); if (w != null) go(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(w)));
  }
  /** null = chat can work right now. Free mode (also used for 「直接打开 App」) needs: accessibility service on and running, plus any installed + logged-in AI app. */
  private Problem chatProblem(final Chars.Ch c) {
    String m = st.chatMode(c);
    if (Store.M_FREE.equals(m)) {
      final Runnable a11y = () -> go(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS));
      if (!Store.a11yOn(this)) return new Problem("聊天要用「免费模式」：先开启无障碍服务「看板娘·免费模式」，我才能去 " + st.appName(c) + " 里替你问。\n（Android 13+ 若提示「受限设置」：先到 应用信息 → 右上角 ⋮ →「允许受限制的设置」）", "去开启无障碍", a11y);
      if (DriveService.instance == null) return new Problem("无障碍服务好像没在运行（可能被系统关掉了）：到无障碍设置里把「看板娘·免费模式」关掉再重新打开。", "去无障碍设置", a11y);
      final String pkg = st.appPkg(c), an = st.appName(c);
      if (!Launch.installed(this, pkg)) return new Problem("免费模式要借一个 AI App 来回答，但手机上没找到 " + an + "。装好并登录 ChatGPT / Gemini / Claude 里任意一个就行。", "去安装 " + an, () -> installApp(pkg));
      return null;
    }
    if (Store.M_API.equals(m)) {
      if (st.apiReady(c) || chatCfg(c) != null) return null;
      return new Problem("「API」模式还没填 API Key。", "去填 Key", () -> go(new Intent(this, SettingsActivity.class)));
    }
    return new Problem("现在是「仅桌宠」模式，不聊天。", "改成免费模式并聊天", () -> { st.setMode(c.id, Store.M_FREE); startChat(); });
  }
  private void firstRunGuide() {
    if (st.sp().getBoolean("guide162", false)) return;
    st.sp().edit().putBoolean("guide162", true).apply();
    Problem p = chatProblem(ch); if (p != null && bubbleBox.getVisibility() != View.VISIBLE && agent == null) sayProblem(p);
  }
  /** v1.4.1 keeps the tunnel off after a restart; just tell her owner (once per version) that it dropped and how to reconnect. */
  private void museStaleNotice() {
    int ver = BuildInfo.code(this);
    if (!st.remoteAllowed() || !st.mcpTunnel() || McpService.running || st.sp().getInt("mcp_stale_ver", 0) == ver || agent != null) return;
    st.sp().edit().putInt("mcp_stale_ver", ver).apply();
    sayAction("🌐 上次开着的 Muse 隧道，因为 App 更新或重启已经断开了（出于安全，不会自己重新打开）。要继续用，请重新连接；网址会变，要把新设置再发给 Muse。", "重新连接 Muse", this::connectMuse);
  }

  /** Start a chat (from the menu 💬). Single tap pokes her; holding 3 s starts voice chat. */
  private void startChat() {
    Problem p = chatProblem(ch); if (p != null) { sayProblem(p); return; }
    openChat(st.micOnTap());
  }


  // ---------------- 分区触摸 + 好感度 ----------------
  private TextView heartView; private boolean heartAdded = false; private WindowManager.LayoutParams heartLp;
  private final String[] HEAD_LOW = {
    "……别、别摸头。本座的发冠不是给你碰的。",
    "放肆……不过，手法倒还算轻。",
    "哼，凡人的手，竟也敢落到本座头上。"
  };
  private final String[] HEAD_HIGH = {
    "……再摸一会儿也无妨。只许你。",
    "嗯。这样轻轻的，倒也不讨厌。",
    "你的手很暖。本座记下了。"
  };
  private final String[] BODY_LOW = {
    "有事便说，不必动手动脚。",
    "戳本座作甚？",
    "衣袖都让你碰乱了。"
  };
  private final String[] BODY_HIGH = {
    "又来闹我？……那就陪你玩一会儿。",
    "靠近些也没关系。",
    "你一碰，本座便知道是你。"
  };
  private final String[] LEG_LOW = {
    "看哪里呢。再往下，休怪本座不客气。",
    "哼，登徒子。",
    "腿也是你能随便点的？"
  };
  private final String[] LEG_HIGH = {
    "……就知道你会点这里。坏。",
    "哼，这次便饶你。下不为例。",
    "别得意。本座只是懒得躲。"
  };

  private String pickLine(String[] low, String[] high) {
    String[] pool = Bond.level(this) >= 3 ? high : low;
    String t = pool[rnd.nextInt(pool.length)];
    if (t.equals(lastLine) && pool.length > 1) t = pool[(java.util.Arrays.asList(pool).indexOf(t) + 1) % pool.length];
    lastLine = t;
    return t;
  }

  private void zoneReact(int zone) {
    long now = System.currentTimeMillis(); tapTimes.add(now); while (tapTimes.size() > 12) tapTimes.remove(0);
    boolean rapid = Tease.rapid(tapTimes, now, 5000, 4);
    reactUntil = now + 9000; stopAction();
    int before = Bond.level(this);
    int gain = zone == 0 ? 2 : 1;
    int pts = Bond.add(this, gain);
    int after = Bond.levelOf(pts);
    String text;
    int pose;
    if (zone == 0) {
      text = rapid ? Tease.pick(ch.id, true, lastLine, rnd).text : pickLine(HEAD_LOW, HEAD_HIGH);
      pose = pickUnlocked(new int[]{1, 3}, Bond.idlePose()); // side blink / front
      bounceHead();
    } else if (zone == 2) {
      text = rapid ? Tease.pick(ch.id, true, lastLine, rnd).text : pickLine(LEG_LOW, LEG_HIGH);
      pose = pickUnlocked(new int[]{0, 6, 8, 5, 1, 3}, Bond.idlePose());
      hopLegs();
    } else {
      text = rapid ? Tease.pick(ch.id, true, lastLine, rnd).text : pickLine(BODY_LOW, BODY_HIGH);
      pose = pickUnlocked(new int[]{2, 3, 5, 4}, Bond.idlePose());
      squashBody();
    }
    setBody(pose);
    if (after > before) {
      text = "好感度提升！Lv." + after + " " + Bond.levelName(after) + " ✨\n" + text;
      if (pts >= 100 && before < 5) text += "\n已解锁隐藏换装与姿势";
    }
    say(text, -1, after > before ? 6500 : 4200);
    floatHeart(gain);
  }

  private void bounceHead() {
    if (pet == null) return;
    pet.animate().cancel();
    pet.setPivotX(pet.getWidth() / 2f); pet.setPivotY(pet.getHeight() * 0.2f);
    pet.animate().scaleX(1.04f).scaleY(0.96f).rotation(6f).setDuration(120)
      .withEndAction(() -> pet.animate().scaleX(1f).scaleY(1f).rotation(-4f).setDuration(140)
        .withEndAction(() -> pet.animate().rotation(0f).setDuration(120).start()).start()).start();
  }
  private void squashBody() {
    if (pet == null) return;
    pet.animate().cancel();
    pet.setPivotX(pet.getWidth() / 2f); pet.setPivotY(pet.getHeight());
    pet.animate().scaleX(1.08f).scaleY(0.90f).setDuration(110)
      .withEndAction(() -> pet.animate().scaleX(0.96f).scaleY(1.06f).setDuration(120)
        .withEndAction(() -> pet.animate().scaleX(1f).scaleY(1f).setDuration(120).start()).start()).start();
  }
  private void hopLegs() {
    if (pet == null) return;
    pet.animate().cancel();
    pet.animate().translationY(-dp(16)).setDuration(120)
      .withEndAction(() -> pet.animate().translationY(0f).setDuration(160).start()).start();
  }

  private void floatHeart(int gain) {
    try {
      if (heartView == null) {
        heartView = new TextView(this);
        heartView.setTextSize(18);
        heartView.setTextColor(Color.parseColor("#ff4f8b"));
        heartView.setShadowLayer(4f, 0f, 1f, Color.WHITE);
        heartLp = new WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT);
        heartLp.gravity = Gravity.TOP | Gravity.START;
      }
      heartView.animate().cancel();
      heartView.setText("+" + gain + " ♥");
      heartView.setAlpha(1f); heartView.setTranslationY(0f);
      int pw = petRoot.getWidth() > 0 ? petRoot.getWidth() : dp(80);
      heartLp.x = petLp.x + pw / 2 - dp(18);
      heartLp.y = Math.max(0, petLp.y - dp(8));
      if (!heartAdded) { wm.addView(heartView, heartLp); heartAdded = true; }
      else wm.updateViewLayout(heartView, heartLp);
      heartView.setVisibility(View.VISIBLE);
      heartView.animate().translationY(-dp(42)).alpha(0f).setDuration(900).withEndAction(() -> {
        if (heartView != null) heartView.setVisibility(View.GONE);
      }).start();
    } catch (Exception ignored) {}
  }

  // ---------------- 单击：随机换一个表情或动作 ----------------
  private int lastReact = -1; private String lastLine = null; private final List<Long> tapTimes = new ArrayList<>();
  private int faceByName(String mood) {
    for (int i = 0; i < ch.faceNames.length && i < ch.faces; i++) if (ch.faceNames[i].contains(mood) || mood.contains(ch.faceNames[i])) return i;
    return -1;
  }
  /** 单击 = 调戏：random expression or action (never the same twice in a row) plus a short line in her own voice (never the same twice in a row). */
  private void randomReact() {
    long now = System.currentTimeMillis(); tapTimes.add(now); while (tapTimes.size() > 12) tapTimes.remove(0);
    boolean rapid = Tease.rapid(tapTimes, now, 5000, 4);
    boolean custom = ch instanceof CustomPets.CustomCh;
    int exprs = custom ? (((CustomPets.CustomCh) ch).hasExprArt() ? ch.faces : 0) : (ch.faces > 1 ? ch.faces : 0);
    int acts = actionNames().size() - 1; // minus 转一圈, it takes too long for a poke
    int k = RotationCore.tapPick(exprs, acts, lastReact, rnd);
    reactUntil = now + 9000; stopAction();
    String text; String mood = "";
    if (custom) { // her own lines are her personality
      List<Chars.Line> pool = new ArrayList<>(); for (Chars.Line x : ch.lines) if (!x.text.equals(lastLine)) pool.add(x);
      Chars.Line l = pool.isEmpty() ? pick(ch.lines) : pick(pool); text = l.text; mood = l.mood;
    } else { Tease.Line l = Tease.pick(ch.id, rapid, lastLine, rnd); text = l.text; mood = l.mood; }
    lastLine = text;
    int f = -1;
    if (k >= 0) {
      lastReact = k;
      if (k < exprs) { f = k; if (custom) exprOnBody(k, 5000); else if (ch.bodies > 1) setBody(nextUnlockedBody(body)); }
      else playAction(1 + (k - exprs));
    }
    if (f < 0) f = faceByName(mood);
    say(text, f, 4500);
  }

  // ---------------- 晃动：振动 + 头晕 ----------------
  private ShakeCore shake; private boolean shaking = false, shakeHadVib = false; private long lastPulse = 0; private String lastDizzy = null;
  private final Runnable shakeEnd = this::shakeEndNow;
  /** v1.6.4: only the in-app switch and "Do Not Disturb: total silence" block vibration (silent mode / touch-feedback off no longer do). */
  private boolean vibAllowed() {
    if (!st.sp().getBoolean("shake_vib", true)) return false;
    try {
      android.app.NotificationManager nm = (android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE);
      if (nm != null && Build.VERSION.SDK_INT >= 23 && nm.getCurrentInterruptionFilter() == android.app.NotificationManager.INTERRUPTION_FILTER_NONE) return false;
    } catch (Exception ignored) {}
    return true;
  }
  /** Strong pulse that ROMs don't treat as touch feedback. */
  @SuppressWarnings("deprecation")
  static void vibrateStrong(android.content.Context c, long ms) {
    try {
      Vibrator v = (Vibrator) c.getSystemService(VIBRATOR_SERVICE); if (v == null || !v.hasVibrator()) return;
      if (Build.VERSION.SDK_INT >= 33) v.vibrate(VibrationEffect.createOneShot(ms, 255), new android.os.VibrationAttributes.Builder().setUsage(android.os.VibrationAttributes.USAGE_ALARM).build());
      else if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createOneShot(ms, 255), new android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_ALARM).setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
      else v.vibrate(ms);
    } catch (Exception e) {
      try { Vibrator v = (Vibrator) c.getSystemService(VIBRATOR_SERVICE); if (v != null && Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE)); } catch (Exception ignored) {}
    }
  }
  private void pulse() {
    long now = System.currentTimeMillis(); if (now - lastPulse < 110) return; lastPulse = now;
    if (!vibAllowed()) return;
    vibrateStrong(this, 70);
    shakeHadVib = true;
  }
  private void shakeFeed(MotionEvent e) {
    if (shake == null) shake = new ShakeCore(dp(12));
    if (shake.feed(e.getRawX(), e.getRawY(), System.currentTimeMillis())) { shaking = true; pulse(); h.removeCallbacks(shakeEnd); h.postDelayed(shakeEnd, 700); }
  }
  private void shakeEndNow() {
    h.removeCallbacks(shakeEnd);
    boolean was = shaking; shaking = false; if (shake != null) shake.reset();
    if (!was) return;
    reactUntil = System.currentTimeMillis() + 9000; stopAction();
    Tease.Line l = Tease.dizzy(ch.id, lastDizzy, rnd); lastDizzy = l.text;
    int f = faceByName("惊讶"); if (f < 0) f = faceByName(l.mood);
    pet.animate().rotation(-14).setDuration(110).withEndAction(() -> pet.animate().rotation(14).setDuration(160).withEndAction(() -> pet.animate().rotation(-7).setDuration(140).withEndAction(() -> pet.animate().rotation(0).setDuration(120).start()).start()).start()).start();
    say(l.text, f, 4500);
  }

  // ---------------- 按住 3 秒：语音聊天 ----------------
  /** The character whose API settings / key chat will use: her own, else the first one that has a key. */
  private Chars.Ch chatCfg(Chars.Ch c) { if (st.apiReady(c)) return c; for (Chars.Ch x : Chars.ALL) if (st.hasKey(x)) return x; return null; }
  private void startVoiceChat() {
    reactUntil = System.currentTimeMillis() + 15000;
    if (listening || recording) { toggleMic(); return; }
    if (agent != null) { say("代理模式还在进行中，先停下再聊吧～", -1, 3000); return; }
    Problem p = chatProblem(ch); if (p != null) { sayProblem(p); return; }
    startListening();
  }
  /** Result from the system voice-input screen (VoiceInputActivity). Empty = nothing heard / cancelled. */
  public void voiceResult(String t) {
    h.post(() -> { sysVoice = false; if (t == null || t.isEmpty()) say("没听清～按住我 3 秒再说一次吧。", -1, 3500); else { input.setText(""); send(t); } });
  }
  private boolean sysVoice = false;

  // ---------------- 按住 3 秒打开 App（现在放在长按菜单里） ----------------
  static final long HOLD_MS = 3000;
  private HoldRing ring; private android.animation.ValueAnimator holdAnim; private boolean holdFired = false; private TextView holdHint;
  static final class HoldRing extends View {
    float p = 0; final android.graphics.Paint pa = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG), bg = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
    HoldRing(Context c) { super(c); float d = c.getResources().getDisplayMetrics().density; pa.setStyle(android.graphics.Paint.Style.STROKE); pa.setStrokeWidth(5 * d); pa.setColor(0xFF7B6CFF); pa.setStrokeCap(android.graphics.Paint.Cap.ROUND);
      bg.setStyle(android.graphics.Paint.Style.STROKE); bg.setStrokeWidth(5 * d); bg.setColor(0x33FFFFFF); setVisibility(GONE); }
    @Override protected void onDraw(android.graphics.Canvas c) {
      float m = pa.getStrokeWidth(), sz = Math.min(getWidth(), getHeight()) - m * 2; if (sz <= 0) return;
      float l = (getWidth() - sz) / 2f, t = (getHeight() - sz) / 2f; android.graphics.RectF r = new android.graphics.RectF(l, t, l + sz, t + sz);
      c.drawArc(r, 0, 360, false, bg); c.drawArc(r, -90, 360f * p, false, pa);
    }
  }
  private boolean holdTargetOk() { return agent == null; }
  private void holdStart() {
    holdCancel(); holdFired = false; if (!holdTargetOk()) return;
    holdAnim = android.animation.ValueAnimator.ofFloat(0f, 1f); holdAnim.setDuration(HOLD_MS); holdAnim.setInterpolator(new android.view.animation.LinearInterpolator());
    holdAnim.addUpdateListener(a -> {
      float v = (float) a.getAnimatedValue(); ring.p = v; ring.setVisibility(v > 0.15f ? View.VISIBLE : View.GONE); ring.invalidate();
      if (holdHint != null && menuBox.getVisibility() == View.VISIBLE) holdHint.setText("继续按住 " + (int) Math.ceil((1 - v) * HOLD_MS / 1000.0) + " 秒开始语音聊天…（拖动或松手取消）");
    });
    holdAnim.addListener(new android.animation.AnimatorListenerAdapter() {
      boolean cancelled = false;
      @Override public void onAnimationCancel(android.animation.Animator a) { cancelled = true; }
      @Override public void onAnimationEnd(android.animation.Animator a) { if (cancelled) return; ring.setVisibility(View.GONE); holdFired = true; holdDone(); }
    });
    holdAnim.start();
  }
  private void holdCancel() {
    if (holdAnim != null) { android.animation.ValueAnimator a = holdAnim; holdAnim = null; a.cancel(); }
    if (ring != null) ring.setVisibility(View.GONE);
  }
  private void holdDone() { holdAnim = null; menuBox.setVisibility(View.GONE); refreshPanel(); startVoiceChat(); }

  /** Opens this character's official app, or its web page if the app isn't installed / can't start. Says what happened. */
  private void openCharApp() {
    reactUntil = System.currentTimeMillis() + 8000;
    if (ch.app.isEmpty()) { say(ch.name + " 没有对应的官方 App 哦～", -1, 3500); return; }
    String pkg = ch.app, an = ch.appName; // her own app (the menu item is only shown when she has one)
    boolean had = Launch.installed(this, pkg);
    int r = Launch.openOrWeb(this, pkg, st.sp().getBoolean("voiceEntry", false));
    if (r == Launch.OPENED_APP) say("帮你打开 " + an + " 啦～", -1, 2500);
    else if (r == Launch.OPENED_WEB) say((had ? "打不开 " + an + " App，" : "手机上没装 " + an + " App，") + "帮你打开网页版啦～", -1, 3500);
    else say("打不开 " + an + "…" + (had ? "系统可能不让桌宠从后台弹出界面：到 系统设置 → 应用 → 看板娘 → 权限，打开「后台弹出界面」。" : "也没有网页版，先去应用商店装一个吧。"), -1, 7000);
  }

  private void nextExpression() {
    Chars.Line l = pick(ch.lines);
    reactUntil = System.currentTimeMillis() + 8000; stopAction();
    if (ch.faces > 1) { int f = l.face; if (f == face) f = (face + 1 + rnd.nextInt(ch.faces - 1)) % ch.faces; l = lineFor(f, l); setFace(f); exprOnBody(f, 6000); }
    if (ch.bodies > 1 && !(ch instanceof CustomPets.CustomCh)) setBody(nextUnlockedBody(body));
    say(l.text, -1, 4000);
  }
  private Chars.Line lineFor(int f, Chars.Line fallback) {
    List<Chars.Line> c = new ArrayList<>(); for (Chars.Line x : ch.lines) if (x.face == f) c.add(x);
    return c.isEmpty() ? fallback : pick(c);
  }

  private void showMenu() {
    menuBox.removeAllViews(); closeChatSilently();
    addRow(btn("💬 聊天", v -> { menuBox.setVisibility(View.GONE); onTapChat(); }), Chars.ALL.size() > 1 ? btn("👗 换角色", v -> charMenu()) : btn("✨ 换动作", v -> { menuBox.setVisibility(View.GONE); refreshPanel(); randomReact(); }));
    addRow(btn(agent != null ? "⏹ 停止代理模式" : "🤖 代理模式（帮你操作）", v -> { menuBox.setVisibility(View.GONE); refreshPanel(); if (agent != null) stopAgent(); else if (!RemoteGate.on(this)) say(REMOTE_OFF_HINT, faceFor("sad"), 6000); else startAgentInput(); }));
    if (!RemoteGate.on(this)) { /* 远程助手总开关关闭：不显示连接 Muse 入口 */ }
    else if (McpService.tunnelWanted()) addRow(btn("📋 复制 Muse 设置", v -> { menuBox.setVisibility(View.GONE); refreshPanel(); copyMuseSetup(); }), btn("⛔ 断开隧道", v -> { menuBox.setVisibility(View.GONE); refreshPanel(); McpService.disconnectTunnel(this); say("🌐 已断开 Muse 隧道，公网再也连不到这台手机了。", faceFor("sad"), 4000); }));
    else addRow(btn("🌐 连接 Muse（免费隧道）", v -> { menuBox.setVisibility(View.GONE); refreshPanel(); connectMuse(); }));
    addRow(btn("📏 大小", v -> sizeMenu()), btn("🔄 转一圈", v -> { menuBox.setVisibility(View.GONE); refreshPanel(); spin(); }), btn("🎬 动作", v -> actionMenu()));
    addRow(btn("⚙️ 设置", v -> { menuBox.setVisibility(View.GONE); refreshPanel(); startActivity(new Intent(this, SettingsActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }),
        btn("🙈 隐藏", v -> stopSelf()));
    if (!ch.app.isEmpty()) addRow(btn("📱 打开 " + ch.appName, v -> { menuBox.setVisibility(View.GONE); refreshPanel(); openCharApp(); }));
    addRow(btn("🐞 调试：导出当前界面节点", v -> { menuBox.setVisibility(View.GONE); refreshPanel(); dumpNodes(); }));
    holdHint = null;
    { holdHint = new TextView(this); holdHint.setTextSize(11); holdHint.setTextColor(Color.parseColor("#7b6cff")); holdHint.setPadding(dp(4), dp(4), dp(4), 0);
      holdHint.setText("按住她 3 秒可以和她语音聊天"); menuBox.addView(holdHint); }
    menuBox.setVisibility(View.VISIBLE); refreshPanel();
  }
  private void onTapChat() {
    startChat();
  }
  private void addRow(View... vs) {
    LinearLayout r = new LinearLayout(this); r.setOrientation(LinearLayout.HORIZONTAL);
    for (View v : vs) { LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1); lp.setMargins(dp(3), dp(3), dp(3), dp(3)); r.addView(v, lp); }
    menuBox.addView(r);
  }
  private void charMenu() {
    menuBox.removeAllViews();
    List<View> row = new ArrayList<>();
    for (Chars.Ch c : Chars.ALL) {
      row.add(btn(c.name, v -> { switchChar(c); menuBox.setVisibility(View.GONE); refreshPanel(); }));
      if (row.size() == 2) { addRow(row.toArray(new View[0])); row.clear(); }
    }
    if (!row.isEmpty()) addRow(row.toArray(new View[0]));
    addRow(btn("🎨 自定义角色…", v -> { menuBox.setVisibility(View.GONE); refreshPanel(); startActivity(new Intent(this, CustomPetsActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }));
    refreshPanel();
  }
  private void sizeMenu() {
    menuBox.removeAllViews();
    addRow(btn("小", v -> setSize(110)), btn("中", v -> setSize(150)), btn("大", v -> setSize(200)));
    refreshPanel();
  }
  private void setSize(int d) { st.setSize(d); applySize(); menuBox.setVisibility(View.GONE); refreshPanel(); }
  private void switchChar(Chars.Ch c) {
    stopAction(); lastReact = -1; ch = c; st.setChar(c.id); body = (c instanceof CustomPets.CustomCh) ? 0 : Bond.idlePose(); setBody(body); setFace(0); schedulePose(); scheduleIdle();
    h.postDelayed(() -> greet(), 200);
  }
  private String turnPath(int i) {
    if (ch instanceof CustomPets.CustomCh || !"blue".equals(ch.id)) return ch.turn(i);
    if (Bond.hiddenUnlocked(this)) return "c/blue_t" + i + ".webp";
    return "c/blue_tm" + i + ".webp";
  }

  private void spin() {
    stopAction(); reactUntil = System.currentTimeMillis() + 4000;
    if (ch.turns == 0) { // no turnaround art: just mirror flip
      pet.animate().scaleX(-1f).setDuration(250).withEndAction(() -> pet.animate().scaleX(1f).setDuration(250).start()).start(); return;
    }
    turning = true; final int n = ch.turns * 2 + 1;
    for (int k = 0; k < n; k++) { final int fr = k % ch.turns; final boolean last = k == n - 1;
      h.postDelayed(() -> { if (last) { turning = false; setBody(body); } else pet.setImageBitmap(bmp(turnPath(fr))); }, k * 170L); }
  }
  private void dumpNodes() {
    DriveService d = DriveService.instance;
    if (d == null) { say("导出节点需要先开启无障碍「看板娘·免费模式」。先打开 ChatGPT/Gemini，再长按我选这个。", -1, 5500); return; }
    String where = d.dump(); say("已导出当前界面节点到：" + where + "\n把这个文件发给开发者就能帮你修识别～", -1, 7000);
  }

  // ---------------- chat ----------------
  private void openChat(boolean startMic) {
    menuBox.setVisibility(View.GONE); chatRow.setVisibility(View.VISIBLE);
    if (bubbleBox.getVisibility() != View.VISIBLE) say("我在听～说话或者打字都行。", -1, 0);
    setPanelFocusable(true); refreshPanel();
    if (startMic) h.postDelayed(this::startListening, 250);
  }
  private void closeChatSilently() { if (chatRow.getVisibility() == View.VISIBLE) { stopListening(); chatRow.setVisibility(View.GONE); setPanelFocusable(false); hideKeyboard(); } }
  private void closeChat() { closeChatSilently(); h.removeCallbacks(hideBubble); h.postDelayed(hideBubble, 1500); refreshPanel(); }
  private void hideKeyboard() { try { ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(input.getWindowToken(), 0); } catch (Exception ignored) {} }

  private void sendInput() { String t = input.getText().toString().trim(); if (t.isEmpty()) return; input.setText(""); stopListening(); send(t); }

  private void send(String text) {
    hideKeyboard(); if (tts != null) tts.stop();
    if (agent != null && agentAsking) {
      agentAsking = false; Agent a = agent; closeChatSilently(); agentRow.setVisibility(View.VISIBLE);
      say("「" + text + "」收到～继续干活", -1, 0); a.answer(text); return;
    }
    if (agent != null) { say("代理模式还在进行中，先点「⏹ 停止代理」再聊吧～", -1, 0); return; }
    String goal = null;
    if (agentInput) goal = text;
    else for (String pre : new String[]{"/代理", "代理：", "代理:", "/agent"}) if (text.startsWith(pre)) { goal = text.substring(pre.length()).trim(); break; }
    if (goal != null) { if (goal.isEmpty()) { setAgentInput(true); return; } startAgent(goal); return; }
    final Chars.Ch c = ch; String m = st.chatMode(c);
    List<Ai.Msg> hist = history.get(c.id); if (hist == null) { hist = st.loadHistory(c.id); history.put(c.id, hist); }
    hist.add(new Ai.Msg("user", text)); while (hist.size() > 10) hist.remove(0);
    final List<Ai.Msg> snapshot = new ArrayList<>(hist);
    say("「" + text + "」\n" + c.name + " 思考中…", -1, 0);
    if (Store.M_FREE.equals(m)) {
      DriveService d = DriveService.instance;
      if (d == null) { Problem pr = chatProblem(c); if (pr != null) sayProblem(pr); else say("无障碍服务没在运行，免费模式用不了。", -1, 5000); return; }
      String prompt = text;
      if (!personaSent.contains(c.id)) prompt = "（请扮演「" + c.name + "」——一个可爱的二次元看板娘，用简短口语化的简体中文回答，1~3 句，不要用 Markdown 和列表。）\n" + text;
      final String fp = prompt;
      chatRow.setVisibility(View.GONE); setPanelFocusable(false); refreshPanel();
      d.ask(st.appPkg(c), fp, st.freeform(), new DriveService.Cb() {
        @Override public void progress(String s) { say("「" + text + "」\n" + s, -1, 0); }
        @Override public void done(String reply) { personaSent.add(c.id); Ai.Reply r = Ai.parse(reply, c); r.face = -1; r.pose = -1; addAssistant(c, r.text); applyReply(c, r); }
        @Override public void fail(String msg) { final String pk = st.appPkg(c), an = st.appName(c); sayAction("😣 " + msg, "打开 " + an + " 看看", () -> Launch.openOrWeb(PetService.this, pk, false)); }
      });
      return;
    }
    io.execute(() -> {
      final Chars.Ch cfg = chatCfg(c) == null ? c : chatCfg(c);
      try { Ai.Reply r = Ai.chat(st, c, cfg, snapshot); h.post(() -> { addAssistant(c, r.text); applyReply(c, r); }); }
      catch (final Exception e) { h.post(() -> say("😣 连不上 AI：" + friendly(e), -1, 8000)); }
    });
  }
  private String friendly(Exception e) {
    String m = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
    if (e instanceof java.net.UnknownHostException) return "网络不通或域名无法解析（国内可能需要代理或中转地址）";
    if (e instanceof java.net.SocketTimeoutException) return "请求超时，稍后再试";
    return m;
  }
  private void addAssistant(Chars.Ch c, String t) { List<Ai.Msg> hl = history.get(c.id); if (hl != null) { hl.add(new Ai.Msg("assistant", t)); while (hl.size() > 10) hl.remove(0); st.saveHistory(c.id, hl); } }
  private void applyReply(Chars.Ch c, Ai.Reply r) {
    if (c != ch) return;
    if (r.pose >= 0) setBody(r.pose);
    if (r.face < 0 && ch.faces > 1) r.face = rnd.nextInt(ch.faces);
    reactUntil = System.currentTimeMillis() + 8000; stopAction(); if (r.face >= 0) exprOnBody(r.face, 8000);
    say(r.text, r.face, Math.max(7000, r.text.length() * 260L));
    if (st.tts() && ttsReady) tts.speak(r.text.replaceAll("[\\p{So}\\p{Cn}]", ""), TextToSpeech.QUEUE_FLUSH, null, "r");
  }

  // ---------------- 代理模式（操控手机） ----------------
  private String agentBlocker() {
    if (!Store.a11yOn(this) || DriveService.instance == null) return "代理模式要先开启无障碍服务：长按我 → 设置 → 打开「看板娘·免费模式」。";
    if (Store.AG_MUSE_APP.equals(st.agProv())) { if (!Launch.installed(this, st.musePkg())) return "代理模式选的是「Muse App」，但没检测到 Muse App（" + st.musePkg() + "）。先安装并登录它。"; }
    else if (!st.agHasKey()) return "还没设置代理模式大脑的 API Key～长按我 → ⚙️ 设置 →「代理模式大脑」，默认用 Muse（Meta）。";
    return null;
  }
  private void setAgentInput(boolean on) {
    if (on && !RemoteGate.on(this)) { agentInput = false; say(REMOTE_OFF_HINT, faceFor("sad"), 6000); return; }
    agentInput = on;
    if (agentToggle != null) { agentToggle.setText(on ? "🤖✓" : "🤖"); agentToggle.setBackground(round(Color.parseColor(on ? "#d9d3ff" : "#eef0ff"), 14)); }
    if (input != null) input.setHint(on ? "让我帮你操作手机…" : "说点什么或打字…");
    if (on) {
      String b = agentBlocker(); if (b != null) { agentInput = false; setAgentInput(false); say(b, faceFor("sad"), 6000); return; }
      say("🤖 代理模式：告诉我要在手机上做什么，比如「打开设置把亮度调低」「在 Chrome 搜索今天天气」。", faceFor("happy"), 0);
    }
  }
  private void startAgentInput() {
    if (!RemoteGate.on(this)) { say(REMOTE_OFF_HINT, faceFor("sad"), 6000); return; }
    String b = agentBlocker(); if (b != null) { say(b, faceFor("sad"), 6000); return; }
    openChat(false); setAgentInput(true);
    if (st.micOnTap()) h.postDelayed(this::startListening, 250);
  }
  private void startAgent(String goal) {
    if (!RemoteGate.on(this)) { say(REMOTE_OFF_HINT, faceFor("sad"), 6000); return; }
    String b = agentBlocker(); if (b != null) { say(b, faceFor("sad"), 6000); return; }
    DriveService d = DriveService.instance;
    if (d != null && d.isBusy()) { say("免费模式还在处理上一条，稍等一下～", -1, 4000); return; }
    setAgentInput(false); closeChatSilently();
    agStop.setText("⏹ 停止代理");
    agYes.setVisibility(View.GONE); agNo.setVisibility(View.GONE); agStop.setVisibility(View.VISIBLE); agentRow.setVisibility(View.VISIBLE);
    say("🤖 好的，开始：「" + goal + "」", faceFor("happy"), 0);
    final Agent a = new Agent(st, ch, goal, new Agent.Ui() {
      @Override public void step(String t, String mood) { if (agent != null) say("🤖 " + t, faceFor(mood), 0); }
      @Override public void confirm(String q) {
        if (agent == null) return;
        say(q, faceFor("ask"), 0); agYes.setVisibility(View.VISIBLE); agNo.setVisibility(View.VISIBLE); agentRow.setVisibility(View.VISIBLE); refreshPanel();
        if (st.tts() && ttsReady) tts.speak("这一步需要你确认", TextToSpeech.QUEUE_FLUSH, null, "c");
      }
      @Override public void ask(String q) {
        if (agent == null) return;
        agentAsking = true; say("🤖 " + q + "\n（在下面输入或说出你的回答）", faceFor("ask"), 0); openChat(false);
      }
      @Override public void finished(String summary, boolean ok) { endAgent(); say((ok ? "✅ " : "") + summary, faceFor(ok ? "happy" : "sad"), Math.max(8000, summary.length() * 260L));
        if (st.tts() && ttsReady) tts.speak(summary.replaceAll("[\\p{So}\\p{Cn}]", ""), TextToSpeech.QUEUE_FLUSH, null, "f"); }
    });
    agent = a;
    Thread t = new Thread(a, "agent"); t.setDaemon(true); t.start();
  }
  private void answerConfirm(boolean ok) {
    agYes.setVisibility(View.GONE); agNo.setVisibility(View.GONE); refreshPanel();
    ConfirmCb pc = pendingRemote;
    if (pc != null) { pendingRemote = null; say(ok ? "好，允许这一步～" : "好，拒绝了这一步。", -1, 0); pc.done(ok); return; }
    Agent a = agent; if (a != null) { say(ok ? "好，继续～" : "好，这步不做了。", -1, 0); a.confirm(ok); }
  }
  private void stopAgent() {
    Agent a = agent; endAgent(); if (a != null) a.cancel();
    say("好的，已经停下啦～", faceFor("sad"), 4000);
  }
  private void endAgent() {
    agent = null; agentAsking = false;
    agYes.setVisibility(View.GONE); agNo.setVisibility(View.GONE); agentRow.setVisibility(View.GONE);
    if (chatRow.getVisibility() == View.VISIBLE) closeChatSilently();
    overlayMode(0); refreshPanel();
  }
  private int faceFor(String mood) {
    if (ch.faces <= 1) return 0;
    String[] want = "happy".equals(mood) ? new String[]{"开心", "微笑", "浅笑", "大笑"} : "sad".equals(mood) ? new String[]{"委屈", "生气", "嘟嘴", "惊讶"}
        : "ask".equals(mood) ? new String[]{"惊讶", "害羞"} : null;
    if (want != null) for (String w : want) for (int i = 0; i < ch.faceNames.length && i < ch.faces; i++) if (ch.faceNames[i].contains(w)) return i;
    return (face + 1) % ch.faces;
  }
  /** Called by DriveService on its worker thread around gestures / screenshots. */
  private void overlayModeSync(int mode) {
    if (Looper.myLooper() == Looper.getMainLooper()) { overlayMode(mode); return; }
    final java.util.concurrent.CountDownLatch l = new java.util.concurrent.CountDownLatch(1);
    h.post(() -> { try { overlayMode(mode); } finally { l.countDown(); } });
    try { l.await(1, java.util.concurrent.TimeUnit.SECONDS); } catch (InterruptedException ignored) {}
  }
  private void overlayMode(int mode) {
    int nt = WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
    try {
      petLp.flags = mode >= 1 ? petLp.flags | nt : petLp.flags & ~nt; petRoot.setVisibility(mode == 2 ? View.INVISIBLE : View.VISIBLE); wm.updateViewLayout(petRoot, petLp);
    } catch (Exception ignored) {}
    if (panelAdded) try {
      panelLp.flags = mode >= 1 ? panelLp.flags | nt : panelLp.flags & ~nt; panel.setVisibility(mode == 2 ? View.INVISIBLE : View.VISIBLE); wm.updateViewLayout(panel, panelLp);
    } catch (Exception ignored) {}
  }

  static final String REMOTE_OFF_HINT = "🔒 远程助手默认关闭。要用的话：长按我 → ⚙️ 设置 → 打开「允许远程助手（默认关闭）」，按提示完成 3 次确认。";
  public void stopAgentForGate() { h.post(() -> { if (agent != null) stopAgent(); }); }
  public void openSettingsForRemote() {
    startActivity(new Intent(this, SettingsActivity.class).putExtra("remote", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
  }

  // ---------------- MCP 远程控制（给 Muse 等 AI 用） ----------------
  public boolean agentRunning() { return agent != null; }
  /** Called from an MCP worker thread; blocks until the user taps 确认/取消 or the timeout passes. */
  public boolean remoteConfirm(String q, long timeoutMs) {
    final java.util.concurrent.CountDownLatch l = new java.util.concurrent.CountDownLatch(1);
    final boolean[] res = {false};
    h.post(() -> {
      ConfirmCb old = pendingRemote; if (old != null) old.done(false);
      pendingRemote = ok -> { res[0] = ok; l.countDown(); };
      remoteActive = true; h.removeCallbacks(remoteIdle);
      say(q, faceFor("ask"), 0);
      agStop.setText("⏹ 断开 MCP"); agYes.setVisibility(View.VISIBLE); agNo.setVisibility(View.VISIBLE); agStop.setVisibility(View.VISIBLE);
      agentRow.setVisibility(View.VISIBLE); refreshPanel();
      if (st.tts() && ttsReady) tts.speak("有一步需要你确认", TextToSpeech.QUEUE_FLUSH, null, "rc");
    });
    boolean got = false;
    try { got = l.await(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS); } catch (InterruptedException ignored) {}
    if (!got) h.post(() -> { if (pendingRemote != null) { pendingRemote = null; agYes.setVisibility(View.GONE); agNo.setVisibility(View.GONE); say("⌛ 超时没确认，已拒绝那一步。", faceFor("sad"), 0); refreshPanel(); } });
    if (got) h.post(() -> h.postDelayed(remoteIdle, 20000));
    return got && res[0];
  }
  public void remoteSay(String text, String expr) {
    h.post(() -> {
      String mood = expr == null ? "" : expr.toLowerCase(Locale.ROOT);
      int f = mood.isEmpty() ? -1 : faceFor(mood);
      if (!mood.isEmpty()) for (int i = 0; i < ch.faceNames.length && i < ch.faces; i++) if (ch.faceNames[i].equals(expr)) f = i;
      say(text, f, remoteActive ? 0 : Math.max(6000, text.length() * 260L));
    });
  }
  /** Show that an AI is remote-controlling the phone, with a 断开 button. Auto-hides 20 s after the last call. */
  public void remoteActivity(String client, String what) {
    h.post(() -> {
      if (agent != null) return;
      remoteActive = true; h.removeCallbacks(remoteIdle);
      say("🔌 " + client + " 正在通过远程助手操作\n" + what, faceFor("think"), 0);
      agStop.setText("⏹ 断开 MCP"); agStop.setVisibility(View.VISIBLE);
      if (pendingRemote == null) { agYes.setVisibility(View.GONE); agNo.setVisibility(View.GONE); }
      agentRow.setVisibility(View.VISIBLE); refreshPanel();
      h.postDelayed(remoteIdle, 20000);
    });
  }
  private void remoteIdleNow() {
    if (pendingRemote != null || agent != null) return;
    remoteActive = false; agentRow.setVisibility(View.GONE); refreshPanel();
    h.removeCallbacks(hideBubble); h.postDelayed(hideBubble, 2500);
  }
  private void connectMuse() {
    if (!RemoteGate.on(this)) { say(REMOTE_OFF_HINT, faceFor("sad"), 6000); return; }
    if (!Store.a11yOn(this) || DriveService.instance == null) { say("先开无障碍服务：长按我 → 设置 → 打开「看板娘·免费模式」，Muse 才能操作手机。", faceFor("sad"), 5500); return; }
    if (!CfTunnel.available(this)) { say("这个版本的安装包里没有适合本机 CPU 的隧道程序 😢", faceFor("sad"), 5000); return; }
    McpService.connectMuse(this);
    say("🌐 正在开免费隧道，一般 5~20 秒…连上后我会告诉你。", faceFor("think"), 0);
    final long t0 = System.currentTimeMillis();
    h.postDelayed(new Runnable() { @Override public void run() {
      if (!McpService.tunnelWanted()) return;
      if (!McpService.tunnelUrl().isEmpty()) { copyMuseSetup(); return; }
      if (System.currentTimeMillis() - t0 > 90000) { String s = McpService.tunnelStatus(PetService.this); say("隧道还没连上…\n" + s + "\n可以去 设置 → MCP 服务 看详情。", faceFor("sad"), 8000); return; }
      h.postDelayed(this, 1500);
    } }, 1500);
  }
  private void copyMuseSetup() {
    String u = McpService.tunnelUrl();
    if (u.isEmpty()) { say(McpService.tunnelWanted() ? "隧道还在连接，稍等几秒再点～" : "先长按我 →「🌐 连接 Muse」。", -1, 4000); return; }
    android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
    cm.setPrimaryClip(android.content.ClipData.newPlainText("Muse 设置", McpService.museSetup(u)));
    say("📋 已复制 Muse 设置！打开 Muse App 粘贴发送。Muse 要访问密钥时，去 设置 → MCP 服务 点「复制访问密钥」，粘进它的安全凭据框（别发在聊天里）。\n网址：" + u, faceFor("happy"), 12000);
  }
  private void disconnectMcp() {
    ConfirmCb pc = pendingRemote; pendingRemote = null; if (pc != null) pc.done(false);
    st.setMcpEnabled(false); st.setMcpTunnel(false); McpService.stop(this);
    remoteActive = false; h.removeCallbacks(remoteIdle);
    agYes.setVisibility(View.GONE); agNo.setVisibility(View.GONE); agentRow.setVisibility(View.GONE);
    say("🔌 已断开远程助手（MCP）。要重新开，去 设置 → 远程助手。", faceFor("sad"), 5000);
  }

  // ---------------- voice ----------------
  private void toggleMic() { if (listening) stopListening(); else if (recording) stopRecording(true); else startListening(); }
  private boolean micGranted() { return Build.VERSION.SDK_INT < 23 || checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED; }

  private void askMicPermission() {
    say("需要麦克风权限才能听你说话～我打开 App，会先讲一下用途，再点「允许」就好（也可以直接打字）。", -1, 6000);
    startActivity(new Intent(this, MainActivity.class).putExtra("askMic", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
  }
  private void startListening() {
    if (tts != null) tts.stop();
    boolean srOk = !srBroken && SpeechRecognizer.isRecognitionAvailable(this);
    boolean intentOk = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).resolveActivity(getPackageManager()) != null;
    if (srOk) {
      if (!micGranted()) { askMicPermission(); return; }
      try {
        if (sr == null) { sr = SpeechRecognizer.createSpeechRecognizer(this); sr.setRecognitionListener(listener); }
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN"); i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        sr.startListening(i); listening = true; mic.setText("⏹"); say("🎤 在听…说完会自动发送（点我一下可以取消）", -1, 0); return;
      } catch (Exception e) { srBroken = true; }
    }
    if (intentOk && !sysVoice) { // no recognizer service on this phone: use the system voice-input screen
      sysVoice = true; h.postDelayed(() -> sysVoice = false, 60000); say("🎤 打开系统语音输入…说完会自动发给我", -1, 0);
      try { startActivity(new Intent(this, VoiceInputActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return; } catch (Exception e) { sysVoice = false; }
    }
    if (!micGranted()) { askMicPermission(); return; }
    startRecording();
  }
  private void stopListening() { if (listening && sr != null) { try { sr.stopListening(); } catch (Exception ignored) {} } listening = false; mic.setText("🎤"); }

  private final RecognitionListener listener = new RecognitionListener() {
    @Override public void onReadyForSpeech(Bundle b) {} @Override public void onBeginningOfSpeech() {} @Override public void onRmsChanged(float v) {}
    @Override public void onBufferReceived(byte[] b) {} @Override public void onEndOfSpeech() {} @Override public void onEvent(int t, Bundle b) {}
    @Override public void onPartialResults(Bundle b) { ArrayList<String> r = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION); if (r != null && !r.isEmpty()) input.setText(r.get(0)); }
    @Override public void onResults(Bundle b) {
      listening = false; mic.setText("🎤");
      ArrayList<String> r = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
      String t = r == null || r.isEmpty() ? "" : r.get(0).trim();
      if (t.isEmpty()) say("没听清～再点 🎤 说一次，或者打字。", -1, 0); else { input.setText(""); send(t); }
    }
    @Override public void onError(int e) {
      listening = false; mic.setText("🎤");
      if (e == SpeechRecognizer.ERROR_NO_MATCH || e == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) { say("没听清～再点 🎤 说一次，或者打字。", -1, 0); return; }
      if (e == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) { say("麦克风权限没开～", -1, 4000); return; }
      srBroken = true; // vendor / no Google speech: system voice input, else recording + transcription with the user's key
      startListening();
    }
  };

  /** First configured key that can turn speech into text: this character first, then any other (Gemini, OpenAI, SiliconFlow, Groq, compatible relays). */
  private Chars.Ch sttConfig() {
    if (Ai.sttCapable(st, ch)) return ch;
    for (Chars.Ch c : Chars.ALL) if (Ai.sttCapable(st, c)) return c;
    return null;
  }
  private void startRecording() {
    if (sttConfig() == null) { sayAction("这台手机没有可用的系统语音识别～可以先打字；点 设置 → 一键设置 接入免费 AI 即可语音聊天。", "✨ 去一键设置", () -> go(new Intent(this, SetupWizardActivity.class))); return; }
    try {
      recFile = new File(getCacheDir(), "voice.m4a");
      rec = Build.VERSION.SDK_INT >= 31 ? new MediaRecorder(this) : new MediaRecorder();
      rec.setAudioSource(MediaRecorder.AudioSource.MIC); rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
      rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC); rec.setAudioSamplingRate(16000); rec.setAudioChannels(1); rec.setAudioEncodingBitRate(48000);
      rec.setOutputFile(recFile.getAbsolutePath()); rec.prepare(); rec.start();
      recording = true; mic.setText("⏹"); say("🎙 录音中…说完点 ⏹（最长 30 秒）", -1, 0); h.postDelayed(recLimit, 30000);
    } catch (Exception e) { recording = false; say("录音失败：" + e.getMessage() + "，请打字吧～", -1, 6000); }
  }
  private void stopRecording(boolean transcribe) {
    h.removeCallbacks(recLimit); recording = false; mic.setText("🎤");
    try { rec.stop(); } catch (Exception e) { transcribe = false; } try { rec.release(); } catch (Exception ignored) {} rec = null;
    if (!transcribe) { say("没录到声音～再试一次或打字。", -1, 0); return; }
    final Chars.Ch c = sttConfig(); if (c == null) return;
    say("正在把语音转成文字…", -1, 0);
    io.execute(() -> {
      try { String t = Ai.transcribe(st, c, recFile); h.post(() -> { if (t.isEmpty()) say("没听清～再试一次或打字。", -1, 0); else send(t); }); }
      catch (Exception e) { h.post(() -> say("😣 语音转文字失败：" + friendly(e), -1, 7000)); }
    });
  }
}
