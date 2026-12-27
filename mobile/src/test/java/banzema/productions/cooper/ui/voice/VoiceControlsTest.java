/*
 * COOPER(voice): new for the voice search port. The words the parser reads with, and the rules
 * that let a user have their own without taking ours away from anyone else.
 */
package banzema.productions.cooper.ui.voice;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.junit.Test;

/**
 * What the words do once the built-in table is an input instead of the law.
 *
 * <p>Each case is a thing a person would do on the settings screen: give a command a word of
 * their own, add one to ours, put one word back, put everything back.</p>
 */
public class VoiceControlsTest {

    private static final String ARABIC = "ar-EG";
    private static final String ENGLISH = "en-US";

    private static List<String> words(String... words) {
        return Arrays.asList(words);
    }

    private static VoiceAsk said(String said, String language, boolean playing, VoiceControls controls) {
        return VoiceWords.of(said, language, playing, controls);
    }

    /** Our words for a command, in the form the reading matches, in declaration order. */
    private static List<String> ours(String language, VoiceCommand command) {
        List<String> matching = new ArrayList<String>();
        for (String word : VoiceWords.builtIn(language).get(command)) {
            matching.add(VoiceWords.normalise(word, language));
        }
        return matching;
    }

    @Test
    public void noOverridesReadExactlyTheBuiltInTable() {
        for (String language : new String[]{ENGLISH, ARABIC}) {
            VoiceControls controls = VoiceControls.defaults(language);
            assertTrue(controls.collisions().isEmpty());
            for (VoiceCommand command : VoiceCommand.values()) {
                List<String> builtIn = ours(language, command);
                assertEquals(command + " in " + language, builtIn, controls.words(command));
                for (String word : builtIn) {
                    assertEquals(word + " in " + language, command, controls.commandFor(word));
                }
            }
            assertEquals(VoiceControls.defaults(language),
                    VoiceControls.of(language, VoiceOverrides.none(language)));
        }
        // The four commands the grammar reads carry no words of their own: nothing to edit there.
        for (VoiceCommand grammar : new VoiceCommand[]{VoiceCommand.SEARCH, VoiceCommand.PLAY,
                VoiceCommand.OPEN, VoiceCommand.SKIP}) {
            assertTrue(grammar + " has words", VoiceControls.defaults(ENGLISH).words(grammar).isEmpty());
            assertTrue(grammar + " has words", VoiceControls.defaults(ARABIC).words(grammar).isEmpty());
        }
        // The table itself, written out, so a default that quietly changes is not a pass.
        assertEquals(words("pause", "pause video", "pause the video", "pause it"),
                VoiceControls.defaults(ENGLISH).words(VoiceCommand.PAUSE));
        assertEquals(words("like", "like the video", "like this video", "thumbs up"),
                VoiceControls.defaults(ENGLISH).words(VoiceCommand.LIKE));
        assertEquals(words("اشترك", "اشترك في القناه", "اعمل اشتراك", "سبسكرايب", "اعمل سبسكرايب"),
                VoiceControls.defaults(ARABIC).words(VoiceCommand.SUBSCRIBE));
        // "استنى" and "استني" are one word once the alef maqsura is made even, so the row is
        // nine words and not ten: the table itself has no duplicate.
        assertEquals(words("وقف", "وقف الفيديو", "وقف الفديو", "وقف شويه", "توقف", "استني",
                "خلاص وقف", "ايقاف موقت", "ايقاف"), VoiceControls.defaults(ARABIC).words(VoiceCommand.PAUSE));
    }

