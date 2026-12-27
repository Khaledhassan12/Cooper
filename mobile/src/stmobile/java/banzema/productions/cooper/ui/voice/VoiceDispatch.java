/*
 * COOPER(voice): the half that does what was said. Ported behaviour from 1-play
 * (https://github.com/xskysharma/1-play, GNU GPL v3, Copyright (C) Aakash Sharma): a spoken
 * command acts on the app itself, never on a copy of its state.
 * Modified 2026-12-27 for Cooper: every command goes through one named entry of the app's own
 * public surface, and a command that cannot be honoured says so instead of acting.
 */
package banzema.productions.cooper.ui.voice;

/**
 * Runs one spoken command through the app's own buttons.
 *
 * <p>The parser ({@link VoiceWords}) reads the sentence; this decides what that means for the
 * app. Every command is one entry of {@link Actions}, and the phone's real entries are
 * {@link CooperVoiceActions}: the same {@code PlaybackPresenter} calls, {@code SearchPresenter}
 * opens, {@code VideoDownloads} request and page intents the app's own controls use, so a spoken
 * command can never do something a tap could not.</p>
 *
 * <p>Two rules hold for every command:</p>
 * <ul>
 *   <li><b>Read the state first.</b> A sentence states a wish, not a toggle: "pause" over a
 *   paused video leaves it paused instead of starting it, and "like" on a liked video does not
 *   take the like off. Each entry reads what is there and either reaches the state asked for or
 *   reports that it could not.</li>
 *   <li><b>Never act silently.</b> A command the app cannot honour returns
 *   {@link Answer#CANNOT} and nothing is touched, so the sheet can say so in its own words.
 *   A sentence with no command in it returns {@link Answer#UNMATCHED}.</li>
 * </ul>
 *
 * <p>The sheet holds the video while it listens, and hands its {@code resume} runnable in with
 * the sentence. Every command that is honoured lets the video go on once it has worked - not
 * before, so a command that cannot be done leaves the video exactly as the sheet left it. The two
 * exceptions own the held video themselves: "pause", the one sentence that asks for it to stay
 * still, and "resume", which is the letting go.</p>
 *
 * <p>Wiring, from the sheet's listener (the sheet owns the wording):</p>
 * <pre>
 * VoiceDispatch.Answer answer = CooperVoiceActions.answer(this, said, language, resume);
 * if (!answer.isActed()) {
 *     sheet.showAnswer(getString(answer.isUnmatched()
 *             ? R.string.mobile_listen_unmatched : R.string.mobile_listen_cannot));
 * }
 * </pre>
 *
 * <p>COOPER(voice): new for the voice search port. No Android in it, so the decision runs as a
 * plain unit test with a fake {@link Actions}; {@link CooperVoiceActions} is the phone's half.</p>
 */
public final class VoiceDispatch {

    /**
     * The app entries a spoken command can reach, one method each. Every method answers whether
     * the app could do it: false means nothing was changed and the sheet says it cannot.
     */
    public interface Actions {
        /** Whether a video is open in the player - playing or paused - so its words count. */
        boolean videoOpen();
        /** Whether that video is playing right now, as opposed to paused. */
        boolean playing();
        boolean pause();
        boolean resume();
        boolean next();
        boolean previous();
        boolean stop();
        /** Move {@code seconds} inside the video; negative goes back. False when there is nothing to move in. */
        boolean skip(int seconds);
        void search(String words);
        void play(String words);
        boolean download();
        boolean subscribe();
        boolean like();
        boolean repeat();
        boolean shuffle();
        boolean showPlayer();
        /** Open the page, or false when this build has no way there. */
        boolean openPage(VoiceAsk.Page page);
    }

    /**
     * What the sheet does next: nothing, because the sentence was acted on, or say one line.
     *
     * <p>Three values and nothing else, so the sheet's listener can switch on the answer instead
     * of guessing from a number. The {@code is*} methods stay for callers that read better that
     * way, and they answer from this value, so there is one truth.</p>
     */
    public enum Answer {
        /** The app did what was asked, so the sheet has nothing to say. */
        ACTED,
        /** The command was understood but the app cannot do it here. */
        CANNOT,
        /** The sentence held no command at all. */
        UNMATCHED;

        /** True when the app did what was asked. */
        public boolean isActed() {
            return this == ACTED;
        }

        /** True when the command was understood but the app cannot do it here. */
        public boolean isCannot() {
            return this == CANNOT;
        }

        /** True when the sentence held no command at all. */
        public boolean isUnmatched() {
            return this == UNMATCHED;
        }
    }

