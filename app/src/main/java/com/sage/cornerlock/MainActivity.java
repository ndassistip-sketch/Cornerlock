package com.sage.cornerlock;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.ImageDecoder;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.provider.Settings;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {
    private static final int REQ_PICK = 1;
    private static final long MAX_FILE_BYTES = 20L * 1024 * 1024;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private LinearLayout previews;
    private Button chooseBtn;
    private Button lockBtn;
    private Button alwaysBtn;
    private LinearLayout unlockBox;
    private LinearLayout focusBox;
    private TextView focusInfo;
    private CheckBox focusDiscord;
    private CheckBox focusChrome;
    private CheckBox focusYoutube;
    private TextView restInfo;
    private TextView alarmInfo;
    private TextView gateInfo;
    private Button gateBtn;
    private Button gateTestBtn;
    private TextView adminInfo;
    private Button adminBtn;
    private final Button[] sizeBtns = new Button[Lock.SIZE_DP.length];
    private TextView status;
    private String previewKey = "";

    private final Runnable refresher = new Runnable() {
        @Override public void run() {
            refresh();
            handler.postDelayed(this, 30_000);
        }
    };

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        float d = getResources().getDisplayMetrics().density;
        int pad = Math.round(24 * d);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("Corner Lock");
        title.setTextSize(28);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText("Puts your images in the four corners of the screen: for 24 hours, or always on "
                + "with no break.\n"
                + "Pick 1 image for all corners, or up to 4 (one per corner). Animated GIFs move.\n"
                + "The preview is the real size.");
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, Math.round(8 * d), 0, Math.round(24 * d));
        root.addView(sub);

        previews = new LinearLayout(this);
        previews.setOrientation(LinearLayout.HORIZONTAL);
        previews.setGravity(Gravity.CENTER);
        previews.setMinimumHeight(Math.round(Lock.SIZE_DP[Lock.SIZE_DP.length - 1] * d));
        root.addView(previews, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout sizes = new LinearLayout(this);
        sizes.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < sizeBtns.length; i++) {
            final int idx = i;
            Button b = new Button(this);
            b.setOnClickListener(v -> { Lock.setSizeIndex(this, idx); refresh(); });
            sizes.addView(b, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            sizeBtns[i] = b;
        }
        LinearLayout.LayoutParams sizesLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sizesLp.topMargin = Math.round(16 * d);
        root.addView(sizes, sizesLp);

        chooseBtn = new Button(this);
        chooseBtn.setText("Choose images (1 to 4)");
        chooseBtn.setOnClickListener(v -> pickImages());
        LinearLayout.LayoutParams wide = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wide.topMargin = Math.round(24 * d);
        root.addView(chooseBtn, wide);

        lockBtn = new Button(this);
        lockBtn.setText("Lock for 24 hours");
        lockBtn.setOnClickListener(v -> onLockPressed());
        LinearLayout.LayoutParams wide2 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wide2.topMargin = Math.round(8 * d);
        root.addView(lockBtn, wide2);

        alwaysBtn = new Button(this);
        alwaysBtn.setText("Always on (no break)");
        alwaysBtn.setOnClickListener(v -> onAlwaysPressed());
        LinearLayout.LayoutParams wide3 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wide3.topMargin = Math.round(8 * d);
        root.addView(alwaysBtn, wide3);

        // Shown only while "always on" is set: the morning gate.
        unlockBox = new LinearLayout(this);
        unlockBox.setOrientation(LinearLayout.VERTICAL);
        unlockBox.setPadding(0, Math.round(24 * d), 0, 0);
        gateInfo = new TextView(this);
        gateInfo.setGravity(Gravity.CENTER);
        gateInfo.setPadding(0, Math.round(8 * d), 0, 0);
        unlockBox.addView(gateInfo);
        gateBtn = new Button(this);
        gateBtn.setText("Morning gate: allow in Accessibility");
        gateBtn.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        unlockBox.addView(gateBtn);
        gateTestBtn = new Button(this);
        gateTestBtn.setText("Start the morning gate now (test, 5 minutes)");
        gateTestBtn.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("Start the gate now?")
                .setMessage("It lasts 5 minutes, then you press \"Ho pregato\" to close it. Only WhatsApp, Chrome and calls stay usable.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Start", (dlg, which) -> Gate.startNow(this))
                .show());
        unlockBox.addView(gateTestBtn);
        adminInfo = new TextView(this);
        adminInfo.setGravity(Gravity.CENTER);
        adminInfo.setPadding(0, Math.round(16 * d), 0, 0);
        unlockBox.addView(adminInfo);
        adminBtn = new Button(this);
        adminBtn.setText("Protect against uninstall");
        adminBtn.setOnClickListener(v -> {
            Intent i = new Intent(android.app.admin.DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN);
            i.putExtra(android.app.admin.DevicePolicyManager.EXTRA_DEVICE_ADMIN,
                    new android.content.ComponentName(this, AdminReceiver.class));
            i.putExtra(android.app.admin.DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                    "Android will then refuse to uninstall Corner Lock.");
            startActivity(i);
        });
        unlockBox.addView(adminBtn);
        root.addView(unlockBox, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Focus mode: a button that, for a fixed time, shuts every app except calls, WhatsApp, Kindle and Claude.
        focusBox = new LinearLayout(this);
        focusBox.setOrientation(LinearLayout.VERTICAL);
        focusBox.setPadding(0, Math.round(24 * d), 0, 0);
        focusInfo = new TextView(this);
        focusInfo.setGravity(Gravity.CENTER);
        focusBox.addView(focusInfo);
        focusDiscord = new CheckBox(this);
        focusDiscord.setText("Keep Discord open");
        focusBox.addView(focusDiscord);
        focusChrome = new CheckBox(this);
        focusChrome.setText("Keep Chrome open (for the Menologio)");
        focusBox.addView(focusChrome);
        focusYoutube = new CheckBox(this);
        focusYoutube.setText("Keep YouTube open (Shorts too, I can't separate them)");
        focusBox.addView(focusYoutube);
        LinearLayout focusRow = new LinearLayout(this);
        focusRow.setOrientation(LinearLayout.HORIZONTAL);
        for (int h : new int[]{1, 2, 4, 8}) {
            Button b = new Button(this);
            b.setText(h + " h");
            b.setOnClickListener(v -> onFocusPressed(h));
            focusRow.addView(b, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        }
        focusBox.addView(focusRow);
        restInfo = new TextView(this);
        restInfo.setGravity(Gravity.CENTER);
        restInfo.setPadding(0, Math.round(16 * d), 0, 0);
        focusBox.addView(restInfo);
        Button restBtn = new Button(this);
        restBtn.setText("Riposo fino alle 7:00");
        restBtn.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("Riposo fino alle 7:00?")
                .setMessage("YouTube, Instagram, TikTok, Facebook, X, Reddit e Snapchat tornano alla home fino a domani alle 7:00. "
                        + "Il resto resta aperto. Non si pu\u00f2 annullare. Parte da solo anche dopo la preghiera della notte.")
                .setNegativeButton("Annulla", null)
                .setPositiveButton("Avvia", (dlg, w) -> { Rest.startUntilMorning(this); refresh(); })
                .show());
        focusBox.addView(restBtn);
        root.addView(focusBox, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // The optional alarm: rings until the Jesus prayer is typed or said. Meant as an extra, not as the only alarm.
        LinearLayout alarmBox = new LinearLayout(this);
        alarmBox.setOrientation(LinearLayout.VERTICAL);
        alarmBox.setPadding(0, Math.round(24 * d), 0, 0);
        alarmInfo = new TextView(this);
        alarmInfo.setGravity(Gravity.CENTER);
        alarmBox.addView(alarmInfo);
        LinearLayout alarmRow = new LinearLayout(this);
        alarmRow.setOrientation(LinearLayout.HORIZONTAL);
        Button alarmSet = new Button(this);
        alarmSet.setText("Imposta sveglia");
        alarmSet.setOnClickListener(v -> new TimePickerDialog(this, (tp, h, m) -> { Alarms.set(this, h, m); refresh(); },
                Alarms.hour(this), Alarms.minute(this), true).show());
        alarmRow.addView(alarmSet, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        Button alarmOff = new Button(this);
        alarmOff.setText("Spegni sveglia");
        alarmOff.setOnClickListener(v -> { Alarms.turnOff(this); refresh(); });
        alarmRow.addView(alarmOff, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        alarmBox.addView(alarmRow);
        root.addView(alarmBox, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        status = new TextView(this);
        status.setGravity(Gravity.CENTER);
        status.setTextSize(16);
        status.setPadding(0, Math.round(24 * d), 0, 0);
        root.addView(status);

        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        scroll.addView(root);
        setContentView(scroll);

        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 0);
        }
    }

    @Override protected void onResume() {
        super.onResume();
        if (Lock.enforced(this)) {
            if (!Settings.canDrawOverlays(this)) askOverlayPermission(true);
            Lock.startService(this); // make sure it's running
        }
        handler.post(refresher);
    }

    @Override protected void onPause() {
        super.onPause();
        handler.removeCallbacks(refresher);
    }

    private void onFocusPressed(int hours) {
        long end = Math.max(System.currentTimeMillis() + hours * 3_600_000L, Focus.until(this));
        String until = java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(new java.util.Date(end));
        boolean discord = focusDiscord.isChecked();
        boolean chrome = focusChrome.isChecked();
        boolean youtube = focusYoutube.isChecked();
        new AlertDialog.Builder(this)
                .setTitle("Focus until " + until + "?")
                .setMessage("Only calls, WhatsApp, Kindle, Claude" + (discord ? ", Discord" : "") + (chrome ? ", Chrome" : "") + (youtube ? ", YouTube" : "") + " stay open. "
                        + "Everything else goes back to the home screen. It can't be ended before " + until + ".")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Start", (dlg, w) -> { Focus.start(this, hours, discord, chrome, youtube); refresh(); })
                .show();
    }

    /** Choices (images, size, locking) are open only when nothing is enforced. */
    private boolean editable() {
        return !Lock.enforced(this);
    }

    private void refresh() {
        boolean always = Lock.alwaysOn(this);
        boolean editable = editable();
        int sel = Lock.sizeIndex(this);
        int n = Lock.imageCount(this);

        String key = sel + ":" + n + ":" + (n > 0 ? Lock.imageFile(this, 0).lastModified() : 0);
        if (!key.equals(previewKey)) {
            previewKey = key;
            rebuildPreviews(sel, n);
        }

        chooseBtn.setEnabled(editable);
        lockBtn.setEnabled(editable);
        lockBtn.setVisibility(always ? View.GONE : View.VISIBLE);
        alwaysBtn.setEnabled(editable);
        alwaysBtn.setVisibility(always ? View.GONE : View.VISIBLE);
        unlockBox.setVisibility(always ? View.VISIBLE : View.GONE);
        boolean gateOn = Gate.serviceEnabled(this);
        focusBox.setVisibility(gateOn ? View.VISIBLE : View.GONE);
        focusInfo.setText(Focus.active(this)
                ? "Focus on until " + java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(new java.util.Date(Focus.until(this)))
                : "Focus mode: shuts every app except calls, WhatsApp, Kindle, Claude, ChatGPT, Gemini and YouTube Music. Pick how long.");
        if (!Focus.lastBlocked(this).isEmpty()) focusInfo.append("\nLast app sent back: " + Focus.lastBlocked(this));
        restInfo.setText(Rest.active(this)
                ? "Riposo attivo fino alle " + java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(new java.util.Date(Rest.until(this)))
                : "Riposo: limita YouTube, Instagram e simili fino alle 7:00.");
        alarmInfo.setText(Alarms.enabled(this)
                ? "Sveglia alle " + Alarms.timeText(this) + ". Si spegne scrivendo o dicendo la preghiera di Ges\u00f9. Tieni anche la sveglia normale."
                : "Sveglia di Corner Lock spenta.");
        gateBtn.setVisibility(gateOn ? View.GONE : View.VISIBLE);
        boolean adminOn = Gate.adminActive(this);
        adminBtn.setVisibility(adminOn ? View.GONE : View.VISIBLE);
        adminInfo.setText((adminOn ? "Uninstall protection is on." : "Uninstall protection is off.")
                + (always ? (Removal.inWindow()
                        ? "\nRemoval code for today (valid until " + Removal.TO_HOUR + ":00): " + Removal.todaysCode()
                        : "\nRemoval is possible only between " + Removal.FROM_HOUR + ":00 and " + Removal.TO_HOUR + ":00, with a code shown here.") : ""));
        long idle = Gate.lastActive(this) == 0 ? -1 : (System.currentTimeMillis() - Gate.lastActive(this)) / 60000;
        String usedAgo = idle < 0 ? "not recorded yet" : (idle / 60) + "h " + (idle % 60) + "m ago";
        gateInfo.setText((Gate.active(this)
                ? "Morning gate is on."
                : gateOn ? "Morning gate ready: after 8 hours unused, the first unlock starts 5 minutes of prayer and the day's readings (a lit screen alone does not count)."
                         : "Morning gate: starts after 8 hours unused. For other apps to be pushed back, turn on \"Corner Lock morning gate\" in Accessibility.")
                + "\nPrayers: " + Prayers.summary() + ".\n" + Fixed.summary(this) + "\nLast use recorded: " + usedAgo + "."
                + (!getSharedPreferences("seen", MODE_PRIVATE).getString("settings_window", "").startsWith("com.android.settings") ? ""
                   : "\nLast Settings window seen: " + getSharedPreferences("seen", MODE_PRIVATE).getString("settings_window", "")));
        for (int i = 0; i < sizeBtns.length; i++) {
            sizeBtns[i].setText(i == sel ? "\u2713 " + Lock.SIZE_NAMES[i] : Lock.SIZE_NAMES[i]);
            sizeBtns[i].setEnabled(editable);
        }

        if (always) {
            status.setText("Always on. No way out inside the app.");
        } else if (Lock.timedLock(this)) {
            long left = Lock.until(this) - System.currentTimeMillis();
            status.setText("Locked. " + Lock.remainingText(left) + " left.");
        } else {
            status.setText("Not locked.");
        }
    }

    /** One preview per chosen image, at the real on-screen size; animated ones play. */
    private void rebuildPreviews(int sel, int n) {
        previews.removeAllViews();
        float d = getResources().getDisplayMetrics().density;
        int px = Math.round(Lock.SIZE_DP[sel] * d);
        int gap = Math.round(6 * d);
        int shown = n > 0 ? n : Lock.MAX_IMAGES;   // no pick yet: show the four built-in icons
        for (int i = 0; i < shown; i++) {
            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            iv.setImageDrawable(Lock.loadDrawable(this, i, px));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px, px);
            lp.setMargins(gap, 0, gap, 0);
            previews.addView(iv, lp);
        }
    }

    private void pickImages() {
        Intent i;
        if (Build.VERSION.SDK_INT >= 33) {
            i = new Intent(MediaStore.ACTION_PICK_IMAGES);
            i.setType("image/*");
            i.putExtra(MediaStore.EXTRA_PICK_IMAGES_MAX, Lock.MAX_IMAGES);
        } else {
            i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("image/*");
            i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        }
        startActivityForResult(i, REQ_PICK);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_PICK || resultCode != RESULT_OK || data == null) return;
        if (!editable()) return;

        List<Uri> uris = new ArrayList<>();
        ClipData clip = data.getClipData();
        if (clip != null) {
            for (int k = 0; k < clip.getItemCount() && uris.size() < Lock.MAX_IMAGES; k++) {
                Uri u = clip.getItemAt(k).getUri();
                if (u != null) uris.add(u);
            }
        } else if (data.getData() != null) {
            uris.add(data.getData());
        }
        if (uris.isEmpty()) return;

        try {
            saveImages(uris);
        } catch (IOException | RuntimeException e) {
            Toast.makeText(this, "Couldn't use one of those images (max 20 MB each).", Toast.LENGTH_LONG).show();
        }
        refresh();
    }

    /** Copies the picked files as they are (so animations survive), checks each one decodes, then swaps them in. */
    private void saveImages(List<Uri> uris) throws IOException {
        File dir = getFilesDir();
        File[] tmp = new File[uris.size()];
        try {
            for (int k = 0; k < uris.size(); k++) {
                tmp[k] = new File(dir, "pick" + k + ".tmp");
                copy(uris.get(k), tmp[k]);
                if (Lock.decode(ImageDecoder.createSource(tmp[k]), 64) == null) {
                    throw new IOException("Not a readable image");
                }
            }
            for (int k = 0; k < uris.size(); k++) {
                if (!tmp[k].renameTo(Lock.imageFile(this, k))) throw new IOException("Couldn't save image");
            }
            Lock.setImageCount(this, uris.size());
        } finally {
            for (File f : tmp) {
                if (f != null && f.exists()) f.delete();
            }
        }
    }

    private void copy(Uri uri, File dst) throws IOException {
        try (InputStream in = getContentResolver().openInputStream(uri);
             OutputStream out = new FileOutputStream(dst)) {
            if (in == null) throw new IOException("No data");
            byte[] buf = new byte[64 * 1024];
            long total = 0;
            int r;
            while ((r = in.read(buf)) != -1) {
                total += r;
                if (total > MAX_FILE_BYTES) throw new IOException("Too big");
                out.write(buf, 0, r);
            }
        }
    }

    private void onLockPressed() {
        if (!Settings.canDrawOverlays(this)) {
            askOverlayPermission(false);
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Lock for 24 hours?")
                .setMessage("The images will stay in your screen corners for 24 hours. You can't turn it off from this app until then.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Lock", (dlg, which) -> {
                    Lock.start(this);
                    Lock.startService(this);
                    refresh();
                })
                .show();
    }

    private void onAlwaysPressed() {
        if (!Settings.canDrawOverlays(this)) {
            askOverlayPermission(false);
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Always on?")
                .setMessage("The images stay in your screen corners all the time, with no break. "
                        + "Choose the images and size first: they can't be changed afterwards.\n\n"
                        + "The app has no off switch. Only uninstalling it removes this.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Always on", (dlg, which) -> {
                    Lock.startAlways(this);
                    Lock.startService(this);
                    refresh();
                })
                .show();
    }

    private void openMenologio() {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(Lock.MENOLOGIO_URL)));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "No browser found.", Toast.LENGTH_LONG).show();
        }
    }

    private void askOverlayPermission(boolean lockRunning) {
        String msg = lockRunning
                ? "A lock is running but the \"Display over other apps\" permission is off. Turn it back on for Corner Lock."
                : "Corner Lock needs the \"Display over other apps\" permission to draw in your screen corners. Turn it on for Corner Lock, then come back.";
        new AlertDialog.Builder(this)
                .setTitle("Permission needed")
                .setMessage(msg)
                .setCancelable(!lockRunning)
                .setPositiveButton("Open settings", (dlg, which) -> startActivity(new Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName()))))
                .show();
    }
}
