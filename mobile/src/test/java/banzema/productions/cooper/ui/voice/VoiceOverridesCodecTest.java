/*
 * COOPER(voice): new for the voice search port. The words as text: what the settings screen
 * writes to a preference, and what comes back from it.
 */
package banzema.productions.cooper.ui.voice;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Collections;

import org.junit.Test;

/**
 * The stored words survive a round trip, and a preference that cannot be read costs the user
 * their own words, never the sheet.
 */
public class VoiceOverridesCodecTest {

    private static final String ARABIC = "ar-EG";
    private static final String ENGLISH = "en-US";

    @Test
    public void theWordsWrittenComeBackTheSame() {
        VoiceOverrides stored = VoiceOverrides.none(ARABIC)
                .replaced(VoiceCommand.SUBSCRIBE, "اشتركلي")
                .added(VoiceCommand.LIKE, "حبها", "قلبي")
                .added(VoiceCommand.PAUSE, "استنى شوية");

        String text = VoiceOverridesCodec.encode(stored);
        VoiceOverrides read = VoiceOverridesCodec.decode(text, ARABIC);

        assertEquals(stored, read);
        assertEquals(ARABIC, read.language());
        assertEquals(stored.asMap().keySet(), read.asMap().keySet());
        assertEquals(stored.row(VoiceCommand.SUBSCRIBE).getRemoved(),
                read.row(VoiceCommand.SUBSCRIBE).getRemoved());
        // And the reading is the same one the user had before it was written down.
        assertEquals(VoiceControls.of(ARABIC, stored), VoiceControls.of(ARABIC, read));
        assertTrue(text.startsWith(VoiceOverridesCodec.HEADER));
    }

    @Test
    public void aRowLeftOnOurWordsIsStillARow() {
        // The user opened the row and changed nothing: that is not the same as never having
        // opened it, and it has to survive being written down.
        VoiceOverrides touched = VoiceOverrides.none(ENGLISH).with(VoiceCommand.PAUSE,
                VoiceOverrides.Row.of(Collections.<String>emptyList(), Collections.<String>emptyList()));
        VoiceOverrides read = VoiceOverridesCodec.decode(VoiceOverridesCodec.encode(touched), ENGLISH);
        assertTrue(read.has(VoiceCommand.PAUSE));
        assertTrue(read.row(VoiceCommand.PAUSE).isEmpty());
        assertFalse(VoiceOverrides.none(ENGLISH).has(VoiceCommand.PAUSE));
        assertFalse(touched.equals(VoiceOverrides.none(ENGLISH)));
        // It reads as our words either way, which is the point of keeping it apart.
        assertEquals(VoiceControls.of(ENGLISH, VoiceOverrides.none(ENGLISH)),
                VoiceControls.of(ENGLISH, read));
    }

    @Test
    public void aTableFromTheOtherLanguageIsNotRead() {
        VoiceOverrides arabic = VoiceOverrides.none(ARABIC).added(VoiceCommand.SUBSCRIBE, "اشتركلي");
        String text = VoiceOverridesCodec.encode(arabic);
        // Handed to the English table by mistake: nothing is taken from it.
        assertEquals(VoiceOverrides.none(ENGLISH), VoiceOverridesCodec.decode(text, ENGLISH));
        assertEquals(0, VoiceOverridesCodec.decode(text, ENGLISH).size());
        assertEquals(arabic, VoiceOverridesCodec.decode(text, ARABIC));
    }

    @Test
    public void corruptInputGivesOurWordsBackWithoutThrowing() {
        String[] corrupt = {
                null,
                "",
                "   ",
                "not a table at all",
                "cooper-voice-words v2\nlike=+love it\n",
                "cooper-voice-words\nlike=+love it\n",
                VoiceOverridesCodec.HEADER,
                VoiceOverridesCodec.HEADER + "\nlike\n",
                VoiceOverridesCodec.HEADER + "\n=bob\n",
                VoiceOverridesCodec.HEADER + "\nlike=+love it",
                VoiceOverridesCodec.HEADER + "\r\nlike=+love it\r\n",
        };
        for (String stored : corrupt) {
            VoiceOverrides read = VoiceOverridesCodec.decode(stored, ENGLISH);
            assertEquals(String.valueOf(stored), ENGLISH, read.language());
            if (stored != null && stored.trim().endsWith("love it") && stored.contains("v1")) {
                // The last two are a table without a trailing newline and one written on Windows:
                // both are read, and only the words are kept.
                assertEquals(VoiceOverrides.none(ENGLISH).added(VoiceCommand.LIKE, "love it"), read);
            } else {
                assertEquals(String.valueOf(stored), 0, read.size());
            }
        }
        // A row with nothing in it is a row, not a corrupt line.
        VoiceOverrides empty = VoiceOverridesCodec.decode(VoiceOverridesCodec.HEADER + "\nlike=+\n", ENGLISH);
        assertTrue(empty.has(VoiceCommand.LIKE));
        assertTrue(empty.row(VoiceCommand.LIKE).isEmpty());
    }

    @Test
    public void aCommandThisBuildDoesNotHaveIsIgnored() {
        String text = VoiceOverridesCodec.HEADER + "\nlanguage=en-US\nlike=+love it\nvoice_search=+old\n"
                + "shuffle=+mix it\n";
        VoiceOverrides read = VoiceOverridesCodec.decode(text, ENGLISH);
        assertEquals(2, read.size());
        assertNull(read.row(null));
        assertFalse(read.asMap().keySet().contains(null));
        assertEquals(VoiceOverrides.none(ENGLISH).added(VoiceCommand.LIKE, "love it")
                .added(VoiceCommand.SHUFFLE, "mix it"), read);
        assertTrue(read.has(VoiceCommand.LIKE));
        assertTrue(read.has(VoiceCommand.SHUFFLE));
    }

    @Test
    public void aWordWithoutItsMarkIsStillTheUsersWord() {
        // Hand-written or from an older build: no mark, read as one of theirs.
        VoiceOverrides read = VoiceOverridesCodec.decode(
                VoiceOverridesCodec.HEADER + "\nlike=love it, +really love it\n", ENGLISH);
        assertEquals(2, read.row(VoiceCommand.LIKE).getWords().size());
        assertEquals("love it", read.row(VoiceCommand.LIKE).getWords().get(0));
        assertEquals("really love it", read.row(VoiceCommand.LIKE).getWords().get(1));
        assertEquals(VoiceAsk.of(VoiceCommand.LIKE),
                VoiceWords.of("love it", ENGLISH, true, VoiceControls.of(ENGLISH, read)));
    }
}
