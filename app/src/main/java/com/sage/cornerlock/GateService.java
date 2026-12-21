package com.sage.cornerlock;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;

/** Brings the gate screen back whenever another app comes to the front during the gate. Reads nothing else. */
public class GateService extends AccessibilityService {
    @Override public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e == null || e.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        if (!Gate.active(this)) return;
        CharSequence pkg = e.getPackageName();
        if (Gate.allowed(pkg == null ? null : pkg.toString(), getPackageName())) return;
        Gate.show(this);
    }

    @Override public void onInterrupt() { }
}