    @Test
    public void theSheetExampleReadsAsPause() {
        // The sheet's Arabic examples line tells the user to say this. It has to be a word the
        // app understands, not one that reads as a search.
        assertEquals(VoiceAsk.of(VoiceCommand.PAUSE), said("إيقاف مؤقت", ARABIC, true, VoiceControls.defaults(ARABIC)));
        assertEquals(VoiceAsk.of(VoiceCommand.PAUSE), said("إيقاف", ARABIC, true, VoiceControls.defaults(ARABIC)));
        // The same through the seam's own entry, and spelled the way a recognizer may return it.
        assertEquals(VoiceAsk.of(VoiceCommand.PAUSE), VoiceWords.of("ايقاف مؤقت", ARABIC, true,
                VoiceControls.defaults(ARABIC)));
        // Nothing playing is still a search: the video's own words need a video.
        assertEquals(VoiceAsk.search("إيقاف مؤقت"), said("إيقاف مؤقت", ARABIC, false, VoiceControls.defaults(ARABIC)));
        // And every pause word that was already there still reads as Pause.
        for (String word : new String[]{"وقف", "وقف الفيديو", "توقف", "استنى", "استني", "خلاص وقف"}) {
            assertEquals(word, VoiceAsk.of(VoiceCommand.PAUSE), said(word, ARABIC, true, VoiceControls.defaults(ARABIC)));
        }
    }

    @Test
    public void aStoredRowReplacesTheWordsOfItsCommand() {
        VoiceControls controls = VoiceControls.of(ARABIC,
                VoiceOverrides.none(ARABIC).replaced(VoiceCommand.SUBSCRIBE, "اشتركلي"));
        assertEquals(words("اشتركلي"), controls.words(VoiceCommand.SUBSCRIBE));
        assertEquals(VoiceAsk.of(VoiceCommand.SUBSCRIBE), said("اشتركلي", ARABIC, true, controls));
        // The word we had is gone from the command, so it reads as a search again.
        assertNull(controls.commandFor("اشترك"));
        assertEquals(VoiceAsk.search("اشترك"), said("اشترك", ARABIC, true, controls));
        assertTrue(controls.collisions().isEmpty());
    }

    @Test
    public void aRowThatKeepsOurWordsReadsBoth() {
        VoiceControls controls = VoiceControls.of(ARABIC,
                VoiceOverrides.none(ARABIC).added(VoiceCommand.SUBSCRIBE, "اشتركلي"));
        assertEquals(VoiceAsk.of(VoiceCommand.SUBSCRIBE), said("اشترك", ARABIC, true, controls));
        assertEquals(VoiceAsk.of(VoiceCommand.SUBSCRIBE), said("اشتركلي", ARABIC, true, controls));
        assertEquals(words("اشترك", "اشترك في القناه", "اعمل اشتراك", "سبسكرايب", "اعمل سبسكرايب",
                "اشتركلي"), controls.words(VoiceCommand.SUBSCRIBE));
    }

    @Test
    public void anotherLanguagesWordsAreNotReadHere() {
        VoiceOverrides arabicWords = VoiceOverrides.none(ARABIC).replaced(VoiceCommand.SUBSCRIBE, "اشتركلي");
        VoiceControls arabic = VoiceControls.of(ARABIC, arabicWords);
        // The same words handed to an English reading are only something to search for.
        assertEquals(VoiceAsk.search("اشتركلي"), said("اشتركلي", ENGLISH, true, arabic));
        // A table stored for Arabic is not even read as an English table.
        assertEquals(VoiceControls.defaults(ENGLISH), VoiceControls.of(ENGLISH, arabicWords));

        VoiceOverrides englishWords = VoiceOverrides.none(ENGLISH).added(VoiceCommand.LIKE, "love it");
        VoiceControls english = VoiceControls.of(ENGLISH, englishWords);
        assertEquals(VoiceAsk.search("love it"), said("love it", ARABIC, true, english));
        assertEquals(VoiceAsk.of(VoiceCommand.LIKE), said("love it", ENGLISH, true, english));
        // And each table still answers in its own language.
        assertEquals(VoiceAsk.of(VoiceCommand.SUBSCRIBE), said("اشتركلي", ARABIC, true, arabic));
    }

