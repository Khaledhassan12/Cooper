/*
 * Ported from 1-play (https://github.com/xskysharma/1-play),
 * app/src/main/java/com/streamtube/app/ui/voice/VoiceWords.kt, Copyright (C) Aakash Sharma,
 * licensed under the GNU GPL v3.
 * Modified 2026-12-27 for Cooper: Java instead of Kotlin; the words live in one table per
 * language and the caller says which language was heard, so Egyptian Arabic reads as well as
 * English; Arabic spelling is made even before anything is matched; the commands grew from nine
 * to fifteen; and a sentence that matched no command keeps the words it was said with.
 */
package banzema.productions.cooper.ui.voice;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads what the speech recognizer heard and says what it asked for.
 *
 * <p>The order of the checks is 1-play's, and it is what makes a phrase behave: the words that act
 * on a video first and only while something plays, then a page behind an open verb, then a search
 * verb, then "play", then the bare words as a search. So "next" over a silent screen is a search
 * for "next", "open downloads" is a page, and "open mic night" is a search.</p>
 *
 * <p>A page name is allowed one wrong letter, because a recognizer drops or adds one: "Open
 * townloads" opens Downloads. Arabic is compared after its own tidy-up, so a missing hamza, a
 * final {@code ة} heard as {@code ه} or a {@code ال} that was or was not there still matches the
 * same page.</p>
 *
 * <p>Nothing here touches Android: the sheet passes the recognizer's language tag in, and a
 * language that is not Arabic is read with the English words.</p>
 *
 * <p>COOPER(voice): new for the voice search port. This is the half that reads what was
 * said; it has no Android in it, so it runs as a plain unit test.</p>
 */
public final class VoiceWords {

    private VoiceWords() {
    }

    /**
     * Reads what was said with the built-in words.
     *
     * @param said     what the recognizer heard
     * @param language the recognizer's language tag, such as "ar-EG"; anything that does not start
     *                 with "ar" is read as English, and so is a null
     * @param playing  whether a video is playing, which is what lets the video's own words count
     * @return what was asked for, or null when nothing was said
     */
    public static VoiceAsk of(String said, String language, boolean playing) {
        return of(said, language, playing, VoiceControls.defaults(language));
    }

    /**
     * The same, with the words the user has of their own.
     *
     * <p>Only the control phrases come from {@code controls}: the verbs, the pages, the skip
     * grammar and the rule that a video's own words need a video playing are this class's, and
     * stay as they are. Controls built for the other language are not read here, so a word the
     * user gave the Arabic table never answers to an English reading.</p>
     *
     * @param controls the words that count, built once for this recognition; null reads the
     *                 built-in words
     * @return what was asked for, or null when nothing was said
     */
    public static VoiceAsk of(String said, String language, boolean playing, VoiceControls controls) {
        if (said == null) {
            return null;
        }
        return tongue(language).ask(said, playing, heard(controls, language));
    }

    /** The words to read with: another language's table is not this reading's to use. */
    private static VoiceControls heard(VoiceControls controls, String language) {
        if (controls == null || isArabic(controls.language()) != isArabic(language)) {
            return VoiceControls.defaults(language);
        }
        return controls;
    }

    /** Whether a recognizer tag is Arabic; anything else, including null, is read as English. */
    static boolean isArabic(String language) {
        return language != null && language.toLowerCase(Locale.ROOT).startsWith("ar");
    }

    private static Tongue tongue(String language) {
        return isArabic(language) ? Arabic.INSTANCE : English.INSTANCE;
    }

    /**
     * A phrase the way this language's parser compares it: one case, one space, no punctuation
     * around it, and this language's letters made even. The same word said or typed two ways
     * comes out the same, which is what makes "اشترك" and "إشترك" one word.
     */
    static String normalise(String phrase, String language) {
        if (phrase == null) {
            return "";
        }
        return tongue(language).flat(Tongue.tidy(trimPunctuation(phrase)));
    }

