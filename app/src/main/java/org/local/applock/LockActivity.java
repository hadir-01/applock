package org.local.applock;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.hardware.biometrics.BiometricPrompt;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Small verification card on an opaque background that hides the app behind it. */
public class LockActivity extends Activity {
    static final String TARGET = "target";
    private String target;
    private EditText password;
    private TextView message;
    private CancellationSignal cancel;
    private boolean promptPending;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        build();
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        String next = i.getStringExtra(TARGET);
        if (next != null && next.equals(target)) return; // already asking for this app
        setIntent(i);
        stopPrompt();
        build();
    }

    private void build() {
        target = getIntent().getStringExtra(TARGET);
        if (target == null) target = getPackageName();
        int pad = (int) (24 * getResources().getDisplayMetrics().density);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(pad, pad, pad, pad);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.rgb(32, 34, 38));
        bg.setCornerRadius(pad);
        card.setBackground(bg);

        TextView title = new TextView(this);
        title.setText(label() + " is locked");
        title.setTextSize(18);
        title.setTextColor(Color.WHITE);
        title.setGravity(Gravity.CENTER);

        message = new TextView(this);
        message.setGravity(Gravity.CENTER);
        message.setTextColor(Color.LTGRAY);

        password = new EditText(this);
        password.setHint("Password");
        password.setTextColor(Color.WHITE);
        password.setHintTextColor(Color.GRAY);
        password.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        password.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);

        Button ok = new Button(this);
        ok.setText("Unlock");
        ok.setOnClickListener(v -> {
            Store s = new Store(this);
            if (s.check(password.getText().toString())) succeed();
            else message.setText(s.waitSeconds() > 0
                    ? "Try again in " + s.waitSeconds() + " s" : "Wrong password");
            password.setText("");
        });

        Button finger = new Button(this);
        finger.setText("Use fingerprint");
        finger.setOnClickListener(v -> prompt());

        for (View v : new View[]{title, message, password, ok, finger}) card.addView(v);

        LinearLayout root = new LinearLayout(this);
        root.setGravity(Gravity.CENTER);
        root.setPadding(pad, pad, pad, pad);
        root.setBackgroundColor(Color.rgb(12, 13, 15));
        root.addView(card, new LinearLayout.LayoutParams(-1, -2));
        setContentView(root);
        promptPending = true;
        if (hasWindowFocus()) onWindowFocusChanged(true);
    }

    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (focus && promptPending) {
            promptPending = false;
            prompt();
        }
    }

    private String label() {
        if (LockService.RECENTS.equals(target)) return "Recent apps";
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
                .setNegativeButton("Use password", getMainExecutor(), (d, w) -> password.requestFocus())
                .build()
                .authenticate(cancel, getMainExecutor(), new BiometricPrompt.AuthenticationCallback() {
                    @Override public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult r) {
                        succeed();
                    }
                    @Override public void onAuthenticationError(int code, CharSequence text) {
                        if (code != BiometricPrompt.BIOMETRIC_ERROR_CANCELED) message.setText(text);
                    }
                });
    }

    private void stopPrompt() {
        if (cancel != null) cancel.cancel();
        cancel = null;
    }

    private void succeed() {
        LockService.unlock(target);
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
