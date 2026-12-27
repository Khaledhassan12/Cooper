/*
 * COOPER(voice): new for the voice words screen. What the screen does, without a device.
 */
package banzema.productions.cooper.ui.voice;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.Test;

public class VoiceWordsEditorTest {

    private static final String EN = VoiceWordsEditor.ENGLISH;
    private static final String AR = VoiceWordsEditor.ARABIC;

    private static List<String> shown(VoiceWordsEditor editor, VoiceCommand command) {
        List<String> out = new ArrayList<String>();
        for (VoiceWordsEditor.Chip chip : editor.chips(command)) {
            out.add(chip.shown());
        }
        return out;
    }

    private static List<String> keys(VoiceWordsEditor editor, VoiceCommand command) {
        List<String> out = new ArrayList<String>();
        for (VoiceWordsEditor.Chip chip : editor.chips(command)) {
            out.add(chip.key());
        }
        return out;
    }

    /** A screen opened on the text a preference holds, as {@link VoiceStore} reads it. */
    private static VoiceWordsEditor reopen(String language, String stored) {
        return VoiceWordsEditor.open(language, VoiceOverridesCodec.decode(stored, language));
    }

    /** The chip whose word is {@code word} as the parser reads it. */
    private static String keyOf(String language, String word) {
        return VoiceWords.normalise(word, language);
    }

    // 1. the eleven rows, in the dispatch piece's order, in both languages -------------------------

    @Test
    public void theRowsAreTheElevenSupportedCommandsInOrder() {
        List<VoiceCommand> expected = Arrays.asList(VoiceCommand.PAUSE, VoiceCommand.RESUME,
                VoiceCommand.NEXT, VoiceCommand.PREVIOUS, VoiceCommand.STOP, VoiceCommand.DOWNLOAD,
                VoiceCommand.SUBSCRIBE, VoiceCommand.LIKE, VoiceCommand.REPEAT, VoiceCommand.SHUFFLE,
                VoiceCommand.SHOW_PLAYER);
        assertEquals(expected, VoiceWordsEditor.ROWS);
        for (String language : new String[] {EN, AR}) {
            VoiceWordsEditor editor = VoiceWordsEditor.open(language, null);
            assertEquals("rows of " + language, expected, editor.rows());
            for (VoiceCommand command : editor.rows()) {
                assertFalse("a row with no words at all: " + command + " " + language,
                        editor.chips(command).isEmpty());
            }
        }
    }

    @Test
    public void grammarHasNoRow() {
        // Search, play, open and skip are grammar: a row for them could not be edited into anything.
        for (VoiceCommand command : new VoiceCommand[] {VoiceCommand.SEARCH, VoiceCommand.PLAY,
                VoiceCommand.OPEN, VoiceCommand.SKIP}) {
            assertFalse(command + " must not get a row", VoiceWordsEditor.ROWS.contains(command));
        }
        List<VoiceCommand> withoutRows = new ArrayList<VoiceCommand>(Arrays.asList(VoiceCommand.values()));
        withoutRows.removeAll(VoiceWordsEditor.ROWS);
        assertEquals(Arrays.asList(VoiceCommand.SEARCH, VoiceCommand.PLAY, VoiceCommand.OPEN, VoiceCommand.SKIP),
                withoutRows);
    }

    // 2. the spelling on the chips ---------------------------------------------------------------

    @Test
    public void arabicPauseShowsTheParsersWordsSpelledAsWritten() {
        VoiceWordsEditor editor = VoiceWordsEditor.open(AR, (VoiceOverrides) null);
        List<String> chips = shown(editor, VoiceCommand.PAUSE);
        // The chips are the parser's own words, in its order: the seam is where the words live now,
        // so the count is whatever the table holds (nine today, two of them formal).
        assertEquals(VoiceWords.builtIn(AR).get(VoiceCommand.PAUSE), chips);
        // The spelling is the table's, not the form the matching uses: hamza and all.
        assertTrue(chips.toString(), chips.contains("إيقاف مؤقت"));
        assertTrue(chips.toString(), chips.contains("استنى"));
        assertFalse("the other spelling of the same word is not a second chip", chips.contains("استني"));
        assertEquals("وقف", chips.get(0));
        // The words that made the brief: the flattened table would draw these wrong.
        assertTrue(shown(editor, VoiceCommand.SUBSCRIBE).contains("اشترك في القناة"));
        assertTrue(shown(editor, VoiceCommand.SHUFFLE).contains("عشوائي"));
    }

