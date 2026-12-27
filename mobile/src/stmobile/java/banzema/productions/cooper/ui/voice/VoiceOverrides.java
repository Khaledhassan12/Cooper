/*
 * COOPER(voice): new for the voice search port. What the settings screen stores about the words:
 * only the commands the user changed, and only as a difference from the words this build has.
 * Our own words are never written into it, so a word we add, rename or drop in a later build
 * still reaches everyone who left that row alone, and a word a user puts back stays ours.
 */
package banzema.productions.cooper.ui.voice;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * One language's words, kept as a difference from the built-in table.
 *
 * <p>One row per command the user changed. A row has two lists: the built-in words they took
 * away, and the words of their own they added. A command with no row reads its built-in words
 * exactly, which is why a command this build adds needs nothing stored for it to work.</p>
 *
 * <p>A row that is present and empty is not the same thing as no row at all: it says the user
 * looked at that command and left our words alone. Keeping the two apart is what lets a word we
 * change in a later build still reach someone who once edited the row. Nothing here ever writes
 * one of our words in as if the user had chosen it.</p>
 *
 * <p>The language is carried, not assumed: a set of words belongs to the table it was edited on,
 * so "put every word back" can only ever mean every word of that one table.</p>
 */
public final class VoiceOverrides {

    /** One command's difference from the built-in words. */
    public static final class Row {

        private final List<String> removed;
        private final List<String> words;

        private Row(List<String> removed, List<String> words) {
            this.removed = removed;
            this.words = words;
        }

        /** A row of our words taken away and the user's own words added. */
        public static Row of(List<String> removed, List<String> words) {
            return new Row(frozen(removed), frozen(words));
        }

        /** A row that keeps our words and adds these. */
        public static Row adding(List<String> words) {
            return of(Collections.<String>emptyList(), words);
        }

        /** The same, written out. */
        public static Row adding(String... words) {
            return adding(Arrays.asList(words));
        }

        /** Our words the user took away, spelled as the built-in table spells them. */
        public List<String> getRemoved() {
            return removed;
        }

        /** The user's own words, in the order they gave them. */
        public List<String> getWords() {
            return words;
        }

