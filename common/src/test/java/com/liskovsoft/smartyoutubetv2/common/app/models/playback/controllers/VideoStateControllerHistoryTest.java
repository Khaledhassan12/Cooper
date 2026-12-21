package com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import android.app.Application;
import android.content.Context;

import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService.State;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;

import java.lang.reflect.Proxy;
import java.util.function.Predicate;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE, application = Application.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class VideoStateControllerHistoryTest {
    private Video video;
    private VideoStateService states;
    private VideoStateController controller;
    private Predicate<Video> previousOwnHistory;
    private long positionMs;
    private long durationMs = 600_000;
    private boolean containsMedia = true;
    private boolean playing = true;

    @Before
    public void setUp() {
        Context context = RuntimeEnvironment.getApplication();
        GeneralData.instance(context).setHistoryState(GeneralData.HISTORY_ENABLED);
        previousOwnHistory = VideoStateController.sOwnHistory;
        // Skip remote YouTube service calls in Robolectric while exercising local save/persist logic.
        VideoStateController.sOwnHistory = v -> true;
        states = VideoStateService.instance(context);
        states.getStates().clear();
        video = new Video();
        video.videoId = "history-video";
        positionMs = 0;

        PlaybackView player = (PlaybackView) Proxy.newProxyInstance(
                PlaybackView.class.getClassLoader(), new Class<?>[] {PlaybackView.class},
                (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "getVideo": return video;
                        case "getDurationMs": return durationMs;
                        case "getPositionMs":
                        case "getHistoryPositionMs": return positionMs;
                        case "containsMedia": return containsMedia;
                        case "isEngineInitialized": return true;
                        case "isPlaying": return playing;
                        case "getSpeed": return 1.0f;
                        case "getVolume": return 1.0f;
                        default:
                            Class<?> type = method.getReturnType();
                            if (type == boolean.class) return false;
                            if (type == int.class) return 0;
                            if (type == long.class) return 0L;
                            if (type == float.class) return 0f;
                            if (type == double.class) return 0d;
                            return null;
                    }
                });
        controller = new VideoStateController() {
            @Override public PlaybackView getPlayer() { return player; }
            @Override public Video getVideo() { return video; }
            @Override public Context getContext() { return context; }
        };
    }

    @After
    public void tearDown() {
        VideoStateController.sOwnHistory = previousOwnHistory;
    }

    @Test
    public void tickleSavesOnFirstMinuteWhilePlaying() {
        positionMs = 75_000;
        controller.onTickle();
        State saved = states.getByVideoId(video.videoId);
        assertEquals(75_000, saved.positionMs);
    }

    @Test
    public void pauseSavesLocalPositionImmediately() {
        positionMs = 142_000;
        controller.onPause();
        State saved = states.getByVideoId(video.videoId);
        assertEquals(142_000, saved.positionMs);
    }

    @Test
    public void viewPausedFlushesCurrentPosition() {
        positionMs = 230_000;
        controller.onViewPaused();
        State saved = states.getByVideoId(video.videoId);
        assertEquals(230_000, saved.positionMs);
    }

    @Test
    public void metadataAtZeroDoesNotOverwriteSavedMidVideoPosition() {
        states.save(new State(video, 240_000, durationMs, 1.0f));
        positionMs = 0;
        controller.onMetadata(null);
        State saved = states.getByVideoId(video.videoId);
        assertEquals(240_000, saved.positionMs);
    }

    @Test
    public void unknownDurationDoesNotSaveBogusCompletedState() {
        durationMs = -1;
        positionMs = 0;
        controller.onViewPaused();
        assertNull(states.getByVideoId(video.videoId));
    }
}
