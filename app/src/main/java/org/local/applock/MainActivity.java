package org.local.applock;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.Map;
import java.util.TreeMap;

public class MainActivity extends Activity {
    private static final long[] TIMES = {0, 15_000, 60_000, 300_000, -1};
    private static final String[] NAMES =
            {"Immediately", "After 15 seconds", "After 1 minute", "After 5 minutes", "When screen turns off"};
    private Store store;
    private boolean authed, asking;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        store = new Store(this);
    }

    @Override protected void onResume() {
        super.onResume();
        if (!store.hasPassword()) createPassword();
        else if (authed) build();
        else if (!asking) {
            asking = true;
            setContentView(new View(this));
            startActivityForResult(new Intent(this, SelfLockActivity.class), 1);
        }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        asking = false;
        if (request != 1) return;
        if (result == RESULT_OK) authed = true; else finish();
    }

    @Override protected void onStop() {
        super.onStop();
        if (!asking) authed = false;
    }

    private void createPassword() {
        LinearLayout l = column();
        text(l, "Create a password (at least 6 characters). If you forget it, see the README.");
        EditText a = field(l, "Password");
        EditText b = field(l, "Repeat password");
        button(l, "Save", () -> {
            String s = a.getText().toString();
            if (s.length() < 6) a.setError("Too short");
            else if (!s.equals(b.getText().toString())) b.setError("Does not match");
            else {
                store.setPassword(s);
                authed = true;
                build();
            }
        });
        setContentView(l);
    }

    private void build() {
        LinearLayout l = column();
        button(l, "1. Enable accessibility service",
                () -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));

        DevicePolicyManager dpm = getSystemService(DevicePolicyManager.class);
        ComponentName admin = new ComponentName(this, AdminReceiver.class);
        boolean active = dpm.isAdminActive(admin);
        button(l, active ? "Allow uninstall (turn off device admin)" : "2. Block uninstall (device admin)", () -> {
            if (dpm.isAdminActive(admin)) {
                dpm.removeActiveAdmin(admin);
                store.setFlag("guard", false);
                getWindow().getDecorView().postDelayed(this::build, 700);
            } else {
                startActivity(new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                        .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin));
            }
        });

        Button time = button(l, "Relock: " + NAMES[index()], null);
        time.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setSingleChoiceItems(NAMES, index(), (d, i) -> {
                    store.setDuration(TIMES[i]);
                    d.dismiss();
                    build();
                }).show());

        toggle(l, "Lock Settings and installer (protects the uninstall block)", store.flag("guard"),
                on -> store.setFlag("guard", on));
        toggle(l, "Lock Recent apps screen (experimental)", store.flag("recents"),
                on -> store.setFlag("recents", on));
        text(l, "Last system window: " + store.lastSystemWindow());

        text(l, "\nLocked apps");
        Map<String, String> apps = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo r : getPackageManager().queryIntentActivities(launcher, 0)) {
            String pkg = r.activityInfo.packageName;
            if (!pkg.equals(getPackageName())) {
                apps.put(r.loadLabel(getPackageManager()) + "\n" + pkg, pkg);
            }
        }
        for (Map.Entry<String, String> e : apps.entrySet()) {
            toggle(l, e.getKey(), store.locked().contains(e.getValue()),
                    on -> store.setLocked(e.getValue(), on));
        }
        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        scroll.addView(l);
        setContentView(scroll);
    }

    private int index() {
        for (int i = 0; i < TIMES.length; i++) if (TIMES[i] == store.duration()) return i;
        return 0;
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        l.setPadding(pad, pad, pad, pad);
        return l;
    }

    private void text(LinearLayout l, String s) {
        TextView t = new TextView(this);
        t.setText(s);
        l.addView(t);
    }

    private EditText field(LinearLayout l, String hint) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        l.addView(e);
        return e;
    }

    private Button button(LinearLayout l, String s, Runnable action) {
        Button b = new Button(this);
        b.setText(s);
        if (action != null) b.setOnClickListener(v -> action.run());
        l.addView(b);
        return b;
    }

    private void toggle(LinearLayout l, String s, boolean on, java.util.function.Consumer<Boolean> change) {
        CheckBox c = new CheckBox(this);
        c.setText(s);
        c.setChecked(on);
        c.setOnCheckedChangeListener((v, checked) -> change.accept(checked));
        l.addView(c);
    }
}
