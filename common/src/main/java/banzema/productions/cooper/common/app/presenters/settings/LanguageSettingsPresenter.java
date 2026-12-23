package banzema.productions.cooper.common.app.presenters.settings;

import android.content.Context;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.sharedutils.helpers.MessageHelpers;
import com.liskovsoft.sharedutils.locale.LocaleUpdater;
import com.liskovsoft.sharedutils.locale.LocaleUtility;
import khaled.banzema.productions.cooper.common.R;
import banzema.productions.cooper.common.app.models.playback.ui.OptionCategory;
import banzema.productions.cooper.common.app.models.playback.ui.OptionItem;
import banzema.productions.cooper.common.app.models.playback.ui.UiOptionItem;
import banzema.productions.cooper.common.app.presenters.AppDialogPresenter;
import banzema.productions.cooper.common.app.presenters.base.BasePresenter;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;

public class LanguageSettingsPresenter extends BasePresenter<Void> {
    private final LocaleUpdater mLangUpdater;
    private boolean mRestartApp;
    private final Runnable mOnFinish = () -> {
        if (mRestartApp) {
            mRestartApp = false;
            MessageHelpers.showLongMessage(getContext(), R.string.msg_restart_app);
        }
    };

    public LanguageSettingsPresenter(Context context) {
        super(context);
        mLangUpdater = new LocaleUpdater(context);
    }

    public static LanguageSettingsPresenter instance(Context context) {
        return new LanguageSettingsPresenter(context);
    }

    public void show() {
        AppDialogPresenter settingsPresenter = AppDialogPresenter.instance(getContext());

        appendLanguageCategory(settingsPresenter);
        appendCountryCategory(settingsPresenter);

        settingsPresenter.showDialog(getContext().getString(R.string.settings_language_country), mOnFinish);
    }

    private void appendLanguageCategory(AppDialogPresenter settingsPresenter) {
        OptionCategory category = createLanguageCategory();
        settingsPresenter.appendRadioCategory(category.title, category.options);
    }

    private void appendCountryCategory(AppDialogPresenter settingsPresenter) {
        OptionCategory category = createCountryCategory();
        settingsPresenter.appendRadioCategory(category.title, category.options);
    }

    /**
     * COOPER(settings): the language list on its own, for the phone Settings' Language row (which
     * shows the current pick itself, so the title is the plain "Language"). A pick takes effect
     * after a restart, which the phone row offers.
     */
    public OptionCategory createLanguageCategory() {
        Map<String, String> languages = getSupportedLanguages();
        String language = mLangUpdater.getPreferredLanguage();
        String languageTitle = "";

        List<OptionItem> options = new ArrayList<>();

        for (Entry<String, String> entry : languages.entrySet()) {
            if (entry.getValue().equals(language)) {
                languageTitle = String.format(" (%s)", entry.getKey());
            }

            options.add(UiOptionItem.from(
                    entry.getKey(),
                    option -> {
                        mLangUpdater.setPreferredLanguage(entry.getValue());
                        mRestartApp = true;
                        //settingsPresenter.closeDialog(); // sometimes cause crashes
                    },
                    entry.getValue().equals(language)));
        }

        return OptionCategory.from(0, OptionCategory.TYPE_RADIO_LIST,
                getContext().getString(R.string.dialog_select_language) + languageTitle, options);
    }

    /** COOPER(settings): the country list on its own (see {@link #createLanguageCategory}). */
    public OptionCategory createCountryCategory() {
        Map<String, String> countries = getSupportedCountries();
        String country = mLangUpdater.getPreferredCountry();
        String countryTitle = "";

        List<OptionItem> options = new ArrayList<>();

        for (Entry<String, String> entry : countries.entrySet()) {
            if (entry.getValue().equals(country)) {
                countryTitle = String.format(" (%s)", entry.getKey());
            }

            options.add(UiOptionItem.from(
                    entry.getKey(),
                    option -> {
                        mLangUpdater.setPreferredCountry(entry.getValue());
                        mRestartApp = true;
                        //settingsPresenter.closeDialog(); // sometimes cause crashes
                    },
                    entry.getValue().equals(country)));
        }

        return OptionCategory.from(0, OptionCategory.TYPE_RADIO_LIST,
                getContext().getString(R.string.dialog_select_country) + countryTitle, options);
    }

    /**
     * Gets map of Human readable locale names and their respective lang codes
     * @return locale name/code map
     */
    private Map<String, String> getSupportedLanguages() {
        LinkedHashMap<String, String> map = new LinkedHashMap<>();
        String language = LocaleUtility.getCurrentLocale(getContext()).getDisplayLanguage();
        map.put(getContext().getResources().getString(R.string.default_lang) + " - " + language, "");
        return Helpers.getMap(Helpers.sortNatural(getContext().getResources().getStringArray(R.array.supported_languages)), "|", map);
    }

    private Map<String, String> getSupportedCountries() {
        LinkedHashMap<String, String> map = new LinkedHashMap<>();
        String country = LocaleUtility.getCurrentLocale(getContext()).getDisplayCountry();
        map.put(getContext().getResources().getString(R.string.default_lang) + " - " + country, "");
        return Helpers.getMap(Helpers.sortNatural(getContext().getResources().getStringArray(R.array.supported_countries)), "|", map);
    }
}
