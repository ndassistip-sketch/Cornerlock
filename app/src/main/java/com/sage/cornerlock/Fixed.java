package com.sage.cornerlock;

import android.content.Context;
import android.provider.Settings;

import java.util.Calendar;

/**
 * The fixed list, on all the time while "always on" is set: social apps and other browsers are pushed back to the
 * home screen, and the mail apps open only in two daily windows. It lifts only inside the 08:00-09:00 window after the
 * day's code, like the removal.
 */
final class Fixed {
    private static final String[] APPS = {
        "com.reddit.frontpage",
        "com.google.android.youtube",
        "com.zhiliaoapp.musically", "com.ss.android.ugc.trill",
        "com.facebook.katana", "com.facebook.lite",
        "com.twitter.android", "com.snapchat.android",
        "com.pinterest", "com.tumblr", "tv.twitch.android.app",
        "com.instagram.barcelona",                                    // Threads (Instagram itself stays open outside focus and rest)
        // browsers other than Chrome
        "org.mozilla.firefox", "org.mozilla.firefox_beta", "org.mozilla.fenix", "com.brave.browser", "com.opera.browser",
        "com.opera.mini.native", "com.microsoft.emmx", "com.sec.android.app.sbrowser", "com.duckduckgo.mobile.android",
        "com.vivaldi.browser", "com.kiwibrowser.browser"
    };
    private static final String[] MAIL = {
        "com.google.android.gm", "com.microsoft.office.outlook", "com.samsung.android.email.provider",
        "ch.protonmail.android", "com.fsck.k9", "com.yahoo.mobile.client.android.mail", "me.bluemail.mail"
    };
    private static final String[] INSTAGRAM = {"com.instagram.android", "com.instagram.lite"};
    /** Windows as {from, to} in minutes since midnight. Mail: 12:00-13:00 and 18:00-19:00. */
    private static final int[][] MAIL_WINDOWS = {{12 * 60, 13 * 60}, {18 * 60, 19 * 60}};
    /** Instagram: one hour a day in total, and only between 07:00 and 22:30 (never at night). */
    private static final long INSTAGRAM_BUDGET_MS = 15L * 60 * 1000;
    private static final int[][] INSTAGRAM_HOURS = {{7 * 60, 22 * 60 + 30}};
    private static final String PREFS = "fixed";

    private Fixed() { }

    private static boolean inWindow(int[][] windows) {
        Calendar now = Calendar.getInstance();
        int m = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
        for (int[] w : windows) if (m >= w[0] && m < w[1]) return true;
        return false;
    }

    static boolean blocked(Context c, String pkg) {
        if (pkg == null || !Lock.alwaysOn(c) || Removal.allowed(c)) return false;
        for (String a : APPS) if (pkg.equals(a)) return true;
        for (String m : MAIL) if (pkg.equals(m)) return !inWindow(MAIL_WINDOWS);
        for (String i : INSTAGRAM) if (pkg.equals(i)) return !inWindow(INSTAGRAM_HOURS) || usedMs(c) >= INSTAGRAM_BUDGET_MS;
        return false;
    }

    static boolean isInstagram(String pkg) {
        for (String i : INSTAGRAM) if (i.equals(pkg)) return true;
        return false;
    }

    private static android.content.SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** Instagram time used today, in milliseconds. */
    static long usedMs(Context c) {
        // One-time reset: the counter of the first version of this feature started from a wrong value.
        if (!prefs(c).getBoolean("ig_reset_1", false)) {
            prefs(c).edit().putBoolean("ig_reset_1", true).putLong("ig_used", 0).apply();
        }
        String today = java.time.LocalDate.now().toString();
        return today.equals(prefs(c).getString("ig_day", "")) ? prefs(c).getLong("ig_used", 0) : 0;
    }

    /** Adds time used on Instagram today (called every second by the counter of the accessibility service). */
    static void addMs(Context c, long ms) {
        String today = java.time.LocalDate.now().toString();
        android.content.SharedPreferences p = prefs(c);
        long used = today.equals(p.getString("ig_day", "")) ? p.getLong("ig_used", 0) : 0;
        p.edit().putString("ig_day", today).putLong("ig_used", used + Math.max(0, ms)).apply();
    }

    static long remainingMs(Context c) { return Math.max(0, INSTAGRAM_BUDGET_MS - usedMs(c)); }

    /** True when a private DNS hostname is already set: from then on its settings screen is locked. */
    static boolean privateDnsSet(Context c) {
        try {
            return "hostname".equals(Settings.Global.getString(c.getContentResolver(), "private_dns_mode"));
        } catch (RuntimeException e) {
            return false;
        }
    }

    static String summary(Context c) {
        long left = remainingMs(c) / 1000;
        return "Fixed list on: Reddit, YouTube, TikTok, Facebook, X, Snapchat and other browsers. Mail only 12-13 and 18-19. "
                + "Instagram: 15 minutes a day, 07:00-22:30 (left today: " + (left / 60) + ":" + String.format(java.util.Locale.ROOT, "%02d", left % 60) + ").";
    }
}
