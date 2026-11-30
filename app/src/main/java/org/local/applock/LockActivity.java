package org.local.applock;

import android.app.Activity;
import android.content.Intent;
import android.hardware.biometrics.BiometricPrompt;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.ImageView;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Small verification card on an opaque background that hides the app behind it. */
public class LockActivity extends Activity {
    static final String TARGET = "target";
    private String target;
    private EditText password;
    private View entry;
    private TextView message;
    private CancellationSignal cancel;
    private boolean promptPending;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        overridePendingTransition(0, 0);
        build();
    }

    @Override protected void onResume() {
        super.onResume();
        // remove the cover after the first frame of this screen is drawn
        getWindow().getDecorView().post(() -> LockEngine.get(this).hideCover());
    }

    @Override public void finish() {
        super.finish();
        overridePendingTransition(0, 0);
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        String next = i.getStringExtra(TARGET);
        if (next != null && next.equals(target)) { // already asking for this app
            LockEngine.get(this).hideCover();
            return;
        }
        setIntent(i);
        stopPrompt();
        build();
    }

    private void build() {
        target = getIntent().getStringExtra(TARGET);
        if (target == null) target = getPackageName();
        Store store = new Store(this);

        LinearLayout card = Ui.card(this);
        card.setPadding(Ui.dp(this, 24), Ui.dp(this, 28), Ui.dp(this, 24), Ui.dp(this, 20));
        card.setGravity(Gravity.CENTER_HORIZONTAL);

        ImageView icon = new ImageView(this);
        try {
            icon.setImageDrawable(getPackageManager().getApplicationIcon(target));
        } catch (Exception e) {
            icon.setImageResource(R.drawable.icon);
        }
        card.addView(icon, new LinearLayout.LayoutParams(Ui.dp(this, 60), Ui.dp(this, 60)));
        TextView title = Ui.add(card, Ui.text(this, label(), 20, R.color.text, true), 12);
        title.setGravity(Gravity.CENTER);
        message = Ui.add(card, Ui.text(this, "Locked", 14, R.color.sub, false), 4);
        message.setGravity(Gravity.CENTER);

        LinearLayout entry = Ui.column(this);
        password = Ui.add(entry, Ui.field(this, "Password", true, store.flag("pin")), 0);
        password.setImeOptions(EditorInfo.IME_ACTION_DONE);
        password.setOnEditorActionListener((v, id, e) -> {
            if (id != EditorInfo.IME_ACTION_DONE) return false;
            submit();
            return true;
        });
        Ui.add(entry, Ui.button(this, "Unlock", true, this::submit), 10);
        entry.setVisibility(View.GONE);
        this.entry = entry;
        Ui.add(card, entry, 18);

        Ui.add(card, Ui.button(this, "Use fingerprint", true, this::prompt), 16);
        Ui.add(card, Ui.button(this, "Use password", false, this::showPassword), 8);

        LinearLayout root = Ui.column(this);
        root.setGravity(Gravity.CENTER);
        int pad = Ui.dp(this, 36);
        root.setPadding(pad, pad, pad, pad);
        root.setBackgroundColor(getColor(R.color.bg));
        root.addView(card, new LinearLayout.LayoutParams(-1, -2));
        setContentView(root);
        promptPending = true;
        if (hasWindowFocus()) onWindowFocusChanged(true);
    }

    private void showPassword() {
        stopPrompt();
        entry.setVisibility(View.VISIBLE);
        password.requestFocus();
        password.post(() -> getSystemService(InputMethodManager.class).showSoftInput(password, 0));
    }

    private void submit() {
        Store s = new Store(this);
        if (s.check(password.getText().toString())) succeed();
        else if (s.waitSeconds() > 0) message.setText("Try again in " + s.waitSeconds() + " s");
        else {
            s.addFailure(label());
            message.setText("Wrong password");
        }
        password.setText("");
    }

    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (focus && promptPending) {
            promptPending = false;
            prompt();
        }
    }

    private String label() {
        if (LockEngine.RECENTS.equals(target)) return "Recent apps";
        try {
            return getPackageManager().getApplicationLabel(
                    getPackageManager().getApplicationInfo(target, 0)).toString();
        } catch (Exception e) {
            return "This app";
        }
    }

    private void prompt() {
        stopPrompt();
        cancel = new CancellationSignal();
        new BiometricPrompt.Builder(this)
                .setTitle("Unlock " + label())
                .setNegativeButton("Use password", getMainExecutor(), (d, w) -> showPassword())
                .build()
                .authenticate(cancel, getMainExecutor(), new BiometricPrompt.AuthenticationCallback() {
                    @Override public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult r) {
                        succeed();
                    }
                    @Override public void onAuthenticationFailed() {
                        new Store(LockActivity.this).addFailure(label());
                    }
                    @Override public void onAuthenticationError(int code, CharSequence text) {
                        if (code == BiometricPrompt.BIOMETRIC_ERROR_CANCELED) return;
                        message.setText(text);
                        showPassword();
                    }
                });
    }

    private void stopPrompt() {
        if (cancel != null) cancel.cancel();
        cancel = null;
    }

    private void succeed() {
        LockEngine.get(this).unlock(target);
        if (LockEngine.RECENTS.equals(target)) LockService.openRecents();
        setResult(RESULT_OK);
        finish();
    }

    @Override public void onBackPressed() {
        setResult(RESULT_CANCELED);
        startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        finish();
    }

    @Override protected void onStop() {
        super.onStop();
        stopPrompt();
        if (!isChangingConfigurations()) finish();
    }
}