    @Test
    public void noChipEverShowsAFlattenedSpelling() {
        for (String language : new String[] {EN, AR}) {
            for (VoiceCommand command : VoiceWordsEditor.ROWS) {
                List<String> written = VoiceWords.builtIn(language).get(command);
                for (VoiceWordsEditor.Chip chip : VoiceWordsEditor.open(language, null).chips(command)) {
                    assertTrue("a chip is one of the parser's own words: " + chip.shown(),
                            written.contains(chip.shown()));
                    assertEquals(chip.key(), VoiceWords.normalise(chip.shown(), language));
                }
            }
        }
    }

    /**
     * The guard the display table used to need: what the screen draws for our words is what the
     * parser holds, word for word and in its order, for every command and both languages.
     */
    @Test
    public void theSpellingsComeFromTheParserAndAreInItsOrder() {
        for (String language : new String[] {EN, AR}) {
            for (VoiceCommand command : VoiceCommand.values()) {
                List<String> written = VoiceWords.builtIn(language).get(command);
                List<String> matched = VoiceControls.defaults(language).words(command);
                assertEquals("the two lists are the same length: " + command + " " + language,
                        written.size(), matched.size());
                for (int i = 0; i < written.size(); i++) {
                    assertEquals("word " + i + " of " + command + " " + language,
                            matched.get(i), VoiceWords.normalise(written.get(i), language));
                }
                List<String> chips = shown(VoiceWordsEditor.open(language, null), command);
                assertEquals("and the chips draw them as written: " + command + " " + language,
                        written, chips);
            }
        }
    }

    @Test
    public void englishChipsAreTheParsersOwnWords() {
        VoiceWordsEditor editor = VoiceWordsEditor.open(EN, null);
        for (VoiceCommand command : VoiceWordsEditor.ROWS) {
            for (VoiceWordsEditor.Chip chip : editor.chips(command)) {
                assertEquals(chip.key(), chip.shown());
            }
        }
        assertTrue(shown(editor, VoiceCommand.PAUSE).contains("pause"));
    }

    // 3. a word survives leaving and reopening ---------------------------------------------------

    @Test
    public void anAddedWordSurvivesLeavingAndReopeningTheScreen() {
        VoiceWordsEditor editor = VoiceWordsEditor.open(AR, null);
        assertEquals(VoiceWordsEditor.Kind.ADDED, editor.add(VoiceCommand.SUBSCRIBE, "اشتركلي").kind());
        assertTrue(editor.dirty());
        String stored = editor.stored();

        VoiceWordsEditor reopened = reopen(AR, stored);
        assertTrue(shown(reopened, VoiceCommand.SUBSCRIBE).contains("اشتركلي"));
        assertFalse("reopening is not a change", reopened.dirty());
        assertEquals(stored, reopened.stored());
        // and it answers now
        assertEquals(VoiceCommand.SUBSCRIBE, reopened.read("اشتركلي", true).getCommand());
    }

    @Test
    public void theTypedSpellingIsWhatTheChipShows() {
        VoiceWordsEditor editor = VoiceWordsEditor.open(AR, null);
        editor.add(VoiceCommand.LIKE, "دوس لايك");
        assertTrue(shown(editor, VoiceCommand.LIKE).contains("دوس لايك"));
        // The same word spelled another way is one chip, not two.
        int before = editor.chips(VoiceCommand.LIKE).size();
        assertEquals(VoiceWordsEditor.Kind.NOTHING, editor.add(VoiceCommand.LIKE, "دوس لايك").kind());
        assertEquals(VoiceWordsEditor.Kind.NOTHING, editor.add(VoiceCommand.LIKE, "لايك").kind());
        assertEquals(before, editor.chips(VoiceCommand.LIKE).size());
    }

    @Test
    public void anEnglishWordIsOneWordHoweverItIsTyped() {
        VoiceWordsEditor editor = VoiceWordsEditor.open(EN, null);
        assertEquals(VoiceWordsEditor.Kind.NOTHING, editor.add(VoiceCommand.PAUSE, "Pause").kind());
        assertEquals(VoiceWordsEditor.Kind.NOTHING, editor.add(VoiceCommand.PAUSE, "  pause.  ").kind());
    }

    // 4. a conflict ----------------------------------------------------------------------------

