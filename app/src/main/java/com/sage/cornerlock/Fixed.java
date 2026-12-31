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
    /** Instagram: 15:30-16:00 and 23:00-23:30. */
    private static final int[][] INSTAGRAM_WINDOWS = {{15 * 60 + 30, 16 * 60}, {23 * 60, 23 * 60 + 30}};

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
        for (String i : INSTAGRAM) if (pkg.equals(i)) return !inWindow(INSTAGRAM_WINDOWS);
        return false;
    }

    /** True when a private DNS hostname is already set: from then on its settings screen is locked. */
    static boolean privateDnsSet(Context c) {
        try {
            return "hostname".equals(Settings.Global.getString(c.getContentResolver(), "private_dns_mode"));
        } catch (RuntimeException e) {
            return false;
        }
    }

    static String summary() {
        return "Fixed list on: Reddit, YouTube, TikTok, Facebook, X, Snapchat and other browsers. Mail only 12-13 and 18-19. Instagram only 15:30-16:00 and 23:00-23:30.";
    }
}
