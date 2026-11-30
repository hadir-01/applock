package org.local.applock;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class MainActivity extends Activity {
    private static final long[] TIMES =
            {0, 15_000, 30_000, 60_000, 300_000, 600_000, 1_800_000, -1};

    private static final class App {
        String name, pkg;
        ResolveInfo info;
    }

    private Store store;
    private boolean authed, asking, inSettings;
    private final List<App> all = new ArrayList<>();
    private final List<App> shown = new ArrayList<>();
    private String query = "";

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        store = new Store(this);
    }

    @Override protected void onResume() {
        super.onResume();
        MonitorService.sync(this);
        if (!store.hasPassword()) createPassword();
        else if (authed) refresh();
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

    @Override public void onBackPressed() {
        if (authed && inSettings) {
            inSettings = false;
            refresh();
        } else super.onBackPressed();
    }

    private void refresh() {
        MonitorService.sync(this);
        if (inSettings) showSettings(); else showHome();
    }

    private LinearLayout page() {
        LinearLayout l = Ui.column(this);
        int p = Ui.dp(this, 20);
        l.setPadding(p, p, p, 0);
        l.setFitsSystemWindows(false);
        return l;
    }

    private void createPassword() {
        LinearLayout l = page();
        Ui.add(l, Ui.text(this, "Welcome", 30, R.color.text, true), 24);
        Ui.add(l, Ui.text(this, "Create a password or PIN of at least 6 characters.", 15, R.color.sub, false), 6);
        EditText a = Ui.add(l, Ui.field(this, "Password", true, false), 24);
        EditText b = Ui.add(l, Ui.field(this, "Repeat password", true, false), 12);
        Ui.add(l, Ui.button(this, "Save", true, () -> {
            if (!valid(a, b)) return;
            store.setPassword(a.getText().toString());
            authed = true;
            showHome();
        }), 20);
        setContentView(l);
    }

    private boolean valid(EditText a, EditText b) {
        String s = a.getText().toString();
        if (s.length() < 6) a.setError("At least 6 characters");
        else if (!s.equals(b.getText().toString())) b.setError("Does not match");
        else return true;
        return false;
    }

    private boolean ready() {
        return store.usageMode() ? MonitorService.ready(this) : serviceOn();
    }

    private void openSetup() {
        if (!store.usageMode()) {
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        } else if (!MonitorService.usageAllowed(this)) {
            startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
        } else {
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    android.net.Uri.parse("package:" + getPackageName())));
        }
    }

    private void chooseMethod() {
        String[] names = {"Accessibility (faster, can lock recent apps)",
                "Usage access (no accessibility, cannot lock recent apps)"};
        new AlertDialog.Builder(this).setTitle("Detection method")
                .setSingleChoiceItems(names, store.usageMode() ? 1 : 0, (d, i) -> {
                    store.setFlag("usage", i == 1);
                    d.dismiss();
                    refresh();
                }).show();
    }

    private boolean serviceOn() {
        String on = Settings.Secure.getString(getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        return on != null && on.contains(getPackageName() + "/");
    }

    private void showHome() {
        loadApps();
        LinearLayout l = page();

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(Ui.text(this, "App Lock", 30, R.color.text, true), new LinearLayout.LayoutParams(0, -2, 1));
        top.addView(Ui.button(this, "Lock now", false, () -> {
            LockEngine.get(this).lockAll();
            Toast.makeText(this, "All apps locked", Toast.LENGTH_SHORT).show();
        }));
        TextView gap = new TextView(this);
        top.addView(gap, new LinearLayout.LayoutParams(Ui.dp(this, 8), 1));
        top.addView(Ui.button(this, "Settings", false, () -> {
            inSettings = true;
            showSettings();
        }));
        Ui.add(l, top, 0);

        // status card
        LinearLayout status = Ui.card(this);
        status.setBackground(Ui.round(this, R.color.soft, 22));
        boolean service = ready();
        boolean paused = store.flag("paused");
        String title = !service ? "Setup needed" : paused ? "Protection is off" : "Protection is on";
        String detail = !service ? store.usageMode() ? "Tap to allow usage access and display over other apps"
                : "Tap to turn on the accessibility service"
                : store.locked().size() + " apps locked";
        if (service) {
            Switch s = Ui.toggle(this, !paused);
            s.setText(title);
            s.setTextSize(18);
            s.setTextColor(getColor(R.color.text));
            s.setOnCheckedChangeListener((v, on) -> {
                store.setFlag("paused", !on);
                showHome();
            });
            Ui.add(status, s, 0);
        } else {
            Ui.add(status, Ui.text(this, title, 18, R.color.text, true), 0);
            status.setOnClickListener(v -> openSetup());
        }
        Ui.add(status, Ui.text(this, detail, 14, R.color.sub, false), 4);
        Ui.add(l, status, 16);
        item(l, "Unlock timer", timeName(store.duration()), this::chooseTime);

        EditText search = Ui.add(l, Ui.field(this, "Search apps", false, false), 12);
        search.setText(query);

        BaseAdapter adapter = new BaseAdapter() {
            @Override public int getCount() { return shown.size(); }
            @Override public Object getItem(int i) { return shown.get(i); }
            @Override public long getItemId(int i) { return i; }
            @Override public View getView(int i, View old, ViewGroup parent) { return row(shown.get(i)); }
        };
        filter();
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                query = s.toString();
                filter();
                adapter.notifyDataSetChanged();
            }
        });
        ListView list = new ListView(this);
        list.setDivider(null);
        list.setDividerHeight(Ui.dp(this, 8));
        list.setVerticalScrollBarEnabled(false);
        list.setSelector(android.R.color.transparent);
        list.setAdapter(adapter);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, 0, 1);
        p.topMargin = Ui.dp(this, 12);
        l.addView(list, p);
        setContentView(l);
        list.requestFocus();
    }

    private View row(App app) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        int p = Ui.dp(this, 14);
        r.setPadding(p, p, p, p);
        r.setBackground(Ui.round(this, R.color.card, 20));
        ImageView icon = new ImageView(this);
        icon.setImageDrawable(app.info.loadIcon(getPackageManager()));
        r.addView(icon, new LinearLayout.LayoutParams(Ui.dp(this, 42), Ui.dp(this, 42)));
        boolean on = store.locked().contains(app.pkg);
        LinearLayout names = Ui.column(this);
        names.setPadding(p, 0, p, 0);
        names.addView(Ui.text(this, app.name, 16, R.color.text, true));
        TextView state = Ui.text(this, on ? "Locked" : "Not locked", 13, on ? R.color.primary : R.color.sub, false);
        names.addView(state);
        r.addView(names, new LinearLayout.LayoutParams(0, -2, 1));
        Switch s = Ui.toggle(this, on);
        s.setContentDescription("Lock " + app.name);
        s.setOnCheckedChangeListener((v, checked) -> {
            store.setLocked(app.pkg, checked);
            state.setText(checked ? "Locked" : "Not locked");
            state.setTextColor(getColor(checked ? R.color.primary : R.color.sub));
        });
        r.addView(s);
        return r;
    }

    /** Locked apps first, then by name. The order only changes when the screen is rebuilt. */
    private void loadApps() {
        all.clear();
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        Set<String> seen = new java.util.HashSet<>();
        for (ResolveInfo info : getPackageManager().queryIntentActivities(launcher, 0)) {
            App a = new App();
            a.pkg = info.activityInfo.packageName;
            if (a.pkg.equals(getPackageName()) || !seen.add(a.pkg)) continue;
            a.name = info.loadLabel(getPackageManager()).toString();
            a.info = info;
            all.add(a);
        }
        Set<String> locked = store.locked();
        all.sort((x, y) -> {
            int c = Boolean.compare(locked.contains(y.pkg), locked.contains(x.pkg));
            return c != 0 ? c : x.name.compareToIgnoreCase(y.name);
        });
    }

    private void filter() {
        shown.clear();
        String q = query.trim().toLowerCase();
        for (App a : all) if (a.name.toLowerCase().contains(q)) shown.add(a);
    }

    private void showSettings() {
        LinearLayout l = page();
        l.setPadding(l.getPaddingLeft(), l.getPaddingTop(), l.getPaddingRight(), Ui.dp(this, 24));
        Ui.add(l, Ui.text(this, "Settings", 30, R.color.text, true), 0);

        item(l, "Unlock timer", timeName(store.duration()), this::chooseTime);
        item(l, "Detection method", store.usageMode() ? "Usage access" : "Accessibility", this::chooseMethod);
        if (store.usageMode()) {
            item(l, "Usage access", MonitorService.usageAllowed(this) ? "Allowed" : "Tap to allow",
                    () -> startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)));
            item(l, "Display over other apps", Settings.canDrawOverlays(this) ? "Allowed" : "Tap to allow",
                    () -> startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            android.net.Uri.parse("package:" + getPackageName()))));
        } else {
            item(l, "Accessibility service", serviceOn() ? "On" : "Off, tap to turn on",
                    () -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        }
        item(l, "Change password", "Password or PIN", this::changePassword);

        DevicePolicyManager dpm = getSystemService(DevicePolicyManager.class);
        ComponentName admin = new ComponentName(this, AdminReceiver.class);
        item(l, "Block uninstall", dpm.isAdminActive(admin) ? "On, tap to turn off" : "Off, tap to turn on", () -> {
            if (dpm.isAdminActive(admin)) {
                dpm.removeActiveAdmin(admin);
                store.setFlag("guard", false);
                getWindow().getDecorView().postDelayed(() -> {
                    if (authed && inSettings) showSettings();
                }, 700);
            } else {
                startActivity(new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                        .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin));
            }
        });
        option(l, "Lock Settings and installer", "Protects the uninstall block", "guard");
        if (!store.usageMode()) {
            option(l, "Lock recent apps", "Asks before previews are shown. Experimental", "recents");
        }

        List<String> fails = store.failures();
        item(l, "Failed attempts", fails.isEmpty() ? "None" : fails.size() + " saved, tap to see", () ->
                new AlertDialog.Builder(this)
                        .setTitle("Failed attempts")
                        .setMessage(fails.isEmpty() ? "None" : String.join("\n", fails))
                        .setPositiveButton("Close", null)
                        .setNegativeButton("Clear", (d, w) -> {
                            store.clearFailures();
                            showSettings();
                        }).show());
        item(l, "Last system windows", store.systemWindows(), () -> {});

        ScrollView scroll = new ScrollView(this);
        scroll.addView(l);
        setContentView(scroll);
    }

    private void item(LinearLayout l, String title, String detail, Runnable action) {
        LinearLayout c = Ui.card(this);
        c.addView(Ui.text(this, title, 16, R.color.text, true));
        c.addView(Ui.text(this, detail, 13, R.color.sub, false));
        c.setOnClickListener(v -> action.run());
        Ui.add(l, c, 10);
    }

    private void option(LinearLayout l, String title, String detail, String key) {
        LinearLayout c = Ui.card(this);
        Switch s = Ui.toggle(this, key.equals("recents") ? store.recents() : store.flag(key));
        s.setText(title);
        s.setTextSize(16);
        s.setTextColor(getColor(R.color.text));
        s.setOnCheckedChangeListener((v, on) -> store.setFlag(key, on));
        c.addView(s);
        c.addView(Ui.text(this, detail, 13, R.color.sub, false));
        Ui.add(l, c, 10);
    }

    private void changePassword() {
        LinearLayout l = Ui.column(this);
        int p = Ui.dp(this, 20);
        l.setPadding(p, p, p, 0);
        EditText old = Ui.add(l, Ui.field(this, "Current password", true, false), 0);
        EditText a = Ui.add(l, Ui.field(this, "New password", true, false), 10);
        EditText b = Ui.add(l, Ui.field(this, "Repeat new password", true, false), 10);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Change password").setView(l)
                .setPositiveButton("Save", null).setNegativeButton("Cancel", null).create();
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (!valid(a, b)) return;
            if (!store.check(old.getText().toString())) {
                old.setError(store.waitSeconds() > 0 ? "Wait " + store.waitSeconds() + " s" : "Wrong password");
                return;
            }
            store.setPassword(a.getText().toString());
            dialog.dismiss();
            Toast.makeText(this, "Password changed", Toast.LENGTH_SHORT).show();
        });
    }

    private static String timeName(long ms) {
        if (ms < 0) return "Until the screen turns off";
        if (ms == 0) return "Ask every time";
        if (ms < 60_000) return ms / 1000 + " seconds after leaving the app";
        long m = ms / 60_000;
        return m + (m == 1 ? " minute" : " minutes") + " after leaving the app";
    }

    private void chooseTime() {
        String[] names = new String[TIMES.length + 1];
        int selected = TIMES.length;
        for (int i = 0; i < TIMES.length; i++) {
            names[i] = timeName(TIMES[i]);
            if (TIMES[i] == store.duration()) selected = i;
        }
        names[TIMES.length] = "Custom";
        new AlertDialog.Builder(this).setTitle("Unlock timer")
                .setSingleChoiceItems(names, selected, (d, i) -> {
                    d.dismiss();
                    if (i == TIMES.length) customTime();
                    else saveTime(TIMES[i]);
                }).show();
    }

    private void customTime() {
        EditText minutes = Ui.field(this, "Minutes (1 to 720)", false, false);
        minutes.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        new AlertDialog.Builder(this).setTitle("Custom timer").setView(minutes)
                .setPositiveButton("Save", (d, w) -> {
                    try {
                        int m = Integer.parseInt(minutes.getText().toString());
                        if (m >= 1 && m <= 720) {
                            saveTime(m * 60_000L);
                            return;
                        }
                    } catch (NumberFormatException ignored) {
                        // empty or too large, handled below
                    }
                    Toast.makeText(this, "Enter 1 to 720", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null).show();
    }

    private void saveTime(long ms) {
        store.setDuration(ms);
        refresh();
    }
}
