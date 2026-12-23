package banzema.productions.cooper.ui.browse;

import android.os.SystemClock;
import android.view.View;
import android.widget.TextView;

import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import khaled.banzema.productions.cooper.R;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.TimeUnit;

import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.schedulers.Schedulers;

/** The existing Charts feed, indexed by video ID. All view/cache operations run on the main thread. */
public final class TrendingRanks {
    private static final long REFRESH_MS = TimeUnit.MINUTES.toMillis(15);
    private static final long RETRY_MS = TimeUnit.MINUTES.toMillis(2);
    private static final Map<TextView, String> VIEWS = new WeakHashMap<>();
    private static Map<String, Rank> ranks = Collections.emptyMap();
    private static boolean loading;
    private static long nextRefresh;

    private TrendingRanks() {}

    public static void bind(TextView view, String videoId) {
        if (view == null) return;
        if (videoId == null || videoId.isEmpty()) {
            VIEWS.remove(view);
            render(view, null);
            return;
        }
        VIEWS.put(view, videoId);
        render(view, rankFor(videoId));
        refreshIfDue();
    }

    private static void refreshIfDue() {
        if (loading || SystemClock.elapsedRealtime() < nextRefresh) return;
        loading = true;
        Single.defer(() -> YouTubeServiceManager.instance().getContentService()
                .getTrendingObserve().firstOrError())
                .subscribeOn(Schedulers.io())
                .timeout(20, TimeUnit.SECONDS)
                .map(TrendingRanks::index)
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(result -> finish(result, REFRESH_MS),
                        error -> finish(Collections.emptyMap(), RETRY_MS));
    }

    private static void finish(Map<String, Rank> result, long interval) {
        ranks = result;
        nextRefresh = SystemClock.elapsedRealtime() + interval;
        loading = false;
        rebindViews();
    }

    private static Rank rankFor(String id) {
        return ranks.get(id);
    }

    private static void rebindViews() {
        for (Map.Entry<TextView, String> entry : VIEWS.entrySet()) {
            TextView view = entry.getKey();
            if (view != null) render(view, rankFor(entry.getValue()));
        }
    }

    // Use the service's chart order, before any UI filtering or deduplication.
    private static Map<String, Rank> index(List<MediaGroup> groups) {
        Map<String, Rank> result = new HashMap<>();
        for (MediaGroup group : groups) {
            if (group == null || group.getTitle() == null || group.getTitle().trim().isEmpty()
                    || group.getMediaItems() == null) continue;
            String title = group.getTitle().trim();
            int position = 0;
            for (MediaItem item : group.getMediaItems()) {
                ++position;
                if (item == null || item.getVideoId() == null || item.getVideoId().isEmpty()) continue;
                String id = item.getVideoId();
                Rank old = result.get(id);
                if (old == null || position < old.position) {
                    result.put(id, new Rank(position, title));
                }
            }
        }
        return result;
    }

    private static void render(TextView view, Rank rank) {
        view.setText(rank == null ? null : view.getResources().getString(
                R.string.cooper_chart_rank, rank.position, rank.title));
        view.setVisibility(rank == null ? View.GONE : View.VISIBLE);
    }

    private static final class Rank {
        final int position;
        final String title;
        Rank(int position, String title) {
            this.position = position;
            this.title = title;
        }
    }
}
