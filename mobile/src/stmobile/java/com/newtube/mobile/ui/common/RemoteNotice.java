package com.newtube.mobile.ui.common;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.liskovsoft.sharedutils.helpers.MessageHelpers;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;
import com.liskovsoft.smartyoutubetv2.tv.R;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Fetches an optional remote announcement from {@code notices/notice.json} in the OrviTube-Pro
 * repository and shows a dismissible dialog once per notice id. Pairs with {@link ReportForm}
 * when {@code showReportButton} is enabled in the notice payload.
 */
public final class RemoteNotice {
    static final String NOTICE_URL =
            "https://raw.githubusercontent.com/guru-mandal/OrviTube-Pro/main/notices/notice.json";

    private static final String PREFS = "orvitube_remote_notice";
    private static final String KEY_DISMISSED_ID = "last_dismissed_id";
    private static final String KEY_LAST_CHECKED_MS = "last_checked_ms";
    private static final long CHECK_INTERVAL_MS = 6L * 60 * 60 * 1000;
    private static final int TIMEOUT_MS = 8_000;
    private static final int MAX_BYTES = 32 * 1024;

    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static boolean sChecking;
    private static WeakReference<AlertDialog> sDialog = new WeakReference<>(null);

    private RemoteNotice() {
    }

    /** Quietly checks for a new remote notice on Home resume when the check interval has passed. */
    public static void checkIfDue(@NonNull Activity activity) {
        if (sChecking || isShowing()) {
            return;
        }
        SharedPreferences prefs = prefs(activity);
        long now = System.currentTimeMillis();
        if (now - prefs.getLong(KEY_LAST_CHECKED_MS, 0) < CHECK_INTERVAL_MS) {
            return;
        }
        fetch(activity, /* manual= */ false);
    }

    /** Manual check from About/Settings: ignores rate-limit and dismissed id. */
    public static void checkNow(@NonNull Context context) {
        if (sChecking) {
            return;
        }
        fetch(context, /* manual= */ true);
    }

    public static boolean isShowing() {
        AlertDialog dialog = sDialog.get();
        return dialog != null && dialog.isShowing();
    }

    private static void fetch(@NonNull Context context, boolean manual) {
        sChecking = true;
        Context app = context.getApplicationContext();
        WeakReference<Context> targetRef = new WeakReference<>(context);
        long versionCode = appVersionCode(app);

        WORKER.execute(() -> {
            Notice notice = null;
            boolean failed = false;
            try {
                String json = downloadText(NOTICE_URL);
                notice = parse(json, versionCode);
            } catch (Exception e) {
                failed = true;
            }
            Notice finalNotice = notice;
            boolean finalFailed = failed;
            MAIN.post(() -> {
                sChecking = false;
                if (!finalFailed) {
                    prefs(app).edit().putLong(KEY_LAST_CHECKED_MS, System.currentTimeMillis()).apply();
                }
                Context target = targetRef.get();
                if (target == null) {
                    return;
                }
                if (finalFailed) {
                    if (manual) {
                        MessageHelpers.showMessage(target, R.string.mobile_notice_failed);
                    }
                    return;
                }
                if (finalNotice == null) {
                    if (manual) {
                        MessageHelpers.showMessage(target, R.string.mobile_notice_none);
                    }
                    return;
                }
                if (!manual && finalNotice.id.equals(prefs(app).getString(KEY_DISMISSED_ID, ""))) {
                    return;
                }
                if (target instanceof Activity) {
                    showDialog((Activity) target, finalNotice, manual);
                }
            });
        });
    }