    /**
     * The player's button state as a spoken command has to read it, in plain Java so the decision
     * can be proved without a player: a sentence states a wish, and clicking a button that is
     * already on would undo it.
     *
     * <p>The three values are PlayerUI's own ({@code BUTTON_OFF}, {@code BUTTON_ON},
     * {@code BUTTON_DISABLED}); {@link VoiceButtonTest} asserts all three against PlayerUI, so
     * this cannot drift from the player it is reading.</p>
     */
    public static final class Button {
        /** PlayerUI.BUTTON_OFF: the button is in its "not yet" state. */
        public static final int OFF = 0;
        /** PlayerUI.BUTTON_ON: what the button switches is already the case. */
        public static final int ON = 1;
        /** PlayerUI.BUTTON_DISABLED: the button cannot be used right now. */
        public static final int DISABLED = -1;

        private Button() {
        }

        /** Whether a command should click at all: never on a button that already reads as on. */
        public static boolean shouldClick(int state) {
            return state != ON;
        }

        /** The state to hand the click: a button that is not available counts as its "not yet" state. */
        public static int clickState(int state) {
            return state == DISABLED ? OFF : state;
        }
    }

    private final Actions mActions;

    public VoiceDispatch(Actions actions) {
        mActions = actions;
    }

    /**
     * Acts on one sentence.
     *
     * @param said     what the recognizer heard
     * @param language the app's language tag, from the sheet
     * @param resume   lets the video the sheet held go on; run for every honoured command but
     *                 "pause" and "resume"
     */
    public Answer answer(String said, String language, Runnable resume) {
        // "playing" is the parser's word for "there is a video to control": a paused video still
        // has its own buttons, and with nothing open "resume" could never mean anything.
        return answer(VoiceWords.of(said, language, mActions.videoOpen()), resume);
    }

    /**
     * Acts on a reading the sheet already made.
     *
     * <p>{@code ask} is null when the sentence held no command. This is the one to call when the
     * sheet parses with the user's own command words
     * ({@code VoiceWords.of(said, language, playing, controls)}): the reading is the sheet's, and
     * nothing here matches words again, so a word the user rewrote still lands on its command.</p>
     */
    public Answer answer(VoiceAsk ask, Runnable resume) {
        if (ask == null) {
            return Answer.UNMATCHED;
        }

        switch (ask.getCommand()) {
            case PAUSE:
                // The one sentence that asks for the held video to stay held.
                return mActions.pause() ? Answer.ACTED : Answer.CANNOT;
            case RESUME:
                return mActions.resume() ? Answer.ACTED : Answer.CANNOT;
            case NEXT:
                return letGoAnd(resume, mActions::next);
            case PREVIOUS:
                return letGoAnd(resume, mActions::previous);
            case STOP:
                return letGoAnd(resume, mActions::stop);
            case SKIP:
                return letGoAnd(resume, () -> mActions.skip(ask.getSeconds()));
            case DOWNLOAD:
                return letGoAnd(resume, mActions::download);
            case SUBSCRIBE:
                return letGoAnd(resume, mActions::subscribe);
            case LIKE:
                return letGoAnd(resume, mActions::like);
            case REPEAT:
                return letGoAnd(resume, mActions::repeat);
            case SHUFFLE:
                return letGoAnd(resume, mActions::shuffle);
            case SHOW_PLAYER:
                return letGoAnd(resume, mActions::showPlayer);
            case OPEN:
                return openPage(ask.getPage(), resume);
            case SEARCH:
                return find(ask.getWords(), resume, false);
            case PLAY:
                return find(ask.getWords(), resume, true);
            default:
                return Answer.CANNOT;
        }
    }

    /** A page: once the app has somewhere to go, the sheet's hold lets go. */
    private Answer openPage(VoiceAsk.Page page, Runnable resume) {
        if (page == null || !mActions.openPage(page)) {
            return Answer.CANNOT;
        }
        resume.run();
        return Answer.ACTED;
    }

    /** Words to look for: a search that shows the results, or one that plays the first of them. */
    private Answer find(String words, Runnable resume, boolean play) {
        if (words == null || words.trim().isEmpty()) {
            return Answer.CANNOT;
        }
        if (play) {
            mActions.play(words);
        } else {
            mActions.search(words);
        }
        resume.run();
        return Answer.ACTED;
    }

    /**
     * Every command but the two above: the command runs first and the video goes on only once it
     * worked, so a command the app cannot honour leaves the held video exactly as the sheet left it.
     */
    private Answer letGoAnd(Runnable resume, Action action) {
        if (!action.run()) {
            return Answer.CANNOT;
        }
        resume.run();
        return Answer.ACTED;
    }

    /** One entry of {@link Actions} that reports whether it could do it. */
    private interface Action {
        boolean run();
    }
}
