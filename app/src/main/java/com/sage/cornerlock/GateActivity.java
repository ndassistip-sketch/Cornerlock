package com.sage.cornerlock;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Full-screen morning gate: five minutes with the Padre nostro and the day's readings, then it lets go by itself. */
public class GateActivity extends Activity {
    private static final String PRAYER =
            "Padre nostro che sei nei cieli, sia santificato il tuo nome, venga il tuo regno, "
            + "sia fatta la tua volont\u00e0 come in cielo cos\u00ec in terra. Dacci oggi il nostro pane quotidiano "
            + "e rimetti a noi i nostri debiti come anche noi li rimettiamo ai nostri debitori, "
            + "e non abbandonarci alla tentazione, ma liberaci dal male. Amen.";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView countdown;
    private Button done;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!Gate.active(GateActivity.this)) { finish(); return; }
            long s = Gate.remainingMs(GateActivity.this) / 1000;
            countdown.setText(String.format("%d:%02d", s / 60, s % 60));
            done.setEnabled(s == 0);
            done.setText(s == 0 ? "Ho pregato" : "Ho pregato (dopo il timer)");
            handler.postDelayed(this, 500);
        }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (!Gate.active(this)) { finish(); return; }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setShowWhenLocked(true);

        float d = getResources().getDisplayMetrics().density;
        int pad = Math.round(24 * d);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setBackgroundColor(Color.rgb(24, 20, 16));
        root.setPadding(pad, pad * 2, pad, pad);

        Prayers.Slot slot = "morning".equals(Gate.kind(this)) ? null : Prayers.byId(Gate.kind(this));
        TextView title = text(slot == null ? "Prima di tutto la preghiera" : slot.title, 26, true);
        root.addView(title);

        countdown = text("5:00", 48, true);
        root.addView(countdown);

        TextView prayer = text(slot == null ? PRAYER + todaysReadings()
                : slot.text + (slot.readings ? todaysReadings() : ""), 18, false);
        prayer.setGravity(Gravity.START);
        ScrollView sv = new ScrollView(this);
        sv.addView(prayer);
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        done = new Button(this);
        done.setEnabled(false);
        done.setOnClickListener(v -> { if (Gate.confirm(this)) finish(); });
        root.addView(done);

        Button menologio = new Button(this);
        menologio.setText("Menologio");
        menologio.setOnClickListener(v -> openMenologio());
        root.addView(menologio);

        Button whatsapp = new Button(this);
        whatsapp.setText("WhatsApp");
        whatsapp.setOnClickListener(v -> openWhatsApp());
        root.addView(whatsapp);

        setContentView(root);
        hideBars();
        if (slot == null && Gate.takeAutoOpen(this)) openMenologio();   // once per gate; Chrome is allowed during the gate
    }

    /** Apostolo and Vangelo of today (Julian calendar, as in the Menologio), from the bundled readings.json. */
    private String todaysReadings() {
        try (InputStream in = getAssets().open("readings.json")) {
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            byte[] chunk = new byte[16384];
            int n;
            while ((n = in.read(chunk)) > 0) buf.write(chunk, 0, n);
            JSONObject root = new JSONObject(new String(buf.toByteArray(), StandardCharsets.UTF_8));
            JSONArray day = root.getJSONObject("d").optJSONArray(LocalDate.now().toString());
            if (day == null) return "";
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < day.length(); i++) {
                JSONArray e = day.getJSONArray(i);
                JSONObject p = root.getJSONObject("p").getJSONObject(e.getString(1));
                sb.append("\n\n").append(e.getString(0).toUpperCase()).append("  ").append(p.getString("ref"))
                  .append("\n").append(p.getString("text"));
            }
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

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

    private void hideBars() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
    }

    private void openMenologio() {
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(Lock.MENOLOGIO_URL))); }
        catch (ActivityNotFoundException ignored) { }
    }

    private void openWhatsApp() {
        for (String pkg : new String[]{"com.whatsapp", "com.whatsapp.w4b"}) {
            Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
            if (i != null) { startActivity(i); return; }
        }
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://web.whatsapp.com"))); }
        catch (ActivityNotFoundException ignored) { }
    }

    @Override protected void onResume() {
        super.onResume();
        hideBars();
        handler.post(tick);
    }

    @Override protected void onPause() {
        handler.removeCallbacks(tick);
        super.onPause();
    }

    @Override public void onBackPressed() { /* no way out until the ten minutes are over */ }
}
