package org.local.applock;

import android.accessibilityservice.AccessibilityService;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityEvent;

public class LockService extends AccessibilityService {
    private static LockService instance;

    @Override protected void onServiceConnected() {
        instance = this;
        LockEngine.get(this).launcher = this;
    }

    @Override public void onDestroy() {
        if (instance == this) {
            instance = null;
            LockEngine.get(this).hideCover();
            LockEngine.get(this).launcher = null;
        }
        super.onDestroy();
    }

    @Override public void onInterrupt() {}

    static void openRecents() {
        LockService s = instance;
        if (s == null) return;
        new Handler(Looper.getMainLooper()).postDelayed(
                () -> s.performGlobalAction(GLOBAL_ACTION_RECENTS), 300);
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event.getPackageName() == null || new Store(this).usageMode()) return;
        LockEngine.get(this).onForeground(event.getPackageName().toString(),
                String.valueOf(event.getClassName()));
    }
}
