package com.iorzn.kanban;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

final class Ui {
  static int dp(Context c, float v) { return (int) (v * c.getResources().getDisplayMetrics().density + 0.5f); }
  static TextView title(Context c, String s) { TextView t = new TextView(c); t.setText(s); t.setTextSize(22); t.setTypeface(Typeface.DEFAULT_BOLD); t.setTextColor(Color.parseColor("#2b2b45")); t.setPadding(0, dp(c, 8), 0, dp(c, 8)); return t; }
  static TextView h2(Context c, String s) { TextView t = new TextView(c); t.setText(s); t.setTextSize(16); t.setTypeface(Typeface.DEFAULT_BOLD); t.setTextColor(Color.parseColor("#5b4bd6")); t.setPadding(0, dp(c, 16), 0, dp(c, 4)); return t; }
  static TextView p(Context c, String s) { TextView t = new TextView(c); t.setText(s); t.setTextSize(14); t.setTextColor(Color.parseColor("#44445a")); t.setLineSpacing(0, 1.2f); t.setPadding(0, dp(c, 2), 0, dp(c, 2)); return t; }
  static Button btn(Context c, String s, View.OnClickListener l, boolean primary) {
    Button b = new Button(c); b.setText(s); b.setAllCaps(false); b.setTextSize(15); b.setOnClickListener(l);
    GradientDrawable g = new GradientDrawable(); g.setCornerRadius(dp(c, 12)); g.setColor(Color.parseColor(primary ? "#7b6cff" : "#eceaff")); b.setBackground(g);
    b.setTextColor(primary ? Color.WHITE : Color.parseColor("#3a3470"));
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT); lp.setMargins(0, dp(c, 6), 0, dp(c, 6)); b.setLayoutParams(lp);
    return b;
  }
}
