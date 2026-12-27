/*
 * COOPER(voice words): new for the voice search port. The page that lets someone change the
 * words each voice command answers to.
 */
package banzema.productions.cooper.ui.settings;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.os.ConfigurationCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import banzema.productions.cooper.ui.common.AccentCard;
import banzema.productions.cooper.ui.common.Haptics;
import banzema.productions.cooper.ui.voice.VoiceAsk;
import banzema.productions.cooper.ui.voice.VoiceCommand;
import banzema.productions.cooper.ui.voice.VoiceWordsEditor;
import banzema.productions.cooper.ui.voice.VoiceStore;
import khaled.banzema.productions.cooper.R;

import java.util.ArrayList;
import java.util.List;

/**
 * Settings > General > Voice commands: the words behind the mic, per language, edited in place.
 *
 * <p>A page of the Settings tree, not an activity of its own: it is pushed on the same fragment
 * back stack, frosts in and out like every other page, and takes its theme from the app. Every
 * word it shows and every word it stores comes from {@link VoiceWordsEditor}, which owns the
 * behaviour; this class draws it, and nothing here parses or stores a word on its own.</p>
 *
 * <p>There is no Save: each change is written to {@code cooper_voice_preferences} as it is made,
 * which the app's backup already copies. Opening and closing the page writes nothing.</p>
 */
public final class VoiceWordsFragment extends Fragment {

    private static final String ARG_LANGUAGE = "language";
    private static final int REQUEST_VOICE = 7801;

    private VoiceWordsEditor mEditor;
    private String mLanguage;
    private boolean mPlaying;
    private boolean mPlaybackAsked;

    private LinearLayout mRows;
    private TextView mResetAll;
    private TextView mRecogniser;
    private TextView mEnglish;
    private TextView mArabic;
    private TextView mTryState;
    private TextView mTryLine;
    private EditText mTryInput;
    private final List<Row> mRowViews = new ArrayList<>();

    public static VoiceWordsFragment newInstance() {
        return new VoiceWordsFragment();
    }

    /** One command's card, kept so a change redraws one row instead of the page. */
    private static final class Row {
        VoiceCommand command;
        View root;
        TextView reset;
        ChipFlow chips;
        TextView empty;
        TextView emptyLine;
        TextView reason;
        EditText input;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mLanguage = savedInstanceState != null
                ? savedInstanceState.getString(ARG_LANGUAGE)
                : appLanguage(requireContext());
        if (mLanguage == null) {
            mLanguage = VoiceWordsEditor.ENGLISH;
        }
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_mobile_voice_words, container, false);
        mRows = view.findViewById(R.id.voice_rows);
        mResetAll = view.findViewById(R.id.voice_reset_all);
        mRecogniser = view.findViewById(R.id.voice_recogniser);
        mEnglish = view.findViewById(R.id.voice_language_english);
        mArabic = view.findViewById(R.id.voice_language_arabic);
        mTryState = view.findViewById(R.id.voice_try_state);
        mTryLine = view.findViewById(R.id.voice_try_line);
        mTryInput = view.findViewById(R.id.voice_try_input);

        // COOPER(settings back): a beat for the button's press (animator/press_3d) before the page goes.
        view.findViewById(R.id.voice_back).setOnClickListener(v -> v.postDelayed(() -> {
            if (isResumed()) {
                requireActivity().getOnBackPressedDispatcher().onBackPressed();
            }
        }, 140));

        mEnglish.setOnClickListener(v -> switchTo(VoiceWordsEditor.ENGLISH));
        mArabic.setOnClickListener(v -> switchTo(VoiceWordsEditor.ARABIC));
        mResetAll.setOnClickListener(v -> confirmResetAll());

        mTryInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                // Reads with the table this page already holds: no table is built per keystroke.
                showTryLine();
            }
        });
        mTryState.setOnClickListener(v -> {
            mPlaying = !mPlaying;
            showTryState();
            showTryLine();
        });
        view.findViewById(R.id.voice_try_mic).setOnClickListener(v -> listen());

        open(mLanguage);
        return view;
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(ARG_LANGUAGE, mLanguage);
    }

    @Override
    public void onResume() {
        super.onResume();
        if (!mPlaybackAsked) {
            mPlaybackAsked = true;
            mPlaying = playingNow();
            showTryState();
            showTryLine();
        }
    }

    // ---------------------------------------------------------------------------------------------
    // The table
    // ---------------------------------------------------------------------------------------------

    /** The table the app itself is speaking: the picker starts on it, so the trap is not the default. */
    private static String appLanguage(Context context) {
        String tag = ConfigurationCompat.getLocales(context.getResources().getConfiguration())
                .get(0).getLanguage();
        return tag != null && tag.toLowerCase(java.util.Locale.ROOT).startsWith("ar")
                ? VoiceWordsEditor.ARABIC : VoiceWordsEditor.ENGLISH;
    }

    /** The words for a table, as {@link VoiceStore} keeps them; the built-in words when none are kept. */
    private void open(String language) {
        mLanguage = language;
        mEditor = VoiceWordsEditor.open(language, VoiceStore.read(requireContext(), language));
        render();
    }

    /** Switching the picker edits the other table; what was stored for the first one stays as it is. */
    private void switchTo(String language) {
        if (mEditor != null && language.equals(mEditor.language())) {
            return;
        }
        open(language);
    }

    /**
     * Writes the words after a change, and only after a change.
     *
     * <p>Every edit and both resets come through here, and here is {@link VoiceStore#write}: a
     * reset that only cleared the screen would come back with the page, so a reset is written
     * like any other change.</p>
     */
    private void save() {
        if (mEditor == null || !mEditor.dirty()) {
            return;
        }
        VoiceStore.write(requireContext(), mEditor.overrides());
    }

    // ---------------------------------------------------------------------------------------------
    // Drawing
    // ---------------------------------------------------------------------------------------------

    private void render() {
        mEnglish.setAlpha(mEditor.language().equals(VoiceWordsEditor.ENGLISH) ? 1f : 0.55f);
        mArabic.setAlpha(mEditor.language().equals(VoiceWordsEditor.ARABIC) ? 1f : 0.55f);
        mRecogniser.setText(appLanguage(requireContext()).equals(VoiceWordsEditor.ARABIC)
                ? R.string.mobile_voice_answers_arabic : R.string.mobile_voice_answers_english);
        mResetAll.setVisibility(mEditor.canResetAll() ? View.VISIBLE : View.GONE);
        renderRows();
        showTryState();
        showTryLine();
    }

    private void renderRows() {
        if (mRowViews.isEmpty()) {
            LayoutInflater inflater = LayoutInflater.from(requireContext());
            for (VoiceCommand command : mEditor.rows()) {
                Row row = new Row();
                row.command = command;
                row.root = inflater.inflate(R.layout.item_mobile_voice_row, mRows, false);
                row.root.setBackground(new AccentCard(requireContext()));
                ((ImageView) row.root.findViewById(R.id.voice_row_icon)).setImageResource(icon(command));
                ((TextView) row.root.findViewById(R.id.voice_row_name)).setText(name(command));
                row.reset = row.root.findViewById(R.id.voice_row_reset);
                row.chips = row.root.findViewById(R.id.voice_row_chips);
                row.empty = row.root.findViewById(R.id.voice_row_empty);
                row.emptyLine = row.root.findViewById(R.id.voice_row_empty_line);
                row.reason = row.root.findViewById(R.id.voice_row_reason);
                row.input = row.root.findViewById(R.id.voice_row_input);
                row.reset.setOnClickListener(v -> {
                    if (mEditor.resetRow(row.command)) {
                        save();
                        Haptics.tick(v);
                        renderRow(row);
                        mResetAll.setVisibility(mEditor.canResetAll() ? View.VISIBLE : View.GONE);
                        showTryLine();
                    }
                });
                row.root.findViewById(R.id.voice_row_add).setOnClickListener(v -> add(row));
                row.input.setOnEditorActionListener((v, actionId, event) -> {
                    if (actionId == EditorInfo.IME_ACTION_DONE) {
                        add(row);
                        return true;
                    }
                    return false;
                });
                mRows.addView(row.root);
                mRowViews.add(row);
            }
        }
        for (Row row : mRowViews) {
            renderRow(row);
        }
    }

    private void renderRow(Row row) {
        row.reset.setVisibility(mEditor.canReset(row.command) ? View.VISIBLE : View.GONE);
        renderChips(row, null);
        boolean empty = mEditor.chips(row.command).isEmpty();
        row.empty.setVisibility(empty ? View.VISIBLE : View.GONE);
        row.emptyLine.setVisibility(empty ? View.VISIBLE : View.GONE);
    }

    /**
     * The chips of one row, or the same with one of them turned into a field ({@code editing} is
     * that chip's word). A chip's own tap changes it in place; its x takes it off.
     */
    private void renderChips(Row row, @Nullable String editing) {
        row.chips.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        List<VoiceWordsEditor.Chip> chips = mEditor.chips(row.command);
        for (VoiceWordsEditor.Chip chip : chips) {
            if (editing != null && editing.equals(chip.key())) {
                row.chips.addView(editView(row, chip, inflater));
                continue;
            }
            View view = inflater.inflate(R.layout.item_mobile_voice_chip, row.chips, false);
            TextView text = view.findViewById(R.id.voice_chip_text);
            text.setText(chip.shown());
            text.setContentDescription(getString(R.string.mobile_voice_edit_word, chip.shown()));
            text.setOnClickListener(v -> {
                row.reason.setVisibility(View.GONE);
                renderChips(row, chip.key());
            });
            // The button beside a word of his: it puts our word back, leaving the row's other
            // words alone. A word of ours is already the default, so it gets no button.
            ImageButton reset = view.findViewById(R.id.voice_chip_reset);
            if (chip.ours()) {
                reset.setVisibility(View.GONE);
            } else {
                reset.setVisibility(View.VISIBLE);
                reset.setContentDescription(getString(R.string.mobile_voice_reset_word, chip.shown()));
                reset.setOnClickListener(v -> {
                    if (mEditor.restore(row.command, chip.key())) {
                        save();
                        Haptics.tick(v);
                        row.reason.setVisibility(View.GONE);
                        renderRow(row);
                        mResetAll.setVisibility(mEditor.canResetAll() ? View.VISIBLE : View.GONE);
                        showTryLine();
                    }
                });
            }
            ImageButton close = view.findViewById(R.id.voice_chip_close);
            close.setContentDescription(getString(R.string.mobile_voice_remove_word, chip.shown()));
            close.setOnClickListener(v -> {
                if (mEditor.remove(row.command, chip.key())) {
                    save();
                    Haptics.tick(v);
                    row.reason.setVisibility(View.GONE);
                    renderRow(row);
                    mResetAll.setVisibility(mEditor.canResetAll() ? View.VISIBLE : View.GONE);
                    showTryLine();
                }
            });
            row.chips.addView(view);
        }
    }

    /** A chip being changed: Enter keeps the typed word, leaving the field puts the chip back. */
    private View editView(Row row, VoiceWordsEditor.Chip chip, LayoutInflater inflater) {
        EditText field = (EditText) inflater.inflate(R.layout.item_mobile_voice_chip_edit, row.chips, false);
        field.setText(chip.shown());
        field.setSelection(field.getText().length());
        field.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                commitEdit(row, chip, field.getText().toString());
                return true;
            }
            return false;
        });
        field.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus) {
                commitEdit(row, chip, field.getText().toString());
            }
        });
        field.requestFocus();
        return field;
    }

    private void commitEdit(Row row, VoiceWordsEditor.Chip chip, String typed) {
        if (row.chips.findViewById(R.id.voice_chip_edit) == null) {
            return; // already settled: the field was taken away by an earlier commit
        }
        if (typed == null || typed.trim().equals(chip.shown())) {
            renderChips(row, null); // unchanged: the chip comes back
            return;
        }
        VoiceWordsEditor.Outcome outcome = mEditor.replace(row.command, chip.key(), typed);
        if (outcome.kind() == VoiceWordsEditor.Kind.COLLIDED) {
            // The row stays as it was, the field keeps what was typed, and the reason says whose word it is.
            row.reason.setText(getString(R.string.mobile_voice_taken, name(outcome.collision().getClaimed())));
            row.reason.setVisibility(View.VISIBLE);
            renderChips(row, chip.key());
            return;
        }
        row.reason.setVisibility(View.GONE);
        if (outcome.kind() == VoiceWordsEditor.Kind.ADDED) {
            save();
            showTryLine();
        }
        renderRow(row);
        mResetAll.setVisibility(mEditor.canResetAll() ? View.VISIBLE : View.GONE);
    }

    private void add(Row row) {
        String typed = row.input.getText().toString();
        VoiceWordsEditor.Outcome outcome = mEditor.add(row.command, typed);
        switch (outcome.kind()) {
            case COLLIDED:
                // No chip, and the word stays in the field so it can be changed rather than retyped.
                row.reason.setText(getString(R.string.mobile_voice_taken, name(outcome.collision().getClaimed())));
                row.reason.setVisibility(View.VISIBLE);
                return;
            case ADDED:
                row.input.setText("");
                row.reason.setVisibility(View.GONE);
                save();
                renderRow(row);
                mResetAll.setVisibility(mEditor.canResetAll() ? View.VISIBLE : View.GONE);
                showTryLine();
                return;
            default:
                row.input.setText("");
                row.reason.setVisibility(View.GONE);
        }
    }

    private void confirmResetAll() {
        new MaterialAlertDialogBuilder(requireContext(), R.style.MobileAlertDialog)
                .setTitle(R.string.mobile_voice_reset_all_title)
                .setMessage(R.string.mobile_voice_reset_all_message)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.mobile_voice_reset_all, (dialog, which) -> {
                    if (mEditor.resetAll()) {
                        save();
                        render();
                    }
                })
                .show();
    }

    // ---------------------------------------------------------------------------------------------
    // Try it
    // ---------------------------------------------------------------------------------------------

    /**
     * What the parser reads the typed or spoken line as, in the app's own words.
     *
     * <p>The line is built from the reading and the app's strings, never from the seam's
     * {@code describe()}, which writes English prose and would read "اشتركلي reads as Subscribe"
     * inside an Arabic screen.</p>
     */
    private void showTryLine() {
        if (mEditor == null || mTryLine == null) {
            return;
        }
        VoiceAsk ask = mEditor.read(mTryInput.getText().toString(), mPlaying);
        if (ask == null) {
            mTryLine.setText(R.string.mobile_voice_heard_nothing);
            return;
        }
        switch (ask.getCommand()) {
            case SEARCH:
                mTryLine.setText(getString(R.string.mobile_voice_heard_search, ask.getWords()));
                break;
            case PLAY:
                mTryLine.setText(getString(R.string.mobile_voice_heard_play, ask.getWords()));
                break;
            case OPEN:
                mTryLine.setText(getString(R.string.mobile_voice_heard_open, page(ask.getPage())));
                break;
            case SKIP:
                mTryLine.setText(ask.getSeconds() < 0
                        ? getString(R.string.mobile_voice_heard_skip_back, -ask.getSeconds())
                        : getString(R.string.mobile_voice_heard_skip_forward, ask.getSeconds()));
                break;
            default:
                mTryLine.setText(name(ask.getCommand()));
        }
    }

    /** The gate the parser applies to a video's own buttons, shown and switchable beside the line. */
    private void showTryState() {
        if (mTryState == null) {
            return;
        }
        mTryState.setText(mPlaying ? R.string.mobile_voice_playing : R.string.mobile_voice_nothing_playing);
    }

    /** Whether something plays now: the same source the sheet uses. */
    private boolean playingNow() {
        try {
            return banzema.productions.cooper.common.app.presenters.PlaybackPresenter
                    .instance(requireContext()).isPlaying();
        } catch (RuntimeException e) {
            return false; // no player yet: nothing is playing
        }
    }

    /** Cooper's own voice path (the RecognizerIntent the search screen fires), in the table's language. */
    private void listen() {
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, mEditor.language());
        intent.putExtra(RecognizerIntent.EXTRA_PROMPT, getString(R.string.mobile_voice_try_hint));
        try {
            startActivityForResult(intent, REQUEST_VOICE);
        } catch (ActivityNotFoundException e) {
            // No voice activity on this phone. Said in the line the page already has, not in a
            // toast: the page reports in place. The field still takes a typed command.
            mTryLine.setText(R.string.mobile_search_no_voice);
        }
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_VOICE || resultCode != Activity.RESULT_OK || data == null) {
            return;
        }
        ArrayList<String> heard = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
        if (heard == null || heard.isEmpty()) {
            return;
        }
        mTryInput.setText(heard.get(0));
        mTryInput.setSelection(mTryInput.getText().length());
        showTryLine();
    }

    // ---------------------------------------------------------------------------------------------
    // Names
    // ---------------------------------------------------------------------------------------------

    private CharSequence name(VoiceCommand command) {
        switch (command) {
            case PAUSE:
                return getString(R.string.mobile_voice_command_pause);
            case RESUME:
                return getString(R.string.mobile_voice_command_resume);
            case NEXT:
                return getString(R.string.mobile_voice_command_next);
            case PREVIOUS:
                return getString(R.string.mobile_voice_command_previous);
            case STOP:
                return getString(R.string.mobile_voice_command_stop);
            case DOWNLOAD:
                return getString(R.string.mobile_voice_command_download);
            case SUBSCRIBE:
                return getString(R.string.mobile_voice_command_subscribe);
            case LIKE:
                return getString(R.string.mobile_voice_command_like);
            case REPEAT:
                return getString(R.string.mobile_voice_command_repeat);
            case SHUFFLE:
                return getString(R.string.mobile_voice_command_shuffle);
            case SHOW_PLAYER:
                return getString(R.string.mobile_voice_command_show_player);
            case SEARCH:
            case PLAY:
            case OPEN:
            case SKIP:
            default:
                return command.name();
        }
    }

    private CharSequence page(VoiceAsk.Page page) {
        switch (page) {
            case HOME:
                return getString(R.string.mobile_voice_page_home);
            case SHORTS:
                return getString(R.string.mobile_voice_page_shorts);
            case SUBSCRIPTIONS:
                return getString(R.string.mobile_voice_page_subscriptions);
            case LIBRARY:
                return getString(R.string.mobile_voice_page_library);
            case HISTORY:
                return getString(R.string.mobile_voice_page_history);
            case DOWNLOADS:
                return getString(R.string.mobile_voice_page_downloads);
            case SETTINGS:
            default:
                return getString(R.string.mobile_voice_page_settings);
        }
    }

    private static int icon(VoiceCommand command) {
        switch (command) {
            case PAUSE:
                return R.drawable.ic_cooper_music_pause;
            case RESUME:
                return R.drawable.ic_cooper_music_play;
            case NEXT:
                return R.drawable.ic_cooper_music_play_next;
            case PREVIOUS:
                return R.drawable.ic_player_previous;
            case STOP:
                return R.drawable.ic_mobile_focus_stop;
            case DOWNLOAD:
                return R.drawable.ic_cooper_music_download;
            case SUBSCRIBE:
                return R.drawable.ic_nav_subscriptions_outline;
            case LIKE:
                return R.drawable.ic_cooper_music_heart;
            case REPEAT:
                return R.drawable.ic_cooper_music_repeat_one;
            case SHUFFLE:
                return R.drawable.ic_cooper_music_shuffle;
            case SHOW_PLAYER:
            default:
                return R.drawable.ic_player_fullscreen;
        }
    }
}