    @Test
    public void aWordAnotherCommandOwnsIsReportedAndNotTaken() {
        VoiceControls controls = VoiceControls.of(ARABIC,
                VoiceOverrides.none(ARABIC).added(VoiceCommand.LIKE, "وقف"));

        assertEquals(1, controls.collisions().size());
        VoiceControls.Collision collision = controls.collisions().get(0);
        assertEquals(VoiceCommand.LIKE, collision.getWanted());
        assertEquals("وقف", collision.getWord());
        assertEquals(VoiceCommand.PAUSE, collision.getClaimed());

        // Pause keeps its word, Like keeps the words it had, and nothing else moved.
        assertEquals(VoiceCommand.PAUSE, controls.commandFor("وقف"));
        assertEquals(VoiceAsk.of(VoiceCommand.PAUSE), said("وقف", ARABIC, true, controls));
        assertEquals(ours(ARABIC, VoiceCommand.LIKE), controls.words(VoiceCommand.LIKE));
        for (VoiceCommand command : VoiceCommand.values()) {
            for (String word : VoiceWords.builtIn(ARABIC).get(command)) {
                assertEquals(word, command, controls.commandFor(word));
            }
        }
    }

    @Test
    public void theSameWordSpelledTwoWaysIsOneWord() {
        VoiceControls controls = VoiceControls.of(ARABIC,
                VoiceOverrides.none(ARABIC).added(VoiceCommand.SUBSCRIBE, "اشترك", "إشترك"));
        // The word is already ours, and its other spelling is the same word, so the row adds nothing.
        assertEquals(ours(ARABIC, VoiceCommand.SUBSCRIBE), controls.words(VoiceCommand.SUBSCRIBE));
        assertTrue(controls.collisions().isEmpty());
        assertEquals(VoiceAsk.of(VoiceCommand.SUBSCRIBE), said("اشترك", ARABIC, true, controls));
        assertEquals(VoiceAsk.of(VoiceCommand.SUBSCRIBE), said("إشترك", ARABIC, true, controls));

        // Two spellings of a word that is not ours yet are still one word.
        VoiceControls mine = VoiceControls.of(ARABIC,
                VoiceOverrides.none(ARABIC).added(VoiceCommand.SUBSCRIBE, "سجلني", "سجلنى"));
        assertEquals(words("اشترك", "اشترك في القناه", "اعمل اشتراك", "سبسكرايب", "اعمل سبسكرايب", "سجلني"),
                mine.words(VoiceCommand.SUBSCRIBE));
    }

    @Test
    public void aRowWithNoWordsIsUnreachableByVoice() {
        VoiceControls controls = VoiceControls.of(ARABIC,
                VoiceOverrides.none(ARABIC).replaced(VoiceCommand.PAUSE));
        assertTrue(controls.words(VoiceCommand.PAUSE).isEmpty());
        assertNull(controls.commandFor("وقف"));
        assertEquals(VoiceAsk.search("وقف"), said("وقف", ARABIC, true, controls));
        // Nothing else moved.
        assertEquals(VoiceAsk.of(VoiceCommand.RESUME), said("كمل", ARABIC, true, controls));
    }

    @Test
    public void resetGoesBackToTheBuiltInWords() {
        VoiceOverrides stored = VoiceOverrides.none(ARABIC)
                .replaced(VoiceCommand.SUBSCRIBE, "اشتركلي")
                .replaced(VoiceCommand.PAUSE)
                .added(VoiceCommand.LIKE, "سجلني");

        // One command back to our words, the others left as they are.
        VoiceControls one = VoiceControls.of(ARABIC, stored.without(VoiceCommand.SUBSCRIBE));
        assertFalse(stored.without(VoiceCommand.SUBSCRIBE).has(VoiceCommand.SUBSCRIBE));
        assertEquals(VoiceControls.defaults(ARABIC).words(VoiceCommand.SUBSCRIBE),
                one.words(VoiceCommand.SUBSCRIBE));
        assertTrue(one.words(VoiceCommand.PAUSE).isEmpty());
        assertEquals(5, one.words(VoiceCommand.LIKE).size());

        // Every word of this table back to ours.
        VoiceControls all = VoiceControls.of(ARABIC, stored.cleared());
        assertEquals(VoiceControls.defaults(ARABIC), all);
        assertTrue(all.collisions().isEmpty());
        assertEquals(VoiceAsk.of(VoiceCommand.PAUSE), said("وقف", ARABIC, true, all));
        // And only this language: the other table is not this one's to clear.
        assertEquals(ARABIC, stored.cleared().language());
    }

