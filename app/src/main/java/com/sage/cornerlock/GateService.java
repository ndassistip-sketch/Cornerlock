package com.sage.cornerlock;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;
import android.content.Intent;
import android.content.SharedPreferences;
import java.util.Locale;

/** Brings the gate screen back whenever another app comes to the front during the gate. Reads nothing else. */
public class GateService extends AccessibilityService {
    @Override public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e == null || e.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        if (Lock.alwaysOn(this) && blockRemoval(e)) return;
        if (!Gate.active(this)) return;
        CharSequence pkg = e.getPackageName();
        if (Gate.allowed(pkg == null ? null : pkg.toString(), getPackageName())) return;
        Gate.show(this);
    }

    /**
     * While always-on is set: the system's uninstall confirmation, the screen that switches off the device
     * administrator (once it is active), the "display over other apps" permission screens, the Accessibility
     * settings (where this service could be switched off) and the multiple-users screen are pushed back. Only window class names are looked at.
     */
    private boolean blockRemoval(AccessibilityEvent e) {
        CharSequence pkg = e.getPackageName(), cls = e.getClassName();
        if (pkg == null || cls == null) return false;
        String p = pkg.toString(), c = cls.toString();
        boolean uninstall = p.contains("packageinstaller") && c.contains("Uninstall");
        boolean adminOff = p.equals("com.android.settings") && c.contains("DeviceAdmin") && Gate.adminActive(this);
        boolean clock = p.equals("com.android.settings") && c.contains("DateTime");   // the window depends on the clock
        // Window titles too: class names differ from phone to phone, the title of the screen is more stable.
        String title = "";
        if (e.getText() != null) title = e.getText().toString().toLowerCase(Locale.ROOT);
        boolean settings = p.equals("com.android.settings") || p.contains("permissioncontroller");
        if (settings) {
            getSharedPreferences("seen", MODE_PRIVATE).edit()
                    .putString("settings_window", p + " / " + c + " / " + title).apply();
        }
        boolean overlay = settings && (c.contains("Overlay") || c.contains("SystemAlertWindow")
                || title.contains("display over other apps") || title.contains("appear on top") || title.contains("draw over")
                || title.contains("sopra altre app") || title.contains("sovrapposizione"));
        boolean access = settings && (c.contains("Accessibility") || title.contains("accessibility") || title.contains("accessibilit"));
        // Other users and the guest profile would not have Corner Lock: the screen that manages them is pushed back too.
        boolean users = settings && (c.contains("UserSettings") || c.contains("UserDetail") || c.contains("MultiUser")
                || title.contains("multiple users") || title.contains("utenti multipli") || title.contains("pi\u00f9 utenti")
                || title.contains("add user") || title.contains("aggiungi utente") || title.contains("guest") || title.contains("ospite"));
        if (!uninstall && !adminOff && !clock && !overlay && !access && !users) return false;
        if (Removal.allowed(this)) return false;   // typed today's code, inside 08:00 to 09:00
        performGlobalAction(GLOBAL_ACTION_BACK);
        performGlobalAction(GLOBAL_ACTION_HOME);
        Intent i = new Intent(this, RemovalActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        try { startActivity(i); } catch (RuntimeException ignored) { }
        return true;
    }

    @Override public void onInterrupt() { }
}
