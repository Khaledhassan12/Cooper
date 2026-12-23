package banzema.productions.cooper.ui.cooper_music;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.util.AttributeSet;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;

import khaled.banzema.productions.cooper.R;
import banzema.productions.cooper.ui.common.MobileSnackbar;

/** A status label carried by the title during the player's minimize animation: Karaoke, else Slowed + reverb's. */
public final class KaraokeChip extends LinearLayout {
    private final Runnable listener = this::refresh;
    private TextView label;
    private android.widget.ImageView mic;
    private View progress;

    public KaraokeChip(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    @Override
    protected void onFinishInflate() {
        super.onFinishInflate();
        label = findViewById(R.id.karaoke_chip_text);
        mic = findViewById(R.id.karaoke_chip_mic);
        progress = findViewById(R.id.karaoke_chip_progress);
        int ink = label.getCurrentTextColor();
        GradientDrawable pill = new GradientDrawable();
        pill.setCornerRadius(CooperMusicAdapter.dp(getContext(), 22));
        pill.setColor(ColorUtils.setAlphaComponent(ink, 46));
        pill.setStroke(1, ColorUtils.setAlphaComponent(ink, 89));
        setBackground(pill);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        CooperMusicKaraoke.addStateListener(listener);
        CooperMusicSlowed.addListener(listener);
        refresh();
    }

    @Override
    protected void onDetachedFromWindow() {
        CooperMusicKaraoke.removeStateListener(listener);
        CooperMusicSlowed.removeListener(listener);
        super.onDetachedFromWindow();
    }

    private void refresh() {
        if (!CooperMusicKaraoke.isOn() && CooperMusicSlowed.isActive(getContext())) {
            mic.setImageResource(R.drawable.ic_mobile_tune);
            mic.setVisibility(VISIBLE);
            progress.setVisibility(GONE);
            label.setText(CooperMusicSlowed.label(getContext()));
            setVisibility(VISIBLE);
            setOnClickListener(v -> { // a tap opens its sheet
                android.app.Activity a = activity();
                if (a != null) CooperMusicSongMenu.slowedSheet(a);
            });
            return;
        }
        setOnClickListener(v -> { // a tap asks before karaoke goes off
            android.app.Activity a = activity();
            if (a == null || !CooperMusicKaraoke.isOn()) return;
            CooperMusicSongMenu.glassConfirm(a, a.getString(R.string.cooper_music_karaoke_off_title),
                    a.getString(R.string.cooper_music_karaoke_off_message), android.R.string.cancel,
                    R.string.cooper_music_karaoke_off_action, () -> {
                        CooperMusicKaraoke.setOn(false);
                        MobileSnackbar.show(a, R.string.cooper_music_karaoke_off_snack);
                    });
        });
        boolean preparing = CooperMusicKaraoke.isPreparing();
        mic.setImageResource(R.drawable.ic_mobile_mic);
        mic.setVisibility(preparing ? GONE : VISIBLE);
        progress.setVisibility(preparing ? VISIBLE : GONE);
        label.setText(preparing ? R.string.cooper_music_karaoke_preparing : R.string.cooper_music_karaoke);
        setVisibility(CooperMusicKaraoke.isOn() ? VISIBLE : GONE);
    }

    private android.app.Activity activity() {
        Context c = getContext();
        while (c instanceof android.content.ContextWrapper && !(c instanceof android.app.Activity)) {
            c = ((android.content.ContextWrapper) c).getBaseContext();
        }
        return c instanceof android.app.Activity ? (android.app.Activity) c : null;
    }

    int contentWidth() {
        View icon = progress.getVisibility() == VISIBLE ? progress : mic;
        LayoutParams text = (LayoutParams) label.getLayoutParams();
        return getPaddingLeft() + getPaddingRight() + icon.getLayoutParams().width + text.getMarginStart()
                + (int) Math.ceil(label.getPaint().measureText(label.getText().toString()));
    }
}
