package banzema.productions.cooper.ui.browse;

import android.content.Context;
import android.content.SharedPreferences;

import banzema.productions.cooper.common.app.models.data.Video;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Counts recent, unwatched uploads already loaded in Subscriptions; no extra requests. */
final class SubscriptionUpdates {
    private static final long RECENT_MS = 3 * 24 * 60 * 60_000L;

    static final class Upload {
        final String channelId, videoId;
        final long published;
        final boolean watched;
        Upload(String channelId, String videoId, long published, boolean watched) {
            this.channelId = channelId;
            this.videoId = videoId;
            this.published = published;
            this.watched = watched;
        }
    }

    private SubscriptionUpdates() {}

    static Map<String, Integer> fromFeed(Context context, List<Video> feed) {
        List<Upload> uploads = new ArrayList<>();
        collect(feed, uploads);
        Map<String, Long> seen = new HashMap<>();
        SharedPreferences prefs = prefs(context);
        for (Upload upload : uploads) {
            seen.put(upload.channelId, prefs.getLong(upload.channelId, 0));
        }
        return count(uploads, seen, System.currentTimeMillis());
    }

    private static void collect(List<Video> videos, List<Upload> uploads) {
        if (videos == null) return;
        for (Video video : videos) {
            if (video == null) continue;
            if (video.shortsShelf != null) {
                collect(video.shortsShelf, uploads);
                continue;
            }
            if (video.channelId == null || video.videoId == null || video.isUpcoming
                    || video.mediaItem == null) continue;
            long published = video.mediaItem.getPublishedDate();
            if (published > 0 && published < 100_000_000_000L) published *= 1_000L;
            uploads.add(new Upload(video.channelId, video.videoId, published, video.percentWatched > 0));
        }
    }

    static Map<String, Integer> count(List<Upload> uploads, Map<String, Long> seen, long now) {
        Map<String, Integer> counts = new HashMap<>();
        Set<String> watched = new HashSet<>();
        Set<String> counted = new HashSet<>();
        for (Upload upload : uploads) {
            if (upload.watched) watched.add(upload.videoId);
        }
        for (Upload upload : uploads) {
            long since = Math.max(now - RECENT_MS, seen.getOrDefault(upload.channelId, 0L));
            if (upload.published <= since || upload.published > now || watched.contains(upload.videoId)
                    || !counted.add(upload.videoId)) continue;
            counts.put(upload.channelId, counts.getOrDefault(upload.channelId, 0) + 1);
        }
        return counts;
    }

    static void markSeen(Context context, String channelId) {
        if (channelId != null) prefs(context).edit().putLong(channelId, System.currentTimeMillis()).apply();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences("orvitube_seen_subscription_channels", Context.MODE_PRIVATE);
    }
}
