package com.iorzn.kanban;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.Intent;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/** 自定义角色：新建 / 编辑 / 导入导出角色包。All images go through the system photo picker and are re-encoded into app-private storage. */
public class CustomPetsActivity extends Activity {
  private static final int R_VIEWS = 10, R_EXPR = 11, R_FRAMES = 12, R_ANIM = 13, R_ZIP_IN = 20, R_ZIP_OUT = 21;
  private PackCore.Pack edit; private boolean isNew; private String exportId;
  private EditText etName, etTag, etLines, etExprNames;
  private ProgressDialog busy; private volatile boolean dirty;

  @Override protected void onCreate(Bundle b) { super.onCreate(b); showList(); }
  @Override public void onBackPressed() { if (edit != null) confirmLeave(); else super.onBackPressed(); }

  private LinearLayout page(String title) {
    ScrollView sv = new ScrollView(this); sv.setBackgroundColor(0xFFF6F4FF);
    LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); int p = Ui.dp(this, 18); l.setPadding(p, p, p, p); sv.addView(l);
    l.addView(Ui.title(this, title)); setContentView(sv); return l;
  }
  private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

  // ---------------- list ----------------
  private void showList() {
    Chars.reloadCustom(this); if (dirty) { dirty = false; refreshPet(); }
    edit = null; LinearLayout l = page("🎨 自定义角色");
    l.addView(Ui.p(this, "用自己的图片做一个看板娘：360° 分镜图（拖动时她会转向移动方向）、各种表情、动作（序列帧或 GIF / WebP 动图），再写几句台词。做好的角色和自带角色一样能当桌宠、聊天、参与随机轮换。图片只存在本机，可以导出成 zip 角色包分享。"));
    l.addView(Ui.btn(this, "➕ 新建角色", v -> { edit = new PackCore.Pack(); edit.id = CustomPets.newId(this); isNew = true; showEdit(); }, true));
    l.addView(Ui.btn(this, "📦 导入角色包（.zip）", v -> {
      Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
          .putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/zip", "application/x-zip-compressed", "application/octet-stream"});
      start(i, R_ZIP_IN);
    }, false));
    List<PackCore.Pack> ps = CustomPets.list(this);
    l.addView(Ui.h2(this, ps.isEmpty() ? "还没有自定义角色" : "我的角色（" + ps.size() + "）"));
    Store st = new Store(this);
    for (PackCore.Pack p : ps) {
      LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL); row.setGravity(Gravity.CENTER_VERTICAL);
      ImageView iv = thumb(p.id, p.views.isEmpty() ? p.exprs.get(0).file : p.views.get(0).file, 64); row.addView(iv);
      TextView t = Ui.p(this, (p.id.equals(st.charId()) ? "✅ " : "") + p.name + "\n分镜 " + p.views.size() + " · 表情 " + p.exprs.size() + " · 动作 " + p.actions.size() + " · 台词 " + p.lines.size());
      t.setPadding(Ui.dp(this, 10), 0, 0, 0); row.addView(t, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1)); l.addView(row);
      LinearLayout btns = new LinearLayout(this); btns.setOrientation(LinearLayout.HORIZONTAL);
      btns.addView(small("✏️ 编辑", v -> { edit = CustomPets.get(this, p.id); isNew = false; if (edit != null) showEdit(); }));
      btns.addView(small("⭐ 设为当前", v -> { st.setChar(p.id); refreshPet(); toast("已切换到 " + p.name); showList(); }));
      btns.addView(small("📤 导出", v -> { exportId = p.id; start(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/zip").putExtra(Intent.EXTRA_TITLE, p.name + ".zip"), R_ZIP_OUT); }));
      btns.addView(small("🗑 删除", v -> new AlertDialog.Builder(this).setTitle("删除「" + p.name + "」？").setMessage("图片和设置会从手机上删除，不能恢复（导出过的角色包不受影响）。")
          .setNegativeButton("取消", null).setPositiveButton("删除", (d, w) -> { CustomPets.delete(this, p.id); if (p.id.equals(st.charId())) st.setChar("gpt"); refreshPet(); showList(); }).show()));
      l.addView(btns);
    }
    l.addView(Ui.p(this, "\n角色包格式：zip 里放 manifest.json 和图片（不能有文件夹）。导入时每张图片都会重新解码检查、过大的自动缩小。"));
  }
  private View small(String s, View.OnClickListener c) {
    android.widget.Button b = Ui.btn(this, s, c, false); b.setTextSize(12);
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1); lp.setMargins(Ui.dp(this, 2), Ui.dp(this, 2), Ui.dp(this, 2), Ui.dp(this, 8)); b.setLayoutParams(lp); return b;
  }
  private ImageView thumb(String id, String file, int dp) {
    ImageView iv = new ImageView(this); iv.setScaleType(ImageView.ScaleType.FIT_CENTER); iv.setBackgroundColor(0xFFFFFFFF);
    try { File f = new File(CustomPets.dir(this, id), file); BitmapFactory.Options o = new BitmapFactory.Options(); o.inSampleSize = 4; iv.setImageBitmap(BitmapFactory.decodeFile(f.getPath(), o)); } catch (Exception ignored) {}
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, dp), Ui.dp(this, dp)); lp.setMargins(0, 0, Ui.dp(this, 4), 0); iv.setLayoutParams(lp); return iv;
  }
  private View strip(List<String> files) {
    HorizontalScrollView hs = new HorizontalScrollView(this); LinearLayout r = new LinearLayout(this); hs.addView(r);
    for (int i = 0; i < files.size() && i < 40; i++) r.addView(thumb(edit.id, files.get(i), 56));
    return hs;
  }

  // ---------------- edit ----------------
  private void collect() {
    if (edit == null || etName == null) return;
    edit.name = PackCore.clean(etName.getText().toString(), PackCore.MAX_NAME); edit.tag = PackCore.clean(etTag.getText().toString(), 40);
    edit.lines.clear();
    for (String s : etLines.getText().toString().split("\n")) { String t = PackCore.clean(s, PackCore.MAX_LINE); if (!t.isEmpty() && edit.lines.size() < PackCore.MAX_LINES) edit.lines.add(t); }
    String[] ns = etExprNames.getText().toString().split("[,，、]");
    for (int i = 0; i < edit.exprs.size(); i++) { String n = i < ns.length ? PackCore.clean(ns[i], 12) : ""; edit.exprs.get(i).name = n.isEmpty() ? "表情" + (i + 1) : n; }
  }
  private void showEdit() {
    LinearLayout l = page(isNew ? "➕ 新建角色" : "✏️ 编辑 " + edit.name);
    l.addView(Ui.p(this, "名字（必填）")); etName = field(edit.name, false); l.addView(etName);
    l.addView(Ui.p(this, "一句话介绍（可选，比如「蓝发魔法少女」，聊天时会告诉 AI）")); etTag = field(edit.tag, false); l.addView(etTag);

    l.addView(Ui.h2(this, "🔄 360° 分镜（" + edit.views.size() + " 张）"));
    l.addView(Ui.p(this, "按顺序一次选好：正面 → 向右转 → … → 背面 → … → 向左转，几张都行（建议 8 张，每 45° 一张）。角度按选择顺序平均分配：0°=正面，90°=朝右，180°=背面，270°=朝左。拖动她时会转向移动的方向，「转一圈」也用这些图。重新选择会替换现有分镜。"));
    if (!edit.views.isEmpty()) { List<String> fs = new ArrayList<>(); for (PackCore.View v : edit.views) fs.add(v.file); l.addView(strip(fs)); }
    l.addView(Ui.btn(this, "🖼 选择分镜图（多选）", v -> { collect(); pickImages(R_VIEWS, PackCore.MAX_VIEWS); }, false));
    if (!edit.views.isEmpty()) l.addView(Ui.btn(this, "清空分镜", v -> { collect(); edit.views.clear(); showEdit(); }, false));

    l.addView(Ui.h2(this, "😊 表情（" + edit.exprs.size() + " 张）"));
    l.addView(Ui.p(this, "每张一个表情，双击她或聊天时会换。没有分镜图时，第一张表情就是她的样子。"));
    if (!edit.exprs.isEmpty()) { List<String> fs = new ArrayList<>(); for (PackCore.Expr e : edit.exprs) fs.add(e.file); l.addView(strip(fs)); }
    l.addView(Ui.p(this, "表情名（用逗号隔开，顺序同上面的图，比如：日常,开心,害羞,生气）"));
    StringBuilder nb = new StringBuilder(); for (PackCore.Expr e : edit.exprs) { if (nb.length() > 0) nb.append(','); nb.append(e.name); }
    etExprNames = field(nb.toString(), false); l.addView(etExprNames);
    l.addView(Ui.btn(this, "➕ 添加表情图（多选）", v -> { collect(); pickImages(R_EXPR, PackCore.MAX_EXPR - edit.exprs.size()); }, false));
    if (!edit.exprs.isEmpty()) l.addView(Ui.btn(this, "删除最后一个表情", v -> { collect(); edit.exprs.remove(edit.exprs.size() - 1); showEdit(); }, false));

    l.addView(Ui.h2(this, "🎬 动作（" + edit.actions.size() + " 个）"));
    l.addView(Ui.p(this, "序列帧：按顺序选多张图，再设每秒几帧。动图：选一张 GIF 或动态 WebP（Android 9+ 会动，更早的系统只显示第一帧）。长按她 →「🎬 动作」播放，空闲时也会随机做动作。"));
    for (int i = 0; i < edit.actions.size(); i++) {
      final int k = i; PackCore.Action a = edit.actions.get(i);
      LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL); row.setGravity(Gravity.CENTER_VERTICAL);
      TextView t = Ui.p(this, "• " + a.name + (a.anim.isEmpty() ? "（" + a.frames.size() + " 帧，" + a.fps + " 帧/秒）" : "（动图）"));
      row.addView(t, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
      row.addView(small("删除", v -> { collect(); edit.actions.remove(k); showEdit(); })); l.addView(row);
    }
    if (edit.actions.size() < PackCore.MAX_ACTIONS) {
      l.addView(Ui.btn(this, "➕ 添加动作：序列帧（多选）", v -> { collect(); pickImages(R_FRAMES, PackCore.MAX_FRAMES); }, false));
      l.addView(Ui.btn(this, "➕ 添加动作：GIF / WebP 动图", v -> { collect(); pickImages(R_ANIM, 1); }, false));
    }

    l.addView(Ui.h2(this, "💬 台词"));
    l.addView(Ui.p(this, "每行一句。可以在开头用 [表情名] 指定说这句时的表情，比如「[开心] 今天也要加油哦！」。聊天时 AI 也会参考这些台词的语气。"));
    StringBuilder lb = new StringBuilder(); for (String s : edit.lines) { if (lb.length() > 0) lb.append('\n'); lb.append(s); }
    etLines = field(lb.toString(), true); l.addView(etLines);

    l.addView(Ui.btn(this, "💾 保存角色", v -> save(), true));
    l.addView(Ui.btn(this, "返回（不保存）", v -> confirmLeave(), false));
  }
  private EditText field(String text, boolean multi) {
    EditText e = new EditText(this); e.setText(text); e.setTextSize(14);
    if (multi) { e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE); e.setMinLines(4); e.setGravity(Gravity.TOP); } else e.setSingleLine(true);
    return e;
  }
  private void confirmLeave() {
    new AlertDialog.Builder(this).setTitle("不保存就返回？").setMessage("这次的修改会丢掉。")
      .setNegativeButton("继续编辑", null).setPositiveButton("返回", (d, w) -> { if (isNew) CustomPets.delete(this, edit.id); showList(); }).show();
  }
  private void save() {
    collect();
    try { CustomPets.save(this, edit); dirty = true; toast("已保存「" + edit.name + "」。长按桌宠 →「👗 换角色」就能用她"); showList(); }
    catch (Exception e) { toast("保存失败：" + e.getMessage()); }
  }

  // ---------------- pickers ----------------
  private void start(Intent i, int req) { try { startActivityForResult(i, req); } catch (Exception e) { toast("这台手机没有可用的文件选择器"); } }
  private void pickImages(int req, int max) {
    if (max <= 0) { toast("已经到上限了"); return; }
    Intent i;
    if (Build.VERSION.SDK_INT >= 33) {
      i = new Intent(MediaStore.ACTION_PICK_IMAGES);
      if (max > 1) i.putExtra(MediaStore.EXTRA_PICK_IMAGES_MAX, Math.min(max, MediaStore.getPickImagesMaxLimit()));
    } else {
      i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*");
      if (max > 1) i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
    }
    start(i, req);
  }
  private static List<Uri> uris(Intent d) {
    List<Uri> l = new ArrayList<>(); if (d == null) return l;
    if (d.getClipData() != null) for (int i = 0; i < d.getClipData().getItemCount(); i++) l.add(d.getClipData().getItemAt(i).getUri());
    else if (d.getData() != null) l.add(d.getData());
    return l;
  }
  interface Job { String run() throws Exception; }
  private void work(String msg, Job j, Runnable after) {
    busy = ProgressDialog.show(this, null, msg, true, false);
    new Thread(() -> { String res; try { res = j.run(); } catch (Exception e) { res = "失败：" + e.getMessage(); }
      final String r = res; runOnUiThread(() -> { try { busy.dismiss(); } catch (Exception ignored) {} if (r != null) toast(r); if (after != null) after.run(); }); }, "pets").start();
  }

  @Override protected void onActivityResult(int req, int res, Intent data) {
    super.onActivityResult(req, res, data);
    if (res != RESULT_OK || data == null) return;
    if (req == R_ZIP_IN) { Uri u = data.getData(); if (u == null) return;
      work("正在导入角色包…", () -> { try (InputStream in = getContentResolver().openInputStream(u)) { if (in == null) throw new Exception("读不到文件"); PackCore.Pack p = CustomPets.importZip(this, in); dirty = true; return "已导入「" + p.name + "」"; } }, this::showList); return; }
    if (req == R_ZIP_OUT) { Uri u = data.getData(); final String id = exportId; if (u == null || id == null) return;
      work("正在导出…", () -> { try (OutputStream os = getContentResolver().openOutputStream(u)) { if (os == null) throw new Exception("写不进文件"); CustomPets.exportZip(this, id, os); return "已导出角色包"; } }, null); return; }
    if (edit == null) return;
    final List<Uri> us = uris(data); if (us.isEmpty()) return;
    final PackCore.Pack p = edit; final String id = p.id;
    if (req == R_VIEWS) {
      work("正在导入 " + us.size() + " 张分镜…", () -> {
        List<PackCore.View> vs = new ArrayList<>(); int n = Math.min(us.size(), PackCore.MAX_VIEWS);
        for (int i = 0; i < n; i++) vs.add(new PackCore.View(CustomPets.importUri(this, us.get(i), id, CustomPets.uniq("v"), CustomPets.VIEW_SIDE, false), PackCore.angleFor(i, n)));
        runOnUiThread(() -> { p.views.clear(); p.views.addAll(vs); });
        return "已导入 " + n + " 张分镜（按选择顺序分配角度）";
      }, this::showEdit);
    } else if (req == R_EXPR) {
      work("正在导入表情…", () -> {
        List<PackCore.Expr> es = new ArrayList<>(); int start = p.exprs.size();
        for (int i = 0; i < us.size() && start + es.size() < PackCore.MAX_EXPR; i++) es.add(new PackCore.Expr("表情" + (start + es.size() + 1), CustomPets.importUri(this, us.get(i), id, CustomPets.uniq("e"), CustomPets.VIEW_SIDE, false)));
        runOnUiThread(() -> p.exprs.addAll(es)); return "已添加 " + es.size() + " 个表情，记得改表情名";
      }, this::showEdit);
    } else if (req == R_FRAMES) {
      final EditText name = field("动作" + (p.actions.size() + 1), false); final EditText fps = field("8", false); fps.setInputType(InputType.TYPE_CLASS_NUMBER);
      LinearLayout box = new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL); int pd = Ui.dp(this, 18); box.setPadding(pd, 0, pd, 0);
      box.addView(Ui.p(this, "动作名")); box.addView(name); box.addView(Ui.p(this, "每秒几帧（1~30）")); box.addView(fps);
      new AlertDialog.Builder(this).setTitle("序列帧动作（" + us.size() + " 帧）").setView(box).setNegativeButton("取消", null).setPositiveButton("导入", (d, w) -> {
        PackCore.Action a = new PackCore.Action(PackCore.clean(name.getText().toString(), 12).isEmpty() ? "动作" + (p.actions.size() + 1) : PackCore.clean(name.getText().toString(), 12));
        try { a.fps = Math.max(1, Math.min(30, Integer.parseInt(fps.getText().toString().trim()))); } catch (Exception e) { a.fps = 8; }
        work("正在导入 " + us.size() + " 帧…", () -> {
          for (int i = 0; i < us.size() && i < PackCore.MAX_FRAMES; i++) a.frames.add(CustomPets.importUri(this, us.get(i), id, CustomPets.uniq("a"), CustomPets.FRAME_SIDE, false));
          runOnUiThread(() -> p.actions.add(a)); return "已添加动作「" + a.name + "」";
        }, this::showEdit);
      }).show();
    } else if (req == R_ANIM) {
      final EditText name = field("动作" + (p.actions.size() + 1), false);
      new AlertDialog.Builder(this).setTitle("动图动作名").setView(name).setNegativeButton("取消", null).setPositiveButton("导入", (d, w) -> {
        PackCore.Action a = new PackCore.Action(PackCore.clean(name.getText().toString(), 12).isEmpty() ? "动作" + (p.actions.size() + 1) : PackCore.clean(name.getText().toString(), 12));
        work("正在导入动图…", () -> {
          String f = CustomPets.importUri(this, us.get(0), id, CustomPets.uniq("g"), CustomPets.FRAME_SIDE, true);
          if (f.endsWith(".png")) a.frames.add(f); else a.anim = f;
          runOnUiThread(() -> p.actions.add(a)); return f.endsWith(".png") ? "这张不是动图，已当作 1 帧动作添加" : "已添加动图动作「" + a.name + "」";
        }, this::showEdit);
      }).show();
    }
  }
  private void refreshPet() {
    if (!PetService.running) return;
    Intent i = new Intent(this, PetService.class).setAction(PetService.ACTION_REFRESH);
    if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
  }
}
