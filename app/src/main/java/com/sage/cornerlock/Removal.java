package com.sage.cornerlock;

import android.content.Context;
import android.content.SharedPreferences;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;

/**
 * Uninstalling (and the other ways of undoing always-on) is possible only between 08:00 and 09:00 local time,
 * and only after typing that day's code, which the app itself shows during that hour.
 * The first correct code only registers a request; the removal opens the next day, in the same window.
 */
final class Removal {
    static final int FROM_HOUR = 8, TO_HOUR = 9;
    static final long GRACE_MS = 10L * 60 * 1000;

    private static final String PREFS = "cornerlock";
    private static final String K_OK_UNTIL = "removal_ok_until";
    private static final String K_REQUESTED = "removal_requested_on";

    private Removal() {}

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static boolean inWindow() {
        int h = LocalTime.now().getHour();
        return h >= FROM_HOUR && h < TO_HOUR;
    }

    /** End of today's window, in epoch milliseconds. */
    static long windowEnd() {
        return LocalDate.now().atTime(TO_HOUR, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }

    static String codeFor(String isoDate) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] h = md.digest(("cornerlock-removal|" + isoDate).getBytes(StandardCharsets.UTF_8));
            long v = ((h[0] & 0xFFL) << 24) | ((h[1] & 0xFFL) << 16) | ((h[2] & 0xFFL) << 8) | (h[3] & 0xFFL);
            return String.format("%06d", v % 1_000_000L);
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    static String todaysCode() { return codeFor(LocalDate.now().toString()); }

    /** The code was typed correctly during the window, and the short grace period has not ended. */
    static boolean allowed(Context c) {
        long until = prefs(c).getLong(K_OK_UNTIL, 0);
        return inWindow() && System.currentTimeMillis() < until;
    }

    enum Result { WRONG, REQUESTED, ALREADY_REQUESTED, OK }

    /** The day a removal was requested, or "" if none. */
    static String requestedOn(Context c) { return prefs(c).getString(K_REQUESTED, ""); }

    static Result confirm(Context c, String typed) {
        if (!inWindow() || typed == null || !typed.trim().equals(todaysCode())) return Result.WRONG;
        LocalDate today = LocalDate.now();
        String req = requestedOn(c);
        if (req.equals(today.toString())) return Result.ALREADY_REQUESTED;
        if (!req.isEmpty() && LocalDate.parse(req).plusDays(1).equals(today)) {
            long until = Math.min(System.currentTimeMillis() + GRACE_MS, windowEnd());
            prefs(c).edit().putLong(K_OK_UNTIL, until).remove(K_REQUESTED).apply();
            return Result.OK;
        }
        // No request, or one that went stale (a missed day): start over, the removal opens tomorrow.
        prefs(c).edit().putString(K_REQUESTED, today.toString()).apply();
        return Result.REQUESTED;
    }

    static long okUntil(Context c) { return prefs(c).getLong(K_OK_UNTIL, 0); }
}
