package com.akhilmulpuri.nerdlauncher;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.os.Build;
import android.view.accessibility.AccessibilityEvent;

/**
 * Zero-event AccessibilityService used exclusively to trigger system sleep (standby)
 * and the native Power/Restart dialog on Android TV without root.
 */
public final class NerdPowerService extends AccessibilityService {

    private static volatile NerdPowerService instance;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // No event types subscribed; intentionally empty.
    }

    @Override
    public void onInterrupt() {
        // Nothing to interrupt.
    }

    @Override
    public boolean onUnbind(Intent intent) {
        if (instance == this) instance = null;
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        if (instance == this) instance = null;
        super.onDestroy();
    }

    static boolean isEnabled() {
        return instance != null;
    }

    /** Puts the TV box into sleep/standby (same action as pressing Power on the remote). */
    static boolean sleep() {
        NerdPowerService s = instance;
        if (s == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false;
        return s.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN);
    }

    /** Opens Android TV's native Power Off / Restart dialog. */
    static boolean openPowerDialog() {
        NerdPowerService s = instance;
        if (s == null) return false;
        return s.performGlobalAction(GLOBAL_ACTION_POWER_DIALOG);
    }
}
