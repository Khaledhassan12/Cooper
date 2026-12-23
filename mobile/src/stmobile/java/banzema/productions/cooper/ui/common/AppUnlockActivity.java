package banzema.productions.cooper.ui.common;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import khaled.banzema.productions.cooper.R;

/** Opaque, non-exported credential gate; cancellation never unlocks the app. */
public final class AppUnlockActivity extends Activity {
    private static final int REQUEST_UNLOCK = 803;
    private boolean prompting;
    private TextView message;
    private Button settings;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        if (!AppLaunchLock.isLocked(this)) {
            finish();
            return;
        }

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER);
        int pad = Math.round(28 * getResources().getDisplayMetrics().density);
        layout.setPadding(pad, pad, pad, pad);
        layout.setBackgroundColor(0xFF101014);
        TextView title = new TextView(this);
        title.setText(R.string.cooper_lock_title);
        title.setTextSize(28);
        title.setTextColor(0xFFFFFFFF);
        title.setGravity(Gravity.CENTER);
        layout.addView(title);

        message = new TextView(this);
        message.setText(R.string.cooper_lock_message);
        message.setTextSize(16);
        message.setTextColor(0xFFCCCCD1);
        message.setGravity(Gravity.CENTER);
        message.setPadding(0, pad / 2, 0, pad);
        layout.addView(message);

        Button unlock = new Button(this);
        unlock.setText(R.string.cooper_unlock);
        unlock.setOnClickListener(v -> confirm());
        layout.addView(unlock);

        settings = new Button(this);
        settings.setText(R.string.cooper_lock_settings);
        settings.setVisibility(View.GONE);
        settings.setOnClickListener(v -> {
            try { startActivity(new Intent(Settings.ACTION_SECURITY_SETTINGS)); }
            catch (RuntimeException error) { message.setText(R.string.cooper_lock_setup_first); }
        });
        layout.addView(settings);
        setContentView(layout);
        // The system delivers a pending activity result after configuration changes.
        prompting = state != null && state.getBoolean("prompting");
        if (state == null) layout.post(this::confirm);
    }

    private void confirm() {
        if (prompting || isFinishing() || !AppLaunchLock.isLocked(this)) return;
        try {
            KeyguardManager manager = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
            Intent intent = manager != null && manager.isDeviceSecure()
                    ? manager.createConfirmDeviceCredentialIntent(
                            getString(R.string.cooper_lock_title), getString(R.string.cooper_lock_message)) : null;
            if (intent == null) {
                message.setText(R.string.cooper_lock_setup_first);
                settings.setVisibility(View.VISIBLE);
                return;
            }
            settings.setVisibility(View.GONE);
            message.setText(R.string.cooper_lock_message);
            prompting = true;
            startActivityForResult(intent, REQUEST_UNLOCK);
        } catch (RuntimeException error) {
            prompting = false;
            message.setText(R.string.cooper_lock_retry);
            settings.setVisibility(View.VISIBLE);
        }
    }

    @Override protected void onResume() {
        super.onResume();
        // A restored gate must always allow retry if Android did not deliver the old result.
        prompting = false;
    }

    @Override protected void onSaveInstanceState(Bundle outState) {
        outState.putBoolean("prompting", prompting);
        super.onSaveInstanceState(outState);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != REQUEST_UNLOCK) return;
        prompting = false;
        if (result == RESULT_OK) {
            AppLaunchLock.unlock();
            finish();
        } else {
            message.setText(R.string.cooper_lock_retry);
        }
    }

    @Override public void onBackPressed() {
        moveTaskToBack(true);
    }
}
