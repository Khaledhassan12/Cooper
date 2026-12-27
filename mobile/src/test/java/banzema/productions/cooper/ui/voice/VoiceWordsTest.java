/*
 * Ported from 1-play (https://github.com/xskysharma/1-play),
 * app/src/test/java/com/streamtube/app/VoiceWordsTest.kt, Copyright (C) Aakash Sharma,
 * licensed under the GNU GPL v3.
 * Modified 2026-12-27 for Cooper: 1-play's cases are kept as they were, then the same rules run
 * again in Egyptian Arabic, the commands Cooper added are covered, and the cap, the padding and
 * the spelling a recognizer returns are written out instead of being implied.
 */
package banzema.productions.cooper.ui.voice;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/**
 * The rules the reading follows, the same in both languages.
 *
 * <p>COOPER(voice): new for the voice search port. Every case here is a phrase someone would say
 * to the phone, not a shape the parser happens to accept.</p>
 */
public class VoiceWordsTest {

    private static VoiceAsk ask(String said) {
        return VoiceWords.of(said, "en-US", false);
    }

    private static VoiceAsk ask(String said, boolean playing) {
        return VoiceWords.of(said, "en-US", playing);
    }

    private static VoiceAsk askInArabic(String said) {
        return VoiceWords.of(said, "ar-EG", false);
    }

    private static VoiceAsk askInArabic(String said, boolean playing) {
        return VoiceWords.of(said, "ar-EG", playing);
    }

    @Test
    public void controlsNeedAVideo() {
        assertEquals(VoiceAsk.of(VoiceCommand.PAUSE), ask("Pause.", true));
        assertEquals(VoiceAsk.of(VoiceCommand.NEXT), ask("please play the next video", true));
        assertEquals(VoiceAsk.of(VoiceCommand.RESUME), ask("play", true));
        assertEquals(VoiceAsk.of(VoiceCommand.STOP), ask("Stop the video please", true));
        // With nothing playing the same words are a search: 1-play's rule, kept on purpose.
        assertEquals(VoiceAsk.search("Pause"), ask("Pause."));
        assertEquals(VoiceAsk.search("next"), ask("next"));
    }

    @Test
    public void skipping() {
        assertEquals(VoiceAsk.skip(30), ask("Skip forward 30 seconds", true));
        assertEquals(VoiceAsk.skip(-10), ask("go back ten seconds", true));
        assertEquals(VoiceAsk.skip(120), ask("jump 2 minutes ahead", true));
    }

    @Test
    public void pages() {
        assertEquals(VoiceAsk.open(VoiceAsk.Page.DOWNLOADS), ask("Open downloads"));
        assertEquals(VoiceAsk.open(VoiceAsk.Page.DOWNLOADS), ask("Open townloads"));
        assertEquals(VoiceAsk.open(VoiceAsk.Page.DOWNLOADS), ask("Open Town Loads"));
        assertEquals(VoiceAsk.open(VoiceAsk.Page.HISTORY), ask("show watch history"));
        assertEquals(VoiceAsk.open(VoiceAsk.Page.HISTORY), ask("show my history"));
        assertEquals(VoiceAsk.open(VoiceAsk.Page.SUBSCRIPTIONS), ask("Go to subscriptions."));
        // A page name alone stays a search, and so does a phrase that only starts like one.
        assertEquals(VoiceAsk.search("history of Rome"), ask("history of Rome"));
        assertEquals(VoiceAsk.search("open mic night"), ask("open mic night"));
    }

    @Test
    public void findingAndPlaying() {
        assertEquals(VoiceAsk.play("Lo-Fi beats"), ask("Play Lo-Fi beats"));
        assertEquals(VoiceAsk.play("Coldplay Yellow"), ask("Hey, play Coldplay Yellow please"));
        assertEquals(VoiceAsk.search("cat videos"), ask("search for cat videos"));
        assertEquals(VoiceAsk.search("how to play chess"), ask("how to play chess"));
        assertEquals(VoiceAsk.search("अरिजीत सिंह"), ask("अरिजीत सिंह।"));
        assertNull(ask(" . "));
        // Nothing but the padding is nothing to act on.
        assertNull(ask("please"));
    }