    @Test
    public void oneWordBackLeavesTheRestOfTheRow() {
        VoiceOverrides stored = VoiceOverrides.none(ARABIC)
                .replaced(VoiceCommand.SUBSCRIBE, "سجلني", "اشتركلي");

        // One of their words goes and one of ours comes back in its place; the other stays.
        VoiceControls one = VoiceControls.of(ARABIC,
                stored.restore(VoiceCommand.SUBSCRIBE, "اشتركلي"));
        assertEquals(words("اشترك", "سجلني"), one.words(VoiceCommand.SUBSCRIBE));
        assertEquals(VoiceAsk.of(VoiceCommand.SUBSCRIBE), said("سجلني", ARABIC, true, one));
        assertEquals(VoiceAsk.of(VoiceCommand.SUBSCRIBE), said("اشترك", ARABIC, true, one));

        // One of ours that they took away comes back, and their words stay.
        VoiceControls back = VoiceControls.of(ARABIC,
                stored.restore(VoiceCommand.SUBSCRIBE, "اعمل اشتراك"));
        assertEquals(words("اعمل اشتراك", "سجلني", "اشتركلي"), back.words(VoiceCommand.SUBSCRIBE));
    }

    @Test
    public void oneTapTakesEverySpellingOfOneWord() {
        // A second recognition can store the same word spelled another way. The screen shows one
        // chip for that word, so one tap has to clear it, not two.
        VoiceOverrides added = VoiceOverrides.none(ARABIC).added(VoiceCommand.LIKE, "إعجاب", "اعجاب");
        assertEquals(5, VoiceControls.of(ARABIC, added).words(VoiceCommand.LIKE).size());
        VoiceControls gone = VoiceControls.of(ARABIC, added.restore(VoiceCommand.LIKE, "إعجاب"));
        assertNull(gone.commandFor("اعجاب"));
        assertEquals(ours(ARABIC, VoiceCommand.LIKE), gone.words(VoiceCommand.LIKE));

        // And when our words are being withheld, one of ours comes back, and only one.
        VoiceOverrides replaced = VoiceOverrides.none(ARABIC)
                .replaced(VoiceCommand.LIKE, "إعجاب", "اعجاب");
        VoiceControls back = VoiceControls.of(ARABIC, replaced.restore(VoiceCommand.LIKE, "إعجاب"));
        assertEquals(words("اعمل لايك"), back.words(VoiceCommand.LIKE));
        assertNull(back.commandFor("اعجاب"));
    }

    @Test
    public void aStoredTableThatPredatesACommandStillWorks() {
        // Only Like was ever changed. Every other command, including one added to this build
        // after the screen wrote that table, reads its built-in words.
        VoiceControls controls = VoiceControls.of(ENGLISH,
                VoiceOverrides.none(ENGLISH).added(VoiceCommand.LIKE, "love it"));
        assertEquals(VoiceControls.defaults(ENGLISH).words(VoiceCommand.SHUFFLE),
                controls.words(VoiceCommand.SHUFFLE));
        assertEquals(VoiceAsk.of(VoiceCommand.SHUFFLE), said("shuffle", ENGLISH, true, controls));
        assertEquals(VoiceAsk.of(VoiceCommand.LIKE), said("love it", ENGLISH, true, controls));

        // A row for a command this build no longer has is ignored, not fatal.
        VoiceOverrides read = VoiceOverridesCodec.decode(
                VoiceOverridesCodec.HEADER + "\nlanguage=en-US\nlike=+love it\nvoice_search=+old\n", ENGLISH);
        VoiceControls fromStored = VoiceControls.of(ENGLISH, read);
        assertEquals(1, read.size());
        assertEquals(VoiceControls.defaults(ENGLISH).words(VoiceCommand.SEARCH),
                fromStored.words(VoiceCommand.SEARCH));
        assertEquals(VoiceAsk.of(VoiceCommand.LIKE), said("love it", ENGLISH, true, fromStored));
    }

