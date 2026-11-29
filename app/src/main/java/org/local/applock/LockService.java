package org.local.applock;

import android.accessibilityservice.AccessibilityService;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ResolveInfo;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.telecom.TelecomManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class LockService extends AccessibilityService {
    static final String RECENTS = "#recents";
    private static final List<String> GUARDED = Arrays.asList(
            "com.android.settings", "com.android.packageinstaller",
            "com.google.android.packageinstaller", "com.samsung.android.packageinstaller");
    private static LockService instance;

    /** Unlocked apps. Value 0 = in use now, otherwise the time the user left it. */
    private final Map<String, Long> unlocked = new HashMap<>();
    private String current = "";
    private long recentsUntil;
    private boolean recentsOpen;
    private Store store;

    private final BroadcastReceiver screenOff = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (Intent.ACTION_SCREEN_OFF.equals(i.getAction())) {
                unlocked.clear();
                recentsOpen = false;
            } else if (!current.isEmpty() && !RECENTS.equals(current)
                    && !unlocked.containsKey(current) && needsLock(current)) {
                showLock(current);
            }
        }
    };

    @Override protected void onServiceConnected() {
        instance = this;
        store = new Store(this);
        IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_USER_PRESENT);
        registerReceiver(screenOff, filter);
    }

    @Override public void onDestroy() {
        if (instance == this) {
            instance = null;
            unregisterReceiver(screenOff);
        }
        super.onDestroy();
    }

    @Override public void onInterrupt() {}

    static void lockAll() {
        if (instance != null) instance.unlocked.clear();
    }

    static void unlock(String pkg) {
        LockService s = instance;
        if (s == null) return;
        if (!RECENTS.equals(pkg)) {
            s.unlocked.put(pkg, 0L);
        } else {
            s.recentsUntil = SystemClock.elapsedRealtime() + 3000;
            new Handler(Looper.getMainLooper()).postDelayed(
                    () -> s.performGlobalAction(GLOBAL_ACTION_RECENTS), 300);
        }
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        if (store == null || event.getPackageName() == null || !store.hasPassword()) return;
        String pkg = event.getPackageName().toString();
        String cls = String.valueOf(event.getClassName());
        if (cls.startsWith("android.widget.")) return; // toasts and popups

        boolean systemUi = pkg.equals("com.android.systemui");
        if (systemUi || pkg.equals(homePackage())) {
            store.setLastSystemWindow(pkg + " / " + cls);
            if (cls.toLowerCase(java.util.Locale.ROOT).contains("recents")) pkg = RECENTS;
            else if (systemUi) return; // notification shade, fingerprint dialog
        }
        if (pkg.equals("android") || isKeyboard(pkg)) return;
        if (pkg.equals(getPackageName()) && !cls.endsWith("MainActivity")) return;

        if (!pkg.equals(current)) {
            if (unlocked.containsKey(current)) unlocked.put(current, SystemClock.elapsedRealtime());
            current = pkg;
        }
        if (RECENTS.equals(pkg)) {
            if (SystemClock.elapsedRealtime() < recentsUntil) recentsOpen = true;
            if (!recentsOpen && needsLock(pkg)) showLock(pkg);
            return;
        }
        recentsOpen = false;
        if (!needsLock(pkg)) return;

        Long left = unlocked.get(pkg);
        long limit = store.duration();
        if (left != null && (left == 0 || limit < 0
                || SystemClock.elapsedRealtime() - left < limit)) {
            unlocked.put(pkg, 0L);
            return;
        }
        unlocked.remove(pkg);
        showLock(pkg);
    }

    private void showLock(String pkg) {
        startActivity(new Intent(this, LockActivity.class)
                .putExtra(LockActivity.TARGET, pkg)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION));
    }

    private boolean needsLock(String pkg) {
        if (pkg.equals(getPackageName())) return false; // MainActivity locks itself
        if (store.flag("paused")) return false;
        if (RECENTS.equals(pkg)) return store.flag("recents") && !store.locked().isEmpty();
        // Never block a ringing or active call.
        AudioManager audio = getSystemService(AudioManager.class);
        if (audio.getMode() != AudioManager.MODE_NORMAL) {
            TelecomManager t = getSystemService(TelecomManager.class);
            if (pkg.equals(t.getDefaultDialerPackage()) || pkg.contains("incallui")) return false;
        }
        return store.locked().contains(pkg) || (store.flag("guard") && GUARDED.contains(pkg));
    }

    private String homePackage() {
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        ResolveInfo r = getPackageManager().resolveActivity(home, 0);
        return r == null ? "" : r.activityInfo.packageName;
    }

    private boolean isKeyboard(String pkg) {
        for (InputMethodInfo i : getSystemService(InputMethodManager.class).getEnabledInputMethodList()) {
            if (i.getPackageName().equals(pkg)) return true;
        }
        return false;
    }
}