    /**
     * The built-in words per command, in the order this class declares them, spelled the way the
     * table spells them.
     *
     * <p>This is the only place they live. A screen keeps a difference from this table, never a
     * copy of it, and shows these words to say what our own are, so a word added, renamed or
     * respelled here reaches everyone who did not change it. The words are shown as written -
     * "اشترك في القناة", not the evened-out form the matching uses - because the screen would
     * otherwise need a spelling table of its own, and that table would drift silently.</p>
     *
     * <p>What the reading matches is these words through {@link #normalise}; the two lists are the
     * same length and the same order.</p>
     */
    public static Map<VoiceCommand, List<String>> builtIn(String language) {
        Map<VoiceCommand, List<String>> words = new LinkedHashMap<VoiceCommand, List<String>>();
        for (VoiceCommand command : VoiceCommand.values()) {
            words.put(command, new ArrayList<String>());
        }
        Tongue tongue = tongue(language);
        for (Map.Entry<String, VoiceCommand> phrase : tongue.builtIn().entrySet()) {
            words.get(phrase.getValue()).add(tongue.asWritten(phrase.getKey()));
        }
        return words;
    }

    /** One language's words, and the reading every language shares. */
    private abstract static class Tongue {

        /**
         * The sentence with this language's letters made even, for matching only.
         *
         * <p>It always has the same words in the same places as the sentence it came from, which
         * is what lets a verb found here be taken off the spoken words by counting words.</p>
         */
        abstract String flat(String plain);

        /**
         * The exact phrases that act on the video, keyed by their {@link #flat} form.
         *
         * <p>The table a reading starts from; a reading uses the {@link VoiceControls} it was
         * given instead, so the user's own words can take its place.</p>
         */
        abstract Map<String, VoiceCommand> builtIn();

        /** The words that start a page, longest first, in {@link #flat} form. */
        abstract String[] openVerbs();

        /** The words that start a search, longest first, in {@link #flat} form. */
        abstract String[] searchVerbs();

        /** The words that start a play, longest first, in {@link #flat} form. */
        abstract String[] playVerbs();

        /** The words people put in front of a command to be polite, in {@link #flat} form. */
        abstract String[] leads();

        /** The same, after the command. */
        abstract String[] trails();

        /** A "forward 30 seconds" phrase read off the {@link #flat} form, or null. */
        abstract VoiceAsk skip(String flat);

        /**
         * A word as the table writes it, for a screen to show. The same as the form that is
         * matched when the language does not respell anything, which English does not.
         */
        String asWritten(String flat) {
            return flat;
        }

        /** The page a name means, or null when it means none of them. */
        abstract VoiceAsk.Page page(String name);

        /** Drops what a word carries in front of it before two page names are compared. */
        String bare(String word) {
            return word;
        }

        VoiceAsk ask(String said, boolean playing, VoiceControls controls) {
            String words = trimPunctuation(said);
            if (words.isEmpty()) {
                return null;
            }
            String plain = stripPolite(tidy(words));
            if (plain.isEmpty()) {
                return null;
            }
            String flat = flat(plain);
            if (playing) {
                VoiceCommand control = controls.commandFor(flat);
                if (control != null) {
                    return VoiceAsk.of(control);
                }
                VoiceAsk skip = skip(flat);
                if (skip != null) {
                    return skip;
                }
            }
            String pageName = after(flat, plain, openVerbs());
            if (pageName != null) {
                VoiceAsk.Page page = page(pageName);
                if (page != null) {
                    return VoiceAsk.open(page);
                }
            }
            String found = after(flat, plain, searchVerbs());
            if (found != null) {
                return VoiceAsk.search(restore(words, found));
            }
            String toPlay = after(flat, plain, playVerbs());
            if (toPlay != null) {
                return VoiceAsk.play(restore(words, toPlay));
            }
            // Nothing matched, so the padding was part of what they said: "hey jude" and "ok
            // computer" are titles, not a greeting and a request. Only a command eats its padding.
            return VoiceAsk.search(words);
        }

        /** One case, one space, and no comma left between the words: "Hey, play" reads as "hey play". */
        static String tidy(String said) {
            String text = said.toLowerCase(Locale.ROOT);
            StringBuilder out = new StringBuilder(text.length());
            boolean space = false;
            for (int i = 0; i < text.length(); i++) {
                char c = text.charAt(i);
                if (Character.isWhitespace(c) || c == ',' || c == '\u060c' || c == ';' || c == '\u061b') {
                    space = out.length() > 0;
                } else {
                    if (space) {
                        out.append(' ');
                        space = false;
                    }
                    out.append(c);
                }
            }
            return out.toString();
        }

