/*
 * COOPER(voice): what each spoken command reaches, and what a command that cannot be done does.
 * Modified 2026-12-27 for Cooper.
 */
package banzema.productions.cooper.ui.voice;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The dispatch half, against a stand-in for the app: which entry every command reaches, in what
 * order, and that a command the app cannot honour changes nothing and says so.
 *
 * <p>The stand-in records calls, so a command that reached the wrong entry - or reached one at
 * all when it should have said "cannot" - is a failure here rather than a surprise on the phone.
 * The phone's own entries are checked by {@link CooperVoiceActionsTest}.</p>
 */
public class VoiceDispatchTest {

    private Fake mApp;
    private VoiceDispatch mDispatch;
    private int mLetGo;

    @Before
    public void setUp() {
        mApp = new Fake();
        mDispatch = new VoiceDispatch(mApp);
        mLetGo = 0;
    }

    /** The sheet's own "the video may go on now". */
    private Runnable letGo() {
        return () -> {
            mLetGo++;
            mApp.calls.add("resume");
        };
    }

    private VoiceDispatch.Answer say(String sentence) {
        return mDispatch.answer(sentence, "en-US", letGo());
    }

    // ---------------------------------------------------------------------------------------
    // The video's own words
    // ---------------------------------------------------------------------------------------

    @Test
    public void pauseLeavesTheHeldVideoHeld() {
        VoiceDispatch.Answer answer = say("Pause.");

        assertTrue(answer.isActed());
        assertEquals(Arrays.asList("pause"), mApp.calls);
        assertEquals("the sheet's hold must stay held for a pause", 0, mLetGo);
    }

    @Test
    public void resumeIsTheLettingGo() {
        mApp.playing = false;

        VoiceDispatch.Answer answer = say("resume");

        assertTrue(answer.isActed());
        assertEquals(Arrays.asList("resume-action"), mApp.calls);
        assertEquals("the sheet does not let go for a resume: the resume is it", 0, mLetGo);
    }

    @Test
    public void everyOtherCommandLetsTheVideoGoOnceItHasWorked() {
        say("next video");

        assertEquals(Arrays.asList("next", "resume"), mApp.calls);
    }

    @Test
    public void nextAndPreviousAreThePlayersOwnButtons() {
        assertTrue(say("next").isActed());
        assertTrue(say("previous video").isActed());

        assertEquals(Arrays.asList("next", "resume", "previous", "resume"), mApp.calls);
    }

    @Test
    public void stopClosesTheVideo() {
        assertTrue(say("stop the video").isActed());

        assertTrue(mApp.calls.contains("stop"));
    }

    @Test
    public void skipCarriesTheSecondsBothWays() {
        assertTrue(say("skip forward 30 seconds").isActed());
        assertEquals(30, mApp.skipped);

        assertTrue(say("go back 15 seconds").isActed());
        assertEquals(-15, mApp.skipped);
    }

    @Test
    public void downloadAsksTheDownloader() {
        assertTrue(say("download the video").isActed());

        assertEquals(1, mApp.downloads);
    }

    @Test
    public void theStateCommandsReachTheirOwnButtons() {
        assertTrue(say("subscribe").isActed());
        assertTrue(say("like this video").isActed());
        assertTrue(say("repeat").isActed());
        assertTrue(say("shuffle the queue").isActed());
        assertTrue(say("show the player").isActed());

        assertEquals(Arrays.asList("subscribe", "resume", "like", "resume", "repeat", "resume",
                "shuffle", "resume", "showPlayer", "resume"), mApp.calls);
    }

    @Test
    public void aCommandTheAppCannotDoChangesNothingAndSaysSo() {
        mApp.canDo = false;

        VoiceDispatch.Answer answer = say("download the video");

        assertTrue(answer.isCannot());
        assertFalse(answer.isActed());
        assertEquals("nothing is touched when the command cannot be done",
                Arrays.asList("download"), mApp.calls);
        assertEquals("a refused command must not let the held video go", 0, mLetGo);
    }

