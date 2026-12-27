package banzema.productions.cooper.ui.common;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Map;
import java.util.Set;

/**
 * COOPER(prefs rename): this app's SharedPreferences files were named after OrviTube. Rename them
 * once, on the first launch after the update, by copying every value into the new file and leaving
 * the old file untouched on disk - an install that goes back to an older build still finds its
 * settings, and a copy that is interrupted half way simply resumes on the next launch.
 *
 * <p>Runs before anything reads a preference, including {@code super.onCreate()}, and only ever
 * writes a key the new file does not already have, so a value the user has changed since the
 * update is never overwritten by the old one.
 */
public final class PrefsRename {
    /** Set in the app file once every name has been copied. */
    private static final String MARKER = "prefs_renamed_cooper";
    private static final String MARKER_PREFS = "cooper_app";

    /** Old file name, new file name. The keys inside a file keep their names. */
    private static final String[][] NAMES = {
            {"cooper_app", "cooper_app"},
            {"cooper_ui", "cooper_ui"},
            {"cooper_background", "cooper_background"},
            {"cooper_performance", "cooper_performance"},
            {"cooper_player", "cooper_player"},
            {"cooper_player_ui", "cooper_player_ui"},
            {"cooper_nav_tabs", "cooper_nav_tabs"},
            {"cooper_loader", "cooper_loader"},
            {"cooper_shorts", "cooper_shorts"},
            {"cooper_audio", "cooper_audio"},
            {"cooper_downloads", "cooper_downloads"},
            {"cooper_usage", "cooper_usage"},
            {"cooper_shake", "cooper_shake"},
            {"cooper_seen_subscription_channels", "cooper_seen_subscription_channels"},
            {"orvitune", "cooper_music"},
    };

    private PrefsRename() {
    }

    /** Copies every old file into its new name once per install; cheap after the marker is set. */
    public static void applyIfNeeded(Context context) {
        Context app = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        SharedPreferences marker = app.getSharedPreferences(MARKER_PREFS, Context.MODE_PRIVATE);
        if (marker.getBoolean(MARKER, false)) {
            return;
        }
        for (String[] pair : NAMES) {
            copy(app, pair[0], pair[1]);
        }
        marker.edit().putBoolean(MARKER, true).apply();
    }

    private static void copy(Context context, String from, String to) {
        Map<String, ?> values;
        try {
            values = context.getSharedPreferences(from, Context.MODE_PRIVATE).getAll();
        } catch (RuntimeException e) {
            return; // an unreadable old file is not a reason to fail the launch
        }
        if (values.isEmpty()) {
            return;
        }
        SharedPreferences target = context.getSharedPreferences(to, Context.MODE_PRIVATE);
        SharedPreferences.Editor editor = target.edit();
        boolean changed = false;
        for (Map.Entry<String, ?> entry : values.entrySet()) {
            String key = entry.getKey();
            if (target.contains(key)) {
                continue; // already migrated, or changed since: keep what the new file holds
            }
            Object value = entry.getValue();
            if (value instanceof Boolean) {
                editor.putBoolean(key, (Boolean) value);
            } else if (value instanceof Integer) {
                editor.putInt(key, (Integer) value);
            } else if (value instanceof Long) {
                editor.putLong(key, (Long) value);
            } else if (value instanceof Float) {
                editor.putFloat(key, (Float) value);
            } else if (value instanceof String) {
                editor.putString(key, (String) value);
            } else if (value instanceof Set) {
                //noinspection unchecked
                editor.putStringSet(key, (Set<String>) value);
            } else {
                continue;
            }
            changed = true;
        }
        if (changed) {
            editor.commit(); // on disk before the first read of the new file
        }
    }
}
