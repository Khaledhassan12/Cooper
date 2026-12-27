/*
 * COOPER(voice): new for the voice words screen. What the screen holds while it is open: the
 * stored words, the table built from them, and the chips drawn from that table.
 */
package banzema.productions.cooper.ui.voice;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The state of the voice words screen, with no Android in it.
 *
 * <p>It owns the whole screen's behaviour so that behaviour can be tested without a device: which
 * commands have a row and in what order, what each row's chips say, what an added word does, what
 * a row that was emptied means, and what the preference holds after every change. The fragment
 * only draws what this class reports and forwards taps to it.</p>
 *
 * <p>It reads and writes words through the signed seam and never parses anything itself: the
 * {@link VoiceControls} it holds is built once when the screen opens and once after each edit, so
 * the try-it line and every chip read the same table, and typing a word to try costs no build.</p>
 */
public final class VoiceWordsEditor {

    /** The two tables the screen edits. */
    public static final String ENGLISH = "en-US";
    public static final String ARABIC = "ar-EG";

    /**
     * The commands that get a row, in the order the dispatch piece hands them in.
     *
     * <p>Search, play, open and skip are grammar: they have no words of their own to edit, so they
     * get no row at all rather than a row that cannot do anything.</p>
     */
    public static final List<VoiceCommand> ROWS = Collections.unmodifiableList(Arrays.asList(
            VoiceCommand.PAUSE,
            VoiceCommand.RESUME,
            VoiceCommand.NEXT,
            VoiceCommand.PREVIOUS,
            VoiceCommand.STOP,
            VoiceCommand.DOWNLOAD,
            VoiceCommand.SUBSCRIBE,
            VoiceCommand.LIKE,
            VoiceCommand.REPEAT,
            VoiceCommand.SHUFFLE,
            VoiceCommand.SHOW_PLAYER));

    /** How an edit ended. */
    public enum Kind {
        /** The word is in the row now. */
        ADDED,
        /** Nothing was typed, or the row already has that word: nothing was stored. */
        NOTHING,
        /** Another command already answers to the word: nothing was stored. */
        COLLIDED
    }

    /** What one edit did, and why when it did nothing. */
    public static final class Outcome {

        private final Kind kind;
        private final VoiceControls.Collision collision;

        private Outcome(Kind kind, VoiceControls.Collision collision) {
            this.kind = kind;
            this.collision = collision;
        }

        static Outcome of(Kind kind) {
            return new Outcome(kind, null);
        }

        static Outcome collided(VoiceControls.Collision collision) {
            return new Outcome(Kind.COLLIDED, collision);
        }

        public Kind kind() {
            return kind;
        }

        /** The command that already answers to the word, on {@link Kind#COLLIDED}; otherwise null. */
        public VoiceControls.Collision collision() {
            return collision;
        }
    }

    /** One chip: the word as it is shown, the form it is matched by, and whose word it is. */
    public static final class Chip {

        private final String shown;
        private final String key;
        private final boolean ours;

        private Chip(String shown, String key, boolean ours) {
            this.shown = shown;
            this.key = key;
            this.ours = ours;
        }

        /** The spelling on the chip: ours as the parser writes it, theirs as they typed it. */
        public String shown() {
            return shown;
        }

        /** The flattened form this chip and the parser agree on; what a tap to remove names. */
        public String key() {
            return key;
        }