    @Test
    public void theCountStopsAtTenMinutes() {
        assertEquals(VoiceAsk.skip(600), ask("jump 900 seconds ahead", true));
        assertEquals(VoiceAsk.skip(-600), ask("go back 1200 seconds", true));
        // 1-play caps the count and then turns it into seconds, so minutes are not capped at ten.
        assertEquals(VoiceAsk.skip(1200), ask("jump 20 minutes ahead", true));
        assertEquals(VoiceAsk.skip(60), ask("skip forward a minute", true));
    }

    @Test
    public void theCommandsCooperAddedNeedAVideoToo() {
        assertEquals(VoiceAsk.of(VoiceCommand.SUBSCRIBE), ask("subscribe", true));
        assertEquals(VoiceAsk.of(VoiceCommand.LIKE), ask("like this video", true));
        assertEquals(VoiceAsk.of(VoiceCommand.DOWNLOAD), ask("download this video", true));
        assertEquals(VoiceAsk.of(VoiceCommand.SHOW_PLAYER), ask("show the player", true));
        assertEquals(VoiceAsk.of(VoiceCommand.REPEAT), ask("repeat", true));
        assertEquals(VoiceAsk.of(VoiceCommand.SHUFFLE), ask("shuffle", true));
        assertEquals(VoiceAsk.search("subscribe"), ask("subscribe"));
        assertEquals(VoiceAsk.search("download this video"), ask("download this video"));
    }

    @Test
    public void arabicControls() {
        assertEquals(VoiceAsk.of(VoiceCommand.PAUSE), askInArabic("وقف", true));
        assertEquals(VoiceAsk.of(VoiceCommand.PAUSE), askInArabic("لو سمحت وقف", true));
        assertEquals(VoiceAsk.of(VoiceCommand.RESUME), askInArabic("كمل", true));
        assertEquals(VoiceAsk.of(VoiceCommand.NEXT), askInArabic("اللي بعده", true));
        assertEquals(VoiceAsk.of(VoiceCommand.PREVIOUS), askInArabic("اللي فات", true));
        assertEquals(VoiceAsk.of(VoiceCommand.STOP), askInArabic("اقفل الفيديو", true));
        assertEquals(VoiceAsk.of(VoiceCommand.SUBSCRIBE), askInArabic("اشترك في القناة", true));
        // The recognizer may return a final ه where the word has a ة; it is the same word.
        assertEquals(VoiceAsk.of(VoiceCommand.SUBSCRIBE), askInArabic("اشترك في القناه", true));
        assertEquals(VoiceAsk.of(VoiceCommand.LIKE), askInArabic("اعمل لايك", true));
        assertEquals(VoiceAsk.of(VoiceCommand.DOWNLOAD), askInArabic("نزل الفيديو", true));
        assertEquals(VoiceAsk.of(VoiceCommand.REPEAT), askInArabic("كرر", true));
        assertEquals(VoiceAsk.of(VoiceCommand.SHUFFLE), askInArabic("عشوائي", true));
        assertEquals(VoiceAsk.of(VoiceCommand.PAUSE), askInArabic("ممكن توقف", true));
        assertEquals(VoiceAsk.of(VoiceCommand.SHOW_PLAYER), askInArabic("رجع الفيديو", true));
        assertEquals(VoiceAsk.of(VoiceCommand.PAUSE), askInArabic("وقف شوية", true));
        assertEquals(VoiceAsk.of(VoiceCommand.NEXT), askInArabic("اللي جاي", true));
        assertEquals(VoiceAsk.of(VoiceCommand.DOWNLOAD), askInArabic("نزل", true));
        assertEquals(VoiceAsk.of(VoiceCommand.DOWNLOAD), askInArabic("حمل", true));
        assertEquals(VoiceAsk.of(VoiceCommand.NEXT), askInArabic("اللي بعدو", true));
        assertEquals(VoiceAsk.of(VoiceCommand.NEXT), askInArabic("اللي بعد كدا", true));
        assertEquals(VoiceAsk.of(VoiceCommand.NEXT), askInArabic("بعده", true));
        assertEquals(VoiceAsk.of(VoiceCommand.NEXT), askInArabic("الفيديو اللي بعده", true));
        assertEquals(VoiceAsk.of(VoiceCommand.PREVIOUS), askInArabic("اللي قبل كده", true));
        assertEquals(VoiceAsk.of(VoiceCommand.PREVIOUS), askInArabic("رجع", true));
        assertEquals(VoiceAsk.of(VoiceCommand.SUBSCRIBE), askInArabic("سبسكرايب", true));
        assertEquals(VoiceAsk.of(VoiceCommand.SUBSCRIBE), askInArabic("اعمل سبسكرايب", true));
        assertEquals(VoiceAsk.of(VoiceCommand.SHOW_PLAYER), askInArabic("رجعني للفيديو", true));
        assertEquals(VoiceAsk.of(VoiceCommand.REPEAT), askInArabic("كررها", true));
        assertEquals(VoiceAsk.of(VoiceCommand.SHUFFLE), askInArabic("راندوم", true));
        // Nothing playing: the same words are a search, exactly as in English.
        assertEquals(VoiceAsk.search("وقف"), askInArabic("وقف"));
    }

