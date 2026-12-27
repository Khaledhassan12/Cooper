package banzema.productions.cooper.ui.cooper_music;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Menu;
import android.view.View;
import android.view.ViewGroup;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.util.TypedValue;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import banzema.productions.cooper.common.app.views.ViewManager;
import khaled.banzema.productions.cooper.R;
import banzema.productions.cooper.ui.browse.GreetingOverlay;
import banzema.productions.cooper.ui.common.Glass;
import banzema.productions.cooper.ui.common.GlassNavBar;
import banzema.productions.cooper.ui.common.Haptics;
import banzema.productions.cooper.ui.common.MobileActivity;
import banzema.productions.cooper.ui.playback.MiniPlayerBridge;
import banzema.productions.cooper.ui.playback.MobileMiniPlayerController;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * COOPER_MUSIC: the music screen. Four tabs on Cooper's glass bar (Home, Explore, Library, Search);
 * a card opens its album, playlist, artist or mood page over the tab, Back steps out again.
 * A song plays in Cooper's player in its music look ({@link Cooper Music#play}); minimized, it docks
 * here as the usual mini card.
 */
public class CooperMusicActivity extends MobileActivity implements MiniPlayerBridge.MiniHost, CooperMusicAdapter.Host {
    static final int HOME = 0;
    private static final int EXPLORE = 1;
    private static final int LIBRARY = 2;
    private static final int SEARCH = 3;

    private static final int SORT_ADDED = 0;
    private static final int SORT_DEFAULT = 1;
    private static final int SORT_AZ = 2;
    private static final int SORT_ZA = 3;

    /** A page on the stack: what it loads and, once loaded, its rows and scroll. */
    private static final class Page {
        final int tab;
        String title;
        String browseId;
        String params;
        /** The page's cover, for the blurred backdrop: the tapped card's, then the head's. */
        String art;
        /** CooperMusicSettings.SETTINGS or EQUALIZER; 0 for music. */
        int settings;
        List<CooperMusicAdapter.Row> rows;
        /** Its list's order (SORT_*) and the find box's words; the head's own queue before either. */
        int sort = SORT_DEFAULT;
        String find = "";
        /** An artist page's picked section chip: 0 is All, then its titled sections in order. */
        int section;
        @Nullable
        View sections;
        /** Liked music, signed in: the phone's own liked list, its section 1 (Account | On this phone). */
        @Nullable
        String likedPhone;
        List<MusicApi.Item> queue;
        android.os.Parcelable scroll;
        int generation;

        Page(int tab) {
            this.tab = tab;
        }
    }

    private final Page[] mTabs = {new Page(HOME), new Page(EXPLORE), new Page(LIBRARY), new Page(SEARCH)};
    private final Deque<Page> mStack = new ArrayDeque<>();
    private int mTab = HOME;
    private int mGeneration;
    private RecyclerView mList;
    private CooperMusicAdapter mAdapter;
    private View mProgress;
    private View mMessage;
    private TextView mMessageText;
    private TextView mMessageAction;
    private TextView mTitle;
    private View mBack;
    private View mSearchGlass;
    private EditText mSearchField;
    private View mSettings;
    private View mSort;
    private View mTitleSpace;
    private GlassNavBar mNavBar;
    private BottomNavigationView mNav;
    private MobileMiniPlayerController mMiniPlayer;
    private CooperMusicMiniPill mPill;