        /** Whether it is a built-in word, which a reset brings back, or one of the user's own. */
        public boolean ours() {
            return ours;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof Chip)) {
                return false;
            }
            Chip that = (Chip) other;
            return ours == that.ours && key.equals(that.key) && shown.equals(that.shown);
        }

        @Override
        public int hashCode() {
            return (key.hashCode() * 31 + shown.hashCode()) * 31 + (ours ? 1 : 0);
        }

        @Override
        public String toString() {
            return (ours ? "ours:" : "theirs:") + shown;
        }
    }

    private final String language;
    private VoiceOverrides overrides;
    private VoiceControls controls;
    private Map<VoiceCommand, List<Chip>> chips;
    private Map<VoiceCommand, Map<String, String>> written;
    private boolean dirty;
    private int builds;

    private VoiceWordsEditor(String language, VoiceOverrides overrides) {
        this.language = language;
        this.overrides = overrides;
        rebuild(VoiceControls.of(language, overrides));
    }

    /**
     * The screen for one language, reading whatever was stored for it.
     *
     * <p>The table comes from {@link VoiceStore}, which reads the stored text through
     * {@link VoiceOverridesCodec}: text that will not decode is the built-in words, and nothing
     * here writes, so opening and closing leaves the preference alone even when it is damaged.</p>
     */
    public static VoiceWordsEditor open(String language, VoiceOverrides stored) {
        String tag = VoiceWords.isArabic(language) ? ARABIC : ENGLISH;
        return new VoiceWordsEditor(tag, stored == null ? VoiceOverrides.none(tag) : stored);
    }


    /** The table being edited: {@link #ENGLISH} or {@link #ARABIC}. */
    public String language() {
        return language;
    }

    /** The commands with a row, in the order the rows are drawn. */
    public List<VoiceCommand> rows() {
        return ROWS;
    }

    /** The words of one command, in the order they are read. */
    public List<Chip> chips(VoiceCommand command) {
        List<Chip> mine = chips.get(command);
        return mine == null ? Collections.<Chip>emptyList() : mine;
    }

    /** Whether this row differs from the built-in words, which is when it offers a reset. */
    public boolean canReset(VoiceCommand command) {
        return overrides.has(command);
    }

    /** Whether any row of this table differs from the built-in words. */
    public boolean canResetAll() {
        return overrides.size() > 0;
    }

    /** Whether anything was changed since the screen opened. */
    public boolean dirty() {
        return dirty;
    }

    /** The table as the preference holds it. */
    public String stored() {
        return VoiceOverridesCodec.encode(overrides);
    }

    /** The table itself, for the store that keeps it. */
    public VoiceOverrides overrides() {
        return overrides;
    }

    /** The words the parser will read with, for whoever needs to read a phrase. */
    public VoiceControls controls() {
        return controls;
    }

    /** How many tables were built: one when the screen opened, one more after each edit. */
    public int builds() {
        return builds;
    }

    /**
     * What the parser reads {@code said} as, with the words this screen holds.
     *
     * <p>It is the reading the sheet would get, so a command's own words only count while
     * something plays.</p>
     */
    public VoiceAsk read(String said, boolean playing) {
        return VoiceWords.of(said, language, playing, controls);
    }

    /**
     * Adds a word the user typed to a command.
     *
     * <p>The word goes through the seam's normalisation first, which is what makes "اشترك" and
     * "إشترك" one word, and the seam's collision report is what decides whether it can be taken:
     * a word another command already answers to is not stored, and the report names that command.
     * The typed spelling is what is kept, so the chip reads the way the user wrote it.</p>
     */
    public Outcome add(VoiceCommand command, String typed) {
        String text = text(typed);
        if (text.isEmpty()) {
            return Outcome.of(Kind.NOTHING);
        }
        String key = VoiceWords.normalise(text, language);
        if (key.isEmpty()) {
            return Outcome.of(Kind.NOTHING);
        }
        for (Chip chip : chips(command)) {
            if (chip.key().equals(key)) {
                return Outcome.of(Kind.NOTHING); // the same word spelled another way is one word
            }
        }
        VoiceOverrides.Row row = overrides.row(command);
        List<String> words = new ArrayList<String>(row == null ? Collections.<String>emptyList() : row.getWords());
        words.add(text);
        VoiceOverrides candidate = overrides.with(command, VoiceOverrides.Row.of(
                row == null ? Collections.<String>emptyList() : row.getRemoved(), words));
        VoiceControls built = VoiceControls.of(language, candidate);
        VoiceControls.Collision hit = collision(built, command, key);
        if (hit != null) {
            return Outcome.collided(hit);
        }
        commit(candidate, built);
        return Outcome.of(Kind.ADDED);
    }

    /**
     * Changes one chip's word in place: the old word goes and the typed one takes its place, as a
     * single change. A word another command owns leaves the row as it was.
     */
    public Outcome replace(VoiceCommand command, String key, String typed) {
        String text = text(typed);
        if (text.isEmpty()) {
            return Outcome.of(Kind.NOTHING);
        }
        String next = VoiceWords.normalise(text, language);
        if (next.isEmpty()) {
            return Outcome.of(Kind.NOTHING);
        }
        Chip current = find(command, key);
        if (current == null) {
            return Outcome.of(Kind.NOTHING);
        }
        if (next.equals(current.key())) {
            return Outcome.of(Kind.NOTHING);
        }
        for (Chip chip : chips(command)) {
            if (!chip.key().equals(current.key()) && chip.key().equals(next)) {
                return Outcome.of(Kind.NOTHING); // already another chip of this row
            }
        }
        VoiceOverrides.Row row = overrides.row(command);
        List<String> removed = new ArrayList<String>(row == null ? Collections.<String>emptyList() : row.getRemoved());
        List<String> words = new ArrayList<String>(row == null ? Collections.<String>emptyList() : row.getWords());
        if (current.ours()) {
            String spelled = spelling(command, current.key());
            if (!removed.contains(spelled)) {
                removed.add(spelled);
            }
        } else {
            drop(words, current.key());
        }
        words.add(text);
        VoiceOverrides candidate = overrides.with(command, VoiceOverrides.Row.of(removed, words));
        VoiceControls built = VoiceControls.of(language, candidate);
        VoiceControls.Collision hit = collision(built, command, next);
        if (hit != null) {
            return Outcome.collided(hit);
        }
        commit(candidate, built);
        return Outcome.of(Kind.ADDED);
    }

    /** Takes one chip off a row. A row left with no difference at all stops being a stored row. */
    public boolean remove(VoiceCommand command, String key) {
        Chip chip = find(command, key);
        if (chip == null) {
            return false;
        }
        VoiceOverrides.Row row = overrides.row(command);
        List<String> removed = new ArrayList<String>(row == null ? Collections.<String>emptyList() : row.getRemoved());
        List<String> words = new ArrayList<String>(row == null ? Collections.<String>emptyList() : row.getWords());
        if (chip.ours()) {
            String spelled = spelling(command, chip.key());
            if (!removed.contains(spelled)) {
                removed.add(spelled);
            }
        } else {
            drop(words, chip.key());
        }
        store(command, removed, words);
        return true;
    }

    /**
     * One chip's word back to ours, leaving the rest of the row as the user left it.
     *
     * <p>This is the button beside a word of theirs: {@link VoiceOverrides#restore} takes their
     * word off and, when the row had taken one of ours away, puts that word of ours back in its
     * place - spelled as the parser writes it, because that is where the spelling comes from. A
     * word of ours is already the default, so its own button does nothing.</p>
     */
    public boolean restore(VoiceCommand command, String key) {
        Chip chip = find(command, key);
        if (chip == null || chip.ours()) {
            return false;
        }
        VoiceOverrides next = overrides.restore(command, key);
        if (next.equals(overrides)) {
            return false;
        }
        VoiceOverrides.Row row = next.row(command);
        if (row != null && row.isEmpty()) {
            next = next.without(command); // the row says nothing our words do not say
        }
        commit(next, VoiceControls.of(language, next));
        return true;
    }

    /** One row back to the built-in words, spelling and count: the row goes, so a word we change later reaches it. */
    public boolean resetRow(VoiceCommand command) {
        if (!overrides.has(command)) {
            return false;
        }
        VoiceOverrides next = overrides.without(command);
        commit(next, VoiceControls.of(language, next));
        return true;
    }

    /** Every word of this table back to ours, and only this table's. */
    public boolean resetAll() {
        if (overrides.size() == 0) {
            return false;
        }
        VoiceOverrides next = overrides.cleared();
        commit(next, VoiceControls.of(language, next));
        return true;
    }

    /** Stores the row, dropping it when it says nothing the built-in words do not already say. */
    private void store(VoiceCommand command, List<String> removed, List<String> words) {
        VoiceOverrides next;
        if (removed.isEmpty() && words.isEmpty()) {
            next = overrides.without(command);
        } else {
            next = overrides.with(command, VoiceOverrides.Row.of(removed, words));
        }
        commit(next, VoiceControls.of(language, next));
    }

    private void commit(VoiceOverrides next, VoiceControls built) {
        overrides = next;
        dirty = true;
        rebuild(built);
    }

    private void rebuild(VoiceControls built) {
        controls = built;
        builds++;
        written = new EnumMap<VoiceCommand, Map<String, String>>(VoiceCommand.class);
        for (VoiceCommand command : VoiceCommand.values()) {
            written.put(command, writtenWords(command));
        }
        Map<VoiceCommand, List<Chip>> fresh = new EnumMap<VoiceCommand, List<Chip>>(VoiceCommand.class);
        for (VoiceCommand command : VoiceCommand.values()) {
            fresh.put(command, readChips(command));
        }
        chips = Collections.unmodifiableMap(fresh);
    }

    /**
     * Our words as the parser writes them, by the form it matches them with.
     *
     * <p>{@link VoiceWords#builtIn(String)} is the one place the built-in words live, and it hands
     * them back spelled as the table spells them, in the order it declares them, the same length
     * and order as the forms the reading matches. Nothing here copies that table: it is read on
     * every rebuild, so a word added or respelled in the parser reaches this screen at once.</p>
     */
    private Map<String, String> writtenWords(VoiceCommand command) {
        Map<String, String> out = new LinkedHashMap<String, String>();
        for (String word : VoiceWords.builtIn(language).get(command)) {
            String key = VoiceWords.normalise(word, language);
            if (!key.isEmpty() && !out.containsKey(key)) {
                out.put(key, word);
            }
        }
        return out;
    }

    /** The spelling one of our words is shown with. */
    private String spelling(VoiceCommand command, String word) {
        Map<String, String> table = written.get(command);
        String spelled = table == null ? null : table.get(word);
        return spelled == null ? word : spelled;
    }

    /**
     * The chips of one command: the effective words the seam reports, each drawn with its own
     * spelling. The seam normalises every word it holds, so the spelling is looked up again here -
     * ours in the parser's own table, theirs as they typed it - and a word it holds twice under two
     * spellings is one chip.
     */
    private List<Chip> readChips(VoiceCommand command) {
        VoiceOverrides.Row row = overrides.row(command);
        Map<String, String> typed = new LinkedHashMap<String, String>();
        if (row != null) {
            for (String word : row.getWords()) {
                String key = VoiceWords.normalise(word, language);
                if (!key.isEmpty() && !typed.containsKey(key)) {
                    typed.put(key, word.trim());
                }
            }
        }
        List<Chip> out = new ArrayList<Chip>();
        List<String> seen = new ArrayList<String>();
        for (String word : controls.words(command)) {
            if (seen.contains(word)) {
                continue;
            }
            seen.add(word);
            String theirs = typed.get(word);
            if (theirs != null) {
                out.add(new Chip(theirs, word, false));
            } else {
                out.add(new Chip(spelling(command, word), word, true));
            }
        }
        return Collections.unmodifiableList(out);
    }

    private Chip find(VoiceCommand command, String key) {
        for (Chip chip : chips(command)) {
            if (chip.key().equals(key)) {
                return chip;
            }
        }
        return null;
    }

    /** Every spelling of that word goes: the screen shows one chip however it was spelled. */
    private void drop(List<String> words, String key) {
        for (int i = words.size() - 1; i >= 0; i--) {
            String word = words.get(i);
            if (word != null && key.equals(VoiceWords.normalise(word, language))) {
                words.remove(i);
            }
        }
    }

    private static String text(String typed) {
        return typed == null ? "" : typed.trim();
    }

    private VoiceControls.Collision collision(VoiceControls built, VoiceCommand command, String key) {
        for (VoiceControls.Collision collision : built.collisions()) {
            if (collision.getWanted() == command
                    && key.equals(VoiceWords.normalise(collision.getWord(), language))) {
                return collision;
            }
        }
        return null;
    }
}
