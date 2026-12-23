package banzema.productions.cooper.ui.cooper_music;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import khaled.banzema.productions.cooper.R;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * COOPER(android auto, issue #253): a YouTube Music page as rows for the car's lists. A song is a
 * row to play; an album, playlist, artist or mood is a row that opens its own page. Read only:
 * Cooper Music's screens never call it.
 */
public final class CarMusic {
    public static final String HOME = "FEmusic_home";
    public static final String LIKED = "VLLM";
    public static final String HISTORY = "FEmusic_history";
    public static final String LIBRARY = "FEmusic_library_landing";
    /** YouTube Music's own mixes for the account (empty when signed out). */
    public static final String MIXED_FOR_YOU = "FEmusic_mixed_for_you";
    /** The songs whole in the player's cache: they play with no network. */
    public static final String CACHED = CooperMusic.CACHED;
    /** The music files already on the phone (Cooper Music's Phone music, issue #383). */
    public static final String LOCAL = CooperMusicLocal.PAGE;

    public static final class Row {
        @NonNull public final String title;
        @Nullable public final String subtitle;
        @Nullable public final String art;
        /** Set for a song. */
        @Nullable public final String videoId;
        /** Set for a page (with {@link #params}) when {@link #videoId} is null. */
        @Nullable public final String browseId;
        @Nullable public final String params;
        /** The shelf it sits on ("Quick picks", "Listen again"): the car's section heading. */
        @Nullable public final String group;

        /** A song the car already has (its art a web link). */
        public Row(@NonNull String videoId, @NonNull String title, @Nullable String subtitle, @Nullable String art) {
            this.videoId = videoId;
            this.title = title;
            this.subtitle = subtitle;
            this.art = art;
            browseId = null;
            params = null;
            group = null;
        }

        Row(MusicApi.Item item, @Nullable String group) {
            this.group = group;
            title = item.title;
            subtitle = item.artist != null ? item.artist : item.subtitle;
            art = item.art != null ? MusicApi.sized(item.art, 544) : null;
            videoId = item.videoId;
            browseId = item.videoId == null ? item.browseId : null;
            params = item.videoId == null ? item.params : null;
        }
    }

    private CarMusic() {
    }

    /** The page's songs and links, top to bottom, each once. Blocking; throws on a network failure. */
    @NonNull
    public static List<Row> page(@NonNull Context context, @NonNull String browseId, @Nullable String params)
            throws Exception {
        if (CooperMusicLibrary.isPlaylist(browseId)) {
            return rows(CooperMusicLibrary.songs(context, browseId)); // a playlist made on the phone
        }
        if (CACHED.equals(browseId)) {
            return rows(CooperMusicSongCache.songs(context));
        }
        if (LOCAL.equals(browseId)) {
            return rows(CooperMusicLocal.songs(context));
        }
        return rows(MusicApi.browse(context, browseId, params));
    }

    /** Cooper Music's library on this phone, no account needed: its playlists, and albums and playlists saved. */
    @NonNull
    public static List<Row> phoneLibrary(@NonNull Context context) {
        MusicApi.Shelf shelf = CooperMusicLibrary.shelf(context);
        shelf.items.removeIf(item -> CooperMusicLibrary.NEW.equals(item.browseId));
        List<MusicApi.Shelf> shelves = new ArrayList<>();
        shelves.add(shelf);
        return rows(shelves);
    }

    /** Where a song whole in the player's cache plays from with no network, or null. */
    @Nullable
    public static String cachedUri(@NonNull Context context, @NonNull String videoId) {
        if (CooperMusicLocal.is(videoId)) return CooperMusicLocal.uri(videoId); // a song on the phone
        return CooperMusicSongCache.cachedUri(context, videoId);
    }

    /** YouTube Music's songs for a spoken or typed query, best match first. Blocking. */
    @NonNull
    public static List<Row> searchSongs(@NonNull Context context, @NonNull String query) throws Exception {
        return rows(MusicApi.search(context, query, MusicApi.FILTERS[1]));
    }

    /** YouTube Music's radio after a song, the song itself left out. Blocking. */
    @NonNull
    public static List<Row> radio(@NonNull Context context, @NonNull String videoId) throws Exception {
        List<Row> rows = new ArrayList<>();
        if (CooperMusicLocal.is(videoId)) return rows; // a song on the phone has no YouTube Music radio
        for (MusicApi.Item item : MusicApi.radio(context, videoId, "RDAMVM" + videoId)) {
            if (!videoId.equals(item.videoId)) {
                rows.add(new Row(item, null));
            }
        }
        return rows;
    }

    /** Whether the phone's music can be read (the permission is asked on the phone, in Cooper Music). */
    public static boolean phoneMusicAllowed(@NonNull Context context) {
        return CooperMusicLocal.allowed(context);
    }

    public static boolean signedIn(@NonNull Context context) {
        return MusicApi.signedIn(context);
    }

    /** Blocking. Signed out, whether the song is in the phone's Liked music playlist. */
    public static boolean liked(@NonNull Context context, @NonNull String videoId) throws Exception {
        if (signedIn(context)) {
            return MusicApi.liked(context, videoId);
        }
        String playlist = phoneLiked(context, false);
        if (playlist != null) {
            for (MusicApi.Shelf shelf : CooperMusicLibrary.songs(context, playlist)) {
                for (MusicApi.Item item : shelf.items) {
                    if (videoId.equals(item.videoId)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /**
     * Blocking: likes the song, or takes the like back. Signed in on YouTube Music; signed out (as
     * with no account) in a phone playlist, Liked music, made at the first like.
     */
    public static void like(@NonNull Context context, @NonNull String videoId, @Nullable String title,
                            @Nullable String artist, @Nullable String art, boolean like) throws Exception {
        if (signedIn(context)) {
            MusicApi.rate(context, videoId, like ? "like" : "removelike");
            return;
        }
        String playlist = phoneLiked(context, like);
        if (playlist == null) {
            return;
        }
        if (like) {
            MusicApi.Item song = new MusicApi.Item();
            song.kind = MusicApi.SONG;
            song.videoId = videoId;
            song.title = title;
            song.artist = artist;
            song.art = art;
            List<MusicApi.Item> one = new ArrayList<>();
            one.add(song);
            CooperMusicLibrary.add(context, playlist, one);
        } else {
            CooperMusicLibrary.remove(context, playlist, videoId);
        }
    }

    /** The page Liked music opens: YouTube Music's, or signed out the phone's (null before a first like). */
    @Nullable
    public static String likedPage(@NonNull Context context) {
        return signedIn(context) ? LIKED : phoneLiked(context, false);
    }

    /** The phone playlist the car's likes go in, made if {@code make} (again, if it was deleted). */
    @Nullable
    static synchronized String phoneLiked(Context context, boolean make) {
        String id = CooperMusic.prefs(context).getString("car_liked", null);
        if (id != null && CooperMusicLibrary.exists(context, id)) {
            return id;
        }
        if (!make) {
            return null;
        }
        id = CooperMusicLibrary.create(context, context.getString(R.string.cooper_music_liked));
        CooperMusic.prefs(context).edit().putString("car_liked", id).apply();
        return id;
    }

    /** What Cooper Music was playing on the phone when it was sent to the car. */
    public static final class Phone {
        /** The song, then its Up next (queued songs first, then the radio's). */
        public final List<Row> songs = new ArrayList<>();
        /** Per song: the downloaded file it plays from, or null. */
        public final List<String> files = new ArrayList<>();
        public long position;
    }

    /**
     * Main thread. The car carries on with Cooper Music's song from the phone: the song, where it is, and
     * its Up next; the phone's player pauses. Null (the phone left alone) when it has no song.
     */
    @Nullable
    public static Phone takeFromPhone(@Nullable banzema.productions.cooper.common.app.models.data.Video playing,
                                      @Nullable androidx.media3.exoplayer.ExoPlayer player) {
        if (playing == null || player == null || !CooperMusic.isMusic(playing)) {
            return null;
        }
        List<banzema.productions.cooper.common.app.models.data.Video> order = new ArrayList<>();
        order.add(playing);
        List<banzema.productions.cooper.common.app.models.data.Video> queued =
                banzema.productions.cooper.common.app.models.data.Playlist.instance().getAllAfterCurrent();
        if (queued != null) { // null with nothing queued
            order.addAll(queued);
        }
        List<banzema.productions.cooper.common.app.models.data.Video> upNext = CooperMusic.upNext(playing);
        if (upNext != null) {
            order.addAll(upNext);
        }
        Phone phone = new Phone();
        Set<String> seen = new LinkedHashSet<>();
        for (banzema.productions.cooper.common.app.models.data.Video video : order) {
            if (video == null || video.videoId == null || !CooperMusic.isMusic(video) || !seen.add(video.videoId)) {
                continue; // a Cooper video queued after the song stays on the phone
            }
            MusicApi.Item item = CooperMusic.item(video);
            String art = item.art != null ? item.art : CooperMusic.art(video);
            phone.songs.add(new Row(video.videoId, item.title != null ? item.title : "",
                    item.artist != null ? item.artist : CooperMusic.artist(item.subtitle), MusicApi.sized(art, 544)));
            phone.files.add(video.localUri);
        }
        phone.position = player.getCurrentPosition();
        player.pause();
        return phone;
    }

    /** The songs played in Cooper Music on this phone, newest first: Cooper Music's History. */
    @NonNull
    public static List<Row> recents(@NonNull Context context) {
        return rows(CooperMusic.history(context));
    }

    /** A song the car played goes into Cooper Music's History too. Main thread. */
    public static void remember(@NonNull Context context, @NonNull String videoId, @Nullable String title,
                                @Nullable String artist, @Nullable String art) {
        CooperMusic.remember(context, videoId, title, artist, art);
    }

    /** Car settings (Cooper Music's settings page has them): similar songs after the queue's end. */
    public static boolean autoplay(@NonNull Context context) {
        return CooperMusic.prefs(context).getBoolean("car_autoplay", true);
    }

    static void setAutoplay(@NonNull Context context, boolean on) {
        CooperMusic.prefs(context).edit().putBoolean("car_autoplay", on).apply();
    }

    /** The line being sung in the title's place on the car's screen. */
    public static boolean lyrics(@NonNull Context context) {
        return CooperMusic.prefs(context).getBoolean("car_lyrics", false);
    }

    public static void setLyrics(@NonNull Context context, boolean on) {
        CooperMusic.prefs(context).edit().putBoolean("car_lyrics", on).apply();
    }

    /** The sound the car fetches at most: Cooper Music's Streaming quality for the network it is on. */
    public static int maxAudioBitrate(@NonNull Context context) {
        return CooperMusic.maxAudioBitrate(context);
    }

    private static List<Row> rows(List<MusicApi.Shelf> shelves) {
        List<Row> rows = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (MusicApi.Shelf shelf : shelves) {
            if (shelf.header) {
                continue; // the album or artist itself, already the page the car is on
            }
            for (MusicApi.Item item : shelf.items) {
                String key = item.videoId != null ? "v" + item.videoId : "b" + item.browseId + "|" + item.params;
                if (item.title != null && (item.videoId != null || item.browseId != null) && seen.add(key)) {
                    rows.add(new Row(item, shelf.title));
                }
            }
        }
        return rows;
    }
}