        /** Takes the padding off both ends: "please play it for me" is "play it". */
        String stripPolite(String plain) {
            String text = plain;
            boolean again = true;
            while (again) {
                again = false;
                for (String lead : leads()) {
                    String flat = flat(text);
                    if (flat.equals(lead)) {
                        return "";
                    }
                    if (flat.startsWith(lead + " ")) {
                        text = dropFirstWords(text, wordCount(lead));
                        again = true;
                        break;
                    }
                }
            }
            again = true;
            while (again) {
                again = false;
                for (String trail : trails()) {
                    String flat = flat(text);
                    if (flat.equals(trail)) {
                        return "";
                    }
                    if (flat.endsWith(" " + trail)) {
                        text = dropLastWords(text, wordCount(trail));
                        again = true;
                        break;
                    }
                }
            }
            return text;
        }

        /**
         * The same word but for one letter, as in "townloads" or a misheard "town loads".
         *
         * <p>1-play's rule kept as it was: two names match when, once their common start and end
         * are taken off, at most one letter is left over on each side.</p>
         */
        boolean near(String heard, String name) {
            String said = bare(flat(heard)).replace(" ", "");
            String word = bare(flat(name)).replace(" ", "");
            int start = commonStart(said, word);
            int end = commonEnd(said.substring(start), word.substring(start));
            return said.length() - start - end <= 1 && word.length() - start - end <= 1;
        }

        private static int commonStart(String one, String other) {
            int length = Math.min(one.length(), other.length());
            int at = 0;
            while (at < length && one.charAt(at) == other.charAt(at)) {
                at++;
            }
            return at;
        }

        private static int commonEnd(String one, String other) {
            int length = Math.min(one.length(), other.length());
            int at = 0;
            while (at < length && one.charAt(one.length() - 1 - at) == other.charAt(other.length() - 1 - at)) {
                at++;
            }
            return at;
        }

        /** The words after one of {@code verbs}, as they were said, or null when none starts the sentence. */
        static String after(String flat, String plain, String[] verbs) {
            for (String verb : verbs) {
                if (flat.startsWith(verb + " ")) {
                    String rest = dropFirstWords(plain, wordCount(verb));
                    if (!rest.isEmpty()) {
                        return rest;
                    }
                }
            }
            return null;
        }

        /** {@code rest} as it stands in {@code words}: with the capitals and spelling it was said with. */
        static String restore(String words, String rest) {
            int at = words.toLowerCase(Locale.ROOT).indexOf(rest);
            return at < 0 ? rest : words.substring(at, at + rest.length());
        }

        static String dropFirstWords(String text, int count) {
            int at = 0;
            for (int i = 0; i < count; i++) {
                int space = text.indexOf(' ', at);
                if (space < 0) {
                    return "";
                }
                at = space + 1;
            }
            return text.substring(at).trim();
        }

        static String dropLastWords(String text, int count) {
            int end = text.length();
            for (int i = 0; i < count; i++) {
                int space = text.lastIndexOf(' ', end - 1);
                if (space < 0) {
                    return "";
                }
                end = space;
            }
            return text.substring(0, end).trim();
        }

        static int wordCount(String phrase) {
            return phrase.trim().split("\\s+").length;
        }

        /** A skip of {@code count} units; 1-play caps the count at 600 before turning it into seconds. */
        static VoiceAsk seconds(boolean back, int count, boolean minutes) {
            int seconds = Math.min(count, 600) * (minutes ? 60 : 1);
            return VoiceAsk.skip(back ? -seconds : seconds);
        }

        /** The count as a number: digits, or the word for them. */
        static Integer number(String count, Map<String, Integer> words) {
            try {
                return Integer.parseInt(count);
            } catch (NumberFormatException e) {
                return words.get(count);
            }
        }

        static void put(Map<String, VoiceCommand> table, VoiceCommand command, String... phrases) {
            for (String phrase : phrases) {
                table.put(phrase, command);
            }
        }

        static void put(Map<String, Integer> table, Integer value, String... words) {
            for (String word : words) {
                table.put(word, value);
            }
        }
    }

    /** The sentence without the punctuation and spaces around it. */
    static String trimPunctuation(String said) {
        int start = 0;
        int end = said.length();
        while (start < end && (Character.isWhitespace(said.charAt(start)) || isPunctuation(said.charAt(start)))) {
            start++;
        }
        while (end > start && (Character.isWhitespace(said.charAt(end - 1)) || isPunctuation(said.charAt(end - 1)))) {
            end--;
        }
        return said.substring(start, end);
    }

