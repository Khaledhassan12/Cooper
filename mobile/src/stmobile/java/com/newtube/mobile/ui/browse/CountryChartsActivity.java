package com.newtube.mobile.ui.browse;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.ConcatAdapter;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.bumptech.glide.Glide;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.disposables.Disposable;
import io.reactivex.rxjava3.schedulers.Schedulers;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.views.ViewManager;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.newtube.mobile.ui.common.MobileActivity;
import com.newtube.mobile.ui.playback.MiniPlayerBridge;
import com.newtube.mobile.ui.playback.MiniPlayerListInset;
import com.newtube.mobile.ui.playback.MobileMiniPlayerController;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/** Native Hype screen. Class name retained for compatibility with existing activity shortcuts. */
public final class CountryChartsActivity extends MobileActivity implements MiniPlayerBridge.MiniHost {
    private static final int BG = 0xFF0F0F0F, SURFACE = 0xFF272727, WHITE = 0xFFFFFFFF, GRAY = 0xFFAAAAAA;
    private static final String[] HYPE_CATEGORIES = {"All", "Gaming", "Sport", "Music", "Food", "DIY", "Style", "Books", "Podcast"};
    private android.widget.LinearLayout chips;
    private List<Entry> fullEntries = Collections.emptyList();
    private String filter = "All", query = "";
    private TextView status, retry;
    private View progress;
    private Rows rows;
    private Disposable nativeRequest;
    private RecyclerView chartList;
    private MobileMiniPlayerController miniPlayer;
    @Nullable private android.os.Parcelable pendingListState;
    private int generation;

    private static final class Entry {
        final int rank;
        final String videoId, title, artists, section;
        final long durationMs;
        Entry(int rank, String videoId, String title, String artists, String section, long durationMs) {
            this.rank=rank; this.videoId=videoId; this.title=title; this.artists=artists;
            this.section=section; this.durationMs=durationMs;
        }
    }

    public static void open(Context context) {
        ViewManager manager = ViewManager.instance(context);
        manager.register(CountryChartsActivity.class, CountryChartsActivity.class, MobileBrowseActivity.class);
        manager.startView(CountryChartsActivity.class);
    }

    @Override protected void onCreate(@Nullable Bundle state) {
        super.onCreate(state);
        ViewManager.instance(this).register(CountryChartsActivity.class, CountryChartsActivity.class,
                MobileBrowseActivity.class);
        registerBackHandler(this::finish);
        if (state != null) {
            filter = state.getString("hype_filter", "All");
            query = state.getString("hype_query", "");
            pendingListState = state.getParcelable("hype_list");
        }
        buildScreen();
        buildChips();
        reload();
    }