    @Test
    public void aWordAnotherCommandOwnsIsNotTakenAndTheReasonNamesThatCommand() {
        VoiceWordsEditor editor = VoiceWordsEditor.open(EN, null);
        List<String> before = shown(editor, VoiceCommand.PAUSE);
        String stored = editor.stored();

        VoiceWordsEditor.Outcome outcome = editor.add(VoiceCommand.PAUSE, "stop");
        assertEquals(VoiceWordsEditor.Kind.COLLIDED, outcome.kind());
        assertNotNull(outcome.collision());
        assertEquals(VoiceCommand.STOP, outcome.collision().getClaimed());
        assertEquals(VoiceCommand.PAUSE, outcome.collision().getWanted());
        assertEquals("stop", outcome.collision().getWord());

        assertEquals("no chip was added", before, shown(editor, VoiceCommand.PAUSE));
        assertEquals("nothing was stored", stored, editor.stored());
        assertFalse(editor.dirty());
        assertEquals("a refused word does not build a table to keep", 1, editor.builds());
    }

    @Test
    public void aWordFreedByAnEmptiedRowCanBeTakenByAnyCommand() {
        // The seam lets every row go of the words it withheld before any row adds one, so a word
        // freed by an emptied row is free whichever side of the order the two commands sit on:
        // Pause comes before Stop and Like after it, and both can have the word.
        for (VoiceCommand taker : new VoiceCommand[] {VoiceCommand.PAUSE, VoiceCommand.LIKE}) {
            VoiceWordsEditor editor = VoiceWordsEditor.open(EN, null);
            for (String key : keys(editor, VoiceCommand.STOP)) {
                editor.remove(VoiceCommand.STOP, key);
            }
            assertTrue(editor.chips(VoiceCommand.STOP).isEmpty());
            assertEquals("the word is free for " + taker,
                    VoiceWordsEditor.Kind.ADDED, editor.add(taker, "stop").kind());
            assertTrue(shown(editor, taker).contains("stop"));
            assertEquals(taker, editor.read("stop", true).getCommand());
            // and it stays taken after a reopen, with Stop still empty
            VoiceWordsEditor reopened = reopen(EN, editor.stored());
            assertTrue(shown(reopened, taker).contains("stop"));
            assertTrue(reopened.chips(VoiceCommand.STOP).isEmpty());
        }
    }

    @Test
    public void aConflictInArabicNamesTheArabicCommandsWord() {
        VoiceWordsEditor editor = VoiceWordsEditor.open(AR, null);
        String nextWord = shown(editor, VoiceCommand.NEXT).get(0); // "اللي بعده"
        VoiceWordsEditor.Outcome outcome = editor.add(VoiceCommand.PAUSE, nextWord);
        assertEquals(VoiceWordsEditor.Kind.COLLIDED, outcome.kind());
        assertEquals(VoiceCommand.NEXT, outcome.collision().getClaimed());
    }

    // 5. an empty row ---------------------------------------------------------------------------

    @Test
    public void anEmptiedRowStaysEmptyOnReopenAndStopsAnswering() {
        VoiceWordsEditor editor = VoiceWordsEditor.open(AR, null);
        assertEquals(VoiceCommand.PAUSE, editor.read("وقف", true).getCommand());
        for (String key : keys(editor, VoiceCommand.PAUSE)) {
            assertTrue(editor.remove(VoiceCommand.PAUSE, key));
        }
        assertTrue(editor.chips(VoiceCommand.PAUSE).isEmpty());
        assertTrue("the row is still a row", editor.canReset(VoiceCommand.PAUSE));

        VoiceWordsEditor reopened = reopen(AR, editor.stored());
        assertTrue("emptied stays emptied", reopened.chips(VoiceCommand.PAUSE).isEmpty());
        assertTrue(reopened.canReset(VoiceCommand.PAUSE));
        assertNotEquals("the emptied command no longer answers",
                VoiceCommand.PAUSE, reopened.read("وقف", true).getCommand());
        assertEquals("it reads as a search instead", VoiceCommand.SEARCH, reopened.read("وقف", true).getCommand());
        // The other commands are untouched.
        assertEquals(VoiceCommand.RESUME, reopened.read("كمل", true).getCommand());
    }

    @Test
    public void anEmptyRowIsNotTheSameAsNoRow() {
        VoiceWordsEditor emptied = VoiceWordsEditor.open(EN, null);
        for (String key : keys(emptied, VoiceCommand.LIKE)) {
            emptied.remove(VoiceCommand.LIKE, key);
        }
        assertTrue(emptied.stored().contains("LIKE="));
        assertTrue("the row is written, empty", emptied.canReset(VoiceCommand.LIKE));

        VoiceWordsEditor untouched = VoiceWordsEditor.open(EN, null);
        assertFalse(untouched.canReset(VoiceCommand.LIKE));
        assertFalse("no row, nothing stored", untouched.stored().contains("LIKE="));
    }