    @Test
    public void arabicSkipping() {
        // Arabic-Indic digits are what the recognizer returns, and the words for a number work too.
        assertEquals(VoiceAsk.skip(30), askInArabic("قدم ٣٠ ثانية", true));
        assertEquals(VoiceAsk.skip(-10), askInArabic("رجع ١٠ ثواني", true));
        assertEquals(VoiceAsk.skip(30), askInArabic("٣٠ ثانية قدام", true));
        assertEquals(VoiceAsk.skip(-120), askInArabic("ارجع دقيقتين", true));
        assertEquals(VoiceAsk.skip(60), askInArabic("قدم دقيقة", true));
        assertEquals(VoiceAsk.skip(120), askInArabic("قدم دقيقتين", true));
        assertEquals(VoiceAsk.skip(-30), askInArabic("رجع تلاتين ثانية", true));
        assertEquals(VoiceAsk.skip(600), askInArabic("قدم ٩٠٠ ثانية", true));
        // "دقايق" is minutes as much as "دقيقة" is, and the dual carries its own two.
        assertEquals(VoiceAsk.skip(-300), askInArabic("رجع ٥ دقايق", true));
        assertEquals(VoiceAsk.skip(60), askInArabic("دقيقة قدام", true));
        assertEquals(VoiceAsk.skip(-60), askInArabic("دقيقة لورا", true));
    }

    @Test
    public void arabicPages() {
        assertEquals(VoiceAsk.open(VoiceAsk.Page.DOWNLOADS), askInArabic("افتح التحميلات"));
        assertEquals(VoiceAsk.open(VoiceAsk.Page.DOWNLOADS), askInArabic("روح على التنزيلات"));
        // One letter missing, the way a recognizer drops one.
        assertEquals(VoiceAsk.open(VoiceAsk.Page.DOWNLOADS), askInArabic("افتح التنزيلت"));
        assertEquals(VoiceAsk.open(VoiceAsk.Page.SETTINGS), askInArabic("افتح الإعدادات"));
        // The same word without its hamza is the same word.
        assertEquals(VoiceAsk.open(VoiceAsk.Page.SETTINGS), askInArabic("وريني الاعدادات"));
        assertEquals(VoiceAsk.open(VoiceAsk.Page.HISTORY), askInArabic("افتح سجل المشاهدة"));
        assertEquals(VoiceAsk.open(VoiceAsk.Page.SUBSCRIPTIONS), askInArabic("خدني على الاشتراكات"));
        assertEquals(VoiceAsk.open(VoiceAsk.Page.LIBRARY), askInArabic("ممكن تفتح المكتبة"));
        assertEquals(VoiceAsk.open(VoiceAsk.Page.SHORTS), askInArabic("افتح الشورتس"));
        assertEquals(VoiceAsk.open(VoiceAsk.Page.HOME), askInArabic("افتح الرئيسية"));
        // The ways a person actually asks for a page: "open for me", "go to the", "look at the".
        assertEquals(VoiceAsk.open(VoiceAsk.Page.DOWNLOADS), askInArabic("افتحلي التحميلات"));
        assertEquals(VoiceAsk.open(VoiceAsk.Page.DOWNLOADS), askInArabic("روح للتحميلات"));
        assertEquals(VoiceAsk.open(VoiceAsk.Page.HISTORY), askInArabic("بص على السجل"));
        // The recognizer writes these spaced as often as joined, and both have to be a verb.
        assertEquals(VoiceAsk.open(VoiceAsk.Page.DOWNLOADS), askInArabic("افتح لي التحميلات"));
        assertEquals(VoiceAsk.open(VoiceAsk.Page.HISTORY), askInArabic("وديني على السجل"));
        // A page name alone is a search here too.
        assertEquals(VoiceAsk.search("التحميلات"), askInArabic("التحميلات"));
        assertEquals(VoiceAsk.search("سجل الرومان"), askInArabic("سجل الرومان"));
    }

