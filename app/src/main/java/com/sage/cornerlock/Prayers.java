package com.sage.cornerlock;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;

/**
 * Prayers at fixed times, only while "always on" is set. At the time a notification arrives; as soon as the phone
 * is unlocked (within 30 minutes of the time) the same 5-minute full-screen state as the morning gate starts,
 * with that prayer's text. A time that passes with the phone untouched is simply missed.
 */
final class Prayers {
    static final class Slot {
        final String id, title, text;
        final int hour, minute;
        final boolean readings;   // adds the day's Apostolo and Vangelo, like the morning gate
        Slot(String id, int hour, int minute, String title, String text, boolean readings) {
            this.id = id; this.hour = hour; this.minute = minute; this.title = title; this.text = text; this.readings = readings;
        }
        String time() { return String.format("%02d:%02d", hour, minute); }
    }

    private static final String PADRE_NOSTRO =
            "Padre nostro che sei nei cieli, sia santificato il tuo nome, venga il tuo regno, "
            + "sia fatta la tua volont\u00e0 come in cielo cos\u00ec in terra. Dacci oggi il nostro pane quotidiano "
            + "e rimetti a noi i nostri debiti come anche noi li rimettiamo ai nostri debitori, "
            + "e non abbandonarci alla tentazione, ma liberaci dal male. Amen.";
    private static final String RE_CELESTE =
            "Re celeste, Consolatore, Spirito di verit\u00e0, che sei ovunque e tutto riempi, tesoro di beni e donatore di vita, "
            + "vieni e dimora in noi, purificaci da ogni macchia e salva, o Buono, le nostre anime.";
    private static final String TRISAGIO =
            "Santo Dio, Santo Forte, Santo Immortale, abbi piet\u00e0 di noi. (tre volte)\n\n"
            + "Gloria al Padre e al Figlio e allo Spirito Santo, ora e sempre e nei secoli dei secoli. Amen.";
    private static final String GESU =
            "Signore Ges\u00f9 Cristo, Figlio di Dio, abbi piet\u00e0 di me peccatore.";
    private static final String PASTO =
            "Prima del pasto\n\nGli occhi di tutti sono rivolti a te, Signore, e tu dai loro il cibo a tempo opportuno; "
            + "tu apri la tua mano e sazi ogni vivente di benevolenza. Amen.\n\n"
            + "Dopo il pasto\n\nTi rendiamo grazie, Cristo Dio nostro, perch\u00e9 ci hai saziati dei tuoi beni terreni; "
            + "non privarci del tuo regno celeste, ma come sei venuto in mezzo ai tuoi discepoli, o Salvatore, donaci la pace e salvaci.";

    static final Slot[] SLOTS = {
        new Slot("mattina", 7, 0, "Preghiere del mattino",
                RE_CELESTE + "\n\n" + TRISAGIO + "\n\n" + PADRE_NOSTRO + "\n\n" + GESU, true),
        new Slot("pranzo", 12, 0, "A mezzogiorno, prima del pranzo",
                PASTO + "\n\n" + PADRE_NOSTRO, false),
        new Slot("pomeriggio", 16, 0, "Preghiera del pomeriggio",
                TRISAGIO + "\n\n" + PADRE_NOSTRO + "\n\n" + GESU + " (ripetila lentamente)", false),
        new Slot("cena", 19, 0, "La sera, prima della cena",
                PASTO + "\n\n" + PADRE_NOSTRO, false),
        new Slot("notte", 22, 30, "Preghiera della notte",
                RE_CELESTE + "\n\n" + TRISAGIO + "\n\n" + PADRE_NOSTRO + "\n\n"
                + "Degnati, Signore, di custodirci questa notte senza peccato. Benedetto sei tu, Signore, Dio dei nostri padri, "
                + "e lodato e glorificato \u00e8 il tuo nome nei secoli. Amen.\n\n" + GESU, false),
    };

    private static final long WINDOW_MS = 30L * 60 * 1000;
    private static final String PREFS = "prayers";
    private static final String CHANNEL = "prayer";

    private Prayers() { }

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }

    static Slot byId(String id) {
        for (Slot s : SLOTS) if (s.id.equals(id)) return s;
        return null;
    }

    private static long timeToday(Slot s) {
        return LocalDateTime.of(LocalDate.now(), LocalTime.of(s.hour, s.minute))
                .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }

    /** The prayer whose time has come (within the last 30 minutes) and that was not done today, or null. */
    static Slot due(Context c) {
        long now = System.currentTimeMillis();
        String today = LocalDate.now().toString();
        for (Slot s : SLOTS) {
            long t = timeToday(s);
            if (now >= t && now < t + WINDOW_MS && !today.equals(prefs(c).getString("done_" + s.id, ""))) return s;
        }
        return null;
    }

    /** Called every minute and on unlock. */
    static void check(Context c) {
        if (!Lock.alwaysOn(c) || Gate.active(c)) return;
        Slot s = due(c);
        if (s == null) return;
        String today = LocalDate.now().toString();
        if (Gate.inUse(c)) {
            prefs(c).edit().putString("done_" + s.id, today).apply();
            Gate.startPrayer(c, s.id);
        } else if (!today.equals(prefs(c).getString("notified_" + s.id, ""))) {
            prefs(c).edit().putString("notified_" + s.id, today).apply();
            notifyPrayer(c, s);
        }
    }

    private static void notifyPrayer(Context c, Slot s) {
        try {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Ore di preghiera", NotificationManager.IMPORTANCE_HIGH));
            PendingIntent pi = PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
            Notification n = new Notification.Builder(c, CHANNEL)
                    .setSmallIcon(R.drawable.default_corner)
                    .setContentTitle(s.title)
                    .setContentText("\u00c8 l'ora. Quando sblocchi il telefono, cinque minuti di preghiera.")
                    .setContentIntent(pi).setAutoCancel(true).build();
            nm.notify(1000 + s.hour, n);
        } catch (RuntimeException ignored) { }
    }

    static String summary() {
        StringBuilder sb = new StringBuilder();
        for (Slot s : SLOTS) sb.append(sb.length() == 0 ? "" : ", ").append(s.time()).append(" ").append(s.id);
        return sb.toString();
    }
}
