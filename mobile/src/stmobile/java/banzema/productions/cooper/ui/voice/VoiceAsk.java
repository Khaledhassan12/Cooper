/*
 * Ported from 1-play (https://github.com/xskysharma/1-play),
 * app/src/main/java/com/streamtube/app/ui/voice/VoiceWords.kt, Copyright (C) Aakash Sharma,
 * licensed under the GNU GPL v3. Modified for Cooper: one final class with typed getters instead
 * of a Kotlin sealed interface, so a screen can switch on the command without unpacking a type.
 */
package banzema.productions.cooper.ui.voice;

/**
 * What a spoken command asked for: a {@link VoiceCommand} and the words, page or seconds that go
 * with it.
 *
 * <p>The parser hands back one of these instead of text, so the sheet holds the reading and the
 * screen acts on {@link #getCommand()} without looking at the words again. Everything a command
 * does not use is null, or zero for the seconds.</p>
 */
public final class VoiceAsk {

    /** The pages a voice command can open. */
    public enum Page {
        HOME, SHORTS, SUBSCRIPTIONS, LIBRARY, HISTORY, DOWNLOADS, SETTINGS
    }

    private final VoiceCommand command;
    private final String words;
    private final Page page;
    private final int seconds;

    private VoiceAsk(VoiceCommand command, String words, Page page, int seconds) {
        this.command = command;
        this.words = words;
        this.page = page;
        this.seconds = seconds;
    }

    /** Find the words and show the results. */
    public static VoiceAsk search(String words) {
        return new VoiceAsk(VoiceCommand.SEARCH, words, null, 0);
    }

    /** Find the words and play the first video. */
    public static VoiceAsk play(String words) {
        return new VoiceAsk(VoiceCommand.PLAY, words, null, 0);
    }

    /** Go to the page. */
    public static VoiceAsk open(Page page) {
        return new VoiceAsk(VoiceCommand.OPEN, null, page, 0);
    }

    /** Move by the seconds; negative goes back. */
    public static VoiceAsk skip(int seconds) {
        return new VoiceAsk(VoiceCommand.SKIP, null, null, seconds);
    }

    /** One of the commands that carries nothing but itself. */
    public static VoiceAsk of(VoiceCommand command) {
        switch (command) {
            case SEARCH:
            case PLAY:
            case OPEN:
            case SKIP:
                throw new IllegalArgumentException(command + " is read with its words, page or seconds");
            default:
                return new VoiceAsk(command, null, null, 0);
        }
    }

    public VoiceCommand getCommand() {
        return command;
    }

    /** The words to look for, on {@link VoiceCommand#SEARCH} and {@link VoiceCommand#PLAY}; otherwise null. */
    public String getWords() {
        return words;
    }

    /** The page, on {@link VoiceCommand#OPEN}; otherwise null. */
    public Page getPage() {
        return page;
    }

    /** The seconds to move, on {@link VoiceCommand#SKIP}; otherwise 0. */
    public int getSeconds() {
        return seconds;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof VoiceAsk)) {
            return false;
        }
        VoiceAsk that = (VoiceAsk) other;
        return command == that.command
                && seconds == that.seconds
                && page == that.page
                && (words == null ? that.words == null : words.equals(that.words));
    }

    @Override
    public int hashCode() {
        int hash = command.hashCode();
        hash = 31 * hash + (words == null ? 0 : words.hashCode());
        hash = 31 * hash + (page == null ? 0 : page.hashCode());
        return 31 * hash + seconds;
    }

    /** Reads as what was asked, so a failed comparison says which two readings differ. */
    @Override
    public String toString() {
        switch (command) {
            case SEARCH:
            case PLAY:
                return command + "(\"" + words + "\")";
            case OPEN:
                return command + "(" + page + ")";
            case SKIP:
                return command + "(" + seconds + ")";
            default:
                return command.toString();
        }
    }
}
