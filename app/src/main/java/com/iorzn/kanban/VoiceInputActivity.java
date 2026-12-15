package com.iorzn.kanban;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.speech.RecognizerIntent;

import java.util.ArrayList;

/** Transparent hop to the system voice-input screen (RecognizerIntent), used when the phone has no SpeechRecognizer service (common on Chinese ROMs). */
public class VoiceInputActivity extends Activity {
  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN").putExtra(RecognizerIntent.EXTRA_PROMPT, "请说话，说完会自动发给她");
    try { startActivityForResult(i, 1); } catch (Exception e) { done(""); }
  }
  @Override protected void onActivityResult(int req, int res, Intent data) {
    super.onActivityResult(req, res, data);
    String t = "";
    if (res == RESULT_OK && data != null) { ArrayList<String> l = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS); if (l != null && !l.isEmpty()) t = l.get(0).trim(); }
    done(t);
  }
  private void done(String t) { PetService s = PetService.instance; if (s != null) s.voiceResult(t); finish(); }
}
