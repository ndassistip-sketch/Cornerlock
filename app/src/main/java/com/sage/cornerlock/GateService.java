package com.sage.cornerlock;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;
import android.content.Intent;
import android.content.SharedPreferences;
import java.util.Locale;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.WindowManager;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.widget.TextView;

/** Brings the gate screen back whenever another app comes to the front during the gate. Reads nothing else. */
public class GateService extends AccessibilityService {
    private long lastFocusToast;
    // Counter shown only on top of Instagram (its daily time is counted here, second by second, while it is on screen).
    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView igView;
    private boolean igOn;
    private String igPkg = "";
    private long igLast;
    private final Runnable igTick = new Runnable() {
        @Override public void run() { tickInstagram(); }
    };

    private void trackInstagram(String p, boolean state) {
        if (Fixed.isInstagram(p)) {
            if (Lock.alwaysOn(this) && !Removal.allowed(this) && !Fixed.blocked(this, p)) startInstagram(p);
            else stopInstagram();
        } else if (state && !p.equals("com.android.systemui") && !p.equals("android")
                && !p.contains("inputmethod") && !p.contains("keyboard")) {
            stopInstagram();
        }
    }

    private void startInstagram(String p) {
        igPkg = p;
        if (igOn) return;
        igOn = true;
        igLast = SystemClock.elapsedRealtime();
        try {
            igView = new TextView(this);
            igView.setTextColor(0xFFFFFFFF);
            igView.setTextSize(13);
            igView.setPadding(28, 10, 28, 10);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(0xB0000000);
            bg.setCornerRadius(60);
            igView.setBackground(bg);
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT);
            lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
            lp.y = (int) (56 * getResources().getDisplayMetrics().density);
            igView.setText(left());
            ((WindowManager) getSystemService(WINDOW_SERVICE)).addView(igView, lp);
        } catch (RuntimeException ex) {
            igView = null;
        }
        handler.removeCallbacks(igTick);
        handler.postDelayed(igTick, 1000);
    }

    private void stopInstagram() {
        if (!igOn) return;
        igOn = false;
        handler.removeCallbacks(igTick);
        if (igView != null) {
            try { ((WindowManager) getSystemService(WINDOW_SERVICE)).removeView(igView); } catch (RuntimeException ignored) { }
            igView = null;
        }
    }

    private String left() {
        long s = Fixed.remainingMs(this) / 1000;
        return "Restano " + (s / 60) + ":" + String.format(Locale.ROOT, "%02d", s % 60);
    }

    private void tickInstagram() {
        if (!igOn) return;
        android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
        android.app.KeyguardManager km = (android.app.KeyguardManager) getSystemService(KEYGUARD_SERVICE);
        if ((pm != null && !pm.isInteractive()) || (km != null && km.isKeyguardLocked())) { stopInstagram(); return; }
        long now = SystemClock.elapsedRealtime();
        Fixed.addMs(this, Math.min(now - igLast, 2000));
        igLast = now;
        if (Fixed.blocked(this, igPkg) || Fixed.remainingMs(this) <= 0) {
            stopInstagram();
            performGlobalAction(GLOBAL_ACTION_HOME);
            android.widget.Toast.makeText(this, "Instagram: per oggi hai finito.", android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        if (igView != null) {
            igView.setText(left());
            igView.setTextColor(Fixed.remainingMs(this) < 120000 ? 0xFFFF6B6B : 0xFFFFFFFF);
        }
        handler.postDelayed(igTick, 1000);
    }

    @Override public void onDestroy() {
        stopInstagram();
        super.onDestroy();
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e == null) return;
        int type = e.getEventType();
        boolean state = type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED;
        CharSequence trackPkg = e.getPackageName();
        if (trackPkg != null) trackInstagram(trackPkg.toString(), state);
        // Content changes (only the package name, never the content) let a window time limit end an app already open.
        if (!state && type != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) return;
        if (state && Lock.alwaysOn(this) && blockRemoval(e)) return;
        if (Focus.active(this)) {
            CharSequence fp = e.getPackageName();
            if (fp != null && !Focus.allowed(this, fp.toString())) {
                performGlobalAction(GLOBAL_ACTION_HOME);
                Focus.blocked(this, fp.toString());
                long now = System.currentTimeMillis();
                if (now - lastFocusToast > 4000) {
                    lastFocusToast = now;
                    String until = java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT)
                            .format(new java.util.Date(Focus.until(this)));
                    android.widget.Toast.makeText(this, "Modalit\u00e0 concentrazione fino alle " + until, android.widget.Toast.LENGTH_SHORT).show();
                }
                return;
            }
        }
        CharSequence fixedPkg = e.getPackageName();
        if (fixedPkg != null && Fixed.blocked(this, fixedPkg.toString())) {
            performGlobalAction(GLOBAL_ACTION_HOME);
            long nowF = System.currentTimeMillis();
            if (nowF - lastFocusToast > 4000) {
                lastFocusToast = nowF;
                android.widget.Toast.makeText(this, "Bloccato dalla lista fissa.", android.widget.Toast.LENGTH_SHORT).show();
            }
            return;
        }
        if (Rest.active(this)) {
            CharSequence rp = e.getPackageName();
            if (rp != null && Rest.blocked(this, rp.toString())) {
                performGlobalAction(GLOBAL_ACTION_HOME);
                long now = System.currentTimeMillis();
                if (now - lastFocusToast > 4000) {
                    lastFocusToast = now;
                    android.widget.Toast.makeText(this, "Riposo: a domani mattina.", android.widget.Toast.LENGTH_SHORT).show();
                }
                return;
            }
        }
        if (!state) return;
        if (!Gate.active(this)) return;
        CharSequence pkg = e.getPackageName();
        if (Gate.allowed(pkg == null ? null : pkg.toString(), getPackageName())) return;
        Gate.show(this);
    }

    /**
     * While always-on is set: the system's uninstall confirmation, the screen that switches off the device
     * administrator (once it is active), the "display over other apps" permission screens, the Accessibility
     * settings (where this service could be switched off) and the multiple-users screen are pushed back. Only window class names are looked at.
     */
    private boolean blockRemoval(AccessibilityEvent e) {
        CharSequence pkg = e.getPackageName(), cls = e.getClassName();
        if (pkg == null || cls == null) return false;
        String p = pkg.toString(), c = cls.toString();
        boolean uninstall = p.contains("packageinstaller") && c.contains("Uninstall");
        boolean adminOff = p.equals("com.android.settings") && c.contains("DeviceAdmin") && Gate.adminActive(this);
        boolean clock = p.equals("com.android.settings") && c.contains("DateTime");   // the window depends on the clock
        // Window titles too: class names differ from phone to phone, the title of the screen is more stable.
        String title = "";
        if (e.getText() != null) title = e.getText().toString().toLowerCase(Locale.ROOT);
        boolean settings = p.equals("com.android.settings") || p.contains("permissioncontroller");
        // The user switcher and the "new user" dialogs live in the system UI (quick settings, lock screen) as well.
        boolean sysui = p.equals("com.android.systemui");
        String lc = c.toLowerCase(Locale.ROOT);
        boolean userish = lc.contains("user") || lc.contains("guest") || title.contains("user") || title.contains("utent")
                || title.contains("guest") || title.contains("ospite");
        // Only the Settings screens are noted (for tuning the blocks), never the system UI, whose text can hold notifications.
        if (settings) {
            getSharedPreferences("seen", MODE_PRIVATE).edit()
                    .putString("settings_window", p + " / " + c + " / " + (title.length() > 60 ? title.substring(0, 60) : title)).apply();
        }
        boolean overlay = settings && (c.contains("Overlay") || c.contains("SystemAlertWindow")
                || title.contains("display over other apps") || title.contains("appear on top") || title.contains("draw over")
                || title.contains("sopra altre app") || title.contains("sovrapposizione"));
        boolean access = settings && (c.contains("Accessibility") || title.contains("accessibility") || title.contains("accessibilit"));
        // Other users and the guest profile would not have Corner Lock: the screen that manages them is pushed back too.
        boolean users = settings && (c.contains("UserSettings") || c.contains("UserDetail") || c.contains("MultiUser")
                || title.contains("multiple users") || title.contains("utenti multipli") || title.contains("pi\u00f9 utenti")
                || title.contains("add user") || title.contains("aggiungi utente") || title.contains("guest") || title.contains("ospite"));
        boolean newUser = (settings || sysui) && (lc.contains("createuser") || lc.contains("adduser") || lc.contains("newuser")
                || lc.contains("usercreat") || lc.contains("userswitch") || lc.contains("exitguest") || lc.contains("guestexit")
                || title.contains("new user") || title.contains("nuovo utente") || title.contains("add user")
                || title.contains("aggiungi utente") || title.contains("add guest") || title.contains("switch user")
                || title.contains("cambia utente"));
        // Once a private DNS (a filter for the whole phone) is set, its screen is locked like the others.
        boolean dns = settings && Fixed.privateDnsSet(this) && (c.contains("PrivateDns") || title.contains("private dns")
                || title.contains("dns privato"));
        if (!uninstall && !adminOff && !clock && !overlay && !access && !users && !newUser && !dns) return false;
        if (Removal.allowed(this)) return false;   // typed today's code, inside 08:00 to 09:00
        performGlobalAction(GLOBAL_ACTION_BACK);
        performGlobalAction(GLOBAL_ACTION_HOME);
        Intent i = new Intent(this, RemovalActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        try { startActivity(i); } catch (RuntimeException ignored) { }
        return true;
    }

    @Override public void onInterrupt() { }
}