    @Test
    public void everyRefusedCommandSaysSo() {
        mApp.canDo = false;

        String[] sentences = {"pause", "resume", "next", "previous video", "stop", "skip forward 30 seconds",
                "download", "subscribe", "like", "repeat", "shuffle", "show the player"};

        for (String sentence : sentences) {
            assertTrue(sentence, say(sentence).isCannot());
        }
    }

    // ---------------------------------------------------------------------------------------
    // Words and pages
    // ---------------------------------------------------------------------------------------

    @Test
    public void searchingShowsTheResultsAndPlayingStartsTheFirstOne() {
        assertTrue(say("search for lo-fi beats").isActed());
        assertEquals("lo-fi beats", mApp.searched);
        assertEquals(Arrays.asList("search", "resume"), mApp.calls);

        mApp.calls.clear();
        assertTrue(say("play bohemian rhapsody").isActed());
        assertEquals("bohemian rhapsody", mApp.played);
        assertEquals(Arrays.asList("play", "resume"), mApp.calls);
    }

    @Test
    public void thePagesThisBuildHasOpen() {
        assertTrue(say("open downloads").isActed());
        assertEquals(Arrays.asList(VoiceAsk.Page.DOWNLOADS), mApp.pages);

        assertTrue(say("open settings").isActed());
        assertTrue(say("open watch history").isActed());
        assertTrue(say("open shorts").isActed());
        assertTrue(say("open library").isActed());

        assertEquals(Arrays.asList(VoiceAsk.Page.DOWNLOADS, VoiceAsk.Page.SETTINGS,
                VoiceAsk.Page.HISTORY, VoiceAsk.Page.SHORTS, VoiceAsk.Page.LIBRARY), mApp.pages);
    }

    @Test
    public void aPageTheAppCannotOpenSaysCannot() {
        mApp.canOpenPage = false;

        VoiceDispatch.Answer answer = say("open home");

        assertTrue(answer.isCannot());
        assertEquals(0, mLetGo);
    }

    // ---------------------------------------------------------------------------------------
    // Nothing understood
    // ---------------------------------------------------------------------------------------

    // ---------------------------------------------------------------------------------------
    // The button decision, which every state command goes through
    // ---------------------------------------------------------------------------------------

    @Test
    public void aButtonThatAlreadyReadsOnIsNeverClicked() {
        assertFalse("clicking an on button is how subscribe becomes unsubscribe",
                VoiceDispatch.Button.shouldClick(VoiceDispatch.Button.ON));
        assertTrue(VoiceDispatch.Button.shouldClick(VoiceDispatch.Button.OFF));
        assertTrue(VoiceDispatch.Button.shouldClick(VoiceDispatch.Button.DISABLED));
    }

    @Test
    public void theClickIsHandedTheStateItIsIn() {
        assertEquals("a disabled button counts as its not-yet state, because the click toggles",
                VoiceDispatch.Button.OFF, VoiceDispatch.Button.clickState(VoiceDispatch.Button.DISABLED));
        assertEquals(VoiceDispatch.Button.OFF, VoiceDispatch.Button.clickState(VoiceDispatch.Button.OFF));
        assertEquals("an on button is handed on, never off", VoiceDispatch.Button.ON,
                VoiceDispatch.Button.clickState(VoiceDispatch.Button.ON));
    }

    @Test
    public void theAnswerIsOneOfThreeValuesTheSheetCanSwitchOn() {
        // The wiring switches on these, so they are the interface - not a number behind a method.
        assertEquals(VoiceDispatch.Answer.ACTED,
                mDispatch.answer(VoiceAsk.of(VoiceCommand.PAUSE), letGo()));

        mApp.canDo = false;
        assertEquals(VoiceDispatch.Answer.CANNOT,
                mDispatch.answer(VoiceAsk.of(VoiceCommand.NEXT), letGo()));

        assertEquals(VoiceDispatch.Answer.UNMATCHED, mDispatch.answer((VoiceAsk) null, letGo()));

        assertTrue(VoiceDispatch.Answer.ACTED.isActed());
        assertTrue(VoiceDispatch.Answer.CANNOT.isCannot());
        assertTrue(VoiceDispatch.Answer.UNMATCHED.isUnmatched());
    }

