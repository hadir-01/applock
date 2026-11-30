package org.local.applock;

import android.accessibilityservice.AccessibilityService;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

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
        String pkg = event.getPackageName().toString();
        String cls = String.valueOf(event.getClassName());
        boolean contentOnly = event.getEventType() == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED;
        LockEngine engine = LockEngine.get(this);

        // screen content is only looked at on the home screen app
        if (pkg.equals(engine.homePackage()) && new Store(this).recents()) {
            if (recentsShowing(pkg)) {
                engine.onForeground(pkg, "RecentsScreen");
                return;
            }
            if (contentOnly) {
                if (engine.onRecents()) engine.onForeground(pkg, "HomeScreen");
                return;
            }
        }
        if (!contentOnly) engine.onForeground(pkg, cls);
    }

    private boolean recentsShowing(String home) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null || !home.contentEquals(String.valueOf(root.getPackageName()))) return false;
        for (String label : new String[]{"Close all", "\u0625\u063a\u0644\u0627\u0642 \u0627\u0644\u0643\u0644"}) {
            for (AccessibilityNodeInfo node : root.findAccessibilityNodeInfosByText(label)) {
                if (node.isVisibleToUser()) return true;
            }
        }
        return false;
    }
}