    private static boolean isPunctuation(char c) {
        return ".,!?\"\u201c\u201d\u0964\u061f\u060c\u061b\u06d4:".indexOf(c) >= 0;
    }

    private static final class English extends Tongue {

        static final English INSTANCE = new English();

        private static final Map<String, VoiceCommand> CONTROLS = controlTable();
        private static final Map<String, Integer> NUMBERS = numberTable();

        private static final String[] LEADS = {"please", "hey", "ok", "okay", "can you", "could you"};
        private static final String[] TRAILS = {"please", "for me"};
        private static final String[] OPEN_VERBS = {"go to", "show me", "open", "show"};
        private static final String[] SEARCH_VERBS = {"search youtube for", "search for", "search", "find", "look for", "look up"};
        private static final String[] PLAY_VERBS = {"play"};

        private static final Pattern SKIP = Pattern.compile(
                "^(?:go |skip |jump |seek |move )?(forward|forwards|ahead|back|backward|backwards)(?: by)? (\\d+|[a-z]+) (seconds?|minutes?)$");
        private static final Pattern SKIP_TURNED = Pattern.compile(
                "^(?:go|skip|jump|seek|move) (\\d+|[a-z]+) (seconds?|minutes?) (forward|forwards|ahead|back|backward|backwards)$");

        private static Map<String, VoiceCommand> controlTable() {
            Map<String, VoiceCommand> table = new LinkedHashMap<>();
            put(table, VoiceCommand.PAUSE, "pause", "pause video", "pause the video", "pause it");
            put(table, VoiceCommand.RESUME, "play", "resume", "continue", "unpause", "play video",
                    "play the video", "continue playing");
            put(table, VoiceCommand.NEXT, "next", "next video", "play next", "play the next video", "skip");
            put(table, VoiceCommand.PREVIOUS, "previous", "previous video", "play previous", "last video");
            put(table, VoiceCommand.STOP, "stop", "stop video", "stop the video", "stop playing", "close video");
            put(table, VoiceCommand.SUBSCRIBE, "subscribe", "subscribe to the channel", "subscribe to this channel");
            put(table, VoiceCommand.LIKE, "like", "like the video", "like this video", "thumbs up");
            put(table, VoiceCommand.DOWNLOAD, "download", "download the video", "download this video",
                    "save the video", "save this video");
            put(table, VoiceCommand.SHOW_PLAYER, "show the player", "open the player", "show the video",
                    "back to the video", "open the mini player", "show the mini player");
            put(table, VoiceCommand.REPEAT, "repeat", "repeat the video", "repeat this video", "loop",
                    "loop the video");
            put(table, VoiceCommand.SHUFFLE, "shuffle", "shuffle the queue", "shuffle the playlist", "play random");
            return table;
        }

        private static Map<String, Integer> numberTable() {
            Map<String, Integer> table = new HashMap<>();
            put(table, 1, "a", "one");
            put(table, 2, "two");
            put(table, 3, "three");
            put(table, 5, "five");
            put(table, 10, "ten");
            put(table, 15, "fifteen");
            put(table, 20, "twenty");
            put(table, 30, "thirty");
            put(table, 40, "forty");
            put(table, 60, "sixty");
            return table;
        }

        String flat(String plain) {
            return plain;
        }

        Map<String, VoiceCommand> builtIn() {
            return CONTROLS;
        }

        String[] openVerbs() {
            return OPEN_VERBS;
        }

        String[] searchVerbs() {
            return SEARCH_VERBS;
        }

        String[] playVerbs() {
            return PLAY_VERBS;
        }

        String[] leads() {
            return LEADS;
        }

        String[] trails() {
            return TRAILS;
        }

        VoiceAsk skip(String flat) {
            Matcher forwards = SKIP.matcher(flat);
            if (forwards.matches()) {
                Integer count = number(forwards.group(2), NUMBERS);
                return count == null ? null
                        : seconds(forwards.group(1).startsWith("back"), count, forwards.group(3).startsWith("minute"));
            }
            Matcher turned = SKIP_TURNED.matcher(flat);
            if (turned.matches()) {
                Integer count = number(turned.group(1), NUMBERS);
                return count == null ? null
                        : seconds(turned.group(3).startsWith("back"), count, turned.group(2).startsWith("minute"));
            }
            return null;
        }