    private int dp(float value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private android.widget.LinearLayout column() {
        android.widget.LinearLayout l = new android.widget.LinearLayout(this);
        l.setOrientation(android.widget.LinearLayout.VERTICAL);
        return l;
    }
    private android.widget.LinearLayout horizontal() {
        android.widget.LinearLayout l = new android.widget.LinearLayout(this);
        l.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        l.setGravity(android.view.Gravity.CENTER_VERTICAL);
        return l;
    }
    private TextView label(String value, int sp, int color, boolean bold) {
        TextView v = new TextView(this);
        v.setText(value); v.setTextSize(sp); v.setTextColor(color);
        if (bold) v.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        return v;
    }
    private android.graphics.drawable.GradientDrawable round(int color, float radius) {
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
        d.setColor(color); d.setCornerRadius(dp(radius)); return d;
    }
    private android.widget.ImageButton icon(int res, String description) {
        android.widget.ImageButton b = new android.widget.ImageButton(this);
        b.setImageResource(res); b.setColorFilter(WHITE);
        b.setBackground(round(0x00000000, 24)); b.setContentDescription(description);
        b.setPadding(dp(11), dp(11), dp(11), dp(11));
        return b;
    }
    private TextView pill(String text, boolean active) {
        TextView v = label(text, 14, active ? BG : WHITE, true);
        v.setBackground(round(active ? WHITE : SURFACE, 8));
        v.setPadding(dp(13), dp(9), dp(13), dp(9));
        v.setMinHeight(dp(44)); v.setGravity(android.view.Gravity.CENTER);
        return v;
    }
    private void buildScreen() {
        setContentView(R.layout.activity_orvi_hype);
        android.widget.LinearLayout root = findViewById(R.id.orvi_hype_column);
        root.setBackgroundColor(BG);
        android.widget.LinearLayout bar = horizontal();
        android.widget.ImageButton back = icon(R.drawable.ic_mobile_back_arrow, "Back");
        back.setOnClickListener(v -> finish()); bar.addView(back, dp(48), dp(56));
        TextView page = label(getString(R.string.orvi_country_charts), 22, WHITE, true);
        bar.addView(page, new android.widget.LinearLayout.LayoutParams(0, -2, 1));
        android.widget.ImageButton search = icon(R.drawable.ic_mobile_search, "Search Hype");
        search.setOnClickListener(v -> search()); bar.addView(search, dp(48), dp(48));
        android.widget.ImageButton menu = icon(R.drawable.ic_mobile_more_vert, "More options");
        menu.setOnClickListener(v -> overflow(menu)); bar.addView(menu, dp(48), dp(48));
        root.addView(bar, -1, dp(56));
        // The toolbar alone is fixed. This single header row scrolls with the chart.
        android.widget.LinearLayout listHeader = column();
        listHeader.setLayoutParams(new RecyclerView.LayoutParams(-1, -2));
        android.widget.LinearLayout info = column();
        info.setPadding(dp(16), dp(8), dp(16), dp(4));
        status = label("", 13, GRAY, false);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        info.addView(status, -1, -2);
        retry = pill("Retry", false); retry.setVisibility(View.GONE);
        retry.setOnClickListener(v -> reload()); info.addView(retry,-2,-2);
        listHeader.addView(info,-1,-2);
        android.widget.HorizontalScrollView chipScroll = new android.widget.HorizontalScrollView(this);
        chipScroll.setHorizontalScrollBarEnabled(false);
        chips = horizontal(); chips.setPadding(dp(16), 0, dp(8), dp(8));
        chipScroll.setNestedScrollingEnabled(false);
        chipScroll.addView(chips); listHeader.addView(chipScroll, -1, -2);
        progress = new android.widget.ProgressBar(this);
        android.widget.LinearLayout.LayoutParams pp = new android.widget.LinearLayout.LayoutParams(dp(28), dp(28));
        pp.gravity = android.view.Gravity.CENTER; listHeader.addView(progress, pp);
        chartList = new RecyclerView(this);
        chartList.setLayoutManager(new LinearLayoutManager(this));
        rows = new Rows();
        chartList.setAdapter(new ConcatAdapter(new HeaderAdapter(listHeader), rows));
        chartList.setPadding(0, dp(4), 0, dp(16)); chartList.setClipToPadding(false);
        root.addView(chartList, new android.widget.LinearLayout.LayoutParams(-1,0,1));
        miniPlayer = new MobileMiniPlayerController(this);
        MiniPlayerListInset.attach(findViewById(R.id.mobile_mini_player), chartList);
    }

    /** One persistent scrollable header; row updates never recreate the chip strip. */
    private static final class HeaderAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        private final View header;
        HeaderAdapter(View header) { this.header = header; }
        @Override public int getItemCount() { return 1; }
        @NonNull @Override public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
            return new RecyclerView.ViewHolder(header) {};
        }
        @Override public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {}
    }

    private void overflow(View anchor) {
        android.widget.PopupMenu menu = new android.widget.PopupMenu(this, anchor);
        menu.getMenu().add("Refresh").setOnMenuItemClickListener(i -> { reload(); return true; });
        menu.show();
    }

    private void reload() {
        int token = ++generation;
        if (nativeRequest != null) nativeRequest.dispose();
        nativeRequest = null;
        fullEntries = Collections.emptyList(); rows.show(fullEntries);
        retry.setVisibility(View.GONE);
        status.setText(R.string.orvi_chart_loading);
        progress.setVisibility(View.VISIBLE);
        loadNative(token);
    }

    private void search() {
        android.widget.EditText input = new android.widget.EditText(this); input.setSingleLine(true);
        input.setHint("Video or artist"); input.setText(query);
        new android.app.AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Search Hype").setView(input).setNegativeButton("Cancel", null)
                .setNeutralButton("Clear", (d,w) -> applyQuery(""))
                .setPositiveButton("Search", (d,w) -> applyQuery(input.getText().toString().trim())).show();
    }
    private void applyQuery(String value) {
        query = value;
        applyFilter();
    }
    private boolean matches(String value) {
        return query.isEmpty() || value.toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT));
    }
    private void buildChips() {
        chips.removeAllViews(); java.util.LinkedHashSet<String> categories = new java.util.LinkedHashSet<>();
        Collections.addAll(categories,HYPE_CATEGORIES);
        for (Entry entry:fullEntries) if (entry.section != null && !entry.section.isEmpty()
                && !entry.section.equals(fullEntries.get(0).section)) categories.add(entry.section);
        for (String name:categories) {
            TextView chip = pill(name,name.equals(filter));
            android.widget.LinearLayout.LayoutParams p = new android.widget.LinearLayout.LayoutParams(-2,-2); p.rightMargin=dp(8);
            chips.addView(chip,p); chip.setOnClickListener(v -> {filter=name;buildChips();applyFilter();});
        }
    }
    private boolean categoryMatches(String title, String category) {
        if(title==null) return false;
        String a=title.toLowerCase(Locale.ROOT), b=category.toLowerCase(Locale.ROOT);
        return a.equals(b) || a.contains(b) || ("sport".equals(b) && a.contains("sports"));
    }
    private void applyFilter() {
        List<Entry> filtered = new ArrayList<>();
        String first=fullEntries.isEmpty()?null:fullEntries.get(0).section;
        for(Entry entry:fullEntries) {
            if ("All".equals(filter) ? !java.util.Objects.equals(first,entry.section) : !categoryMatches(entry.section,filter)) continue;
            if(matches(entry.title+" "+entry.artists)) filtered.add(entry);
        }
        rows.show(filtered);
        if(progress.getVisibility()!=View.VISIBLE)
            status.setText(filtered.isEmpty() ? "No published Hype entries for this filter. Uses your app Location." :
                "Take a look at the videos that fans hyped the most this week. · App Location");
    }
    private String thumb(Entry item) { return "https://i.ytimg.com/vi/"+item.videoId+"/hqdefault.jpg"; }
    private void play(Entry item) {
        Video video=Video.from(item.videoId); video.title=item.title; video.author=item.artists;
        video.cardImageUrl=thumb(item); PlaybackPresenter.instance(this).openVideo(video);
    }
    private void loadNative(int token) {
        nativeRequest = io.reactivex.rxjava3.core.Single.defer(() ->
                        YouTubeServiceManager.instance().getContentService().getTrendingObserve().firstOrError())
                .subscribeOn(Schedulers.io())
                .timeout(20, TimeUnit.SECONDS)
                .map(this::nativeEntries)
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(entries -> reportNative(token, entries),
                        error -> reportNative(token, Collections.emptyList()));
    }

    private List<Entry> nativeEntries(List<MediaGroup> groups) {
        List<Entry> result = new ArrayList<>();
        if (groups == null) return result;
        for (MediaGroup group : groups) {
            if (group == null || group.getMediaItems() == null) continue;
            String category = group.getTitle();
            if (category == null || category.trim().isEmpty()) category = getString(R.string.orvi_chart_native);
            int rank = 0;
            for (MediaItem item : group.getMediaItems()) {
                rank++;
                if (item == null) continue;
                String id = item.getVideoId(), title = item.getTitle();
                if (id == null || !id.matches("[A-Za-z0-9_-]{11}") || title == null || title.trim().isEmpty()) continue;
                Video video = Video.from(item);
                String author = video.getAuthor();
                result.add(new Entry(rank, id, title, author == null ? "" : author, category, video.getDurationMs()));
            }
        }
        return result;
    }

    private void reportNative(int token, List<Entry> entries) {
        if (isFinishing() || isDestroyed() || token != generation) return;
        nativeRequest = null;
        progress.setVisibility(View.GONE);
        fullEntries = entries;
        buildChips(); applyFilter();
        if (entries.isEmpty()) {
            status.setText(R.string.orvi_chart_native_unavailable);
            retry.setVisibility(View.VISIBLE);
        } else if (pendingListState != null) {
            RecyclerView.LayoutManager layout = chartList.getLayoutManager();
            if (layout != null) layout.onRestoreInstanceState(pendingListState);
            pendingListState = null;
        }
    }

    // The playback Activity can now hand its existing session back to this exact Hype instance,
    // not the previously resumed Home host. None of these callbacks reloads the chart.
    @Override protected void onResume() {
        super.onResume();
        MiniPlayerBridge.registerMiniHost(this);
        if (miniPlayer != null) miniPlayer.sync(false);
    }

    @Override protected void onPause() {
        if (miniPlayer != null) miniPlayer.onHostPause();
        super.onPause();
    }

    @Override protected void onStop() {
        super.onStop();
        if (miniPlayer != null) miniPlayer.onHostStop();
    }

    @Override protected void onSaveInstanceState(@NonNull Bundle out) {
        out.putString("hype_filter", filter);
        out.putString("hype_query", query);
        RecyclerView.LayoutManager layout = chartList != null ? chartList.getLayoutManager() : null;
        android.os.Parcelable listState = pendingListState != null ? pendingListState
                : layout != null ? layout.onSaveInstanceState() : null;
        out.putParcelable("hype_list", listState);
        super.onSaveInstanceState(out);
    }

    @Override public boolean prepareMiniPlayerForHandoff(Runnable onDrawn) {
        return miniPlayer != null && miniPlayer.prepareForHandoff(onDrawn);
    }

    @Override public void syncMiniCard() {
        if (miniPlayer != null) miniPlayer.sync(false);
    }

    @Override public Class<?> getMiniHostViewClass() { return CountryChartsActivity.class; }
    @Override public int getMiniCardBottomOffsetPx() { return 0; }

    @Override protected void onDestroy() {
        generation++;
        if (nativeRequest != null) nativeRequest.dispose();
        MiniPlayerBridge.unregisterMiniHost(this);
        super.onDestroy();
    }

    private final class Rows extends RecyclerView.Adapter<Row> {
        private List<Entry> entries = Collections.emptyList();
        void show(List<Entry> next) { entries=next; notifyDataSetChanged(); }
        @NonNull @Override public Row onCreateViewHolder(@NonNull ViewGroup parent,int viewType) {
            return new Row();
        }
        @Override public int getItemCount() { return entries.size(); }
        @Override public void onBindViewHolder(@NonNull Row holder,int position) {
            Entry item=entries.get(position);
            holder.rank.setText(String.valueOf(item.rank)); holder.title.setText(item.title);
            holder.artist.setText(item.artists); holder.artist.setVisibility(item.artists.isEmpty()?View.GONE:View.VISIBLE);
            if(item.durationMs>0) {
                long sec=item.durationMs/1000;
                holder.duration.setText(sec>=3600 ? String.format(Locale.ROOT,"%d:%02d:%02d",sec/3600,(sec/60)%60,sec%60) :
                        String.format(Locale.ROOT,"%d:%02d",sec/60,sec%60)); holder.duration.setVisibility(View.VISIBLE);
            } else holder.duration.setVisibility(View.GONE);
            Glide.with(holder.itemView).load(thumb(item)).centerCrop().into(holder.image);
            holder.itemView.setOnClickListener(v -> play(item));
            holder.more.setOnClickListener(v -> {
                android.widget.PopupMenu menu=new android.widget.PopupMenu(CountryChartsActivity.this,holder.more);
                menu.getMenu().add("Play").setOnMenuItemClickListener(i->{play(item);return true;});
                menu.getMenu().add("Share video").setOnMenuItemClickListener(i->{
                    Intent send=new Intent(Intent.ACTION_SEND);send.setType("text/plain");
                    send.putExtra(Intent.EXTRA_TEXT,"https://www.youtube.com/watch?v="+item.videoId);
                    startActivity(Intent.createChooser(send,"Share video"));return true;});
                menu.show();
            });
        }
        @Override public void onViewRecycled(@NonNull Row holder) {
            Glide.with(holder.itemView).clear(holder.image); super.onViewRecycled(holder);
        }
    }
    private final class Row extends RecyclerView.ViewHolder {
        TextView rank,title,artist,duration;
        ImageView image;
        android.widget.ImageButton more;
        Row() { this(CountryChartsActivity.this.horizontal()); }
        Row(android.widget.LinearLayout root) {
            super(root); root.setGravity(android.view.Gravity.TOP);
            root.setLayoutParams(new RecyclerView.LayoutParams(-1,-2));
            root.setPadding(dp(12),dp(8),dp(12),dp(14));
            rank=label("",27,WHITE,true); rank.setGravity(android.view.Gravity.TOP|android.view.Gravity.CENTER_HORIZONTAL);
            root.addView(rank,dp(44),-2);
            android.widget.LinearLayout body=column(); root.addView(body,new android.widget.LinearLayout.LayoutParams(0,-2,1));
            FrameLayout art=new FrameLayout(CountryChartsActivity.this) {
                @Override protected void onMeasure(int w,int h) {
                    super.onMeasure(w,View.MeasureSpec.makeMeasureSpec(Math.round(View.MeasureSpec.getSize(w)*9f/16f),View.MeasureSpec.EXACTLY));
                }
            };
            art.setBackground(round(SURFACE,10)); art.setClipToOutline(true); body.addView(art,-1,-2);
            image=new ImageView(CountryChartsActivity.this);image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            art.addView(image,new FrameLayout.LayoutParams(-1,-1));
            duration=label("",12,WHITE,true);duration.setBackground(round(0xCC000000,4));
            duration.setPadding(dp(5),dp(3),dp(5),dp(3));
            FrameLayout.LayoutParams d=new FrameLayout.LayoutParams(-2,-2,android.view.Gravity.BOTTOM|android.view.Gravity.END);
            d.setMargins(0,0,dp(6),dp(6));art.addView(duration,d);
            android.widget.LinearLayout details=horizontal();details.setGravity(android.view.Gravity.TOP);
            title=label("",15,WHITE,true);title.setMaxLines(2);title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            title.setPadding(0,dp(8),0,0);details.addView(title,new android.widget.LinearLayout.LayoutParams(0,-2,1));
            more=icon(R.drawable.ic_mobile_more_vert,"Video options"); details.addView(more,dp(44),dp(44));
            body.addView(details,-1,-2);
            artist=label("",13,GRAY,false);body.addView(artist,-1,-2);
        }
    }
}
