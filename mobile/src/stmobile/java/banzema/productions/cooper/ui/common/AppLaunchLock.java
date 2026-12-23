package banzema.productions.cooper.ui.common;

import android.app.Activity;
import android.app.Application;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;
import android.widget.Toast;

import khaled.banzema.productions.cooper.R;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Optional cold-launch privacy gate for mobile screens. Android verifies the device credential;
 * this class never stores a PIN/password. Unlock lasts only for the current app process.
 */
public final class AppLaunchLock {
    private static final String PREFS = "orvi_launch_lock";
    private static final String ENABLED = "enabled";
    private static boolean unlocked;
    private static final Map<Activity, HiddenWindow> hidden = new WeakHashMap<>();

    private AppLaunchLock() {}

    public static boolean isEnabled(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean(ENABLED, false);
    }

    public static void setEnabled(Context context, boolean enabled) {
        KeyguardManager manager = (KeyguardManager) context.getSystemService(Context.KEYGUARD_SERVICE);
        if (enabled && (manager == null || !manager.isDeviceSecure())) {
            Toast.makeText(context, R.string.cooper_lock_setup_first, Toast.LENGTH_LONG).show();
            return;
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putBoolean(ENABLED, enabled).apply();
        // The user enabled this from a visible settings page; prompt on the next cold launch.
        unlock();
    }

    static boolean isLocked(Context context) {
        return isEnabled(context) && !unlocked;
    }

    static void unlock() {
        unlocked = true;
        for (Map.Entry<Activity, HiddenWindow> entry : hidden.entrySet()) {
            Activity activity = entry.getKey();
            if (activity != null) entry.getValue().restore(activity);
        }
        hidden.clear();
    }

    public static void install(Application application) {
        application.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityStarted(Activity activity) {
                if (protectedScreen(activity) && isLocked(activity)) hide(activity);
            }
            @Override public void onActivityResumed(Activity activity) {
                if (!protectedScreen(activity) || !isLocked(activity)) return;
                hide(activity);
                if (activity.isFinishing()) return;
                Intent intent = new Intent(activity, AppUnlockActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
                activity.startActivity(intent);
            }
            @Override public void onActivityDestroyed(Activity activity) {
                hidden.remove(activity);
            }
            @Override public void onActivityCreated(Activity activity, Bundle state) {}
            @Override public void onActivityPaused(Activity activity) {}
            @Override public void onActivityStopped(Activity activity) {}
            @Override public void onActivitySaveInstanceState(Activity activity, Bundle state) {}
        });
    }

    private static boolean protectedScreen(Activity activity) {
        // Splash is branding only and must be allowed to route to its destination. Deep links,
        // downloads, settings, music and playback all go through the same activity callbacks.
        return !(activity instanceof AppUnlockActivity)
                && !activity.getClass().getName().equals(
                        "banzema.productions.cooper.tv.ui.main.SplashActivity");
    }

    private static void hide(Activity activity) {
        View content = activity.findViewById(android.R.id.content);
        if (content == null || hidden.containsKey(activity)) return;
        hidden.put(activity, new HiddenWindow(content, activity));
        content.setVisibility(View.INVISIBLE);
        activity.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
    }

    private static final class HiddenWindow {
        private final java.lang.ref.WeakReference<View> content;
        private final int visibility;
        private final boolean secure;

        HiddenWindow(View view, Activity activity) {
            content = new java.lang.ref.WeakReference<>(view);
            visibility = view.getVisibility();
            secure = (activity.getWindow().getAttributes().flags
                    & WindowManager.LayoutParams.FLAG_SECURE) != 0;
        }
        void restore(Activity activity) {
            View view = content.get();
            if (view != null) view.setVisibility(visibility);
            if (!secure) activity.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        }
    }
}
