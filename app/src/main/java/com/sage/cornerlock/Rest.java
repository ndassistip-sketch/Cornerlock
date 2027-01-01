package com.sage.cornerlock;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Calendar;

/**
 * Rest mode: from the night prayer (or a button) until 07:00, a short list of distractions is pushed back to the home
 * screen. Unlike the focus mode, everything else stays open.
 */
final class Rest {
    private static final String PREFS = "rest";
    private static final String[] BLOCKED = {
        "com.android.chrome", "com.google.android.youtube", "com.zhiliaoapp.musically", "com.ss.android.ugc.trill",
        "com.facebook.katana", "com.twitter.android", "com.reddit.frontpage", "com.snapchat.android"
    };

    private Rest() { }

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }

    static long until(Context c) { return prefs(c).getLong("until", 0); }
    static boolean active(Context c) { return until(c) > System.currentTimeMillis(); }

    /** Until the next 07:00. */
    static void startUntilMorning(Context c) {
        Calendar t = Calendar.getInstance();
        t.set(Calendar.HOUR_OF_DAY, 7);
        t.set(Calendar.MINUTE, 0);
        t.set(Calendar.SECOND, 0);
        t.set(Calendar.MILLISECOND, 0);
        if (t.getTimeInMillis() <= System.currentTimeMillis()) t.add(Calendar.DAY_OF_YEAR, 1);
        prefs(c).edit().putLong("until", Math.max(t.getTimeInMillis(), until(c))).apply();
    }

    static boolean blocked(Context c, String pkg) {
        if (pkg == null) return false;
        // The Google app (search, its own browser): closed too, except while the alarm is ringing (voice recognizer).
        if (pkg.equals("com.google.android.googlequicksearchbox")) return !Alarms.ringing(c);
        for (String b : BLOCKED) if (pkg.equals(b)) return true;
        return false;
    }
}