    @Test
    public void noOverrideIsNotTheSameAsChoosingOurWords() {
        VoiceOverrides none = VoiceOverrides.none(ENGLISH);
        VoiceOverrides touched = none.with(VoiceCommand.LIKE,
                VoiceOverrides.Row.of(Collections.<String>emptyList(), Collections.<String>emptyList()));
        // The same words either way, but one says the user was here and left our words alone.
        assertFalse(none.has(VoiceCommand.LIKE));
        assertTrue(touched.has(VoiceCommand.LIKE));
        assertTrue(touched.row(VoiceCommand.LIKE).isEmpty());
        assertEquals(VoiceControls.of(ENGLISH, none), VoiceControls.of(ENGLISH, touched));
        assertFalse(none.equals(touched));
    }

    @Test
    public void aWordFreedByOneRowIsFreeForAnyOther() {
        // Pause takes a word Stop gave up. Pause comes before Stop in the enum, so the word has
        // to be free before Pause's row is read, not when Stop's row is read.
        VoiceControls pause = VoiceControls.of(ENGLISH,
                VoiceOverrides.none(ENGLISH).replaced(VoiceCommand.STOP).added(VoiceCommand.PAUSE, "stop"));
        assertTrue(pause.collisions().isEmpty());
        assertEquals(VoiceCommand.PAUSE, pause.commandFor("stop"));
        assertEquals(VoiceAsk.of(VoiceCommand.PAUSE), said("stop", ENGLISH, true, pause));
        assertTrue(pause.words(VoiceCommand.STOP).isEmpty());

        // The other way round, and the same answer: Stop comes after Pause.
        VoiceControls stop = VoiceControls.of(ENGLISH,
                VoiceOverrides.none(ENGLISH).replaced(VoiceCommand.PAUSE).added(VoiceCommand.STOP, "pause"));
        assertTrue(stop.collisions().isEmpty());
        assertEquals(VoiceCommand.STOP, stop.commandFor("pause"));
        assertEquals(VoiceAsk.of(VoiceCommand.STOP), said("pause", ENGLISH, true, stop));
        assertTrue(stop.words(VoiceCommand.PAUSE).isEmpty());

        // A word that is still owned is still reported, and its owner keeps it.
        VoiceControls owned = VoiceControls.of(ENGLISH,
                VoiceOverrides.none(ENGLISH).added(VoiceCommand.PAUSE, "stop"));
        assertEquals(1, owned.collisions().size());
        assertEquals(VoiceCommand.PAUSE, owned.collisions().get(0).getWanted());
        assertEquals(VoiceCommand.STOP, owned.collisions().get(0).getClaimed());
        assertEquals(VoiceCommand.STOP, owned.commandFor("stop"));

        // A row that empties its own command and types one of its own words back is accepted.
        VoiceControls back = VoiceControls.of(ARABIC,
                VoiceOverrides.none(ARABIC).replaced(VoiceCommand.PAUSE).added(VoiceCommand.PAUSE, "وقف"));
        assertTrue(back.collisions().isEmpty());
        assertEquals(words("وقف"), back.words(VoiceCommand.PAUSE));
        assertEquals(VoiceAsk.of(VoiceCommand.PAUSE), said("وقف", ARABIC, true, back));

        // Two rows adding the same new word still resolve by enum order: the first claim wins.
        VoiceControls twice = VoiceControls.of(ARABIC, VoiceOverrides.none(ARABIC)
                .added(VoiceCommand.SUBSCRIBE, "سجلني").added(VoiceCommand.LIKE, "سجلني"));
        assertEquals(VoiceCommand.SUBSCRIBE, twice.commandFor("سجلني"));
        assertEquals(1, twice.collisions().size());
        assertEquals(VoiceCommand.SUBSCRIBE, twice.collisions().get(0).getClaimed());
        assertEquals(VoiceCommand.LIKE, twice.collisions().get(0).getWanted());
    }

