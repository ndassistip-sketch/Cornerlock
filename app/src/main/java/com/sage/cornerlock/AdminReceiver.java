package com.sage.cornerlock;

import android.app.admin.DeviceAdminReceiver;
import android.content.Context;
import android.content.Intent;

/** Registered as a device administrator only so that Android refuses to uninstall the app while it is active. No policies are used. */
public class AdminReceiver extends DeviceAdminReceiver {
    @Override public CharSequence onDisableRequested(Context context, Intent intent) {
        return "Corner Lock e' sempre attivo.";
    }
}
