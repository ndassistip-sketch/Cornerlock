package com.sage.cornerlock;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;
import android.widget.Toast;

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
     * While always-on is set: the system's uninstall confirmation, and the screen that switches off the device
     * administrator (once it is active), are pushed back. Only window class names are looked at, never the content.
     */
    private boolean blockRemoval(AccessibilityEvent e) {
        CharSequence pkg = e.getPackageName(), cls = e.getClassName();
        if (pkg == null || cls == null) return false;
        String p = pkg.toString(), c = cls.toString();
        boolean uninstall = p.contains("packageinstaller") && c.contains("Uninstall");
        boolean adminOff = p.equals("com.android.settings") && c.contains("DeviceAdmin") && Gate.adminActive(this);
        if (!uninstall && !adminOff) return false;
        performGlobalAction(GLOBAL_ACTION_BACK);
        performGlobalAction(GLOBAL_ACTION_HOME);
        Toast.makeText(this, "Corner Lock e' sempre attivo.", Toast.LENGTH_LONG).show();
        return true;
    }

    @Override public void onInterrupt() { }
}
