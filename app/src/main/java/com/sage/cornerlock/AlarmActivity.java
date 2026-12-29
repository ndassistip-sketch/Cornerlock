package com.sage.cornerlock;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.text.InputType;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;

/** The alarm screen: it stops only when the Jesus prayer is typed or said. */
public class AlarmActivity extends Activity {
    private static final int REQ_SPEECH = 5;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setShowWhenLocked(true);
        setTurnScreenOn(true);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        float d = getResources().getDisplayMetrics().density;
        int pad = Math.round(24 * d);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(Color.rgb(24, 20, 16));
        root.setPadding(pad, pad, pad, pad);

        root.addView(text("Sveglia", 30, true));
        root.addView(text("Per spegnerla scrivi o di' queste parole:", 16, false));
        root.addView(text(Alarms.PHRASE, 22, true));
        root.addView(text("oppure, pi\u00f9 breve:\n" + Alarms.SHORT, 18, false));

        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setTextColor(Color.WHITE);
        input.setHint("Scrivi qui");
        input.setHintTextColor(Color.GRAY);
        root.addView(input, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        Button ok = new Button(this);
        ok.setText("Spegni (scritto)");
        ok.setOnClickListener(v -> {
            if (Alarms.typedOk(input.getText().toString())) stopAlarm();
            else Toast.makeText(this, "Non \u00e8 la preghiera. Riprova.", Toast.LENGTH_SHORT).show();
        });
        root.addView(ok);

        Button voice = new Button(this);
        voice.setText("Spegni (a voce)");
        voice.setOnClickListener(v -> {
            Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "it-IT");
            i.putExtra(RecognizerIntent.EXTRA_PROMPT, "Di' la preghiera di Ges\u00f9");
            i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5);
            try {
                startActivityForResult(i, REQ_SPEECH);
            } catch (ActivityNotFoundException e) {
                Toast.makeText(this, "Il riconoscimento vocale non \u00e8 disponibile. Scrivila.", Toast.LENGTH_LONG).show();
            }
        });
        root.addView(voice);
        setContentView(root);
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_SPEECH || res != RESULT_OK || data == null) return;
        ArrayList<String> heard = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
        if (heard != null) {
            for (String s : heard) {
                if (Alarms.saidOk(s)) { stopAlarm(); return; }
            }
        }
        Toast.makeText(this, "Non l'ho capita come la preghiera. Riprova o scrivila.", Toast.LENGTH_LONG).show();
    }

    private void stopAlarm() {
        stopService(new Intent(this, AlarmService.class));
        finish();
    }

    @Override public void onBackPressed() { }   // no way out except the prayer

    private TextView text(String s, int sp, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(Color.rgb(236, 226, 205));
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, 16, 0, 16);
        if (bold) t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        return t;
    }
}