    // 6. reset ---------------------------------------------------------------------------------

    @Test
    public void theButtonBesideAWordOfHisPutsOurWordBack() {
        VoiceWordsEditor editor = VoiceWordsEditor.open(AR, null);
        String ours = keyOf(AR, "عشوائي");
        assertEquals(VoiceWordsEditor.Kind.ADDED,
                editor.replace(VoiceCommand.SHUFFLE, ours, "اخلطهم").kind());
        assertFalse(shown(editor, VoiceCommand.SHUFFLE).contains("عشوائي"));
        assertTrue(editor.canReset(VoiceCommand.SHUFFLE));

        assertTrue(editor.restore(VoiceCommand.SHUFFLE, keyOf(AR, "اخلطهم")));
        assertTrue("our word is back, spelled as the table writes it",
                shown(editor, VoiceCommand.SHUFFLE).contains("عشوائي"));
        assertFalse(shown(editor, VoiceCommand.SHUFFLE).contains("اخلطهم"));
        assertFalse("and the row is our row again", editor.canReset(VoiceCommand.SHUFFLE));
        assertFalse("nothing left to write for that row", editor.stored().contains("SHUFFLE="));
    }

    @Test
    public void theButtonBesideAWordOfHisLeavesTheRowsOtherWordsAlone() {
        VoiceWordsEditor editor = VoiceWordsEditor.open(AR, null);
        editor.remove(VoiceCommand.SHUFFLE, keyOf(AR, "عشوائي"));
        editor.add(VoiceCommand.SHUFFLE, "اخلطهم");
        editor.add(VoiceCommand.SHUFFLE, "كدا");

        assertTrue(editor.restore(VoiceCommand.SHUFFLE, keyOf(AR, "اخلطهم")));
        List<String> chips = shown(editor, VoiceCommand.SHUFFLE);
        assertFalse(chips.contains("اخلطهم"));
        assertTrue("his other word stays", chips.contains("كدا"));
        assertTrue("and one of ours came back", chips.contains("عشوائي"));
    }

    @Test
    public void theButtonDoesNothingOnAWordOfOurs() {
        VoiceWordsEditor editor = VoiceWordsEditor.open(EN, null);
        int builds = editor.builds();
        assertFalse(editor.restore(VoiceCommand.PAUSE, keyOf(EN, "pause")));
        assertEquals(builds, editor.builds());
        assertFalse(editor.dirty());
    }

    @Test
    public void resettingOneRowBringsBackTheBuiltInChipsExactly() {
        VoiceWordsEditor editor = VoiceWordsEditor.open(AR, null);
        List<String> builtIn = shown(editor, VoiceCommand.PAUSE);
        editor.remove(VoiceCommand.PAUSE, keyOf(AR, "وقف"));
        editor.add(VoiceCommand.PAUSE, "بلاش");
        assertTrue(editor.canReset(VoiceCommand.PAUSE));
        assertNotEquals(builtIn, shown(editor, VoiceCommand.PAUSE));

        assertTrue(editor.resetRow(VoiceCommand.PAUSE));
        assertEquals(builtIn, shown(editor, VoiceCommand.PAUSE));
        assertFalse(editor.canReset(VoiceCommand.PAUSE));
        assertFalse("the row is gone, not stored as our words", editor.stored().contains("PAUSE="));
    }

    @Test
    public void resetAllClearsEveryRowOfThisTableOnly() {
        VoiceWordsEditor arabic = VoiceWordsEditor.open(AR, null);
        VoiceWordsEditor english = VoiceWordsEditor.open(EN, null);
        arabic.add(VoiceCommand.LIKE, "دوس لايك");
        arabic.remove(VoiceCommand.STOP, keyOf(AR, "اقفل"));
        english.add(VoiceCommand.LIKE, "love it");
        String englishWords = english.stored();

        assertTrue(arabic.resetAll());
        assertFalse(arabic.canResetAll());
        assertFalse(arabic.dirty() && arabic.canReset(VoiceCommand.LIKE));
        assertEquals("the other table is not touched", englishWords, english.stored());
        assertTrue(shown(arabic, VoiceCommand.LIKE).contains("اعمل لايك"));
        assertFalse(arabic.resetAll());
    }

    // 7. the two tables stay apart ---------------------------------------------------------------

