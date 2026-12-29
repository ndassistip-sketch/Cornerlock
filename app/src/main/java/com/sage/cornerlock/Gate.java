package com.sage.cornerlock;

import android.app.KeyguardManager;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.PowerManager;
import android.provider.Settings;

/**
 * The morning gate: after at least 8 hours without using the phone, the first unlock starts a 5-minute
 * full-screen state. During it only WhatsApp, the browser (for the Menologio), calls and the keyboard are usable.
 * Only active in "always on" mode.
 */
final class Gate {
    static final long IDLE_MS = 8L * 60 * 60 * 1000;
    static final long DURATION_MS = 5L * 60 * 1000;
    /** After the 5 minutes the button "Ho pregato" must be pressed; if it never is, the state ends by itself after an hour. */
    static final long MAX_MS = 60L * 60 * 1000;

    private static final String PREFS = "cornerlock";
    private static final String K_LAST = "gate_last_active";
    private static final String K_START = "gate_start";
    private static final String K_KIND = "gate_kind";   // "morning" or the id of a Prayers slot

    private Gate() {}

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** True once, for each gate: the Menologio is opened by itself when the gate starts. */
    static boolean takeAutoOpen(Context c) {
        long s = start(c);
        SharedPreferences p = prefs(c);
        if (p.getLong("gate_opened", 0) == s) return false;
        p.edit().putLong("gate_opened", s).apply();
        return true;
    }

    static long lastActive(Context c) { return prefs(c).getLong(K_LAST, 0); }

    /** Starts the ten minutes right now (the self-test button in the app). */
    static void startNow(Context c) {
        prefs(c).edit().putLong(K_START, System.currentTimeMillis()).putString(K_KIND, "morning").apply();
        show(c);
    }

    /** A prayer at its time: the same 5 minutes, with that prayer's text. */
    static void startPrayer(Context c, String slotId) {
        prefs(c).edit().putLong(K_START, System.currentTimeMillis()).putString(K_KIND, slotId).apply();
        show(c);
    }

    static String kind(Context c) { return prefs(c).getString(K_KIND, "morning"); }

    static long start(Context c) { return prefs(c).getLong(K_START, 0); }

    static boolean active(Context c) {
        long s = start(c);
        long now = System.currentTimeMillis();
        return Lock.alwaysOn(c) && s > 0 && now >= s && now - s < MAX_MS && prefs(c).getLong("gate_confirmed", 0) != s;
    }

    /** The 5 minutes are over: the button can be pressed. */
    static boolean timerDone(Context c) {
        return System.currentTimeMillis() - start(c) >= DURATION_MS;
    }

    /** "Ho pregato": ends this gate. Only possible after the 5 minutes. */
    static boolean confirm(Context c) {
        if (!timerDone(c)) return false;
        prefs(c).edit().putLong("gate_confirmed", start(c)).apply();
        if ("notte".equals(kind(c))) Rest.startUntilMorning(c);   // after the night prayer, rest mode until 07:00
        return true;
    }

    static long remainingMs(Context c) {
        return Math.max(0, start(c) + DURATION_MS - System.currentTimeMillis());
    }

    /** The phone is in use right now (or just was). */
    static void touch(Context c) {
        prefs(c).edit().putLong(K_LAST, System.currentTimeMillis()).apply();
    }

    /** The screen is on and the phone is unlocked: someone is really using it. A screen that only lit up for a
     *  notification or a touch, and was never unlocked, does not count. */
    static boolean inUse(Context c) {
        PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
        KeyguardManager km = (KeyguardManager) c.getSystemService(Context.KEYGUARD_SERVICE);
        return pm != null && pm.isInteractive() && km != null && !km.isKeyguardLocked();
    }

    /** Call every minute: while the phone is unlocked and in use, the 8 hours start over. */
    static void markActive(Context c) {
        if (inUse(c)) touch(c);
    }

    /** Call on unlock and when the service starts: begins the gate if the phone went 8 hours or more without being unlocked. */
    static void checkAfterUnlock(Context c) {
        if (!Lock.alwaysOn(c)) { markActive(c); return; }
        long last = prefs(c).getLong(K_LAST, 0);
        long now = System.currentTimeMillis();
        boolean on = inUse(c);
        if (last > 0 && on && now - last >= IDLE_MS && !active(c)) {
            prefs(c).edit().putLong(K_START, now).putString(K_KIND, "morning").apply();
            show(c);
        }
        if (on) touch(c);
        Prayers.check(c);
    }

    static void show(Context c) {
        Intent i = new Intent(c, GateActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        try { c.startActivity(i); } catch (RuntimeException ignored) { }
    }

    /** Packages that stay usable during the gate. */
    static boolean allowed(String pkg, String own) {
        if (pkg == null) return true;
        return pkg.equals(own)
                || pkg.equals("com.whatsapp") || pkg.equals("com.whatsapp.w4b")
                || pkg.equals("com.android.chrome")                       // the Menologio
                || pkg.equals("com.android.systemui")                     // notification shade, volume
                || pkg.equals("android")
                || pkg.equals("com.google.android.dialer") || pkg.equals("com.android.incallui")
                || pkg.equals("com.android.server.telecom") || pkg.equals("com.google.android.apps.tachyon")
                || pkg.startsWith("com.google.android.inputmethod")       // keyboard
                || pkg.equals("com.google.android.permissioncontroller");
    }

    static boolean adminActive(Context c) {
        DevicePolicyManager dpm = (DevicePolicyManager) c.getSystemService(Context.DEVICE_POLICY_SERVICE);
        return dpm != null && dpm.isAdminActive(new ComponentName(c, AdminReceiver.class));
    }

    static boolean serviceEnabled(Context c) {
        String enabled = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (enabled == null) return false;
        String me = new ComponentName(c, GateService.class).flattenToString();
        for (String s : enabled.split(":")) if (s.equalsIgnoreCase(me)) return true;
        return false;
    }
}