        /** Whether the row says nothing at all, which is still not the same as no row. */
        public boolean isEmpty() {
            return removed.isEmpty() && words.isEmpty();
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof Row)) {
                return false;
            }
            Row that = (Row) other;
            return removed.equals(that.removed) && words.equals(that.words);
        }

        @Override
        public int hashCode() {
            return 31 * removed.hashCode() + words.hashCode();
        }

        @Override
        public String toString() {
            return "Row{-" + removed + ", +" + words + "}";
        }
    }

    private final String language;
    private final Map<VoiceCommand, Row> rows;

    private VoiceOverrides(String language, Map<VoiceCommand, Row> rows) {
        this.language = language;
        this.rows = Collections.unmodifiableMap(rows);
    }

    /** Nothing stored for this language: every command reads its built-in words. */
    public static VoiceOverrides none(String language) {
        return new VoiceOverrides(language, new EnumMap<VoiceCommand, Row>(VoiceCommand.class));
    }

    /** The rows as they were read from storage, with the nulls dropped. */
    public static VoiceOverrides of(String language, Map<VoiceCommand, Row> rows) {
        EnumMap<VoiceCommand, Row> copy = new EnumMap<VoiceCommand, Row>(VoiceCommand.class);
        if (rows != null) {
            for (Map.Entry<VoiceCommand, Row> row : rows.entrySet()) {
                if (row.getKey() != null && row.getValue() != null) {
                    copy.put(row.getKey(), row.getValue());
                }
            }
        }
        return new VoiceOverrides(language, copy);
    }

    /** The table these words were edited on. */
    public String language() {
        return language;
    }

    /** Whether the user changed this command at all, even to an empty row. */
    public boolean has(VoiceCommand command) {
        return rows.containsKey(command);
    }

    /** The row for this command, or null when the user never changed it. */
    public Row row(VoiceCommand command) {
        return rows.get(command);
    }

    /** How many commands the user changed. */
    public int size() {
        return rows.size();
    }

    /** Every row, read-only. */
    public Map<VoiceCommand, Row> asMap() {
        return rows;
    }

    /** This set with one row replaced. */
    public VoiceOverrides with(VoiceCommand command, Row row) {
        EnumMap<VoiceCommand, Row> copy = copyOfRows();
        copy.put(command, row);
        return new VoiceOverrides(language, copy);
    }

    /** One command back to our words: the row goes, so a change we make later reaches it again. */
    public VoiceOverrides without(VoiceCommand command) {
        if (!rows.containsKey(command)) {
            return this;
        }
        EnumMap<VoiceCommand, Row> copy = copyOfRows();
        copy.remove(command);
        return new VoiceOverrides(language, copy);
    }

    /** Every word of this language's table back to ours, and only this table's. */
    public VoiceOverrides cleared() {
        return none(language);
    }

    /**
     * The user gave this command a list of their own instead of ours: our words go, theirs stay.
     *
     * <p>"Our words" for that command are this build's table in this language, and a row that
     * took our words away has to name them.</p>
     */
    public VoiceOverrides replaced(VoiceCommand command, String... words) {
        return with(command, Row.of(VoiceWords.builtIn(language).get(command), Arrays.asList(words)));
    }

    /** The user kept our words for this command and added these to them. */
    public VoiceOverrides added(VoiceCommand command, String... words) {
        Row row = rows.get(command);
        List<String> kept = new ArrayList<String>();
        List<String> removed = Collections.emptyList();
        if (row != null) {
            kept.addAll(row.getWords());
            removed = row.getRemoved();
        }
        kept.addAll(Arrays.asList(words));
        return with(command, Row.of(removed, kept));
    }

    /**
     * One word back to ours, leaving the rest of the row as the user left it.
     *
     * <p>A word they took away from our list comes back. One of their own words goes, and when
     * our words are being withheld for that command, one of ours comes back in its place, so the
     * reset beside a word always ends with one of our words where theirs was.</p>
     *
     * <p>Every spelling of that word goes, not just the first one found. The screen shows one
     * chip per word however it was spelled, and a second recognition can store the same word
     * again spelled another way, so a tap that removed one spelling would leave the chip in
     * place and need a second tap to clear it.</p>
     */
    public VoiceOverrides restore(VoiceCommand command, String word) {
        Row row = rows.get(command);
        if (row == null) {
            return this;
        }
        String target = VoiceWords.normalise(word, language);
        if (target.isEmpty()) {
            return this;
        }
        List<String> removed = new ArrayList<String>(row.getRemoved());
        List<String> words = new ArrayList<String>(row.getWords());
        boolean theirs = false;
        boolean ours = false;
        for (int i = words.size() - 1; i >= 0; i--) {
            if (VoiceWords.normalise(words.get(i), language).equals(target)) {
                words.remove(i);
                theirs = true;
            }
        }
        for (int i = removed.size() - 1; i >= 0; i--) {
            if (VoiceWords.normalise(removed.get(i), language).equals(target)) {
                removed.remove(i);
                ours = true;
            }
        }
        if (!theirs && !ours) {
            return this;
        }
        // One of ours comes back in the place of theirs, once, and only when it was our word
        // that the tap was on.
        if (theirs && !ours && !removed.isEmpty()) {
            removed.remove(0);
        }
        return with(command, Row.of(removed, words));
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof VoiceOverrides)) {
            return false;
        }
        VoiceOverrides that = (VoiceOverrides) other;
        return (language == null ? that.language == null : language.equals(that.language))
                && rows.equals(that.rows);
    }

    @Override
    public int hashCode() {
        return 31 * (language == null ? 0 : language.hashCode()) + rows.hashCode();
    }

    @Override
    public String toString() {
        return "VoiceOverrides(" + language + ")" + rows;
    }

    /** An empty EnumMap cannot be copied from an empty EnumMap, so the rows are copied by hand. */
    private EnumMap<VoiceCommand, Row> copyOfRows() {
        EnumMap<VoiceCommand, Row> copy = new EnumMap<VoiceCommand, Row>(VoiceCommand.class);
        copy.putAll(rows);
        return copy;
    }

    private static List<String> frozen(List<String> words) {
        List<String> copy = new ArrayList<String>();
        if (words != null) {
            for (String word : words) {
                if (word != null) {
                    copy.add(word);
                }
            }
        }
        return Collections.unmodifiableList(copy);
    }
}