    private static void showDialog(@NonNull Activity activity, @NonNull Notice notice, boolean manual) {
        if (activity.isFinishing() || activity.isDestroyed() || isShowing()) {
            return;
        }
        if (!manual && activity instanceof androidx.lifecycle.LifecycleOwner
                && !((androidx.lifecycle.LifecycleOwner) activity).getLifecycle()
                .getCurrentState().isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) {
            return;
        }

        String title = notice.title.isEmpty() ? activity.getString(R.string.mobile_notice_title) : notice.title;
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(activity, R.style.MobileCastCodeDialog)
                .setTitle(title)
                .setMessage(notice.message)
                .setCancelable(notice.dismissible)
                .setPositiveButton(R.string.mobile_notice_got_it, (dialog, which) -> dismissId(activity, notice.id));

        if (!notice.buttonText.isEmpty() && isSafeWebUrl(notice.buttonUrl)) {
            builder.setNeutralButton(notice.buttonText, (dialog, which) -> {
                dismissId(activity, notice.id);
                Utils.openLinkExt(activity, notice.buttonUrl);
            });
        }
        if (notice.showReportButton) {
            builder.setNegativeButton(R.string.mobile_notice_report, (dialog, which) -> {
                dismissId(activity, notice.id);
                ReportForm.show(activity);
            });
        }

        builder.setOnCancelListener(dialog -> {
            if (notice.dismissible) {
                dismissId(activity, notice.id);
            }
        });
        AlertDialog dialog = builder.show();
        sDialog = new WeakReference<>(dialog);
    }

    private static void dismissId(@NonNull Context context, @NonNull String id) {
        prefs(context).edit().putString(KEY_DISMISSED_ID, id).apply();
    }

    private static SharedPreferences prefs(@NonNull Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static long appVersionCode(@NonNull Context context) {
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            return Build.VERSION.SDK_INT >= Build.VERSION_CODES.P ? info.getLongVersionCode() : info.versionCode;
        } catch (Exception e) {
            return 0;
        }
    }

    @Nullable
    static Notice parse(@Nullable String rawJson, long appVersionCode) {
        if (rawJson == null || rawJson.trim().isEmpty()) {
            return null;
        }
        try {
            JSONObject obj = new JSONObject(rawJson);
            if (!obj.optBoolean("enabled", false)) {
                return null;
            }
            String id = obj.optString("id", "").trim();
            String message = obj.optString("message", "").trim();
            if (id.isEmpty() || message.isEmpty()) {
                return null;
            }
            long minVersion = obj.optLong("minVersionCode", 0);
            long maxVersion = obj.optLong("maxVersionCode", 0);
            if (minVersion > 0 && appVersionCode > 0 && appVersionCode < minVersion) {
                return null;
            }
            if (maxVersion > 0 && appVersionCode > 0 && appVersionCode > maxVersion) {
                return null;
            }
            String title = obj.optString("title", "").trim();
            String buttonText = obj.optString("buttonText", "").trim();
            String buttonUrl = obj.optString("buttonUrl", "").trim();
            boolean showReportButton = obj.optBoolean("showReportButton", false);
            boolean dismissible = obj.optBoolean("dismissible", true);
            return new Notice(id, title, message, buttonText, buttonUrl, showReportButton, dismissible);
        } catch (Exception e) {
            return null;
        }
    }

    static boolean isSafeWebUrl(@Nullable String url) {
        return url != null && (url.startsWith("https://") || url.startsWith("http://"));
    }

    private static String downloadText(@NonNull String urlString) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlString).openConnection();
        conn.setConnectTimeout(TIMEOUT_MS);
        conn.setReadTimeout(TIMEOUT_MS);
        conn.setRequestMethod("GET");
        conn.setRequestProperty("Accept", "application/json");
        conn.setUseCaches(false);
        try {
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) {
                throw new IOException("HTTP " + code);
            }
            try (InputStream in = conn.getInputStream();
                 ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[4096];
                int total = 0;
                int read;
                while ((read = in.read(buffer)) != -1) {
                    total += read;
                    if (total > MAX_BYTES) {
                        throw new IOException("Notice payload too large");
                    }
                    out.write(buffer, 0, read);
                }
                return out.toString(StandardCharsets.UTF_8.name());
            }
        } finally {
            conn.disconnect();
        }
    }

    static final class Notice {
        final String id;
        final String title;
        final String message;
        final String buttonText;
        final String buttonUrl;
        final boolean showReportButton;
        final boolean dismissible;

        Notice(String id, String title, String message, String buttonText, String buttonUrl,
               boolean showReportButton, boolean dismissible) {
            this.id = id;
            this.title = title;
            this.message = message;
            this.buttonText = buttonText;
            this.buttonUrl = buttonUrl;
            this.showReportButton = showReportButton;
            this.dismissible = dismissible;
        }
    }
}
