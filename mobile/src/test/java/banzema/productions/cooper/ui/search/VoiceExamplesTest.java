package banzema.productions.cooper.ui.search;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.content.Context;
import android.content.res.Configuration;

import androidx.annotation.NonNull;

import khaled.banzema.productions.cooper.R;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;
import org.robolectric.annotation.LooperMode;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import banzema.productions.cooper.ui.voice.VoiceAsk;
import banzema.productions.cooper.ui.voice.VoiceCommand;
import banzema.productions.cooper.ui.voice.VoiceWords;

/**
 * COOPER(voice): the three commands the card advertises must be commands the parser understands.
 *
 * <p>The card's examples are one string; if someone edits it, this reads the real string from
 * resources and asks the signed parser what each phrase means while a video plays. A phrase that
 * comes back as a search is a phrase the sheet is promising and the app cannot do - which is how
 * the Arabic "pause" miss got through the first time.</p>
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, manifest = Config.NONE, application = Application.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@LooperMode(LooperMode.Mode.PAUSED)
public class VoiceExamplesTest {

    private static final char BULLET = '\u2022';

    @Test
    public void theEnglishExamplesAreCommands() {
        assertExamplesAreCommands("en");
    }

    @Test
    public void theArabicExamplesAreCommands() {
        assertExamplesAreCommands("ar");
    }

    private void assertExamplesAreCommands(@NonNull String language) {
        Context context = inLanguage(language);
        String examples = context.getString(R.string.mobile_listen_examples);
        List<String> phrases = phrases(examples);
        assertEquals("the card advertises three commands, was " + phrases, 3, phrases.size());
        for (String phrase : phrases) {
            VoiceAsk ask = VoiceWords.of(phrase, language, true);
            assertNotNull("the parser must know \"" + phrase + "\"", ask);
            assertNotEquals("\"" + phrase + "\" is on the card but parses as a search",
                    VoiceCommand.SEARCH, ask.getCommand());
            assertTrue("\"" + phrase + "\" must be a command, not a failure",
                    ask.getCommand() != null);
        }
    }

    /** The card's own line, split on its bullets, with the quotes and spacing taken off. */
    private static List<String> phrases(String examples) {
        List<String> phrases = new ArrayList<>();
        for (String part : examples.split(String.valueOf(BULLET))) {
            String phrase = part.trim()
                    .replace("\u201c", "").replace("\u201d", "")
                    .replace("\u00ab", "").replace("\u00bb", "")
                    .replace("\"", "")
                    .trim();
            if (!phrase.isEmpty()) {
                phrases.add(phrase);
            }
        }
        return phrases;
    }

    private static Context inLanguage(String language) {
        Application app = RuntimeEnvironment.getApplication();
        Configuration configuration = new Configuration(app.getResources().getConfiguration());
        configuration.setLocale(new Locale(language));
        return app.createConfigurationContext(configuration);
    }
}