        VoiceAsk.Page page(String name) {
            String words = name.startsWith("my ") ? name.substring(3) : name;
            if (words.startsWith("the ")) {
                words = words.substring(4);
            }
            if (words.equals("home") || words.equals("home page")) {
                return VoiceAsk.Page.HOME;
            }
            if (words.equals("shorts")) {
                return VoiceAsk.Page.SHORTS;
            }
            if (near(words, "subscriptions")) {
                return VoiceAsk.Page.SUBSCRIPTIONS;
            }
            if (near(words, "library") || near(words, "playlists")) {
                return VoiceAsk.Page.LIBRARY;
            }
            if (near(words, "history") || near(words, "watch history")) {
                return VoiceAsk.Page.HISTORY;
            }
            if (near(words, "downloads")) {
                return VoiceAsk.Page.DOWNLOADS;
            }
            if (near(words, "settings")) {
                return VoiceAsk.Page.SETTINGS;
            }
            return null;
        }
    }

    /**
     * Egyptian Arabic, the way the commands are actually said: "وقف" for pause, "كمل" for
     * continue, "اللي بعده" for next, "نزل الفيديو" for download. The borrowed words people
     * really use for these buttons ("نكست", "باك") are here too, and the polite words they wrap
     * a request in ("لو سمحت", "ممكن", "يا اسطى") are taken off before anything is read.
     */
    private static final class Arabic extends Tongue {

        static final Arabic INSTANCE = new Arabic();

        /** Each word as the table below writes it, keyed by the form that is matched. */
        private static final Map<String, String> AS_WRITTEN = new LinkedHashMap<>();

        private static final Map<String, VoiceCommand> CONTROLS = controlTable();
        private static final Map<String, Integer> NUMBERS = numberTable();

        private static final String[] LEADS = arabic("ممكن", "لو سمحت", "من فضلك", "بعد اذنك", "بقولك", "طيب",
                "يلا", "يا اسطى", "يا صاحبي", "يا صحبي");
        private static final String[] TRAILS = arabic("لو سمحت", "من فضلك", "بعد اذنك", "بليز");
        private static final String[] OPEN_VERBS = arabic("خدني على", "روح على", "ادخل على", "بص على", "وديني على",
                "وريني", "افتح لي", "افتحلي", "افتح", "تفتح", "اعرض", "ادخل", "وديني", "روح");
        private static final String[] SEARCH_VERBS = arabic("دورلي على", "دور على", "ابحثلي عن", "ابحث عن",
                "هاتلي", "هات", "جيبلي", "جيب", "دور", "ابحث");
        private static final String[] PLAY_VERBS = arabic("شغللي", "شغلي", "تشغل", "شغل");

        private static final Pattern SKIP = pattern(
                "^(?:قدم|اتقدم|تقدم|روح قدام|زود|زيادة) (\\d+|[^ ]+) (ثانية|ثواني|دقيقة|دقايق|دقيقتين)$");
        private static final Pattern SKIP_BACK = pattern(
                "^(?:رجع|ارجع|رجعني|لف لورا|روح لورا|ناقص) (\\d+|[^ ]+) (ثانية|ثواني|دقيقة|دقايق|دقيقتين)$");
        private static final Pattern SKIP_TURNED = pattern(
                "^(\\d+|[^ ]+) (ثانية|ثواني|دقيقة|دقايق|دقيقتين) (قدام|لقدام|للأمام|لورا|ورا|للخلف)$");
        private static final Pattern SKIP_ONE = pattern("^(?:قدم|اتقدم|تقدم|روح قدام) (ثانية|ثانيتين|دقيقة|دقيقتين)$");
        private static final Pattern SKIP_ONE_TURNED = pattern("^(ثانية|ثانيتين|دقيقة|دقيقتين) (قدام|لقدام|للأمام|لورا|ورا|للخلف)$");
        private static final Pattern SKIP_ONE_BACK = pattern("^(?:رجع|ارجع|رجعني|لف لورا|روح لورا) (ثانية|ثانيتين|دقيقة|دقيقتين)$");

