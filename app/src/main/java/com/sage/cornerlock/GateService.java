package com.sage.cornerlock;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;
import android.content.Intent;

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
     * administrator (once it is active), the "display over other apps" permission screens and the Accessibility
     * settings (where this service could be switched off) are pushed back. Only window class names are looked at.
     */
    private boolean blockRemoval(AccessibilityEvent e) {
        CharSequence pkg = e.getPackageName(), cls = e.getClassName();
        if (pkg == null || cls == null) return false;
        String p = pkg.toString(), c = cls.toString();
        boolean uninstall = p.contains("packageinstaller") && c.contains("Uninstall");
        boolean adminOff = p.equals("com.android.settings") && c.contains("DeviceAdmin") && Gate.adminActive(this);
        boolean clock = p.equals("com.android.settings") && c.contains("DateTime");   // the window depends on the clock
        boolean overlay = p.equals("com.android.settings") && (c.contains("Overlay") || c.contains("SystemAlertWindow"));
        boolean access = p.equals("com.android.settings") && c.contains("Accessibility");
        if (!uninstall && !adminOff && !clock && !overlay && !access) return false;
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