    @Test
    public void anArabicEditNeverReachesTheEnglishTable() {
        VoiceWordsEditor arabic = VoiceWordsEditor.open(AR, null);
        arabic.add(VoiceCommand.PAUSE, "بلاش كلام");
        String arabicWords = arabic.stored();

        VoiceWordsEditor english = VoiceWordsEditor.open(EN, null);
        assertFalse(shown(english, VoiceCommand.PAUSE).contains("بلاش كلام"));
        assertEquals(VoiceCommand.PAUSE, english.read("pause", true).getCommand());
        assertNull("the Arabic table read as English is no table at all",
                VoiceOverridesCodec.decode(arabicWords, EN).row(VoiceCommand.PAUSE));
        assertTrue("and the words it stored are read back in Arabic",
                shown(reopen(AR, arabicWords), VoiceCommand.PAUSE).contains("بلاش كلام"));
    }

    @Test
    public void oneLanguagesTextIsNotReadAsTheOther() {
        // What keeps the two tables apart now that both live under one key: the codec refuses a
        // document written for the other language, and the store picks the document by language.
        VoiceWordsEditor arabic = VoiceWordsEditor.open(AR, null);
        arabic.add(VoiceCommand.LIKE, "دوس لايك");
        assertNull("Arabic text read as English gives no words",
                VoiceOverridesCodec.decode(arabic.stored(), EN).row(VoiceCommand.LIKE));
        assertEquals(EN, VoiceOverridesCodec.decode(arabic.stored(), EN).language());
    }

    // 8. the playing gate -----------------------------------------------------------------------

    @Test
    public void thePlayingGateChangesWhatAButtonWordReadsAs() {
        VoiceWordsEditor editor = VoiceWordsEditor.open(AR, null);
        assertEquals("while a video plays, وقف is Pause",
                VoiceCommand.PAUSE, editor.read("وقف", true).getCommand());
        assertNotEquals("with nothing playing it is not",
                VoiceCommand.PAUSE, editor.read("وقف", false).getCommand());
        assertEquals(VoiceCommand.SEARCH, editor.read("وقف", false).getCommand());

        // A word the user adds for a button follows the same gate.
        editor.add(VoiceCommand.SHUFFLE, "خلطهم");
        assertEquals(VoiceCommand.SHUFFLE, editor.read("خلطهم", true).getCommand());
        assertEquals(VoiceCommand.SEARCH, editor.read("خلطهم", false).getCommand());
    }

    // 9. the preference -------------------------------------------------------------------------

    @Test
    public void theWordsLiveInOnePlace() {
        assertEquals("cooper_voice_words_preferences", VoiceStore.FILE);
        assertEquals("table", VoiceStore.KEY);
        assertEquals("cooper_voice_words_preferences.xml", VoiceStore.xmlFile());
    }

    /**
     * The backup rule: {@code Utils.BACKUP_PREFS} carries every preference whose file name ends in
     * {@code _preferences.xml}, so the words are in the app's backup and restore with no new code.
     */
    @Test
    public void theWordsFileIsOneTheBackupCopies() {
        assertTrue(VoiceStore.xmlFile().endsWith("_preferences.xml"));
    }

    @Test
    public void aRoundTripThroughThePreferenceRestoresTheWords() {
        VoiceWordsEditor editor = VoiceWordsEditor.open(AR, null);
        editor.add(VoiceCommand.SUBSCRIBE, "اشتركلي");
        editor.remove(VoiceCommand.STOP, keyOf(AR, "اطلع"));
        String stored = editor.stored();

        VoiceWordsEditor reopened = reopen(AR, stored);
        assertEquals(stored, reopened.stored());
        assertEquals(shown(editor, VoiceCommand.SUBSCRIBE), shown(reopened, VoiceCommand.SUBSCRIBE));
        assertEquals(shown(editor, VoiceCommand.STOP), shown(reopened, VoiceCommand.STOP));
        assertEquals(keys(editor, VoiceCommand.STOP), keys(reopened, VoiceCommand.STOP));
    }

    @Test
    public void openingAndClosingStoresNothing() {
        VoiceWordsEditor editor = VoiceWordsEditor.open(AR, null);
        assertFalse(editor.dirty());
        assertEquals("no change, nothing to write", 1, editor.builds());
        // Reading the try-it line and the chips does not build a table either.
        editor.read("كمل", true);
        editor.read("كمل", true);
        editor.read("ك", true);
        editor.read("كم", true);
        shown(editor, VoiceCommand.NEXT);
        assertEquals(1, editor.builds());
        assertFalse(editor.dirty());
    }

