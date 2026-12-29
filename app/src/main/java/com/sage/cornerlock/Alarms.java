package com.sage.cornerlock;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import java.text.Normalizer;
import java.util.Calendar;
import java.util.Locale;

/**
 * An optional daily alarm. It rings until the Jesus prayer is typed or said. It is meant as an addition to the phone's
 * own alarm, not a replacement.
 */
final class Alarms {
    static final String PHRASE = "Signore Ges\u00f9 Cristo, Figlio di Dio, abbi piet\u00e0 di me peccatore.";
    /** The short form is enough too: quicker to type half asleep, still the prayer. */
    static final String SHORT = "Signore Ges\u00f9 Cristo, abbi piet\u00e0 di me.";
    private static final String PREFS = "alarm";

    private Alarms() { }

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }

    static boolean enabled(Context c) { return prefs(c).getBoolean("on", false); }
    static int hour(Context c) { return prefs(c).getInt("hour", 6); }
    static int minute(Context c) { return prefs(c).getInt("minute", 0); }
    static boolean ringing(Context c) { return prefs(c).getBoolean("ringing", false); }
    static void setRinging(Context c, boolean r) { prefs(c).edit().putBoolean("ringing", r).apply(); }

    static String timeText(Context c) { return String.format(Locale.ROOT, "%02d:%02d", hour(c), minute(c)); }

    static void set(Context c, int hour, int minute) {
        prefs(c).edit().putBoolean("on", true).putInt("hour", hour).putInt("minute", minute).apply();
        schedule(c);
    }

    static void turnOff(Context c) {
        prefs(c).edit().putBoolean("on", false).apply();
        cancel(c);
    }

    private static PendingIntent ring(Context c) {
        return PendingIntent.getBroadcast(c, 77, new Intent(c, AlarmReceiver.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static void cancel(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am != null) am.cancel(ring(c));
    }

    /** Sets the next ring: today at the chosen time if it is still ahead, otherwise tomorrow. */
    static void schedule(Context c) {
        if (!enabled(c)) return;
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        Calendar t = Calendar.getInstance();
        t.set(Calendar.HOUR_OF_DAY, hour(c));
        t.set(Calendar.MINUTE, minute(c));
        t.set(Calendar.SECOND, 0);
        t.set(Calendar.MILLISECOND, 0);
        if (t.getTimeInMillis() <= System.currentTimeMillis() + 1000) t.add(Calendar.DAY_OF_YEAR, 1);
        PendingIntent show = PendingIntent.getActivity(c, 78, new Intent(c, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        try {
            am.setAlarmClock(new AlarmManager.AlarmClockInfo(t.getTimeInMillis(), show), ring(c));
        } catch (SecurityException e) {
            // Exact alarms not allowed: fall back to an inexact one so it still rings, a little late.
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t.getTimeInMillis(), ring(c));
        }
    }

    // ---- what counts as the right words

    private static String letters(String s) {
        String n = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return n.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
    }

    private static int distance(String a, String b) {
        int[] prev = new int[b.length() + 1], cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
            }
            int[] tmp = prev; prev = cur; cur = tmp;
        }
        return prev[b.length()];
    }

    /** Typed: accents, capitals and punctuation do not matter; two wrong letters are forgiven. */
    static boolean typedOk(String typed) {
        if (typed == null) return false;
        String t = letters(typed);
        return distance(t, letters(PHRASE)) <= 2 || distance(t, letters(SHORT)) <= 1;
    }

    /** Said: speech recognition is imperfect, so a few words off (about 15 percent of the letters) are forgiven. */
    static boolean saidOk(String said) {
        if (said == null) return false;
        String t = letters(said);
        for (String p : new String[]{PHRASE, SHORT}) {
            String target = letters(p);
            if (distance(t, target) <= Math.round(target.length() * 0.15f)) return true;
        }
        return false;
    }
}
