package com.sage.cornerlock;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.ImageDecoder;
import android.graphics.drawable.AnimatedImageDrawable;
import android.graphics.drawable.Drawable;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;

/** Stores the lock state (24-hour lock or always on), the daily pause, the chosen size and images. */
final class Lock {
    static final long DURATION_MS = 24L * 60 * 60 * 1000;
    static final int MAX_IMAGES = 4;
    static final long PAUSE_MS = 10L * 60 * 1000;
    static final String MENOLOGIO_URL = "https://claude.ai/artifact/DirxjtWFD137rJtQLVvUcS";

    /** Built-in icons, one per corner, clockwise from top-left. */
    private static final int[] DEFAULTS = {
            R.drawable.default_corner1, R.drawable.default_corner2,
            R.drawable.default_corner3, R.drawable.default_corner4
    };

    static final String[] SIZE_NAMES = {"Small", "Medium", "Large"};
    static final int[] SIZE_DP = {40, 56, 72};

    private static final String PREFS = "cornerlock";
    private static final String KEY_UNTIL = "until";
    private static final String KEY_SIZE = "size";
    private static final String KEY_COUNT = "count";
    private static final String KEY_ALWAYS = "always";
    private static final String KEY_PAUSE_UNTIL = "pause_until";
    private static final String KEY_LAST_UNLOCK = "last_unlock";

    private Lock() {}

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static long until(Context c) {
        return prefs(c).getLong(KEY_UNTIL, 0);
    }

    /** True while the 24-hour lock is running. */
    static boolean timedLock(Context c) {
        return until(c) > System.currentTimeMillis();
    }

    static boolean alwaysOn(Context c) {
        return prefs(c).getBoolean(KEY_ALWAYS, false);
    }

    /** The corners are meant to be on: a 24-hour lock is running, or always-on is set. */
    static boolean enforced(Context c) {
        return alwaysOn(c) || timedLock(c);
    }

    static long pauseUntil(Context c) {
        return prefs(c).getLong(KEY_PAUSE_UNTIL, 0);
    }

    /** The daily 10-minute break is running right now. */
    static boolean paused(Context c) {
        return pauseUntil(c) > System.currentTimeMillis();
    }

    static void start(Context c) {
        prefs(c).edit().putLong(KEY_UNTIL, System.currentTimeMillis() + DURATION_MS).commit();
    }

    static void startAlways(Context c) {
        prefs(c).edit().putBoolean(KEY_ALWAYS, true).commit();
    }

    static void clear(Context c) {
        prefs(c).edit().remove(KEY_UNTIL).commit();
    }

    static String today() {
        return LocalDate.now().toString();   // yyyy-MM-dd in the phone's own time zone
    }

    static boolean unlockUsedToday(Context c) {
        return today().equals(prefs(c).getString(KEY_LAST_UNLOCK, ""));
    }

    enum Unlock { OK, WRONG_CODE, ALREADY_USED, NOT_ALWAYS_ON }

    /** One 10-minute break per calendar day, and only with the code the Menologio gives after the readings. */
    static Unlock unlock(Context c, String typed) {
        if (!alwaysOn(c)) return Unlock.NOT_ALWAYS_ON;
        if (unlockUsedToday(c)) return Unlock.ALREADY_USED;
        if (!UnlockCode.matches(typed, today())) return Unlock.WRONG_CODE;
        prefs(c).edit()
                .putLong(KEY_PAUSE_UNTIL, System.currentTimeMillis() + PAUSE_MS)
                .putString(KEY_LAST_UNLOCK, today())
                .commit();
        return Unlock.OK;
    }

    static int sizeIndex(Context c) {
        int i = prefs(c).getInt(KEY_SIZE, 1);
        return (i >= 0 && i < SIZE_DP.length) ? i : 1;
    }

    static void setSizeIndex(Context c, int i) {
        prefs(c).edit().putInt(KEY_SIZE, i).commit();
    }

    /** How many images the user picked (0 = use the built-in default). */
    static int imageCount(Context c) {
        int n = prefs(c).getInt(KEY_COUNT, 0);
        return (n >= 0 && n <= MAX_IMAGES) ? n : 0;
    }

    static void setImageCount(Context c, int n) {
        prefs(c).edit().putInt(KEY_COUNT, n).commit();
    }

    static File imageFile(Context c, int i) {
        return new File(c.getFilesDir(), "corner" + i + ".img");
    }

    /**
     * Image for one corner (0..3, clockwise from top-left), scaled to fit sizePx.
     * With fewer images than corners they repeat, so 2 images sit on opposite diagonals.
     * Animated GIF and WebP files play on a loop.
     */
    static Drawable loadDrawable(Context c, int corner, int sizePx) {
        int n = imageCount(c);
        if (n > 0) {
            Drawable d = decode(ImageDecoder.createSource(imageFile(c, corner % n)), sizePx);
            if (d != null) return d;
        }
        int res = DEFAULTS[corner % DEFAULTS.length];
        Drawable d = decode(ImageDecoder.createSource(c.getResources(), res), sizePx);
        return d != null ? d : c.getDrawable(res);
    }

    static Drawable decode(ImageDecoder.Source src, int sizePx) {
        try {
            Drawable d = ImageDecoder.decodeDrawable(src, (decoder, info, s) -> {
                int w = info.getSize().getWidth();
                int h = info.getSize().getHeight();
                float scale = Math.min(1f, (float) sizePx / Math.max(w, h));
                decoder.setTargetSize(Math.max(1, Math.round(w * scale)), Math.max(1, Math.round(h * scale)));
            });
            if (d instanceof AnimatedImageDrawable) {
                AnimatedImageDrawable a = (AnimatedImageDrawable) d;
                a.setRepeatCount(AnimatedImageDrawable.REPEAT_INFINITE);
                a.start();
            }
            return d;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    static void startService(Context c) {
        c.startForegroundService(new Intent(c, OverlayService.class));
    }

    static String remainingText(long ms) {
        if (ms < 0) ms = 0;
        long totalMin = (ms + 59_999) / 60_000;
        long h = totalMin / 60;
        long m = totalMin % 60;
        return h + "h " + m + "m";
    }
}