    @Test
    public void damagedStorageFallsBackToTheBuiltInWordsWithoutThrowing() {
        String[] damaged = {
                null, "", "not a table at all", "cooper-voice-words v99\nPAUSE=+x",
                "cooper-voice-words v1\nlanguage=ar-EG\nPAUSE=\u0000\u0001",
                "cooper-voice-words v1\nlanguage=ar-EG\nNONSENSE=+x\nPAUSE=+",
        };
        for (String stored : damaged) {
            VoiceWordsEditor editor = reopen(AR, stored);
            assertFalse("damaged storage is not a change: " + stored, editor.dirty());
            assertEquals(shown(VoiceWordsEditor.open(AR, null), VoiceCommand.PAUSE),
                    shown(editor, VoiceCommand.PAUSE));
            assertEquals(VoiceCommand.PAUSE, editor.read("وقف", true).getCommand());
        }
    }

    // 10. builds -------------------------------------------------------------------------------

    @Test
    public void oneTableBuildPerOpenAndPerEditAndNonePerKeystroke() {
        VoiceWordsEditor editor = VoiceWordsEditor.open(EN, null);
        assertEquals(1, editor.builds());

        // Typing a word into the add field and reading the try-it line on every keystroke:
        String typed = "once more";
        for (int i = 1; i <= typed.length(); i++) {
            editor.read(typed.substring(0, i), true);
        }
        assertEquals("no build per keystroke", 1, editor.builds());

        assertEquals(VoiceWordsEditor.Kind.ADDED, editor.add(VoiceCommand.REPEAT, typed).kind());
        assertEquals("one build for the edit", 2, editor.builds());

        assertTrue(editor.remove(VoiceCommand.REPEAT, keyOf(EN, typed)));
        assertEquals("one build for the removal", 3, editor.builds());
        // The row is back to our words, so it is not a stored row any more and there is
        // nothing left for a reset to do.
        assertFalse(editor.canReset(VoiceCommand.REPEAT));
        assertFalse(editor.resetAll());
        assertEquals("and a reset with nothing to reset builds nothing", 3, editor.builds());
    }

    // 11. editing a chip in place ---------------------------------------------------------------

    @Test
    public void aChipIsEditedInPlaceAsOneChange() {
        VoiceWordsEditor editor = VoiceWordsEditor.open(AR, null);
        int builds = editor.builds();
        String old = keyOf(AR, "عشوائي");
        assertEquals(VoiceWordsEditor.Kind.ADDED, editor.replace(VoiceCommand.SHUFFLE, old, "اخلطهم").kind());
        assertEquals(builds + 1, editor.builds());
        assertFalse(shown(editor, VoiceCommand.SHUFFLE).contains("عشوائي"));
        assertTrue(shown(editor, VoiceCommand.SHUFFLE).contains("اخلطهم"));
        assertEquals(VoiceCommand.SHUFFLE, editor.read("اخلطهم", true).getCommand());

        VoiceWordsEditor reopened = reopen(AR, editor.stored());
        assertTrue(shown(reopened, VoiceCommand.SHUFFLE).contains("اخلطهم"));
    }

    @Test
    public void editingAChipOntoAWordAnotherCommandOwnsLeavesTheRowAsItWas() {
        VoiceWordsEditor editor = VoiceWordsEditor.open(AR, null);
        List<String> before = shown(editor, VoiceCommand.PAUSE);
        String stored = editor.stored();
        VoiceWordsEditor.Outcome outcome = editor.replace(VoiceCommand.PAUSE, keyOf(AR, "وقف"),
                shown(editor, VoiceCommand.NEXT).get(0));
        assertEquals(VoiceWordsEditor.Kind.COLLIDED, outcome.kind());
        assertEquals(VoiceCommand.NEXT, outcome.collision().getClaimed());
        assertEquals(before, shown(editor, VoiceCommand.PAUSE));
        assertEquals(stored, editor.stored());
        assertFalse(editor.dirty());
    }

    @Test
    public void editingAChipToOneOfItsOwnWordsChangesNothing() {
        VoiceWordsEditor editor = VoiceWordsEditor.open(EN, null);
        int builds = editor.builds();
        assertEquals(VoiceWordsEditor.Kind.NOTHING,
                editor.replace(VoiceCommand.PAUSE, keyOf(EN, "pause"), "Pause").kind());
        assertEquals(builds, editor.builds());
        assertFalse(editor.dirty());
    }
}