    @Test
    public void theBuiltInWordsAreAvailableAsWritten() {
        // The invariant the screen draws its chips from: one list per command per language, in
        // declaration order, the same length as the words the reading uses, and the same words
        // once they are made even.
        for (String language : new String[]{ENGLISH, ARABIC}) {
            Map<VoiceCommand, List<String>> written = VoiceWords.builtIn(language);
            for (VoiceCommand command : VoiceCommand.values()) {
                List<String> asWritten = written.get(command);
                List<String> effective = VoiceControls.defaults(language).words(command);
                assertTrue(command + " missing in " + language, asWritten != null);
                assertEquals(command + " in " + language, effective.size(), asWritten.size());
                for (int i = 0; i < asWritten.size(); i++) {
                    assertEquals(command + " at " + i + " in " + language, effective.get(i),
                            VoiceWords.normalise(asWritten.get(i), language));
                    assertEquals(asWritten.get(i), command,
                            VoiceControls.defaults(language).commandFor(asWritten.get(i)));
                }
            }
        }
        // The spelling the parser evens out is still there to show: a ة is a ة, not a ه.
        assertTrue(VoiceWords.builtIn(ARABIC).get(VoiceCommand.SUBSCRIBE).contains("اشترك في القناة"));
        assertTrue(VoiceWords.builtIn(ARABIC).get(VoiceCommand.PAUSE).contains("وقف شوية"));
        assertFalse(VoiceWords.builtIn(ARABIC).get(VoiceCommand.SUBSCRIBE).contains("اشترك في القناه"));
        // Pause declares ten words and matches nine, because two spellings are one word: the
        // list keeps the first spelling declared for it, and it lines up with the reading.
        assertEquals(words("وقف", "وقف الفيديو", "وقف الفديو", "وقف شوية", "توقف", "استنى", "خلاص وقف",
                "إيقاف مؤقت", "إيقاف"), VoiceWords.builtIn(ARABIC).get(VoiceCommand.PAUSE));
        assertFalse(VoiceWords.builtIn(ARABIC).get(VoiceCommand.PAUSE).contains("استني"));
        assertEquals(words("اشترك", "اشترك في القناة", "اعمل اشتراك", "سبسكرايب", "اعمل سبسكرايب"),
                VoiceWords.builtIn(ARABIC).get(VoiceCommand.SUBSCRIBE));
        assertEquals(words("pause", "pause video", "pause the video", "pause it"),
                VoiceWords.builtIn(ENGLISH).get(VoiceCommand.PAUSE));
    }

    @Test
    public void describeSaysWhatAPhraseReadAs() {
        VoiceControls defaults = VoiceControls.defaults(ARABIC);
        VoiceControls mine = VoiceControls.of(ARABIC,
                VoiceOverrides.none(ARABIC).added(VoiceCommand.SUBSCRIBE, "اشتركلي"));

        assertEquals("\"اشتركلي\" reads as Subscribe", mine.describe("اشتركلي", true));
        assertEquals("\"اشتركلي\" reads as Search for \"اشتركلي\"", defaults.describe("اشتركلي", true));
        assertEquals("\"افتح التحميلات\" reads as Open Downloads", defaults.describe("افتح التحميلات", false));
        assertEquals("\"قدم ٣٠ ثانية\" reads as Skip 30 seconds forward", defaults.describe("قدم ٣٠ ثانية", true));
        assertEquals("\"رجع ١٠ ثواني\" reads as Skip 10 seconds back", defaults.describe("رجع ١٠ ثواني", true));
        // The playing rule is the parser's, and the line says so.
        assertEquals("\"وقف\" reads as Search for \"وقف\"", defaults.describe("وقف", false));
        assertEquals("\"وقف\" reads as Pause", defaults.describe("وقف", true));
        assertEquals("\"Show the player\" reads as Show player",
                VoiceControls.defaults(ENGLISH).describe("Show the player", true));
        assertEquals("Nothing was said.", defaults.describe("  ", true));
        assertEquals("Nothing was said.", defaults.describe(null, true));
    }
}
