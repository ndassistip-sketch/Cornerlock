package com.sage.cornerlock;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ResolveInfo;

/**
 * Focus mode: started with a button for a fixed time, it can't be ended earlier. While it lasts, every app except
 * calls, WhatsApp, Kindle, Claude (and optionally Discord) is pushed back to the home screen by the accessibility service.
 */
final class Focus {
    private static final String PREFS = "focus";
    private static final String K_UNTIL = "until", K_DISCORD = "discord", K_CHROME = "chrome", K_YOUTUBE = "youtube";

    private Focus() { }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static long until(Context c) { return prefs(c).getLong(K_UNTIL, 0); }
    static boolean active(Context c) { return until(c) > System.currentTimeMillis(); }
    static boolean discord(Context c) { return prefs(c).getBoolean(K_DISCORD, false); }
    static boolean chrome(Context c) { return prefs(c).getBoolean(K_CHROME, false); }
    static boolean youtube(Context c) { return prefs(c).getBoolean(K_YOUTUBE, false); }

    /** Starts, or lengthens: a running focus is never shortened. */
    static void start(Context c, int hours, boolean discord, boolean chrome, boolean youtube) {
        long end = System.currentTimeMillis() + hours * 3_600_000L;
        prefs(c).edit().putLong(K_UNTIL, Math.max(end, until(c))).putBoolean(K_DISCORD, discord).putBoolean(K_CHROME, chrome).putBoolean(K_YOUTUBE, youtube).apply();
    }

    private static String launcher(Context c) {
        try {
            Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
            ResolveInfo ri = c.getPackageManager().resolveActivity(home, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY);
            return ri == null ? null : ri.activityInfo.packageName;
        } catch (RuntimeException e) {
            return null;
        }
    }

    static String lastBlocked(Context c) { return prefs(c).getString("last_blocked", ""); }
    static void blocked(Context c, String pkg) { prefs(c).edit().putString("last_blocked", pkg).apply(); }

    static boolean allowed(Context c, String pkg) {
        if (pkg == null) return true;
        if (pkg.equals(c.getPackageName())
                || pkg.equals("com.whatsapp") || pkg.equals("com.whatsapp.w4b")
                || pkg.equals("com.amazon.kindle")
                || pkg.equals("com.anthropic.claude")
                || pkg.equals("com.openai.chatgpt")
                || pkg.equals("com.google.android.apps.bard")             // Gemini
                || pkg.equals("com.google.android.apps.youtube.music")    // music only
                || pkg.equals("com.android.systemui") || pkg.equals("android")
                || pkg.equals("com.google.android.dialer") || pkg.equals("com.android.incallui")
                || pkg.equals("com.android.server.telecom") || pkg.equals("com.google.android.apps.tachyon")
                || pkg.equals("com.google.android.contacts") || pkg.equals("com.android.contacts")
                || pkg.contains("inputmethod") || pkg.contains("keyboard")   // keyboards
                || pkg.equals("com.google.android.permissioncontroller")
                || pkg.equals("com.google.android.gms")
                || pkg.contains("deskclock") || pkg.contains("clockpackage")   // clock and alarms, whatever the phone brand
                || pkg.equals("com.android.emergency")) return true;
        if (Alarms.ringing(c) && pkg.contains("googlequicksearchbox")) return true;   // the voice recognizer of the alarm
        if (pkg.equals("com.discord")) return discord(c);
        if (pkg.equals("com.google.android.youtube")) return youtube(c);     // Shorts live inside it and can't be told apart
        if (pkg.equals("com.android.chrome")) return chrome(c);               // the Menologio: only if asked for
        String home = launcher(c);
        return home != null && pkg.equals(home);
    }
}
