package com.sage.cornerlock;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** The alarm time has come: ring, and set tomorrow's. */
public class AlarmReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        Alarms.schedule(context);
        if (!Alarms.enabled(context)) return;
        try {
            context.startForegroundService(new Intent(context, AlarmService.class));
        } catch (RuntimeException ignored) { }
    }
}