        private static Map<String, VoiceCommand> controlTable() {
            Map<String, VoiceCommand> table = new LinkedHashMap<>();
            put(table, VoiceCommand.PAUSE, "وقف", "وقف الفيديو", "وقف الفديو", "وقف شوية", "توقف", "استنى",
                    "استني", "خلاص وقف", "إيقاف مؤقت", "إيقاف");
            put(table, VoiceCommand.RESUME, "كمل", "كمل الفيديو", "تكمل", "شغل", "شغل الفيديو", "تشغل",
                    "رجع شغل", "كمل من مكانه");
            put(table, VoiceCommand.NEXT, "اللي بعده", "اللي بعديه", "اللي بعدو", "اللي بعد كده",
                    "اللي بعد كدا", "بعده", "الفيديو اللي بعده", "اللي جاي", "التالي", "نكست",
                    "شغل اللي بعده");
            put(table, VoiceCommand.PREVIOUS, "اللي قبله", "اللي قبلو", "اللي قبل كده", "اللي فات", "السابق",
                    "باك", "رجع", "رجع اللي فات");
            put(table, VoiceCommand.STOP, "اقفل", "اقفل الفيديو", "اقفل الفديو", "قفل الفيديو", "تقفل",
                    "اطلع", "اقفل المشغل");
            put(table, VoiceCommand.SUBSCRIBE, "اشترك", "اشترك في القناة", "اعمل اشتراك", "سبسكرايب",
                    "اعمل سبسكرايب");
            put(table, VoiceCommand.LIKE, "اعمل لايك", "لايك", "حط لايك", "دوس لايك");
            put(table, VoiceCommand.DOWNLOAD, "نزل", "حمل", "نزل الفيديو", "نزل الفديو", "حمل الفيديو",
                    "حمل الفديو", "نزله", "حمله");
            put(table, VoiceCommand.SHOW_PLAYER, "رجع الفيديو", "رجع الفديو", "رجعني للفيديو", "رجع المشغل",
                    "افتح المشغل", "كبر الفيديو");
            put(table, VoiceCommand.REPEAT, "كرر", "كررها", "كرر الفيديو", "كرر الأغنية", "عيد");
            put(table, VoiceCommand.SHUFFLE, "عشوائي", "شغل عشوائي", "راندوم", "اخلط", "شفل");
            return table;
        }

        private static Map<String, Integer> numberTable() {
            Map<String, Integer> table = new HashMap<>();
            put(table, 1, "واحد");
            put(table, 2, "اتنين");
            put(table, 3, "تلاتة");
            put(table, 5, "خمسة");
            put(table, 10, "عشرة");
            put(table, 15, "خمستاشر");
            put(table, 20, "عشرين");
            put(table, 30, "تلاتين");
            put(table, 40, "أربعين");
            put(table, 60, "ستين");
            return table;
        }

        private static String[] arabic(String... words) {
            String[] flat = new String[words.length];
            for (int i = 0; i < words.length; i++) {
                flat[i] = flatArabic(words[i]);
            }
            return flat;
        }

        private static Pattern pattern(String text) {
            return Pattern.compile(flatArabic(text));
        }

        static void put(Map<String, VoiceCommand> table, VoiceCommand command, String... phrases) {
            for (String phrase : phrases) {
                String flat = flatArabic(phrase);
                table.put(flat, command);
                if (!AS_WRITTEN.containsKey(flat)) {
                    AS_WRITTEN.put(flat, phrase);
                }
            }
        }

        static void put(Map<String, Integer> table, Integer value, String... words) {
            for (String word : words) {
                table.put(flatArabic(word), value);
            }
        }

        /**
         * Arabic as a recognizer may return it, made even: no vowel marks or tatweel, the hamza
         * forms of alef written as alef, a final {@code ة} as {@code ه}, alef maqsura as
         * {@code ي}. So "الإعدادات" and "الاعدادات" are the same word.
         *
         * <p>Digits are left as they came: {@link Integer#parseInt} reads Arabic-Indic and
         * extended Arabic-Indic digits as the numbers they are, so "٣٠" is thirty either way.</p>
         */
        private static String flatArabic(String text) {
            StringBuilder out = new StringBuilder(text.length());
            for (int i = 0; i < text.length(); i++) {
                char c = text.charAt(i);
                if (isMark(c)) {
                    continue;
                }
                out.append(letter(c));
            }
            return out.toString();
        }

        /** The vowel marks, the tatweel and the reciting marks: none of them change the word. */
        private static boolean isMark(char c) {
            return (c >= '\u064b' && c <= '\u0652')
                    || c == '\u0670'
                    || c == '\u0640'
                    || (c >= '\u06d6' && c <= '\u06ed');
        }

