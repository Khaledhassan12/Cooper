package banzema.productions.cooper.ui.common;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

/** Home-only, local, literal keyword/phrase matching. No regex or network requests. */
public final class HomeKeywordRules {
    public static final String PREFS = "orvitube_app";
    public static final String KEY = "orvi_home_muted_keywords";
    public static final int MAX_INPUT = 800;
    private final List<String> mTerms;

    public HomeKeywordRules(String raw) {
        LinkedHashSet<String> terms = new LinkedHashSet<>();
        if (raw != null) {
            String input = raw.substring(0, Math.min(raw.length(), MAX_INPUT));
            for (String part : input.split("[,\\r\\n]+")) {
                String term = normalize(part).trim();
                if (!term.isEmpty()) terms.add(term);
            }
        }
        mTerms = new ArrayList<>(terms);
    }

    public int size() { return mTerms.size(); }
    public boolean isEmpty() { return mTerms.isEmpty(); }

    /** Each title/author is matched separately (not across field boundaries). */
    public boolean matches(String... fields) {
        if (mTerms.isEmpty() || fields == null) return false;
        for (String field : fields) {
            if (field == null) continue;
            String text = normalize(field);
            for (String term : mTerms) {
                if (text.contains(term)) return true;
            }
        }
        return false;
    }

    private static String normalize(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
    }
}