    @Test
    public void arabicFindingAndPlaying() {
        assertEquals(VoiceAsk.play("كات فيديو"), askInArabic("شغل كات فيديو"));
        // The padding goes, the words come back spelled the way they were said.
        assertEquals(VoiceAsk.play("أغاني هادية"), askInArabic("يا اسطى شغل أغاني هادية"));
        assertEquals(VoiceAsk.search("قطط"), askInArabic("دور على قطط"));
        assertEquals(VoiceAsk.search("قطط"), askInArabic("ابحث عن قطط"));
        assertEquals(VoiceAsk.search("كات فيديو"), askInArabic("دور كات فيديو"));
        assertEquals(VoiceAsk.search("إزاي أتعلم شطرنج"), askInArabic("إزاي أتعلم شطرنج"));
        assertNull(askInArabic(" . "));
        assertNull(askInArabic("لو سمحت"));
    }

    @Test
    public void theLanguagePicksTheWords() {
        // Each language is read in its own words; a command from the other one is just something to search for.
        assertEquals(VoiceAsk.search("Pause"), VoiceWords.of("Pause", "ar-EG", true));
        assertEquals(VoiceAsk.search("وقف"), VoiceWords.of("وقف", "en-US", true));
        assertEquals(VoiceAsk.of(VoiceCommand.PAUSE), VoiceWords.of("Pause", null, true));
        assertEquals(VoiceAsk.of(VoiceCommand.PAUSE), VoiceWords.of("وقف", "ar", true));
        assertEquals(VoiceAsk.of(VoiceCommand.PAUSE), VoiceWords.of("وقف", "ar-EG", true));
    }
    @Test
    public void theWordsAreKeptWhenNothingElseMatches() {
        // Padding is only eaten when a command was found: these are titles, not greetings.
        assertEquals(VoiceAsk.search("hey jude"), ask("hey jude"));
        assertEquals(VoiceAsk.search("ok computer"), ask("ok computer"));
        assertEquals(VoiceAsk.search("please please me"), ask("please please me"));
        assertEquals(VoiceAsk.search("can you feel the love tonight"), ask("can you feel the love tonight"));
        assertEquals(VoiceAsk.search("يا اسطى كات فيديو"), askInArabic("يا اسطى كات فيديو"));
    }

    @Test
    public void theSpellingARecognizerReturnsStillReads() {
        // Hamza, shadda, tatweel and alef maqsura: the same words come back spelled differently.
        assertEquals(VoiceAsk.of(VoiceCommand.LIKE), askInArabic("أعمل لايك", true));
        assertEquals(VoiceAsk.of(VoiceCommand.DOWNLOAD), askInArabic("نزّل الفيديو", true));
        assertEquals(VoiceAsk.of(VoiceCommand.PAUSE), askInArabic("وقــف", true));
        assertEquals(VoiceAsk.open(VoiceAsk.Page.HISTORY), askInArabic("روح علي السجل"));
        assertEquals(VoiceAsk.skip(30), askInArabic("تقدم ٣٠ ثانية", true));
    }
}