        private static char letter(char c) {
            switch (c) {
                case 'أ':
                case 'إ':
                case 'آ':
                case 'ٱ':
                    return 'ا';
                case 'ة':
                    return 'ه';
                case 'ى':
                    return 'ي';
                case 'ؤ':
                    return 'و';
                case 'ئ':
                    return 'ي';
                default:
                    return c;
            }
        }

        String flat(String plain) {
            return flatArabic(plain);
        }

        /**
         * A page is named with its {@code ال}, without it, or with the {@code لل} that carries the
         * "to": "التحميلات", "تحميلات" and "للتحميلات" are one page.
         */
        @Override
        String bare(String word) {
            if (word.startsWith("لل") && word.length() > 4) {
                return word.substring(2);
            }
            return word.startsWith("ال") && word.length() > 3 ? word.substring(2) : word;
        }

        @Override
        String asWritten(String flat) {
            String written = AS_WRITTEN.get(flat);
            return written == null ? flat : written;
        }

        Map<String, VoiceCommand> builtIn() {
            return CONTROLS;
        }

        String[] openVerbs() {
            return OPEN_VERBS;
        }

        String[] searchVerbs() {
            return SEARCH_VERBS;
        }

        String[] playVerbs() {
            return PLAY_VERBS;
        }

        String[] leads() {
            return LEADS;
        }

        String[] trails() {
            return TRAILS;
        }

        VoiceAsk skip(String flat) {
            Matcher matcher = SKIP.matcher(flat);
            if (matcher.matches()) {
                return counted(false, matcher.group(1), matcher.group(2));
            }
            matcher = SKIP_BACK.matcher(flat);
            if (matcher.matches()) {
                return counted(true, matcher.group(1), matcher.group(2));
            }
            matcher = SKIP_TURNED.matcher(flat);
            if (matcher.matches()) {
                return counted(backwards(matcher.group(3)), matcher.group(1), matcher.group(2));
            }
            matcher = SKIP_ONE.matcher(flat);
            if (matcher.matches()) {
                return one(false, matcher.group(1));
            }
            matcher = SKIP_ONE_BACK.matcher(flat);
            if (matcher.matches()) {
                return one(true, matcher.group(1));
            }
            matcher = SKIP_ONE_TURNED.matcher(flat);
            if (matcher.matches()) {
                return one(backwards(matcher.group(2)), matcher.group(1));
            }
            return null;
        }

        private VoiceAsk counted(boolean back, String count, String unit) {
            Integer number = number(count, NUMBERS);
            return number == null ? null : seconds(back, number, minutes(unit));
        }

        /** "قدم دقيقة" says no number at all: one, or two for the dual. */
        private VoiceAsk one(boolean back, String unit) {
            return seconds(back, unit.endsWith("تين") ? 2 : 1, minutes(unit));
        }

        /** "دقيقة", "دقايق" and "دقيقتين" are all minutes; "ثانية" and "ثواني" are not. */
        private static boolean minutes(String unit) {
            return unit.startsWith("دق");
        }

        private static boolean backwards(String direction) {
            return direction.startsWith("لورا") || direction.startsWith("ورا") || direction.startsWith("للخلف");
        }

        VoiceAsk.Page page(String name) {
            if (near(name, "الرئيسية") || near(name, "الصفحة الرئيسية") || near(name, "هوم")) {
                return VoiceAsk.Page.HOME;
            }
            if (near(name, "شورتس") || near(name, "شورت") || near(name, "فيديوهات قصيرة")) {
                return VoiceAsk.Page.SHORTS;
            }
            if (near(name, "الاشتراكات") || near(name, "اشتراكاتي")) {
                return VoiceAsk.Page.SUBSCRIPTIONS;
            }
            if (near(name, "المكتبة") || near(name, "مكتبتي")) {
                return VoiceAsk.Page.LIBRARY;
            }
            if (near(name, "السجل") || near(name, "سجل المشاهدة")) {
                return VoiceAsk.Page.HISTORY;
            }
            if (near(name, "التحميلات") || near(name, "التنزيلات") || near(name, "التحميل")
                    || near(name, "التنزيل")) {
                return VoiceAsk.Page.DOWNLOADS;
            }
            if (near(name, "الإعدادات") || near(name, "اعدادات")) {
                return VoiceAsk.Page.SETTINGS;
            }
            return null;
        }
    }
}