    @Test
    public void aReadingTheSheetAlreadyMadeIsActedOnAsItIs() {
        // What the sheet does once it parses with the user's own command words: it hands the
        // reading over, so a rewritten trigger word still lands on its command.
        assertTrue(mDispatch.answer(VoiceAsk.of(VoiceCommand.PAUSE), letGo()).isActed());
        assertEquals(Arrays.asList("pause"), mApp.calls);

        mApp.calls.clear();
        assertTrue(mDispatch.answer(VoiceAsk.skip(30), letGo()).isActed());
        assertEquals(30, mApp.skipped);

        assertTrue(mDispatch.answer((VoiceAsk) null, letGo()).isUnmatched());
    }

    @Test
    public void aSentenceWithNothingInItIsUnmatched() {
        assertTrue(say("").isUnmatched());
        assertTrue(mDispatch.answer(null, "en-US", letGo()).isUnmatched());
        assertEquals("an unmatched sentence touches nothing", new ArrayList<String>(), mApp.calls);
    }

    @Test
    public void playingWithNoWordsAfterItSaysCannot() {
        // The empty-words guard in find(): "play" with nothing behind it has nothing to look for.
        VoiceAsk empty = VoiceAsk.play("");

        assertTrue(mDispatch.answer(empty, letGo()).isCannot());
        assertEquals("nothing is searched and nothing is let go", new ArrayList<String>(), mApp.calls);
        assertEquals(0, mLetGo);
    }

    @Test
    public void withNoVideoOpenThePlayersWordsAreASearch() {
        // 1-play's rule, kept by the signed parser: "pause" over a silent screen is a search.
        mApp.open = false;

        assertTrue(say("pause").isActed());
        assertEquals("pause", mApp.searched);
    }

    /** The app, standing in: records what each entry was asked to do. */
    private static final class Fake implements VoiceDispatch.Actions {
        boolean open = true;
        boolean playing = true;
        boolean canDo = true;
        boolean canOpenPage = true;
        final List<String> calls = new ArrayList<>();
        final List<VoiceAsk.Page> pages = new ArrayList<>();
        int skipped;
        int downloads;
        String searched;
        String played;

        @Override
        public boolean videoOpen() {
            return open;
        }

        @Override
        public boolean playing() {
            return playing;
        }

        @Override
        public boolean pause() {
            calls.add("pause");
            return canDo;
        }

        @Override
        public boolean resume() {
            calls.add("resume-action");
            return canDo;
        }

        @Override
        public boolean next() {
            calls.add("next");
            return canDo;
        }

        @Override
        public boolean previous() {
            calls.add("previous");
            return canDo;
        }

        @Override
        public boolean stop() {
            calls.add("stop");
            return canDo;
        }

        @Override
        public boolean skip(int seconds) {
            calls.add("skip");
            skipped = seconds;
            return canDo;
        }

        @Override
        public void search(String words) {
            calls.add("search");
            searched = words;
        }

        @Override
        public void play(String words) {
            calls.add("play");
            played = words;
        }

        @Override
        public boolean download() {
            calls.add("download");
            downloads++;
            return canDo;
        }

        @Override
        public boolean subscribe() {
            calls.add("subscribe");
            return canDo;
        }

        @Override
        public boolean like() {
            calls.add("like");
            return canDo;
        }

        @Override
        public boolean repeat() {
            calls.add("repeat");
            return canDo;
        }

        @Override
        public boolean shuffle() {
            calls.add("shuffle");
            return canDo;
        }

        @Override
        public boolean showPlayer() {
            calls.add("showPlayer");
            return canDo;
        }

        @Override
        public boolean openPage(VoiceAsk.Page page) {
            calls.add("page");
            if (!canOpenPage) {
                return false;
            }
            pages.add(page);
            return true;
        }
    }
}