    @Override
    protected void onCreate(@Nullable Bundle state) {
        super.onCreate(state);
        CooperMusicSongCache.warmUp(this);
        setContentView(R.layout.activity_cooper_music);
        banzema.productions.cooper.ui.common.Motion.frostIn(findViewById(android.R.id.content)); // comes in out of Cooper's blur
        // The mini card reorders its last host through ViewManager; Back from here is Cooper.
        ViewManager.instance(this).register(CooperMusicActivity.class, CooperMusicActivity.class,
                banzema.productions.cooper.ui.browse.MobileBrowseActivity.class);
        registerBackHandler(mBackPeek);

        mList = findViewById(R.id.cooper_music_list);
        // COOPER(edge haptics): its settings pages tick at their ends, as Cooper's do.
        banzema.productions.cooper.ui.common.BounceOverscroll.edgeHaptics(mList, () -> current().settings != 0);
        mProgress = findViewById(R.id.cooper_music_progress);
        mMessage = findViewById(R.id.cooper_music_message);
        mMessageText = findViewById(R.id.cooper_music_message_text);
        mMessageAction = findViewById(R.id.cooper_music_message_action);
        mTitle = findViewById(R.id.cooper_music_title);
        mBack = findViewById(R.id.cooper_music_back);
        mSearchGlass = findViewById(R.id.cooper_music_search_glass);
        mSearchField = findViewById(R.id.cooper_music_search_field);
        mSettings = findViewById(R.id.cooper_music_settings);
        mSort = findViewById(R.id.cooper_music_sort);
        mTitleSpace = findViewById(R.id.cooper_music_title_space);
        mNav = findViewById(R.id.cooper_music_nav);

        View source = findViewById(R.id.cooper_music_blur);
        mTopFrost = findViewById(R.id.cooper_music_top_frost);
        mTopChips = findViewById(R.id.cooper_music_top_chips);
        mChipBar = new banzema.productions.cooper.ui.browse.ChipBar(mTopChips, findViewById(R.id.cooper_music_chip_expand));
        mYouTubeBar = banzema.productions.cooper.ui.common.YouTubeMode.isOn(this);
        if (mYouTubeBar) setUpYouTubeTopBar(); // before the glass gets its source
        // The top pills sit on the top frost (glassOnGlass, as Search's): each live blur re-renders the page
        // every scroll frame, and five more of them made Cooper Music scroll with ~4x Home's janky frames.
        for (int id : new int[] {R.id.cooper_music_nav_glass, R.id.cooper_music_mini, R.id.cooper_music_mini_tab, R.id.cooper_music_mini_search}) {
            Glass.blur(findViewById(id), source);
        }
        banzema.productions.cooper.ui.common.GlassView topFrost = mTopFrost;
        topFrost.setBlur(24f);
        if (!mYouTubeBar) topFrost.setTint(Glass.barTint(this)); // a dark (light theme: white) frost, not washed out
        Glass.blur(topFrost, source);

        mAdapter = new CooperMusicAdapter(this);
        mList.setLayoutManager(new LinearLayoutManager(this));
        mList.setAdapter(mAdapter);
        mList.addItemDecoration(mAdapter.dividers(this));
        // Home's pull to refresh: a new Home from YouTube Music, spinner under the search bar.
        mSwipe = findViewById(R.id.cooper_music_swipe);
        blendIntoStatusBar(topFrost);
        mSwipe.setOnRefreshListener(() -> {
            banzema.productions.cooper.ui.common.RefreshFeedback.play(mSwipe);
            if (current() == mTabs[HOME] && mHomeChip != 0) { // a picked chip (Romance...) refreshes itself, not All
                int chip = mHomeChip;
                mHomeChip = 0;
                pickHomeChip(chip);
            } else if (current() == mTabs[HOME]) show(mTabs[HOME], true);
            else mSwipe.setRefreshing(false);
        });
        mList.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(RecyclerView view, int dx, int dy) {
                followBackdrop();
                syncTopFrost();
                mChipBar.onScrolled(dy, !view.canScrollVertically(-1));
            }
        });
        // As Cooper Home's: chips slide away on scroll down, and the frost's bottom follows them up.
        View topRow = findViewById(R.id.cooper_music_top);
        topFrost.getViewTreeObserver().addOnPreDrawListener(() -> {
            float bottom = topRow.getBottom();
            if (mTopChips.getVisibility() == View.VISIBLE) {
                bottom = Math.max(bottom, mTopChips.getTop() + mTopChips.getTranslationY()
                        + mTopChips.getHeight() * mTopChips.getAlpha());
            }
            // Only YouTube mode's flat bar follows them; the progressive frost stays put, as Search's
            // (sliding up, its dark top went under the status bar and the row kept only the faint tail).
            float slide = mYouTubeBar ? Math.min(0f, bottom - topFrost.getBottom()) : 0f;
            if (topFrost.getTranslationY() != slide) topFrost.setTranslationY(slide);
            return true;
        });
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            float blur = CooperMusicAdapter.dp(this, 40);
            findViewById(R.id.cooper_music_backdrop).setRenderEffect(
                    android.graphics.RenderEffect.createBlurEffect(blur, blur, android.graphics.Shader.TileMode.CLAMP));
        }

        mBack.setOnClickListener(v -> {
            banzema.productions.cooper.ui.common.Motion.pop(v);
            back();
        });
        View brand = findViewById(R.id.cooper_music_brand);
        banzema.productions.cooper.ui.common.Stretch.attach(brand); // COOPER(stretch, #489): pulled, it stretches
        mSnowCap = banzema.productions.cooper.ui.common.SnowCap.install(brand);
        brand.setOnClickListener(v -> { // Home's brand pill: back to Cooper
            Haptics.click(v);
            banzema.productions.cooper.ui.common.Motion.nudge(v);
            CooperMusic.leave(this);
        });
        // COOPER_MUSIC(greeting): holding the brand opens the music greeting, as on Cooper.
        GreetingOverlay greeting = new GreetingOverlay(this, findViewById(R.id.mobile_greet_overlay),
                source, true, () -> push(settingsPage(CooperMusicSettings.SETTINGS)));
        brand.setOnLongClickListener(v -> {
            greeting.show();
            return true;
        });
        mSort.setOnClickListener(v -> {
            Haptics.click(v);
            banzema.productions.cooper.ui.common.Motion.pop(v);
            showSortMenu();
        });
        mSettings.setOnClickListener(v -> {
            Haptics.click(v);
            banzema.productions.cooper.ui.common.Motion.pop(v);
            showAccountMenu();
        });
        View clear = findViewById(R.id.cooper_music_search_clear);
        clear.setOnClickListener(v -> { // clear the query, keep typing, as Cooper's Search
            mSearchField.setText(null);
            typeSearch();
        });
        View hum = findViewById(R.id.cooper_music_search_hum); // Cooper's hum to search, and its switch
        hum.setVisibility(banzema.productions.cooper.ui.search.HumSearch.isEnabled(this) ? View.VISIBLE : View.GONE);
        hum.setOnClickListener(v -> {
            if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) humSearch();
            else requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, REQUEST_HUM);
        });
        mSuggestions = findViewById(R.id.cooper_music_suggestions);
        mTagAdapter = new banzema.productions.cooper.ui.search.SearchTagAdapter(tag -> {
            mSearchField.setText(tag.tag);
            search(tag.tag);
        }, tag -> false, tag -> { // the NW arrow: into the field to refine, as Cooper's Search
            mSearchField.setText(tag.tag);
            mSearchField.setSelection(tag.tag.length());
        });
        mSuggestSongs = new CooperMusicAdapter(this); // the songs, albums and artists YouTube Music suggests, under the words
        mSuggestions.setAdapter(new androidx.recyclerview.widget.ConcatAdapter(mTagAdapter, mSuggestSongs));
        // Tapping back into the field brings the suggestions back for its text (Cooper's Search).
        mSearchField.setOnFocusChangeListener((v, focused) -> {
            if (focused) loadSuggestions();
        });
        mSearchField.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {
                clear.setVisibility(s.length() > 0 ? View.VISIBLE : View.GONE);
                // One suggest call per burst of keys; an emptied field shows recent searches at once.
                mSearchField.removeCallbacks(mSuggestReload);
                if (s.length() == 0) {
                    clearResults();
                    loadSuggestions();
                } else mSearchField.postDelayed(mSuggestReload, 200);
            }
        });
        mSearchField.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                search(v.getText().toString().trim());
                return true;
            }
            return false;
        });

        Menu menu = mNav.getMenu();
        menu.add(Menu.NONE, HOME, 0, R.string.cooper_music_home).setIcon(R.drawable.ic_nav_home);
        menu.add(Menu.NONE, EXPLORE, 1, R.string.cooper_music_explore).setIcon(R.drawable.ic_cooper_music_explore);
        menu.add(Menu.NONE, LIBRARY, 2, R.string.cooper_music_library).setIcon(R.drawable.ic_cooper_music_library);
        menu.add(Menu.NONE, SEARCH, 3, R.string.cooper_music_search).setIcon(R.drawable.ic_mobile_search);
        // Cooper's own bar: its lens, glow, drag and tab-name setting (Settings > Tabs, Cooper's).
        mNavBar = new GlassNavBar(this, findViewById(R.id.cooper_music_nav_glass), mNav,
                findViewById(R.id.cooper_music_nav_lens), new GlassNavBar.Listener() {
                    @Override
                    public void onChosen(int itemId) {
                        switchTab(itemId);
                    }

                    @Override
                    public void onReselected(int itemId) {
                        if (!mStack.isEmpty()) {
                            mStack.clear();
                            show(current(), false);
                        } else {
                            mList.smoothScrollToPosition(0);
                        }
                    }
                });

        mMiniPlayer = new MobileMiniPlayerController(this);
        mPill = new CooperMusicMiniPill(this, findViewById(R.id.cooper_music_nav_glass), mNav, mList,
                () -> mNav.setSelectedItemId(SEARCH));
        // The card floats over the bar, not under it.
        View nav = findViewById(R.id.cooper_music_nav_glass);
        nav.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> placeMiniCard());

        show(current(), false);
        CooperMusic.sHistoryChanged = mHistoryChanged;
        CooperMusic.sHomeMore = mHomeMore;
        CooperMusicLibrary.sChanged = mLibraryChanged;
        sOpen = new java.lang.ref.WeakReference<>(this);
    }

    /** Cooper Music's screen while it is open, so Convert to video can close it (Back then lands in Cooper). */
    @Nullable
    private static java.lang.ref.WeakReference<CooperMusicActivity> sOpen;

    /** Closes Cooper Music's screen under the player: the video converted to is Cooper's now, and so is Back. */
    static void closeUnderPlayer() {
        CooperMusicActivity open = sOpen != null ? sOpen.get() : null;
        if (open == null || open.isFinishing() || open.isDestroyed()) return;
        // After the player is up, so Cooper never flashes between them.
        open.getWindow().getDecorView().postDelayed(() -> {
            if (!open.isFinishing()) open.finish();
        }, 700);
    }

    private void placeMiniCard() {
        View card = findViewById(R.id.mobile_mini_player);
        if (card == null) return;
        ViewGroup.MarginLayoutParams params = (ViewGroup.MarginLayoutParams) card.getLayoutParams();
        int bottom = getMiniCardBottomOffsetPx();
        if (params.bottomMargin != bottom) {
            params.bottomMargin = bottom;
            card.setLayoutParams(params);
        }
    }

    /** A song's download was deleted: the Downloads page, when it shows, lists the rest. */
    /** A song just went into History: an open History page shows it, the Library's card counts it. */
    private final Runnable mHistoryChanged = () -> {
        Page page = current();
        if (page == null || isFinishing()) return;
        if (CooperMusic.HISTORY.equals(page.browseId)) {
            load(page, true);
        } else if (page.tab == LIBRARY && mStack.isEmpty() && page.rows != null) {
            countLocalCards(page);
            mAdapter.notifyDataSetChanged();
        }
    };

    /** The phone library changed: an open phone playlist shows it, and the Library's row when it is on screen. */
    private final Runnable mLibraryChanged = () -> {
        Page page = current();
        if (page == null || isFinishing()) return;
        if (CooperMusicLibrary.isPlaylist(page.browseId) || (page.tab == LIBRARY && mStack.isEmpty())) load(page, true);
        else mTabs[LIBRARY].rows = null; // shown fresh next time
    };

    /** A download moved on: an open Downloads page shows each song's progress and speed as it comes. */
    private final banzema.productions.cooper.downloads.DownloadRegistry.Listener mDownloadProgress = () -> {
        Page page = current();
        if (page == null || page.rows == null || isFinishing() || !CooperMusic.DOWNLOADS.equals(page.browseId)) return;
        // one pass over the registry, not a copy and scan per row: with thousands of offline songs that
        // ran on every progress tick and froze the page (#609)
        java.util.Map<String, banzema.productions.cooper.downloads.DownloadItem> songs = new java.util.HashMap<>();
        for (banzema.productions.cooper.downloads.DownloadItem download
                : banzema.productions.cooper.downloads.DownloadRegistry.instance(this).items()) {
            if (download.song && download.videoId != null) songs.putIfAbsent(download.videoId, download);
        }
        for (CooperMusicAdapter.Row row : page.rows) {
            if (row.item == null || row.item.videoId == null) continue;
            banzema.productions.cooper.downloads.DownloadItem download = songs.get(row.item.videoId);
            if (download != null) CooperMusic.fillDownload(this, row.item, download);
        }
        mAdapter.notifyItemRangeChanged(0, mAdapter.getItemCount(), CooperMusicAdapter.PROGRESS);
    };

    void downloadsChanged() {
        Page page = current();
        if (page != null && CooperMusic.DOWNLOADS.equals(page.browseId)) load(page, true);
    }

    private Page current() {
        return mStack.isEmpty() ? mTabs[mTab] : mStack.peek();
    }

    private void switchTab(int tab) {
        saveScroll();
        mStack.clear();
        boolean opening = tab == SEARCH && mTab != SEARCH;
        if (opening) {
            banzema.productions.cooper.ui.search.SiriGlow.play(this); // Cooper's Search glow, as its Search opens
        }
        mTab = tab;
        show(current(), false);
        if (opening) typeSearch(); // straight to typing: the keyboard and the suggestions come up
    }

    /** The search field focused with the keyboard up; its focus brings up the suggestions. */
    private void typeSearch() {
        mSearchField.requestFocus();
        mSearchField.post(() -> { // once the field shows (it was gone off Search)
            InputMethodManager input = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (input != null) input.showSoftInput(mSearchField, InputMethodManager.SHOW_IMPLICIT);
        });
    }

    private banzema.productions.cooper.ui.common.HapticSwipeRefreshLayout mSwipe;
    private RecyclerView mSuggestions;
    private banzema.productions.cooper.ui.search.SearchTagAdapter mTagAdapter;
    private CooperMusicAdapter mSuggestSongs;
    /** Suggestions arrive out of order on a slow network: only the newest request's show. */
    private int mSuggestGeneration;
    private final Runnable mSuggestReload = this::loadSuggestions;

    private void loadSuggestions() {
        String query = mSearchField.getText().toString().trim();
        int generation = ++mSuggestGeneration;
        CooperMusic.run(this, () -> MusicApi.suggestions(this, query), (found, error) -> {
            if (generation != mSuggestGeneration) return;
            List<banzema.productions.cooper.common.app.models.search.vineyard.Tag> tags = new ArrayList<>();
            List<MusicApi.Shelf> songs = new ArrayList<>();
            if (found != null) {
                for (String text : found.words) tags.add(new banzema.productions.cooper.common.app.models.search.vineyard.Tag(text));
                songs.add(found.songs);
            }
            mTagAdapter.setHistoryMode(query.isEmpty());
            mTagAdapter.setTags(tags);
            mSuggestSongs.setRows(CooperMusicAdapter.searchRows(songs));
            // Only while the field is typed in: a late answer never covers results searched since.
            boolean show = (!tags.isEmpty() || mSuggestSongs.getItemCount() > 0)
                    && mSearchField.hasFocus() && mSearchGlass.getVisibility() == View.VISIBLE;
            mSuggestions.setVisibility(show ? View.VISIBLE : View.GONE);
        });
    }

    /** The suggestions and the keyboard away: a search ran, Back, or another page. */
    private void closeSuggestions() {
        mSearchField.removeCallbacks(mSuggestReload);
        mSuggestGeneration++; // an answer on its way is moot now
        mSuggestions.setVisibility(View.GONE);
        hideKeyboard();
        mSearchField.clearFocus();
    }

    private void push(Page page) {
        saveScroll();
        mStack.push(page);
        show(page, false);
    }

    private void back() {
        if (activeSelection() != null) {
            activeSelection().stop();
            return;
        }
        if (mSuggestions.getVisibility() == View.VISIBLE) { // first Back puts the suggestions away
            closeSuggestions();
        } else if (!mStack.isEmpty()) {
            mStack.pop();
            show(current(), false);
        } else if (mTab != HOME) {
            mNavBar.select(HOME);
            switchTab(HOME);
        } else {
            // Back out of Home leaves the app with the song playing; only the brand pill goes to Cooper.
            moveTaskToBack(true);
        }
    }

    /**
     * COOPER(back peek): the page before shows while the finger is still swiping back. All pages share
     * one list, so a picture of this one is laid over the list and the list really goes back under it.
     */
    private final banzema.productions.cooper.ui.common.BackPeek mBackPeek = new banzema.productions.cooper.ui.common.BackPeek() {
        private ImageView mShot;
        /** The pushed page gone back from, or null for a tab. */
        private Page mFrom;
        private int mFromTab;

        @Override
        protected boolean canPeek() {
            return activeSelection() == null && mSuggestions.getVisibility() != View.VISIBLE
                    && (!mStack.isEmpty() || mTab != HOME) && android.os.Build.VERSION.SDK_INT >= 26;
        }

        @Override
        protected void prepare(Runnable ready) {
            View decor = getWindow().getDecorView();
            if (android.os.Build.VERSION.SDK_INT < 26 || decor.getWidth() == 0 || decor.getHeight() == 0) return;
            android.graphics.Bitmap shot = android.graphics.Bitmap.createBitmap(
                    decor.getWidth(), decor.getHeight(), android.graphics.Bitmap.Config.ARGB_8888);
            try {
                android.view.PixelCopy.request(getWindow(), shot, result -> {
                    if (result != android.view.PixelCopy.SUCCESS || isFinishing() || isDestroyed() || !canPeek()) return;
                    mShot = new ImageView(CooperMusicActivity.this);
                    mShot.setImageBitmap(shot);
                    mShot.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                    ready.run();
                }, decor.getHandler());
            } catch (IllegalArgumentException e) { // no surface to copy: Back as before
                android.util.Log.w("Cooper Music", "back peek: " + e.getMessage());
            }
        }

        @Override
        protected View[] open() {
            ((ViewGroup) getWindow().getDecorView()).addView(mShot, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            saveScroll();
            mFrom = mStack.isEmpty() ? null : mStack.pop();
            mFromTab = mTab;
            if (mFrom == null) {
                mTab = HOME;
                mNavBar.select(HOME);
            }
            showStill();
            return new View[] {mShot, findViewById(android.R.id.content)};
        }

        @Override
        protected void close(boolean left) {
            ImageView shot = mShot;
            mShot = null;
            if (left) {
                ((ViewGroup) getWindow().getDecorView()).removeView(shot);
                return;
            }
            if (mFrom != null) {
                mStack.push(mFrom);
            } else {
                mTab = mFromTab;
                mNavBar.select(mFromTab);
            }
            showStill();
            // The picture goes once the page is back under it.
            shot.animate().alpha(0f).setStartDelay(80).setDuration(120)
                    .withEndAction(() -> ((ViewGroup) getWindow().getDecorView()).removeView(shot));
        }

        /** The page without its own way in: the swipe is that. */
        private void showStill() {
            mStill = true;
            show(current(), false);
            mStill = false;
        }

        @Override
        protected void back() {
            CooperMusicActivity.this.back();
        }
    };
    private boolean mStill;

    private void saveScroll() {
        Page page = current();
        if (mList.getLayoutManager() != null) page.scroll = mList.getLayoutManager().onSaveInstanceState();
    }

    // ----------------------------------------------------------------------------- pages

    /** Only Home pulls to refresh. */
    private void syncPull() {
        mSwipe.setEnabled(mStack.isEmpty() && mTab == HOME);
    }

    private final Runnable mSyncPull = this::syncPull;

    private void show(Page page, boolean reload) {
        mGeneration++; // a load still out for the page before lands nowhere (Home's rows came in under Settings)
        if (!reload && activeSelection() != null) activeSelection().stop(); // another page: not the picked rows
        if (mPill != null) mPill.unfold(); // a new page: the bar comes back
        boolean pushed = !mStack.isEmpty();
        syncPull();
        if (!reload) mSwipe.setRefreshing(false);
        boolean search = !pushed && page.tab == SEARCH;
        mBack.setVisibility(pushed ? View.VISIBLE : View.GONE);
        mSearchGlass.setVisibility(search ? View.VISIBLE : View.GONE);
        boolean brand = !pushed && page.tab == HOME;
        findViewById(R.id.cooper_music_brand).setVisibility(brand ? View.VISIBLE : View.GONE);
        if (brand) showBrand();
        syncCooperHint(brand);
        mTitle.setVisibility(search || brand ? View.GONE : View.VISIBLE);
        boolean library = !pushed && page.tab == LIBRARY;
        View librarySearch = librarySearch();
        if (!library && librarySearch.hasFocus()) hideKeyboard(librarySearch);
        librarySearch.setVisibility(library ? View.VISIBLE : View.GONE);
        mTitleSpace.setVisibility(search || library ? View.GONE : View.VISIBLE);
        mTitle.setText(pushed ? (page.title != null ? page.title : "") : getString(tabTitle(page.tab)));
        boolean home = !pushed && page.tab == HOME;
        syncHomeEffect(!pushed, home);
        mSettings.setVisibility(home || search ? View.VISIBLE : View.GONE); // the avatar beside the search bar too
        mSort.setVisibility(View.GONE); // until a list that sorts has loaded
        if (!search) closeSuggestions();
        showBackdrop(pushed ? page.art : null); // up while the page loads too
        syncTopChips();

        if (page.settings != 0) { // built fresh each time: a value set on the page above shows here
            List<CooperMusicAdapter.Row> rows = new ArrayList<>();
            rows.add(CooperMusicAdapter.viewRow(CooperMusicSettings.page(this, page.settings, mSettingsHost)));
            page.rows = rows;
            render(page);
            return;
        }
        if (CooperMusic.HISTORY.equals(page.browseId)) reload = true; // the songs played since it was last open
        if (page.rows != null && !reload && page.tab == LIBRARY && !pushed) countLocalCards(page);
        if (page.rows != null && !reload) {
            render(page);
            return;
        }
        if (search) {
            if (page.rows == null) {
                mAdapter.setRows(new ArrayList<>());
                message(getString(R.string.cooper_music_search_empty), null, null);
            } else {
                render(page);
            }
            return;
        }
        load(page, reload);
    }

    private static int tabTitle(int tab) {
        switch (tab) {
            case EXPLORE: return R.string.cooper_music_explore;
            case LIBRARY: return R.string.cooper_music_library;
            case SEARCH: return R.string.cooper_music_search;
            default: return R.string.cooper_music_name;
        }
    }

    private void load(Page page, boolean force) {
        int generation = ++mGeneration;
        page.generation = generation;
        mAdapter.setRows(new ArrayList<>());
        mMessage.setVisibility(View.GONE);
        boolean pushed = !mStack.isEmpty();
        int tab = page.tab;
        CooperMusic.Result<List<CooperMusicAdapter.Row>> done = (rows, error) -> {
            if (generation != mGeneration) return; // the page was left before it loaded
            mProgress.setVisibility(View.GONE);
            mSwipe.setRefreshing(false);
            if (rows == null) {
                message(getString(R.string.cooper_music_error), getString(R.string.cooper_music_retry), () -> show(page, true));
                return;
            }
            page.rows = rows;
            if (CarMusic.LIKED.equals(page.browseId) && MusicApi.signedIn(this) && page.likedPhone == null) {
                page.likedPhone = CarMusic.phoneLiked(this, true); // songs liked signed out: a pill away (empty till one)
            }
            CooperMusicAdapter.Row head = head(rows);
            if (head != null && head.item != null && !MusicApi.signedIn(this)) {
                head.item.saved = CooperMusicLibrary.isSaved(this, page.browseId); // its Add is the phone's
                // a signed-out album has no save button of its own (#331): the phone keeps it by page id
                head.item.phoneSave = page.browseId != null && (page.browseId.startsWith("MPRE") || page.browseId.startsWith("VL"));
            }
            render(page);
        };
        if (!pushed && tab == HOME && mOffline) { // COOPER(issue #301): offline, Home is the songs on this phone
            CooperMusic.run(this, () -> {
                List<MusicApi.Shelf> saved = CooperMusic.downloads(this);
                if (!saved.isEmpty() && saved.get(0).title == null) saved.get(0).title = getString(R.string.header_downloads);
                return CooperMusicAdapter.rows(saved, true, false);
            }, done);
            return;
        }
        if (!pushed && tab == HOME) { // usually loaded before Cooper Music opened: no spinner at all
            boolean[] landed = {false};
            CooperMusic.home(this, force, rows -> {
                landed[0] = true;
                mHomeChip = 0;
                done.done(withChips(rows), null);
            });
            if (!landed[0] && !mSwipe.isRefreshing()) mProgress.setVisibility(View.VISIBLE);
            return;
        }
        mProgress.setVisibility(View.VISIBLE);
        CooperMusic.run(this, () -> {
            if (pushed && CooperMusic.HISTORY.equals(page.browseId)) {
                if (CooperMusic.syncingHistory(this)) { // issue #305: the account's YouTube Music History
                    try {
                        List<MusicApi.Shelf> synced = MusicApi.browse(this, "FEmusic_history", null);
                        if (!synced.isEmpty()) return CooperMusicAdapter.rows(synced, true, false);
                    } catch (Exception e) {
                        // offline: the songs played on this phone
                    }
                }
                return CooperMusicAdapter.rows(CooperMusic.history(this), true, false);
            }
            if (pushed && CooperMusic.DOWNLOADS.equals(page.browseId)) {
                return CooperMusicAdapter.rows(CooperMusic.downloads(this), true, false);
            }
            if (pushed && CooperMusicLibrary.isPlaylist(page.browseId)) {
                return CooperMusicAdapter.rows(CooperMusicLibrary.songs(this, page.browseId), true, false);
            }
            if (pushed && CooperMusic.CACHED.equals(page.browseId)) {
                return CooperMusicAdapter.rows(CooperMusicSongCache.songs(this), true, false);
            }
            if (pushed && CooperMusicAddons.isPage(page.browseId)) {
                return CooperMusicAdapter.rows(CooperMusicAddons.page(this, page.browseId), true, false);
            }
            if (pushed && CooperMusicLocal.PAGE.equals(page.browseId)) {
                return CooperMusicAdapter.rows(CooperMusicLocal.songs(this), true, false);
            }
            if (pushed) {
                return CooperMusicAdapter.rows(MusicApi.browse(this, page.browseId, page.params), true, false);
            }
            if (tab == EXPLORE) { // Discover's card first (#410), then YouTube Music's Explore
                List<MusicApi.Shelf> explore = new ArrayList<>(MusicApi.browse(this, "FEmusic_explore", null));
                explore.add(0, CooperMusicDiscover.card(this));
                return CooperMusicAdapter.rows(explore, false, false);
            }
            return grid(CooperMusicAdapter.rows(library(), false, false));
        }, done);
    }

    /** The Library's card rows as grids: every card on screen, three a row; this phone's four as shortcuts, two a row. */
    private static List<CooperMusicAdapter.Row> grid(List<CooperMusicAdapter.Row> rows) {
        for (CooperMusicAdapter.Row row : rows) {
            if (row.type != CooperMusicAdapter.CAROUSEL || row.shelf == null || row.shelf.items.isEmpty()) continue;
            if (CooperMusic.DOWNLOADS.equals(row.shelf.items.get(0).browseId)) row.style = CooperMusicAdapter.SHORTCUTS;
            else if (row.style == CooperMusicAdapter.TILE || row.style == CooperMusicAdapter.WIDE) row.style = CooperMusicAdapter.GRID;
        }
        return rows;
    }

    /** The Library from memory: its Downloads and History cards still count what is on the phone now. */
    private void countLocalCards(Page page) {
        for (CooperMusicAdapter.Row row : page.rows) {
            if (row.shelf == null) continue;
            for (MusicApi.Item item : row.shelf.items) {
                if (CooperMusic.HISTORY.equals(item.browseId)) {
                    List<MusicApi.Shelf> played = CooperMusic.history(this);
                    int n = played.isEmpty() ? 0 : played.get(0).items.size();
                    item.subtitle = getResources().getQuantityString(R.plurals.cooper_music_history_count, n, n);
                } else if (CooperMusic.DOWNLOADS.equals(item.browseId)) {
                    List<MusicApi.Shelf> saved = CooperMusic.downloads(this);
                    int n = saved.isEmpty() ? 0 : saved.get(saved.size() - 1).items.size();
                    item.subtitle = getResources().getQuantityString(R.plurals.cooper_music_download_count, n, n);
                } else if (CooperMusic.CACHED.equals(item.browseId)) {
                    item.subtitle = getString(R.string.cooper_music_cached_summary);
                }
            }
        }
    }

    private List<MusicApi.Shelf> library() throws Exception {
        List<MusicApi.Shelf> shelves = new ArrayList<>();
        boolean account = MusicApi.signedIn(this);
        if (!account && !CooperMusic.noAccount(this)) android.util.Log.w("Cooper Music", "library: no YouTube web session, account playlists left out");
        try {
            // Offline the account's library can't come: the phone's cards show now, not after a 20 s timeout (#526).
            if (account && !mOffline) shelves = MusicApi.browse(this, "FEmusic_library_landing", null);
        } catch (Exception e) { // a weak spot: the cards on this phone still show, Cached songs among them
            android.util.Log.w("Cooper Music", "library landing failed: " + e);
            shelves = new ArrayList<>();
        }
        MusicApi.Shelf phone = CooperMusicLibrary.shelf(this); // no account needed
        MusicApi.Shelf top = new MusicApi.Shelf();
        MusicApi.Item downloads = new MusicApi.Item(); // the songs downloaded from Cooper Music, on this phone
        downloads.kind = MusicApi.CARD;
        downloads.title = getString(R.string.cooper_music_downloads);
        downloads.browseId = CooperMusic.DOWNLOADS;
        downloads.icon = R.drawable.ic_cooper_music_card_downloads;
        List<MusicApi.Shelf> saved = CooperMusic.downloads(this);
        int count = saved.isEmpty() ? 0 : saved.get(saved.size() - 1).items.size();
        downloads.subtitle = getResources().getQuantityString(R.plurals.cooper_music_download_count, count, count);
        MusicApi.Item history = new MusicApi.Item(); // the songs played in Cooper Music, never Cooper's History
        history.kind = MusicApi.CARD;
        history.title = getString(R.string.cooper_music_history);
        history.browseId = CooperMusic.HISTORY;
        history.icon = R.drawable.ic_cooper_music_card_history;
        List<MusicApi.Shelf> played = CooperMusic.history(this);
        int plays = played.isEmpty() ? 0 : played.get(0).items.size();
        history.subtitle = getResources().getQuantityString(R.plurals.cooper_music_history_count, plays, plays);
        MusicApi.Item cached = new MusicApi.Item(); // the songs whole in the cache: they play with no network
        cached.kind = MusicApi.CARD;
        cached.title = getString(R.string.cooper_music_cached);
        cached.browseId = CooperMusic.CACHED;
        cached.icon = R.drawable.ic_cooper_music_card_cached;
        cached.subtitle = getString(R.string.cooper_music_cached_summary);
        MusicApi.Item local = new MusicApi.Item(); // the music files already on the phone (issue #383)
        local.kind = MusicApi.CARD;
        local.title = getString(R.string.cooper_music_local);
        local.browseId = CooperMusicLocal.PAGE;
        local.icon = R.drawable.ic_cooper_music_card_local;
        local.subtitle = getString(R.string.cooper_music_local_summary);
        top.items.add(downloads);
        top.items.add(history);
        top.items.add(cached);
        top.items.add(local);
        // The rest in sections, whoever keeps the card: Playlists (New playlist and Liked Music first), Albums, Artists, Podcasts
        int[] names = {R.string.cooper_music_filter_playlists, R.string.cooper_music_filter_albums, R.string.cooper_music_filter_artists,
                R.string.cooper_music_library_podcasts};
        MusicApi.Shelf[] sections = new MusicApi.Shelf[names.length];
        for (int i = 0; i < names.length; i++) {
            sections[i] = new MusicApi.Shelf();
            sections[i].title = getString(names[i]);
        }
        // Signed in, the phone's liked list is the Liked page's On this phone pill, not a second card.
        String phoneLiked = account ? CarMusic.phoneLiked(this, false) : null;
        if (phoneLiked != null) phone.items.removeIf(item -> phoneLiked.equals(item.browseId));
        MusicApi.Item liked = null; // YouTube Music lists its own Liked Music now: no second one
        for (MusicApi.Shelf shelf : shelves) {
            for (MusicApi.Item item : shelf.items) if ("VLLM".equals(item.browseId)) liked = item;
        }
        if (liked == null && account) {
            liked = new MusicApi.Item();
            liked.kind = MusicApi.CARD;
            liked.title = getString(R.string.cooper_music_liked);
            liked.browseId = "VLLM";
        }
        java.util.Set<String> seen = new java.util.HashSet<>(); // a page saved on the phone and in the account: once
        List<MusicApi.Item> order = new ArrayList<>();
        order.add(phone.items.get(0)); // New playlist
        if (liked != null) order.add(liked);
        order.addAll(phone.items.subList(1, phone.items.size())); // pinned first, as the phone keeps them
        for (MusicApi.Item item : order) {
            if (item.browseId == null || seen.add(item.browseId)) sections[Math.max(0, section(item))].items.add(item);
        }
        List<MusicApi.Shelf> out = new ArrayList<>();
        out.add(top);
        List<MusicApi.Shelf> others = new ArrayList<>(); // what fits no section stays in YouTube's own shelf, last
        for (MusicApi.Shelf shelf : shelves) {
            MusicApi.Shelf left = new MusicApi.Shelf();
            left.title = shelf.title;
            for (MusicApi.Item item : shelf.items) {
                if (item.browseId != null && !seen.add(item.browseId)) continue;
                int at = section(item);
                (at < 0 ? left : sections[at]).items.add(item);
            }
            if (!left.items.isEmpty()) others.add(left);
        }
        for (MusicApi.Item item : sections[0].items) dress(item);
        for (MusicApi.Shelf section : sections) if (!section.items.isEmpty()) out.add(section);
        out.addAll(others);
        return out;
    }

    /**
     * YouTube's own playlists drawn like the phone's cards (a line icon, not its gradient picture), and
     * each liked list saying what it is: Liked Music holds the songs liked with the heart, while a
     * playlist merely named so (an empty "Liked Songs" in the account) is not it.
     */
    private void dress(MusicApi.Item item) {
        String id = item.browseId;
        if (item.art != null && item.art.contains("/pbg/playlist-empty-state")) { // an empty playlist: YouTube's grey stock picture
            item.art = null;
            item.icon = R.drawable.ic_cooper_music_card_playlist;
        }
        if ("VLLM".equals(id) || (id != null && id.equals(CarMusic.phoneLiked(this, false)))) { // or the phone's, signed out
            item.art = null;
            item.icon = R.drawable.ic_cooper_music_card_liked;
            item.subtitle = getString(R.string.cooper_music_liked_summary);
        } else if ("VLRDPN".equals(id) || "VLSE".equals(id)) { // New Episodes, Episodes for later
            item.art = null;
            item.icon = R.drawable.ic_cooper_music_card_episodes;
        } else if (id != null && item.title != null
                && item.title.toLowerCase(java.util.Locale.ROOT).contains("liked") && !CooperMusicLibrary.NEW.equals(id)) {
            String sub = item.subtitle;
            int dot = sub != null ? sub.lastIndexOf(" • ") : -1;
            item.subtitle = getString(R.string.cooper_music_liked_named) + (dot >= 0 ? sub.substring(dot) : "");
        }
    }

    /** A Library card's section: 0 Playlists, 1 Albums, 2 Artists, 3 Podcasts, -1 none of them (a song). */
    private static int section(MusicApi.Item item) {
        String id = item.browseId;
        if (item.kind == MusicApi.SONG || id == null) return -1;
        if (item.round || id.startsWith("UC") || id.startsWith("MPLA")) return 2;
        if (id.startsWith("MPRE")) return 1;
        if (id.startsWith("MPSP")) return 3;
        if (id.startsWith("VL") || id.startsWith("PL") || CooperMusicLibrary.isPlaylist(id) || CooperMusicLibrary.NEW.equals(id)) return 0;
        return -1;
    }

    private static final int REQUEST_HUM = 384;

    private void humSearch() {
        closeSuggestions(); // the dialog over the page, not half under the keyboard
        banzema.productions.cooper.ui.search.HumSearch.start(this, song -> {
            mSearchField.setText(song);
            search(song);
        });
    }

    private void search(String query) {
        if (query.isEmpty()) return;
        mQuery = query;
        mFilter = 0;
        if (mFilters != null) mFilters.setSelected(0);
        runSearch(query);
    }

    /** An emptied field: the old results go (and a search on its way with them), Search is blank again. */
    private void clearResults() {
        if (mQuery == null) return;
        mQuery = null;
        mGeneration++;
        Page page = mTabs[SEARCH];
        page.rows = null;
        page.scroll = null;
        if (current() == page) {
            mProgress.setVisibility(View.GONE);
            show(page, false);
        }
    }

    @Nullable
    private String mQuery;
    /** Search's chip: an index of {@link MusicApi#FILTERS}, or the one after them, Add-ons. */
    private int mFilter;
    @Nullable
    private banzema.productions.cooper.ui.common.GlassChipTrack mFilters;
    @Nullable
    private View mFilterRow;

    /** Home's picked top chip: 0 is All (YouTube Music's own Home), then {@link Cooper Music#sHomeChips} + 1. */
    private int mHomeChip;
    @Nullable
    private banzema.productions.cooper.ui.common.GlassChipTrack mHomeChips;
    @Nullable
    private View mHomeChipRow;

    /** Issue #304: Home's rows under its chips (All, Podcasts, Relax, Feel good...), when it has any. */
    @Nullable
    private List<CooperMusicAdapter.Row> withChips(@Nullable List<CooperMusicAdapter.Row> rows) {
        if (rows == null || CooperMusic.sHomeChips.isEmpty()) return rows == null ? null : new ArrayList<>(rows);
        List<CooperMusicAdapter.Row> out = new ArrayList<>();
        out.add(chipSpace());
        out.addAll(rows);
        return out;
    }

    /** The chips' height: 4dp over them, 44dp of chips, 8dp under. */
    private static final int CHIPS_DP = 56;

    /**
     * The chips stay pinned under the top row (syncTopChips); the list opens with their height of space,
     * so the first shelf starts under them. Labelling them here keeps them in step with the rows.
     */
    private CooperMusicAdapter.Row chipSpace() {
        homeChipRow();
        syncTopChips();
        View space = new View(this);
        space.setLayoutParams(new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                CooperMusicAdapter.dp(this, CHIPS_DP)));
        return CooperMusicAdapter.viewRow(space);
    }

    private View homeChipRow() {
        List<String> labels = new ArrayList<>();
        labels.add(getString(R.string.cooper_music_filter_all));
        for (MusicApi.Item chip : CooperMusic.sHomeChips) labels.add(chip.title);
        if (mHomeChipRow == null) {
            android.widget.FrameLayout frame = new android.widget.FrameLayout(this);
            frame.setPadding(CooperMusicAdapter.dp(this, 14), CooperMusicAdapter.dp(this, 4), CooperMusicAdapter.dp(this, 14),
                    CooperMusicAdapter.dp(this, 8));
            frame.setClipToPadding(false);
            mHomeChips = new banzema.productions.cooper.ui.common.GlassChipTrack(this);
            // frosted from the page itself (as Search's chips), not see-through over the shelves
            View page = findViewById(R.id.cooper_music_blur);
            mHomeChips.setGlassSource(page instanceof banzema.productions.cooper.ui.common.GlassSource
                    ? (banzema.productions.cooper.ui.common.GlassSource) page : null);
            mHomeChips.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override
                public void onViewAttachedToWindow(View v) { // as Search's: the pill runs on to the picked chip
                    mHomeChips.setSelected(-1);
                    mHomeChips.setSelected(mHomeChip);
                }

                @Override
                public void onViewDetachedFromWindow(View v) {
                }
            });
            mHomeChips.setOnPicked(this::pickHomeChip);
            frame.addView(mHomeChips, new android.widget.FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, CooperMusicAdapter.dp(this, 44)));
            mHomeChipRow = frame;
            mTopChips.addView(frame);
        }
        mHomeChips.setChips(labels);
        mHomeChips.setSelected(mHomeChip);
        return mHomeChipRow;
    }

    private void pickHomeChip(int index) {
        if (index == mHomeChip || index > CooperMusic.sHomeChips.size()) return;
        Haptics.click(mHomeChips);
        mHomeChip = index;
        Page page = mTabs[HOME];
        int generation = ++mGeneration;
        page.generation = generation;
        page.scroll = null;
        if (index == 0) { // All: YouTube Music's own Home again, as loaded
            load(page, false);
            return;
        }
        List<CooperMusicAdapter.Row> waiting = new ArrayList<>();
        waiting.add(chipSpace()); // the chips stay while it loads
        mAdapter.setRows(waiting);
        mMessage.setVisibility(View.GONE);
        if (!mSwipe.isRefreshing()) mProgress.setVisibility(View.VISIBLE); // a pull already shows its spinner
        String params = CooperMusic.sHomeChips.get(index - 1).params;
        CooperMusic.run(this, () -> CooperMusic.homeChip(this, params), (rows, error) -> {
            if (generation != mGeneration) return;
            mProgress.setVisibility(View.GONE);
            mSwipe.setRefreshing(false);
            if (rows == null) {
                message(getString(R.string.cooper_music_error), getString(R.string.cooper_music_retry), () -> {
                    mHomeChip = 0;
                    pickHomeChip(index);
                });
                return;
            }
            rows.add(0, chipSpace());
            page.rows = rows;
            if (current() == page) render(page);
        });
    }

    /** Home's later shelves, as they land: under the ones shown, while Home shows All. */
    private final java.util.function.Consumer<List<CooperMusicAdapter.Row>> mHomeMore = rows -> {
        Page page = mTabs[HOME];
        if (mHomeChip != 0 || page.rows == null) return;
        page.rows.addAll(rows);
        if (current() == page) mAdapter.append(rows);
    };

    /** All, Songs, Videos, Albums, Artists, Playlists (and Add-ons, with one on): Cooper's glass segment over the results. */
    private View filterRow() {
        Boolean addons = CooperMusicAddons.on(this);
        if (mFilterRow == null || !addons.equals(mFilterRow.getTag())) {
            android.widget.FrameLayout frame = new android.widget.FrameLayout(this);
            frame.setPadding(CooperMusicAdapter.dp(this, 14), CooperMusicAdapter.dp(this, 4), CooperMusicAdapter.dp(this, 14),
                    CooperMusicAdapter.dp(this, 8));
            frame.setClipToPadding(false); // the track swells as the pill runs: never cut flat
            mFilters = new banzema.productions.cooper.ui.common.GlassChipTrack(this);
            mFilters.setGlassSource(null);
            List<String> chips = new ArrayList<>(java.util.Arrays.asList(getString(R.string.cooper_music_filter_all),
                    getString(R.string.cooper_music_filter_songs), getString(R.string.cooper_music_filter_videos),
                    getString(R.string.cooper_music_filter_albums), getString(R.string.cooper_music_filter_artists),
                    getString(R.string.cooper_music_filter_playlists)));
            if (addons) chips.add(getString(R.string.cooper_music_filter_addons));
            mFilters.setChips(chips);
            mFilters.setSelected(mFilter);
            // Each search re-lists the results, taking this row off screen for a moment: the track stops
            // its pill wherever it was. Back on screen, the pill runs on to the picked chip.
            mFilters.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override
                public void onViewAttachedToWindow(View v) {
                    mFilters.setSelected(-1);
                    mFilters.setSelected(mFilter);
                }

                @Override
                public void onViewDetachedFromWindow(View v) {
                }
            });
            mFilters.setOnPicked(index -> {
                if (index == mFilter || mQuery == null) return;
                Haptics.click(mFilters);
                mFilter = index;
                runSearch(mQuery);
            });
            frame.addView(mFilters, new android.widget.FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, CooperMusicAdapter.dp(this, 44)));
            frame.setTag(addons);
            mFilterRow = frame;
        }
        return mFilterRow;
    }

    private void runSearch(String query) {
        closeSuggestions();
        if (mFilter == MusicApi.FILTERS.length && !CooperMusicAddons.on(this)) mFilter = 0; // turned off since
        Page page = mTabs[SEARCH];
        int generation = ++mGeneration;
        List<CooperMusicAdapter.Row> waiting = new ArrayList<>();
        waiting.add(CooperMusicAdapter.viewRow(filterRow())); // the chips stay while it loads
        mAdapter.setRows(waiting);
        mMessage.setVisibility(View.GONE);
        mProgress.setVisibility(View.VISIBLE);
        int filter = mFilter;
        CooperMusic.run(this, () -> CooperMusicAdapter.searchRows(filter == MusicApi.FILTERS.length
                ? CooperMusicAddons.search(this, query) : MusicApi.search(this, query, MusicApi.FILTERS[filter])), (rows, error) -> {
            if (generation != mGeneration) return;
            mProgress.setVisibility(View.GONE);
            if (rows == null) {
                message(getString(R.string.cooper_music_error), getString(R.string.cooper_music_retry), () -> runSearch(query));
                return;
            }
            if (!rows.isEmpty()) banzema.productions.cooper.ui.common.Haptics.loaded(mList);
            rows.add(0, CooperMusicAdapter.viewRow(filterRow()));
            page.rows = rows;
            page.scroll = null;
            if (current() == page) render(page);
        });
    }

    /**
     * COOPER(issue #471): Cooper's Home effect on Home. The cover backdrop's frame stays empty
     * there but paints the page colour over the top of the screen, so it steps aside meanwhile.
     */
    /** COOPER(issue #471): on every tab's own page (not an album's, with its cover), or Home only if picked so. */
    /** COOPER(issue #471): snow on the brand pill while it snows. */
    private banzema.productions.cooper.ui.common.SnowCap mSnowCap;

    private void syncHomeEffect(boolean root, boolean home) {
        boolean shown = banzema.productions.cooper.ui.common.HomeEffect.homeOnly(this) ? home : root;
        banzema.productions.cooper.ui.common.HomeEffect effect = findViewById(R.id.cooper_music_home_effect);
        effect.setHome(shown);
        if (mSnowCap != null) mSnowCap.setSnowing(effect.isSnowing());
        findViewById(R.id.cooper_music_cover_source).setVisibility(
                shown && banzema.productions.cooper.ui.common.HomeEffect.running(this) ? View.INVISIBLE : View.VISIBLE);
    }

    private void showBackdrop(@Nullable String art) {
        ImageView backdrop = findViewById(R.id.cooper_music_backdrop);
        if (art == null) {
            backdrop.setVisibility(View.GONE);
            Glide.with(backdrop).clear(backdrop);
            return;
        }
        backdrop.setVisibility(View.VISIBLE);
        backdrop.setTranslationY(0f);
        // A small copy scaled up is already soft; Android 12+ blurs it properly on top.
        Glide.with(backdrop).load(art).override(120).into(backdrop);
    }

    /** The backdrop rides with the page's head; gone once the head scrolls away. */
    private void followBackdrop() {
        View backdrop = findViewById(R.id.cooper_music_backdrop);
        if (backdrop.getVisibility() != View.VISIBLE) return;
        View first = mList.getLayoutManager() != null ? mList.getLayoutManager().findViewByPosition(0) : null;
        backdrop.setTranslationY(first != null ? first.getTop() - mList.getPaddingTop() : -backdrop.getHeight());
    }

    private void render(Page page) {
        if (!mStill) banzema.productions.cooper.ui.common.Motion.frostIn(mList); // pages come in out of blur, as Cooper's
        for (CooperMusicAdapter.Row row : page.rows) { // the head's cover is the big one
            if (row.type == CooperMusicAdapter.HEADER && row.item.art != null && !row.item.art.equals(page.art)) {
                page.art = row.item.art;
                showBackdrop(page.art);
                break;
            }
        }
        mProgress.setVisibility(View.GONE);
        mAdapter.setRows(display(page));
        boolean list = trackRun(page.rows)[1] - trackRun(page.rows)[0] > 1 && head(page.rows) != null;
        mSort.setVisibility(list ? View.VISIBLE : View.GONE);
        if (list) mSettings.setVisibility(View.VISIBLE); // the avatar beside Sort, as on Home
        if (page.rows.isEmpty()) {
            message(getString(R.string.cooper_music_empty), null, null);
        } else {
            mMessage.setVisibility(View.GONE);
        }
        if (page.scroll != null && mList.getLayoutManager() != null) {
            mList.getLayoutManager().onRestoreInstanceState(page.scroll);
        } else {
            mList.scrollToPosition(0);
        }
        mList.post(this::followBackdrop); // a page come back to mid-scroll
        if (!mStill && page.settings == 0 && !page.rows.isEmpty()) {
            // Cooper's card pop: once laid out, the page's cards rise in one after another
            int generation = mGeneration;
            banzema.productions.cooper.ui.common.SkeletonReveal.fadeOverCards(null, mList,
                    () -> generation == mGeneration, () -> { });
        }
    }

    // ----------------------------------------------------------------------------- a list's order

    @Nullable
    private static CooperMusicAdapter.Row head(List<CooperMusicAdapter.Row> rows) {
        return !rows.isEmpty() && rows.get(0).type == CooperMusicAdapter.HEADER ? rows.get(0) : null;
    }

    /** The page's track list: its first run of song rows, [start, end). */
    private static int[] trackRun(List<CooperMusicAdapter.Row> rows) {
        int start = -1;
        int end = -1;
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i).type == CooperMusicAdapter.SONG) {
                if (start < 0) start = i;
                end = i + 1;
            } else if (start >= 0) {
                break;
            }
        }
        return new int[] {start, end};
    }

    private View mLibrarySearch;

    /** The Library's search field, beside its heading in the top row: typing narrows the cards (find). */
    private View librarySearch() {
        if (mLibrarySearch == null) {
            mLibrarySearch = findViewById(R.id.cooper_music_library_search);
            android.widget.EditText field = mLibrarySearch.findViewById(R.id.cooper_music_library_search_field);
            field.setOnEditorActionListener((v, action, event) -> {
                hideKeyboard(v); // Search on the keyboard: the cards are already narrowed
                return true;
            });
            field.addTextChangedListener(new android.text.TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                }

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                }

                @Override
                public void afterTextChanged(android.text.Editable s) {
                    if (current() == mTabs[LIBRARY]) find(s.toString());
                }
            });
        }
        return mLibrarySearch;
    }

    /** The Library as shown: with words in its search, only the cards whose name has them, and their titles. */
    private static List<CooperMusicAdapter.Row> libraryShown(Page page) {
        String find = page.find.trim().toLowerCase(java.util.Locale.ROOT);
        if (find.isEmpty()) return page.rows;
        List<CooperMusicAdapter.Row> out = new ArrayList<>();
        CooperMusicAdapter.Row title = null;
        for (CooperMusicAdapter.Row row : page.rows) {
            if (row.type == CooperMusicAdapter.TITLE) {
                title = row; // shown only if its cards have a match
            } else if (row.type == CooperMusicAdapter.CAROUSEL && row.shelf != null) {
                MusicApi.Shelf hits = new MusicApi.Shelf();
                hits.title = row.shelf.title;
                for (MusicApi.Item item : row.shelf.items) {
                    if (CooperMusicLibrary.NEW.equals(item.browseId) || !has(item.title, find)) continue;
                    hits.items.add(item);
                }
                if (hits.items.isEmpty()) continue;
                if (title != null && title.shelf == row.shelf) out.add(title);
                CooperMusicAdapter.Row cards = new CooperMusicAdapter.Row(CooperMusicAdapter.CAROUSEL);
                cards.shelf = hits;
                cards.style = row.style;
                cards.siblings = row.siblings;
                out.add(cards);
            } else {
                out.add(row);
            }
        }
        return out;
    }

    /** The page as shown: its track list in the chosen order, cut to what the find box matches. */
    private static List<CooperMusicAdapter.Row> shown(Page page) {
        if (page.tab == LIBRARY && page.browseId == null && page.settings == 0) return libraryShown(page);
        List<CooperMusicAdapter.Row> rows = page.rows;
        CooperMusicAdapter.Row head = head(rows);
        int[] run = trackRun(rows);
        if (head == null || run[0] < 0) return rows;
        if (page.queue == null) page.queue = head.siblings;
        String find = page.find.trim().toLowerCase(java.util.Locale.ROOT);
        if (page.sort == SORT_DEFAULT && find.isEmpty()) {
            head.siblings = page.queue;
            return rows;
        }
        List<MusicApi.Item> songs = new ArrayList<>();
        for (int i = run[0]; i < run[1]; i++) {
            MusicApi.Item item = rows.get(i).item;
            if (find.isEmpty() || has(item.title, find) || has(item.subtitle, find)) songs.add(item);
        }
        java.util.Comparator<MusicApi.Item> byTitle = (a, b) -> String.CASE_INSENSITIVE_ORDER.compare(a.title, b.title);
        if (page.sort == SORT_ADDED) {
            // ponytail: the newest first is the list backwards (YouTube Music keeps adds at the end);
            // read each item's added date if a list ever comes in another order.
            java.util.Collections.reverse(songs);
        } else if (page.sort == SORT_AZ) {
            songs.sort(byTitle);
        } else if (page.sort == SORT_ZA) {
            songs.sort(byTitle.reversed());
        }
        List<CooperMusicAdapter.Row> out = new ArrayList<>(rows.subList(0, run[0]));
        for (MusicApi.Item item : songs) {
            CooperMusicAdapter.Row row = new CooperMusicAdapter.Row(CooperMusicAdapter.SONG);
            row.item = item;
            row.siblings = songs;
            out.add(row);
        }
        out.addAll(rows.subList(run[1], rows.size()));
        head.siblings = songs.isEmpty() ? page.queue : songs; // Play and Shuffle go by what shows
        return out;
    }

    /**
     * {@link #shown}, and on an artist's page its sections too: a chip for each under the head, and
     * the find box narrowing every section (albums, singles, videos), not only the top songs.
     */
    private List<CooperMusicAdapter.Row> display(Page page) {
        List<CooperMusicAdapter.Row> rows = shown(page);
        if (page.likedPhone != null) { // Liked music: the account's likes, or the ones kept on this phone
            List<CooperMusicAdapter.Row> out = new ArrayList<>(rows);
            out.add(head(rows) != null ? 1 : 0, CooperMusicAdapter.viewRow(sectionChips(page,
                    java.util.Arrays.asList(getString(R.string.cooper_music_liked_account), getString(R.string.cooper_music_on_phone)),
                    () -> {
                        page.browseId = page.section == 1 ? page.likedPhone : CarMusic.LIKED;
                        page.scroll = null;
                        load(page, false);
                    })));
            return out;
        }
        if (page.browseId == null || !page.browseId.startsWith("UC") || head(rows) == null) return rows;
        List<String> titles = new ArrayList<>();
        titles.add(getString(R.string.cooper_music_filter_all));
        for (CooperMusicAdapter.Row row : rows) {
            if (row.type == CooperMusicAdapter.TITLE && row.shelf != null) titles.add(row.shelf.title);
        }
        if (titles.size() < 3) return rows; // one section: nothing to pick between
        if (page.section >= titles.size()) page.section = 0;
        String find = page.find.trim().toLowerCase(java.util.Locale.ROOT);
        List<CooperMusicAdapter.Row> out = new ArrayList<>();
        out.add(rows.get(0));
        out.add(CooperMusicAdapter.viewRow(sectionChips(page, titles, () -> mAdapter.setTail(display(page)))));
        int section = 0;
        CooperMusicAdapter.Row title = null; // shown once its section has something to show
        for (int i = 1; i < rows.size(); i++) {
            CooperMusicAdapter.Row row = rows.get(i);
            if (row.type == CooperMusicAdapter.TITLE && row.shelf != null) {
                section++;
                title = row;
                continue;
            }
            if (page.section != 0 && section != page.section) continue;
            CooperMusicAdapter.Row keep = row;
            if (row.type == CooperMusicAdapter.CAROUSEL && row.shelf != null && !find.isEmpty()) {
                MusicApi.Shelf hits = new MusicApi.Shelf();
                hits.title = row.shelf.title;
                for (MusicApi.Item item : row.shelf.items) {
                    if (has(item.title, find) || has(item.subtitle, find)) hits.items.add(item);
                }
                if (hits.items.isEmpty()) continue;
                keep = new CooperMusicAdapter.Row(CooperMusicAdapter.CAROUSEL);
                keep.shelf = hits;
                keep.style = row.style;
                keep.siblings = row.siblings;
            }
            if (title != null) {
                out.add(title);
                title = null;
            }
            out.add(keep);
        }
        return out;
    }

    /** A page's section chips (an artist's, Liked music's), kept with the page so the pill stays where it was picked. */
    private View sectionChips(Page page, List<String> titles, Runnable picked) {
        if (page.sections == null) {
            android.widget.FrameLayout frame = new android.widget.FrameLayout(this);
            frame.setPadding(CooperMusicAdapter.dp(this, 14), CooperMusicAdapter.dp(this, 4), CooperMusicAdapter.dp(this, 14),
                    CooperMusicAdapter.dp(this, 8));
            frame.setClipToPadding(false);
            banzema.productions.cooper.ui.common.GlassChipTrack chips = new banzema.productions.cooper.ui.common.GlassChipTrack(this);
            chips.setGlassSource(null); // over the blurred cover, as the watch page's Up next chips
            chips.setChips(titles);
            chips.setSelected(page.section);
            // A reload takes the row off screen for a moment: back on it, the pill runs on to the picked chip.
            chips.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override
                public void onViewAttachedToWindow(View v) {
                    chips.setSelected(-1);
                    chips.setSelected(page.section);
                }

                @Override
                public void onViewDetachedFromWindow(View v) {
                }
            });
            chips.setOnPicked(index -> {
                if (index == page.section || current() != page) return;
                Haptics.click(chips);
                page.section = index;
                picked.run();
            });
            frame.addView(chips, new android.widget.FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, CooperMusicAdapter.dp(this, 44)));
            page.sections = frame;
        }
        return page.sections;
    }

    private static boolean has(@Nullable String text, String find) {
        return text != null && text.toLowerCase(java.util.Locale.ROOT).contains(find);
    }

    private void showSortMenu() {
        Page page = current();
        if (page.rows == null) return;
        android.widget.LinearLayout content = new android.widget.LinearLayout(this);
        android.widget.PopupWindow popup = glassPopup(content, 250);
        int[] labels = {R.string.cooper_music_sort_added, R.string.cooper_music_sort_default, R.string.cooper_music_sort_az,
                R.string.cooper_music_sort_za};
        for (int sort = 0; sort < labels.length; sort++) {
            int chosen = sort;
            popupRow(content, getString(labels[sort]), page.sort == sort, () -> {
                popup.dismiss();
                if (page.sort == chosen) return;
                page.sort = chosen;
                mAdapter.setTail(display(page));
            });
        }
        CooperMusicSongMenu.place(this, popup, mSort, false);
    }

    @Override
    public void find(String query) {
        Page page = current();
        if (page.rows == null || query.equals(page.find)) return;
        page.find = query;
        if (page == mTabs[LIBRARY]) {
            mAdapter.setRows(shown(page)); // its first row can go too: no head to keep
        } else {
            mAdapter.setTail(display(page));
        }
    }

    private void hideKeyboard(View view) {
        view.clearFocus();
        android.view.inputmethod.InputMethodManager input =
                (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (input != null) input.hideSoftInputFromWindow(view.getWindowToken(), 0);
    }

    @Override
    public void save(MusicApi.Item head, ImageView icon) {
        if (head.saveId == null && !head.phoneSave) return;
        if (!MusicApi.signedIn(this)) { // no account: the page is saved on the phone instead
            String browseId = current().browseId;
            head.saved = !CooperMusicLibrary.isSaved(this, browseId);
            CooperMusicLibrary.setSaved(this, browseId, head, head.saved);
            icon.setImageResource(head.saved ? R.drawable.ic_mobile_check : R.drawable.ic_mobile_add);
            android.widget.Toast.makeText(this, head.saved ? R.string.cooper_music_saved_phone : R.string.cooper_music_unsaved_phone,
                    android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        boolean save = !head.saved;
        head.saved = save; // at once; put back if YouTube Music says no
        icon.setImageResource(save ? R.drawable.ic_mobile_check : R.drawable.ic_mobile_add);
        String id = head.saveId;
        CooperMusic.run(this, () -> MusicApi.save(this, id, save), (done, error) -> {
            if (done != null) return;
            head.saved = !save;
            icon.setImageResource(head.saved ? R.drawable.ic_mobile_check : R.drawable.ic_mobile_add);
            android.widget.Toast.makeText(this, R.string.cooper_music_save_failed, android.widget.Toast.LENGTH_SHORT).show();
        });
    }

    @Override
    public void pageMenu(View anchor, MusicApi.Item head, List<MusicApi.Item> songs) {
        android.widget.LinearLayout content = new android.widget.LinearLayout(this);
        android.widget.PopupWindow popup = glassPopup(content, 250);
        Page page = current();
        if (CooperMusic.DOWNLOADS.equals(page.browseId)) {
            popupRow(content, getString(R.string.cooper_music_select), false, () -> {
                popup.dismiss();
                selection(true).start(java.util.Collections.emptyList());
            });
            popupRow(content, getString(R.string.cooper_music_cancel_all), false, () -> {
                popup.dismiss();
                cancelDownloads(pageSongIds());
            });
            CooperMusicSongMenu.place(this, popup, anchor, false);
            return;
        }
        if (!songs.isEmpty()) { // every song ticked; untick the ones to leave out
            popupRow(content, getString(R.string.cooper_music_download), false, () -> {
                popup.dismiss();
                selection(false).start(pageSongIds());
            });
        }
        if (page.browseId != null && page.browseId.startsWith("orvitune:")) { // History, Cached: nothing to share
            CooperMusicSongMenu.place(this, popup, anchor, false);
            return;
        }
        popupRow(content, getString(R.string.mobile_watch_share), false, () -> {
            popup.dismiss();
            String link = head.saveId != null ? MusicApi.ORIGIN + "/playlist?list=" + head.saveId
                    : MusicApi.ORIGIN + "/browse/" + page.browseId;
            startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, link), null));
        });
        if (head.saveId != null || head.phoneSave) {
            popupRow(content, getString(head.saved ? R.string.cooper_music_unsave : R.string.cooper_music_save), false, () -> {
                popup.dismiss();
                View row = mList.getLayoutManager() != null ? mList.getLayoutManager().findViewByPosition(0) : null;
                ImageView icon = row != null ? row.findViewById(R.id.cooper_music_add_icon) : null;
                if (icon != null) save(head, icon);
            });
        }
        if (page.browseId != null && !CooperMusicLibrary.isPlaylist(page.browseId) && MusicApi.signedIn(this)) {
            boolean kept = CooperMusicLibrary.isSaved(this, page.browseId); // signed out, Save above already is the phone's
            popupRow(content, getString(kept ? R.string.cooper_music_unsave_phone : R.string.cooper_music_save_phone), false, () -> {
                popup.dismiss();
                CooperMusicLibrary.setSaved(this, page.browseId, head, !kept);
                android.widget.Toast.makeText(this, kept ? R.string.cooper_music_unsaved_phone : R.string.cooper_music_saved_phone,
                        android.widget.Toast.LENGTH_SHORT).show();
            });
        }
        CooperMusicSongMenu.place(this, popup, anchor, false);
    }

    /** Tick-to-pick on a page's songs: a playlist's (Download) or Downloads' (Pause, Cancel). By video id. */
    private banzema.productions.cooper.ui.common.ListSelection<String> mSongPick;
    private banzema.productions.cooper.ui.common.ListSelection<String> mDownloadPick;

    private banzema.productions.cooper.ui.common.ListSelection<String> selection(boolean downloads) {
        banzema.productions.cooper.ui.common.ListSelection<String> pick = downloads ? mDownloadPick : mSongPick;
        if (pick != null) return pick;
        pick = new banzema.productions.cooper.ui.common.ListSelection<>(findViewById(R.id.cooper_music_root), findViewById(R.id.cooper_music_blur), mList,
                new banzema.productions.cooper.ui.common.ListSelection.Items<String>() {
                    @Override
                    public String at(androidx.recyclerview.widget.RecyclerView.ViewHolder holder) {
                        if (holder.getBindingAdapter() != mAdapter) return null;
                        MusicApi.Item song = mAdapter.songAt(holder.getBindingAdapterPosition());
                        return song != null && song.playable() ? song.videoId : null;
                    }

                    @Override
                    public List<String> all() {
                        return pageSongIds();
                    }
                });
        pick.hiding(findViewById(R.id.cooper_music_nav_glass), findViewById(R.id.cooper_music_mini),
                findViewById(R.id.cooper_music_mini_tab), findViewById(R.id.cooper_music_mini_search));
        if (downloads) {
            pick.action(R.string.mobile_download_action_pause, 0, false, this::pauseDownloads)
                    .action(R.string.mobile_update_cancel, 0, true, this::cancelDownloads);
            mDownloadPick = pick;
        } else {
            pick.action(R.string.mobile_playlist_download_selected, R.drawable.ic_watch_download, true, this::downloadSongs);
            mSongPick = pick;
        }
        return pick;
    }

    /** The running selection, or null. */
    @androidx.annotation.Nullable
    private banzema.productions.cooper.ui.common.ListSelection<String> activeSelection() {
        if (mSongPick != null && mSongPick.isActive()) return mSongPick;
        if (mDownloadPick != null && mDownloadPick.isActive()) return mDownloadPick;
        return null;
    }

    private List<String> pageSongIds() {
        List<String> ids = new java.util.ArrayList<>();
        Page page = current();
        if (page == null || page.rows == null) return ids;
        for (CooperMusicAdapter.Row row : page.rows) {
            if (row.type == CooperMusicAdapter.SONG && row.item != null && row.item.playable() && !ids.contains(row.item.videoId)) {
                ids.add(row.item.videoId);
            }
        }
        return ids;
    }

    private void downloadSongs(List<String> ids) {
        List<banzema.productions.cooper.common.app.models.data.Video> videos = new java.util.ArrayList<>();
        Page page = current();
        if (page == null || page.rows == null) return;
        java.util.Set<String> wanted = new java.util.HashSet<>(ids);
        for (CooperMusicAdapter.Row row : page.rows) {
            if (row.type == CooperMusicAdapter.SONG && row.item != null && wanted.remove(row.item.videoId)) {
                if (CooperMusicAddons.is(row.item.videoId)) CooperMusicSongMenu.downloadAddon(this, row.item);
                else videos.add(CooperMusic.video(row.item));
            }
        }
        if (videos.isEmpty()) return;
        banzema.productions.cooper.downloads.PlaylistDownloads.enqueue(this, videos, CooperMusic.downloadQuality(this), true, (queued, unavailable) -> {
            if (isFinishing()) return;
            banzema.productions.cooper.ui.common.MobileSnackbar.show(this, unavailable == 0 ? getString(R.string.cooper_music_download_all_queued, queued)
                    : getString(R.string.cooper_music_download_all_skipped, queued, unavailable), null, null);
            downloadsChanged();
        });
    }

    /** Pauses the picked songs still coming; when every one is paused already, resumes them instead. */
    private void pauseDownloads(List<String> ids) {
        List<banzema.productions.cooper.downloads.DownloadItem> running = new java.util.ArrayList<>();
        List<banzema.productions.cooper.downloads.DownloadItem> paused = new java.util.ArrayList<>();
        for (String id : ids) {
            banzema.productions.cooper.downloads.DownloadItem d = CooperMusic.songDownload(this, id);
            if (d == null) continue;
            if (d.isActive()) running.add(d);
            else if (d.state == banzema.productions.cooper.downloads.DownloadItem.STATE_PAUSED) paused.add(d);
        }
        if (!running.isEmpty()) {
            for (banzema.productions.cooper.downloads.DownloadItem d : running) banzema.productions.cooper.downloads.MobileDownloadService.pause(this, d);
            banzema.productions.cooper.ui.common.MobileSnackbar.show(this, getString(R.string.cooper_music_downloads_paused, running.size()), null, null);
        } else if (!paused.isEmpty()) {
            for (banzema.productions.cooper.downloads.DownloadItem d : paused) banzema.productions.cooper.downloads.MobileDownloadService.resume(this, d);
            banzema.productions.cooper.ui.common.MobileSnackbar.show(this, getString(R.string.cooper_music_downloads_resumed, paused.size()), null, null);
        } else {
            banzema.productions.cooper.ui.common.MobileSnackbar.show(this, getString(R.string.cooper_music_downloads_none_coming), null, null);
        }
    }

    /** Cancels the picked songs still coming (or paused, or failed); finished downloads stay. */
    private void cancelDownloads(List<String> ids) {
        int cancelled = 0;
        for (String id : ids) {
            banzema.productions.cooper.downloads.DownloadItem d = CooperMusic.songDownload(this, id);
            if (d == null || d.isDone()) continue;
            if (d.isActive()) banzema.productions.cooper.downloads.MobileDownloadService.cancel(this, d);
            else banzema.productions.cooper.downloads.DownloadMenu.delete(this, d);
            cancelled++;
        }
        banzema.productions.cooper.ui.common.MobileSnackbar.show(this, cancelled > 0 ? getString(R.string.cooper_music_downloads_cancelled, cancelled)
                : getString(R.string.cooper_music_downloads_none_coming), null, null);
        downloadsChanged();
    }

    private final ActivityResultLauncher<Intent> mExport = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                Uri file = result.getData() != null ? result.getData().getData() : null;
                if (result.getResultCode() != RESULT_OK || file == null) return;
                CooperMusic.run(this, () -> {
                    CooperMusicLibrary.export(this, file);
                    return true;
                }, (done, error) -> android.widget.Toast.makeText(this, done != null ? R.string.cooper_music_exported
                        : R.string.cooper_music_export_failed, android.widget.Toast.LENGTH_SHORT).show());
            });

    private final ActivityResultLauncher<Intent> mImport = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                Uri file = result.getData() != null ? result.getData().getData() : null;
                if (result.getResultCode() != RESULT_OK || file == null) return;
                CooperMusic.run(this, () -> CooperMusicLibrary.importFile(this, file), (counts, error) ->
                        android.widget.Toast.makeText(this, counts != null ? getString(R.string.cooper_music_imported, counts[0], counts[1])
                                : getString(R.string.cooper_music_import_failed), android.widget.Toast.LENGTH_LONG).show());
            });

    /** Settings' Export library: a JSON file where the listener picks. */
    void exportLibrary() {
        mExport.launch(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/json").putExtra(Intent.EXTRA_TITLE, "Cooper Music library.json"));
    }

    /** Settings' Import library: a file exported before, merged in. */
    void importLibrary() {
        mImport.launch(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"));
    }

    /** A frosted popup like Cooper's: the page copied as it opens, blurred inside 18dp corners. */
    private android.widget.PopupWindow glassPopup(android.widget.LinearLayout content, int widthDp) {
        return glassPopup(content, widthDp, 18);
    }

    private android.widget.PopupWindow glassPopup(android.widget.LinearLayout content, int widthDp, int cornerDp) {
        return CooperMusicSongMenu.glassPopup(this, content, widthDp, cornerDp);
    }

    private void popupRow(ViewGroup parent, String label, boolean checked, Runnable onClick) {
        TextView row = new TextView(this);
        row.setText(label);
        row.setTextSize(16);
        row.setTextColor(getColor(R.color.mobile_color_on_surface));
        int h = CooperMusicAdapter.dp(this, 20);
        int v = CooperMusicAdapter.dp(this, 14);
        row.setPadding(h, v, h, v);
        android.util.TypedValue ripple = new android.util.TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true);
        row.setBackgroundResource(ripple.resourceId);
        if (checked) {
            android.graphics.drawable.Drawable tick = getDrawable(R.drawable.ic_mobile_check).mutate();
            tick.setTint(getColor(R.color.mobile_color_on_surface));
            row.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, tick, null);
        }
        row.setOnClickListener(x -> onClick.run());
        parent.addView(row, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private void message(String text, @Nullable String action, @Nullable Runnable onAction) {
        mProgress.setVisibility(View.GONE);
        mMessage.setVisibility(View.VISIBLE);
        mMessageText.setText(text);
        mMessageAction.setVisibility(action != null ? View.VISIBLE : View.GONE);
        mMessageAction.setText(action);
        mMessageAction.setOnClickListener(onAction != null ? v -> onAction.run() : null);
    }

    private void hideKeyboard() {
        InputMethodManager input = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (input != null) input.hideSoftInputFromWindow(mSearchField.getWindowToken(), 0);
    }

    // ----------------------------------------------------------------------------- account

    private void showAvatar() {
        banzema.productions.cooper.ui.signin.WebSignInSheet.loadAvatar(this, findViewById(R.id.cooper_music_account_avatar),
                CooperMusic.signedIn(this) ? banzema.productions.cooper.ui.signin.WebSignInState.accountPhoto(this) : null);
    }

    /**
     * The avatar's popup: Cooper's accounts, the same list as its Accounts sheet (a tap switches
     * Cooper and Cooper Music together, OneAccount), Add account (or Sign in), then Settings.
     */
    private void showAccountMenu() {
        android.widget.LinearLayout content = new android.widget.LinearLayout(this);
        android.widget.PopupWindow popup = glassPopup(content, 280);
        int pad = CooperMusicAdapter.dp(this, 6);
        // A tap on the ticked account takes the tick off: Cooper Music then runs without an account.
        int selected = CooperMusic.signedIn(this) ? banzema.productions.cooper.ui.signin.WebSignInState.selectedSlot(this) : -1;
        for (com.liskovsoft.mediaserviceinterfaces.oauth.Account account : banzema.productions.cooper.ui.signin.OneAccount.accounts()) {
            banzema.productions.cooper.ui.signin.WebSignInState.Account web =
                    banzema.productions.cooper.ui.signin.OneAccount.webFor(this, account);
            View row = getLayoutInflater().inflate(R.layout.item_mobile_account_row, content, false);
            ((TextView) row.findViewById(R.id.mobile_account_row_name)).setText(
                    account.getName() != null ? account.getName() : account.getEmail());
            TextView again = row.findViewById(R.id.mobile_account_row_email);
            again.setText(R.string.mobile_accounts_sign_in_again); // signed in before one sign-in
            again.setTextColor(com.google.android.material.color.MaterialColors.getColor(
                    again, androidx.appcompat.R.attr.colorPrimary));
            again.setVisibility(web == null ? View.VISIBLE : View.GONE);
            boolean ticked = account.isSelected() && web != null && web.slot == selected;
            row.findViewById(R.id.mobile_account_row_check).setVisibility(ticked ? View.VISIBLE : View.INVISIBLE);
            banzema.productions.cooper.ui.signin.WebSignInSheet.loadAvatar(this,
                    row.findViewById(R.id.mobile_account_row_avatar), account.getAvatarImageUrl());
            row.setOnClickListener(v -> {
                popup.dismiss();
                if (web == null) { // signed in before one sign-in: sign in first
                    banzema.productions.cooper.ui.signin.OneAccount.signInFirst(this, account);
                    return;
                }
                CooperMusic.setNoAccount(this, ticked);
                if (!ticked) {
                    banzema.productions.cooper.common.app.presenters.dialogs.AccountSelectionPresenter
                            .instance(this).selectAccount(account);
                    banzema.productions.cooper.ui.signin.OneAccount.follow(this, account);
                }
                showAvatar();
                for (Page page : mTabs) page.rows = null; // the music is the new account's
                show(current(), true);
            });
            content.addView(row);
        }
        boolean signedIn = banzema.productions.cooper.ui.signin.WebSignInState.isSignedIn(this);
        accountMenuRow(content, R.drawable.ic_mobile_add,
                getString(signedIn ? R.string.cooper_music_add_account : R.string.cooper_music_sign_in), () -> {
                    popup.dismiss();
                    CooperMusic.setNoAccount(this, false); // the account added speaks; onResume reloads
                    banzema.productions.cooper.common.app.presenters.YTSignInPresenter.instance(this).start();
                });
        View line = new View(this);
        line.setBackgroundColor(getColor(R.color.mobile_color_on_surface_secondary));
        line.setAlpha(0.2f);
        android.widget.LinearLayout.LayoutParams lineParams =
                new android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1);
        lineParams.setMargins(CooperMusicAdapter.dp(this, 20), pad, CooperMusicAdapter.dp(this, 20), pad);
        content.addView(line, lineParams);
        accountMenuRow(content, R.drawable.ic_mobile_settings, getString(R.string.cooper_music_settings), () -> {
            popup.dismiss();
            push(settingsPage(CooperMusicSettings.SETTINGS));
        });
        // Keyboard down first (Search): the menu took its focus and it slid away under the opening menu.
        hideKeyboard();
        CooperMusicSongMenu.place(this, popup, mSettings, false);
    }

    private void accountMenuRow(ViewGroup parent, int icon, String label, Runnable onClick) {
        View row = getLayoutInflater().inflate(R.layout.item_mobile_account_row, parent, false);
        ImageView glyph = row.findViewById(R.id.mobile_account_row_avatar);
        glyph.setImageResource(icon);
        glyph.setScaleType(ImageView.ScaleType.CENTER);
        glyph.setColorFilter(getColor(R.color.mobile_color_on_surface));
        ((TextView) row.findViewById(R.id.mobile_account_row_name)).setText(label);
        row.findViewById(R.id.mobile_account_row_email).setVisibility(View.GONE);
        row.setOnClickListener(v -> onClick.run());
        parent.addView(row);
    }

    private Page settingsPage(int which) {
        Page page = new Page(mTab);
        page.settings = which;
        page.title = CooperMusicSettings.title(this, which);
        return page;
    }

    private final CooperMusicSettings.Host mSettingsHost = which -> push(settingsPage(which));

    /** "Tap the icon to switch to Cooper" under Home's brand pill, until its X or the first switch back. */
    private void syncCooperHint(boolean home) {
        View hint = findViewById(R.id.cooper_music_cooper_hint);
        if (!home || !CooperMusic.cooperHint(this)) {
            hint.setVisibility(View.GONE);
            return;
        }
        CooperMusic.showSwitchHint(this, hint, findViewById(R.id.cooper_music_brand), findViewById(R.id.cooper_music_blur),
                R.id.cooper_music_cooper_hint_close, () -> CooperMusic.leave(this), () -> CooperMusic.closeCooperHint(this));
    }

    private boolean mOffline;
    private banzema.productions.cooper.ui.common.OfflineWatch mOfflineWatch;

    /** COOPER(issue #301): with no connection the brand pill grows a red Offline label, as Cooper's. */
    private void syncOffline() {
        boolean offline = banzema.productions.cooper.ui.common.OfflineWatch.offline(this);
        if (offline == mOffline) return;
        mOffline = offline;
        android.transition.TransitionManager.beginDelayedTransition((ViewGroup) findViewById(R.id.cooper_music_brand).getParent());
        showBrand();
        // Home switches between YouTube Music and the songs on this phone, and Library gains or loses the
        // account's playlists: now if shown, else on its next visit.
        for (Page tab : new Page[] {mTabs[HOME], mTabs[LIBRARY]}) {
            tab.rows = null;
            if (current() == tab) show(tab, true);
        }
    }

    /** Home's brand pill: the heart and "Cooper Music", or the heart alone on a round glass (Customization). */
    private void showBrand() {
        boolean name = CooperMusic.brandName(this);
        TextView label = findViewById(R.id.cooper_music_brand_name);
        banzema.productions.cooper.ui.common.BrandLabel.fit(label, CooperMusic.brandLabel(this), "orvitune");
        label.setVisibility(name ? View.VISIBLE : View.GONE);
        findViewById(R.id.cooper_music_offline_badge).setVisibility(mOffline ? View.VISIBLE : View.GONE);
        android.widget.LinearLayout row = (android.widget.LinearLayout) label.getParent();
        View heart = row.getChildAt(0);
        ViewGroup.MarginLayoutParams heartLp = (ViewGroup.MarginLayoutParams) heart.getLayoutParams();
        heartLp.setMarginEnd(name ? CooperMusicAdapter.dp(this, 8) : 0);
        heart.setLayoutParams(heartLp); // a start/end margin only re-resolves on setLayoutParams: the old 8dp stayed, heart off-centre
        // YouTube mode: no pill, the heart flush with the page's 16dp edge, as Cooper's logo.
        boolean pill = name || mYouTubeBar || mOffline; // offline, the heart alone grows into a pill
        row.setGravity(pill ? android.view.Gravity.CENTER_VERTICAL : android.view.Gravity.CENTER);
        row.setPaddingRelative(pill && !mYouTubeBar ? CooperMusicAdapter.dp(this, 14) : 0, 0,
                mOffline ? CooperMusicAdapter.dp(this, 10) : name ? CooperMusicAdapter.dp(this, 16) : 0, 0);
        row.getLayoutParams().width = pill ? ViewGroup.LayoutParams.WRAP_CONTENT : ViewGroup.LayoutParams.MATCH_PARENT;
        View brand = findViewById(R.id.cooper_music_brand);
        brand.getLayoutParams().width = pill ? ViewGroup.LayoutParams.WRAP_CONTENT : CooperMusicAdapter.dp(this, 44);
        brand.requestLayout();
    }

    /** The Phone music card tapped while the storage permission was asked. */
    @Nullable
    private MusicApi.Item mAskedLocal;

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == REQUEST_HUM) {
            if (results.length > 0 && results[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) humSearch();
            else android.widget.Toast.makeText(this, R.string.mobile_search_hum_mic, android.widget.Toast.LENGTH_LONG).show();
            return;
        }
        if (requestCode != CooperMusicLocal.REQUEST || mAskedLocal == null) return;
        MusicApi.Item card = mAskedLocal;
        open(card, java.util.Collections.emptyList());
        mAskedLocal = null;
    }

    // ----------------------------------------------------------------------------- CooperMusicAdapter.Host

    @Override
    public void open(MusicApi.Item item, List<MusicApi.Item> siblings) {
        banzema.productions.cooper.ui.common.ListSelection<String> pick = activeSelection();
        if (pick != null) { // selecting: a tap ticks a song instead of playing it
            if (item.kind == MusicApi.SONG && item.playable()) pick.toggle(item.videoId);
            return;
        }
        Haptics.click(mList);
        if (mSuggestions.getVisibility() == View.VISIBLE) closeSuggestions(); // a suggested song or artist picked
        if (item.playable()) {
            // The player grows its cover out of the tapped card's (startOpenMorph).
            View tapped = tappedAt(getWindow().getDecorView(), mTapX, mTapY);
            if (tapped != null) banzema.productions.cooper.ui.playback.PlayerTransitionBridge.prepare(tapped.findViewById(R.id.cooper_music_art));
            Page here = current();
            List<MusicApi.Item> then = new java.util.ArrayList<>();
            String id = here.browseId;
            if ((CooperMusicAddons.is(item.videoId) || id != null && (CooperMusic.CACHED.equals(id) || CooperMusic.DOWNLOADS.equals(id) || CooperMusicLocal.PAGE.equals(id)
                    || CooperMusicLibrary.isPlaylist(id) || id.startsWith("VL") || id.startsWith("MPRE"))) // albums, playlists (#394)
                    && siblings != null) { // the songs after it on the page play on, in the order shown
                // The tapped row's own list: a playlist's song rows carry no shelf, so scanning rows for
                // shelves found nothing on an untitled list and the player fell back to radio.
                boolean after = false;
                for (MusicApi.Item song : siblings) {
                    if (after && song.playable()) then.add(song);
                    if (song == item) after = true;
                }
            }
            // A downloaded song from anywhere else: the other downloads play on, and only they (#353).
            if (then.isEmpty() && !CooperMusic.DOWNLOADS.equals(id)) then = CooperMusic.downloadsAfter(this, item.videoId);
            CooperMusic.play(this, item, 0, then);
            return;
        }
        if (item.browseId == null) return;
        if (CooperMusicDiscover.PAGE.equals(item.browseId)) {
            CooperMusicDiscover.open(this);
            return;
        }
        if (CooperMusicLibrary.NEW.equals(item.browseId)) {
            CooperMusicLibrary.askName(this, null, name -> CooperMusicLibrary.create(this, name));
            return;
        }
        if (CooperMusicLocal.PAGE.equals(item.browseId) && !CooperMusicLocal.allowed(this) && mAskedLocal == null) {
            mAskedLocal = item; // the page opens once the answer is in (empty if refused)
            requestPermissions(new String[]{CooperMusicLocal.permission()}, CooperMusicLocal.REQUEST);
            return;
        }
        Page page = new Page(mTab);
        page.browseId = item.browseId;
        page.params = item.params;
        page.title = item.kind == MusicApi.MOOD || CooperMusic.DOWNLOADS.equals(item.browseId)
                || CooperMusic.CACHED.equals(item.browseId) || CooperMusicLocal.PAGE.equals(item.browseId)
                || CooperMusicLibrary.isPlaylist(item.browseId)
                || CooperMusic.HISTORY.equals(item.browseId) ? item.title : null;
        page.art = item.kind == MusicApi.MOOD ? null : item.art;
        push(page);
    }

    @Override
    public void playAll(List<MusicApi.Item> songs) {
        MusicApi.Item first = null;
        List<MusicApi.Item> then = new java.util.ArrayList<>();
        for (MusicApi.Item song : songs) {
            if (!song.playable()) continue;
            if (first == null) first = song; else then.add(song);
        }
        if (first == null) return;
        Haptics.click(mList);
        CooperMusic.play(this, first, 0, then); // the queue built before the open (see Cooper Music.play)
    }

    @Override
    public void addToPlaylist(MusicApi.Item item) {
        CooperMusicLibrary.addSheet(this, item);
    }

    @Override
    public void cardMenu(View anchor, MusicApi.Item card) {
        if (CooperMusicLocal.PAGE.equals(card.browseId)) { // issue #428: which folders Phone music reads
            CooperMusicLocal.pickFolders(this, null);
        } else if (CooperMusicLibrary.isPlaylist(card.browseId) || CooperMusicLibrary.isSaved(this, card.browseId)) {
            CooperMusicLibrary.cardMenu(this, anchor, card);
        } else if (current() == mTabs[LIBRARY]) {
            accountPlaylistMenu(anchor, card); // only in the Library: Home's playlists are not the account's
        }
    }

    /** A YouTube Music playlist in the Library: Rename (one the account made) and Delete. */
    private void accountPlaylistMenu(View anchor, MusicApi.Item card) {
        String playlistId = card.browseId.substring(2); // VLPL... -> PL...
        android.widget.LinearLayout content = new android.widget.LinearLayout(this);
        android.widget.PopupWindow popup = CooperMusicSongMenu.glassPopup(this, content, 250, 28);
        CooperMusicSongMenu.row(content, R.drawable.ic_menu_edit, getString(R.string.cooper_music_rename), null, () -> {
            popup.dismiss();
            CooperMusicLibrary.askName(this, card.title, name -> accountPlaylistAction(() -> {
                MusicApi.renamePlaylist(this, playlistId, name);
                return R.string.cooper_music_playlist_renamed;
            }));
        });
        CooperMusicSongMenu.row(content, R.drawable.ic_cooper_music_delete, getString(R.string.cooper_music_delete_playlist), null, () -> {
            popup.dismiss();
            CooperMusicSongMenu.glassConfirm(this, getString(R.string.cooper_music_delete_playlist),
                    getString(R.string.cooper_music_delete_playlist_ask, card.title), android.R.string.cancel,
                    R.string.cooper_music_delete, () -> accountPlaylistAction(() -> {
                        try {
                            MusicApi.deletePlaylist(this, playlistId);
                            return R.string.cooper_music_playlist_deleted;
                        } catch (Exception notOwn) { // someone else's: it can only leave the library
                            MusicApi.save(this, playlistId, false);
                            return R.string.cooper_music_playlist_removed;
                        }
                    }));
        });
        CooperMusicSongMenu.place(this, popup, anchor, false);
    }

    /** Runs a playlist change off the main thread (it returns its done text), says how it went, and loads the Library again. */
    private void accountPlaylistAction(CooperMusic.Task<Integer> task) {
        CooperMusic.run(this, task, (doneText, error) -> {
            if (error != null || doneText == null) {
                banzema.productions.cooper.ui.common.MobileSnackbar.show(this, R.string.cooper_music_playlist_refused);
                return;
            }
            banzema.productions.cooper.ui.common.MobileSnackbar.show(this, doneText);
            Page library = mTabs[LIBRARY];
            if (current() == library) load(library, true);
            else library.rows = null; // shown fresh next time
        });
    }

    @Override
    public void showAll(MusicApi.Shelf shelf) {
        Page page = new Page(mTab);
        page.browseId = shelf.moreBrowseId;
        page.params = shelf.moreParams;
        page.title = shelf.title;
        push(page);
    }

    @Override
    public void songMenu(View anchor, MusicApi.Item item) {
        Page page = current();
        if (page != null && CooperMusicLibrary.isPlaylist(page.browseId) && item.videoId != null) {
            String list = page.browseId;
            CooperMusicSongMenu.show(this, anchor, item, this::openBrowse, new CooperMusicSongMenu.Row(R.drawable.ic_cooper_music_delete,
                    R.string.cooper_music_remove_from_playlist, () -> CooperMusicLibrary.remove(this, list, item.videoId)));
        } else {
            CooperMusicSongMenu.show(this, anchor, item, this::openBrowse);
        }
    }

    /** Open album, Open artist: their page, pushed as a card's is. */
    private void openBrowse(String browseId) {
        MusicApi.Item page = new MusicApi.Item();
        page.browseId = browseId;
        page.kind = MusicApi.CARD;
        open(page, new ArrayList<>());
    }

    // ----------------------------------------------------------------------------- the bar

    private float mTapX, mTapY;

    /** The innermost clickable view under (x, y) that holds a cover: the song card or row just tapped. */
    @Nullable
    private static View tappedAt(View view, float x, float y) {
        if (!view.isShown()) return null;
        int[] at = new int[2];
        view.getLocationOnScreen(at);
        if (x < at[0] || x >= at[0] + view.getWidth() || y < at[1] || y >= at[1] + view.getHeight()) return null;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = group.getChildCount() - 1; i >= 0; i--) {
                View inner = tappedAt(group.getChildAt(i), x, y);
                if (inner != null) return inner;
            }
        }
        return view.hasOnClickListeners() && view.findViewById(R.id.cooper_music_art) != null ? view : null;
    }

    @Override
    public boolean dispatchTouchEvent(android.view.MotionEvent event) {
        if (event.getActionMasked() == android.view.MotionEvent.ACTION_UP) {
            mTapX = event.getRawX();
            mTapY = event.getRawY();
        }
        return (mNavBar != null && mNavBar.onTouch(event)) || super.dispatchTouchEvent(event);
    }

    /** COOPER_MUSIC(status bar): the page runs up under the status bar, frosted there as Cooper's Settings. */
    @Override
    protected androidx.core.graphics.Insets contentInsets(androidx.core.view.WindowInsetsCompat windowInsets) {
        androidx.core.graphics.Insets bars = super.contentInsets(windowInsets);
        return androidx.core.graphics.Insets.of(bars.left, 0, bars.right, bars.bottom);
    }

    /** The top row, its frost, the lists and the refresh spinner move down by the status bar themselves. */
    private void blendIntoStatusBar(View topFrost) {
        View row = findViewById(R.id.cooper_music_top);
        View suggestions = findViewById(R.id.cooper_music_suggestions);
        int listBase = mList.getPaddingTop();
        mListBase = listBase;
        int rowHeight = row.getLayoutParams().height;
        ViewCompat.setOnApplyWindowInsetsListener(row, (v, insets) -> {
            int top = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout()).top;
            mStatusTop = top;
            ((ViewGroup.MarginLayoutParams) row.getLayoutParams()).topMargin = top;
            row.requestLayout();
            ((ViewGroup.MarginLayoutParams) mTopChips.getLayoutParams()).topMargin = top + rowHeight;
            mTopChips.requestLayout();
            mList.setPadding(mList.getPaddingLeft(), listBase + top, mList.getPaddingRight(), mList.getPaddingBottom());
            suggestions.setPadding(suggestions.getPaddingLeft(), listBase + top, suggestions.getPaddingRight(),
                    suggestions.getPaddingBottom());
            syncTopChips();
            return insets;
        });
        ViewCompat.requestApplyInsets(row);
    }

    private banzema.productions.cooper.ui.common.GlassView mTopFrost;
    private android.widget.FrameLayout mTopChips;
    private banzema.productions.cooper.ui.browse.ChipBar mChipBar;
    /** The frost runs 40dp past the row (or the chips) so its fade ends below them. */
    private static final int FADE_DP = 40;
    private static final int SETTINGS_FADE_DP = 20;
    /** COOPER(youtube mode): Cooper Home's top bar, one flat frost with the brand and avatar on it. */
    private boolean mYouTubeBar;
    private int mStatusTop;
    private int mListBase;

    /** Home's chips pinned under the top row while Home has them; the frost and the spinner go below them. */
    private void syncTopChips() {
        boolean chips = mStack.isEmpty() && mTab == HOME && !CooperMusic.sHomeChips.isEmpty() && mHomeChipRow != null;
        mChipBar.setActive(chips);
        int chipsHeight = chips ? CooperMusicAdapter.dp(this, CHIPS_DP) : 0;
        // A settings page wears Cooper Settings' bar: the light frost, solid, fading over its last 20dp.
        boolean settings = !mYouTubeBar && current().settings != 0;
        int frost = mStatusTop + CooperMusicAdapter.dp(this, 64) + chipsHeight
                + (mYouTubeBar ? 0 : CooperMusicAdapter.dp(this, settings ? SETTINGS_FADE_DP : FADE_DP));
        if (settings) {
            mTopFrost.setBlur(8f);
            mTopFrost.setTint(androidx.core.content.ContextCompat.getColor(this, R.color.cooper_glass_tint));
            mTopFrost.setFadeBottom(CooperMusicAdapter.dp(this, SETTINGS_FADE_DP));
        } else if (!mYouTubeBar) {
            mTopFrost.setBlur(24f);
            mTopFrost.setTint(Glass.barTint(this));
            // Progressive: full under the status bar, then thinning out over the row (and chips) to nothing.
            mTopFrost.setFadeBottom(frost - mStatusTop);
        }
        if (mTopFrost.getLayoutParams().height != frost) {
            mTopFrost.getLayoutParams().height = frost;
            mTopFrost.requestLayout();
        }
        int base = mListBase + mStatusTop + chipsHeight;
        int spinner = CooperMusicAdapter.dp(this, 40);
        mSwipe.setProgressViewOffset(false, base - spinner, base + spinner / 2);
        syncTopFrost();
    }

    /**
     * The top bar frosts in over the first 48dp of scroll; at the top of a page it's clear. In YouTube
     * mode a tab's bar is always frosted, as Cooper Home's; a pushed page keeps its cover clear.
     */
    private void syncTopFrost() {
        float alpha = mYouTubeBar && mStack.isEmpty() || !mYouTubeBar && current().settings != 0 ? 1f
                : Math.min(1f, mList.computeVerticalScrollOffset() / (float) CooperMusicAdapter.dp(this, 48));
        if (mTopFrost.getAlpha() != alpha) mTopFrost.setAlpha(alpha);
    }

    /** COOPER(youtube mode): as Cooper's setUpYouTubeTopBar, the brand and avatar lose their pills. */
    private void setUpYouTubeTopBar() {
        mTopFrost.setFadeBottom(0);
        TypedValue tint = new TypedValue();
        getTheme().resolveAttribute(R.attr.cooperNavTint, tint, true);
        mTopFrost.setTint(tint.data);
        ((banzema.productions.cooper.ui.common.GlassView) findViewById(R.id.cooper_music_brand)).setPlain();
        ((banzema.productions.cooper.ui.common.GlassView) findViewById(R.id.cooper_music_settings)).setPlain();
        TextView name = findViewById(R.id.cooper_music_brand_name);
        View heart = ((ViewGroup) name.getParent()).getChildAt(0);
        heart.getLayoutParams().width = heart.getLayoutParams().height = CooperMusicAdapter.dp(this, 28);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21);
        name.setTypeface(banzema.productions.cooper.ui.common.AppFont.system("sans-serif-condensed", android.graphics.Typeface.BOLD));
        name.setLetterSpacing(-0.02f);
    }

    @Override
    protected boolean shouldInsetContentForNavigationBar() {
        return false; // OG Mode: the bar docks to the edge; the floating pill rides above the gesture area
    }

    /** COOPER(gesture bar): the pill (the mini pill and its circles follow it) and the lists' ends. */
    @Override
    protected void onDrawUnderNavigationBar(int px) {
        if (mYouTubeBar) {
            return;
        }
        liftBottom(findViewById(R.id.cooper_music_nav_glass), px, true);
        liftBottom(mList, px, false);
        liftBottom(findViewById(R.id.cooper_music_suggestions), px, false);
    }

    // ----------------------------------------------------------------------------- mini card

    @Override
    protected void onResume() {
        super.onResume();
        MiniPlayerBridge.registerMiniHost(this);
        if (mOfflineWatch == null) mOfflineWatch = new banzema.productions.cooper.ui.common.OfflineWatch(this, this::syncOffline);
        mOfflineWatch.start();
        mSwipe.postDelayed(mSyncPull, 1000); // off since onPause
        placeMiniCard();
        syncMini();
        mNavBar.syncLabels(); // Cooper's Settings > Tabs may have changed while away
        syncHomeEffect(mStack.isEmpty(), mStack.isEmpty() && mTab == HOME); // a new pick in Settings lands here
        ((banzema.productions.cooper.ui.common.HomeEffect) findViewById(R.id.cooper_music_home_effect)).setPaused(false);
        // COOPER(nav style): the mini player and the circles the bar folds into wear the bar's style.
        for (int id : new int[] {R.id.cooper_music_mini, R.id.cooper_music_mini_tab, R.id.cooper_music_mini_search}) {
            banzema.productions.cooper.ui.common.NavStyle.applyGlass(findViewById(id));
        }
        showAvatar(); // signed in or switched on Cooper's You page meanwhile
        String account = accountKey();
        if (!account.equals(mAccount)) { // switched in Cooper Music's settings (or Cooper's) meanwhile
            boolean first = mAccount == null;
            mAccount = account;
            if (!first) {
                for (Page page : mTabs) page.rows = null; // the music is the new account's
                mStack.clear();
                show(current(), true);
            }
        }
        String browse = CooperMusic.takeOpenOnReturn(); // the music player's Open album or Open artist
        if (CooperMusic.EQUALIZER.equals(browse)) push(settingsPage(CooperMusicSettings.EQUALIZER)); // its Equalizer
        else if (browse != null) openBrowse(browse);
    }

    @Nullable
    private String mAccount;

    private String accountKey() {
        return CooperMusic.account(this);
    }

    @Override
    protected void onPause() {
        if (mMiniPlayer != null) mMiniPlayer.onHostPause();
        if (mOfflineWatch != null) mOfflineWatch.stop();
        // A second swipe down right after the one that closed the player landed here and reloaded Home.
        mSwipe.removeCallbacks(mSyncPull);
        if (!mSwipe.isRefreshing()) mSwipe.setEnabled(false);
        ((banzema.productions.cooper.ui.common.HomeEffect) findViewById(R.id.cooper_music_home_effect)).setPaused(true); // still under the music player
        super.onPause();
    }

    @Override
    protected void onStart() {
        super.onStart();
        banzema.productions.cooper.downloads.DownloadRegistry.instance(this).addListener(mDownloadProgress);
    }

    @Override
    protected void onStop() {
        banzema.productions.cooper.downloads.DownloadRegistry.instance(this).removeListener(mDownloadProgress);
        super.onStop();
        if (mMiniPlayer != null) mMiniPlayer.onHostStop();
    }

    @Override
    protected void onDestroy() {
        MiniPlayerBridge.unregisterMiniHost(this);
        if (CooperMusic.sHistoryChanged == mHistoryChanged) CooperMusic.sHistoryChanged = null;
        if (CooperMusic.sHomeMore == mHomeMore) CooperMusic.sHomeMore = null;
        if (CooperMusicLibrary.sChanged == mLibraryChanged) CooperMusicLibrary.sChanged = null;
        mPill.release();
        super.onDestroy();
    }

    @Override
    public boolean prepareMiniPlayerForHandoff(Runnable onDrawn) {
        mMiniPlayer.hide(); // Cooper's video card never shows here
        if (!mPill.sync()) return false;
        mPill.whenDrawn(onDrawn);
        return true;
    }

    /**
     * Cooper Music's own song docks as the pill. A Cooper video is Cooper's: it pauses and the song it
     * replaced comes back paused (MiniPlayerBridge.claim); the video waits for Cooper the same way.
     */
    private void syncMini() {
        mPill.land(); // Cooper Music is on top again: a song that just landed shows its own cover
        MiniPlayerBridge.claim(true);
        mPill.sync();
        mMiniPlayer.hide();
    }

    @Override
    public Class<?> getMiniHostViewClass() {
        return CooperMusicActivity.class;
    }

    @Override
    public int getMiniCardBottomOffsetPx() {
        View nav = findViewById(R.id.cooper_music_nav_glass);
        int navSpace = nav != null && nav.getHeight() > 0 ? nav.getHeight() : CooperMusicAdapter.dp(this, 70);
        return navSpace + CooperMusicAdapter.dp(this, 20);
    }
}
