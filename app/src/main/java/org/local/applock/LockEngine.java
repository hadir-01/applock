package org.local.applock;

import android.content.BroadcastReceiver;
import java.util.Set;
import java.util.HashSet;
import android.view.WindowManager;
import android.view.View;
import android.os.Looper;
import android.os.Handler;
import android.graphics.PixelFormat;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ResolveInfo;
import android.media.AudioManager;
import android.os.SystemClock;
import android.telecom.TelecomManager;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Decides when to lock. Fed by the accessibility service or the usage access service. */
final class LockEngine {
    static final String RECENTS = "#recents";
    private static final List<String> GUARDED = Arrays.asList(
            "com.android.settings", "com.android.packageinstaller",
            "com.google.android.packageinstaller", "com.samsung.android.packageinstaller");
    private static LockEngine instance;

    static synchronized LockEngine get(Context c) {
        if (instance == null) instance = new LockEngine(c.getApplicationContext());
        return instance;
    }

    private final Context context;
    /** Set while the accessibility service runs; it is allowed to open screens. */
    Context launcher;
    private final Store store;
    /** Unlocked apps. Value 0 = in use now, otherwise the time the user left it. */
    private final Map<String, Long> unlocked = new HashMap<>();
    private String current = "";
    private long recentsUntil;
    private boolean recentsOpen;
    private long recentsAsked;
    private String home = "";
    private final Set<String> keyboards = new HashSet<>();
    private long lookedUp;
    private View cover;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable uncover = this::hideCover;

    private LockEngine(Context c) {
        context = c;
        store = new Store(c);
        IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_USER_PRESENT);
        c.registerReceiver(new BroadcastReceiver() {
            @Override public void onReceive(Context x, Intent i) {
                if (Intent.ACTION_SCREEN_OFF.equals(i.getAction())) {
                    unlocked.clear();
                    recentsOpen = false;
                    lookedUp = 0; // read the launcher and keyboards again next time
                } else if (!current.isEmpty() && !RECENTS.equals(current)
                        && !unlocked.containsKey(current) && needsLock(current)) {
                    showLock(current);
                }
            }
        }, filter);
    }

    void lockAll() { unlocked.clear(); }

    void unlock(String pkg) {
        if (RECENTS.equals(pkg)) recentsUntil = SystemClock.elapsedRealtime() + 3000;
        else unlocked.put(pkg, 0L);
    }

    void onForeground(String pkg, String cls) {
        if (!store.hasPassword()) return;
        if (cls.startsWith("android.widget.")) return; // toasts and popups

        lookUp();
        boolean systemUi = pkg.equals("com.android.systemui");
        if (systemUi || pkg.equals(home)) {
            store.addSystemWindow(pkg + " / " + cls);
            String name = cls.toLowerCase(Locale.ROOT);
            if (name.contains("recent") || name.contains("overview")) pkg = RECENTS;
            else if (systemUi) return; // notification shade, fingerprint dialog
        }
        if (pkg.equals("android") || keyboards.contains(pkg)) return;
        if (pkg.equals(context.getPackageName()) && !cls.endsWith("MainActivity")) return;

        if (!pkg.equals(current)) {
            if (unlocked.containsKey(current)) unlocked.put(current, SystemClock.elapsedRealtime());
            current = pkg;
        }
        if (RECENTS.equals(pkg)) {
            if (SystemClock.elapsedRealtime() < recentsUntil) recentsOpen = true;
            long now = SystemClock.elapsedRealtime();
            if (!recentsOpen && now - recentsAsked > 1500 && needsLock(pkg)) {
                recentsAsked = now; // one request, even if several events arrive
                showLock(pkg);
            }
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

    String homePackage() {
        lookUp();
        return home;
    }

    boolean onRecents() { return RECENTS.equals(current); }

    private void showLock(String pkg) {
        showCover();
        (launcher != null ? launcher : context).startActivity(new Intent(context, LockActivity.class)
                .putExtra(LockActivity.TARGET, pkg)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION));
    }

    private boolean needsLock(String pkg) {
        if (pkg.equals(context.getPackageName())) return false; // MainActivity locks itself
        if (store.flag("paused")) return false;
        if (RECENTS.equals(pkg)) return !store.usageMode() && store.recents() && !store.locked().isEmpty();
        // Never block a ringing or active call.
        AudioManager audio = context.getSystemService(AudioManager.class);
        if (audio.getMode() != AudioManager.MODE_NORMAL) {
            TelecomManager t = context.getSystemService(TelecomManager.class);
            if (pkg.equals(t.getDefaultDialerPackage()) || pkg.contains("incallui")) return false;
        }
        return store.locked().contains(pkg) || (store.flag("guard") && GUARDED.contains(pkg));
    }

    /** Refreshed every 30 seconds so a new launcher or keyboard is still noticed. */
    private void lookUp() {
        long now = SystemClock.elapsedRealtime();
        if (lookedUp != 0 && now - lookedUp < 30_000) return;
        lookedUp = now;
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        ResolveInfo r = context.getPackageManager().resolveActivity(i, 0);
        home = r == null ? "" : r.activityInfo.packageName;
        keyboards.clear();
        for (InputMethodInfo k : context.getSystemService(InputMethodManager.class).getEnabledInputMethodList()) {
            keyboards.add(k.getPackageName());
        }
    }

    /** A plain layer shown at once, so the app is hidden while the lock screen opens. */
    private void showCover() {
        if (launcher == null || cover != null) return;
        View v = new View(launcher);
        v.setBackgroundColor(context.getColor(R.color.bg));
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(-1, -1,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.OPAQUE);
        launcher.getSystemService(WindowManager.class).addView(v, p);
        cover = v;
        // never leave the screen covered if the lock screen fails to open
        handler.postDelayed(uncover, 1200);
    }

    void hideCover() {
        handler.removeCallbacks(uncover);
        if (cover == null) return;
        try {
            cover.getContext().getSystemService(WindowManager.class).removeView(cover);
        } catch (IllegalArgumentException ignored) {
            // already gone with the service
        }
        cover = null;
    }
}
