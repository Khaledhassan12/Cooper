package banzema.productions.cooper.ui.search;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

/**
 * COOPER(voice): the bars either side of the microphone, the glow behind it, and the press
 * highlight. Everything that moves is only drawn: no frames are asked for while nothing moves.
 *
 * <p>Ported from 1-play's {@code Orb} in {@code ui/voice/VoicePanel.kt}
 * (github.com/xskysharma/1-play, GPL-3.0), modified for Cooper: a View instead of a Compose
 * drawBehind, on Cooper's accent instead of 1-play's glow, and the microphone button is the
 * layout's own child (see {@code sheet_mobile_voice.xml}) rather than part of this drawing.</p>
 *
 * <p>1-play's numbers, kept exactly: bars 4dp wide, 9dp apart, starting 56dp from the centre,
 * at most 11 a side, height 5dp + wave x fade x 62dp, alpha 0.35 + 0.65 x fade, the loudness
 * wave sin(t x 9 - i x 0.9) and the thinking wave 0.22 x (0.5 + 0.5 x sin(t x 6 - i x 0.6));
 * the glow at 38dp + level x 9dp + 1.5dp x sin(t x 2pi / 2.4) at alpha 0.26; the loudness itself
 * eased by a spring of damping 0.7 and stiffness 420 (1-play's {@code animateFloatAsState}).</p>
 */
public final class VoiceOrb extends View {

    private static final int BARS = 11;
    /** 1-play: animateFloatAsState(level, spring(dampingRatio = 0.7f, stiffness = 420f)). */
    private static final float LEVEL_DAMPING = 0.7f;
    private static final float LEVEL_STIFFNESS = 420f;

    private final Paint mBar = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mGlow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mPress = new Paint(Paint.ANTI_ALIAS_FLAG);

    private float mLevel;
    private float mLevelTarget;
    private float mLevelSpeed;
    private long mLastFrame;
    private boolean mLive;
    private boolean mThinking;
    /** The microphone's press, 0 to 1: 1-play's pressable, drawn as its 8% highlight. */
    private float mPressed;

    public VoiceOrb(Context context) {
        this(context, null);
    }

    public VoiceOrb(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setAccent(0xFFFF453A, 0xFFD7372D);
    }

    /** Cooper's accent, as the theme gives it. */
    public void setAccent(int accent, int accentDeep) {
        mBar.setColor(accent);
        mGlow.setColor(accentDeep);
        mPress.setColor(accent);
        invalidate();
    }

    /** 0 quiet to 1 loud. The bars follow it through the spring, as 1-play's did. */
    public void setLevel(float level) {
        mLevelTarget = Math.max(0f, Math.min(1f, level));
        if (mLive) {
            invalidate();
        }
    }

    /** The microphone's press, 0 to 1, driven by the sheet's touch handling. */
    public void setPressed(float pressed) {
        mPressed = Math.max(0f, Math.min(1f, pressed));
        invalidate();
    }

    /** Bars move only while something is being heard. */
    public void setLive(boolean live) {
        if (mLive != live) {
            mLive = live;
            if (!live) {
                mLevelTarget = 0f;
            }
            invalidate();
        }
    }

    /** The sentence has ended: the bars wave on their own while the words are settled. */
    public void setThinking(boolean thinking) {
        mThinking = thinking;
    }

    /** The loudness the bars are drawn at: the spring's answer, not the microphone's last word. */
    float level() {
        return mLevel;
    }

    /** The press the microphone is drawn at, 0 to 1. */
    float press() {
        return mPressed;
    }

    /**
     * The height of bar {@code i}, in pixels, at {@code time} seconds: 1-play's
     * {@code 5dp + wave x fade x 62dp}.
     */
    float barHeight(int i, double time) {
        float dp = getResources().getDisplayMetrics().density;
        float fade = 1f - i / (float) BARS;
        double wave;
        if (mThinking) {
            wave = 0.22 * (0.5 + 0.5 * Math.sin(time * 6 - i * 0.6));
        } else {
            wave = (0.10 + mLevel * 0.9) * (0.55 + 0.45 * Math.sin(time * 9 - i * 0.9));
        }
        return (float) (5 * dp + wave * fade * 62 * dp);
    }

    /** The glow's radius in pixels: 1-play's {@code 38dp + level x 9dp + 1.5dp x sin(t x 2pi/2.4)}. */
    float glowRadius(double time) {
        float dp = getResources().getDisplayMetrics().density;
        return (float) (38 * dp + mLevel * 9 * dp
                + 1.5 * dp * Math.sin(time * 2 * Math.PI / 2.4));
    }

    /**
     * Integrates the loudness spring up to now. Called by {@link #onDraw(Canvas)} and by the
     * motion tests, which need the spring's numbers rather than a picture of them.
     */
    void advance() {
        long now = SystemClock.uptimeMillis();
        if (mLastFrame == 0) {
            mLastFrame = now;
            return;
        }
        float dt = Math.min(0.05f, (now - mLastFrame) / 1000f);
        float omega = (float) Math.sqrt(LEVEL_STIFFNESS);
        float damping = 2 * LEVEL_DAMPING * omega;
        for (float left = dt; left > 0; left -= 0.004f) {
            float step = Math.min(0.004f, left);
            float accel = -LEVEL_STIFFNESS * (mLevel - mLevelTarget) - damping * mLevelSpeed;
            mLevelSpeed += accel * step;
            mLevel += mLevelSpeed * step;
        }
        mLastFrame = now;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float density = getResources().getDisplayMetrics().density;
        float dp = density;
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        long now = SystemClock.uptimeMillis();
        double time = now / 1000.0;

        // The press highlight, whether or not anything is being heard.
        if (mPressed > 0.001f) {
            mPress.setAlpha(Math.round(255 * 0.08f * mPressed));
            canvas.drawCircle(cx, cy, 36 * dp, mPress);
        }

        if (!mLive) {
            mLastFrame = 0;
            return;
        }
        // (the spring is integrated below, in advance())

        // The loudness spring, integrated over the real frame time: 1-play's spring(0.7, 420).
        advance();

        float step = 9 * dp;
        float bar = 4 * dp;
        float inner = 56 * dp;
        for (int i = 0; i < BARS; i++) {
            float x = inner + i * step;
            if (x > getWidth() / 2f) {
                break;
            }
            float fade = 1f - i / (float) BARS;
            float height = barHeight(i, time);
            mBar.setAlpha(Math.round(255 * (0.35f + 0.65f * fade)));
            for (int side = -1; side <= 1; side += 2) {
                float left = cx + side * x - bar / 2f;
                canvas.drawRoundRect(left, cy - height / 2f, left + bar, cy + height / 2f,
                        bar / 2f, bar / 2f, mBar);
            }
        }
        float radius = glowRadius(time);
        mGlow.setAlpha(Math.round(255 * 0.26f));
        canvas.drawCircle(cx, cy, radius, mGlow);

        if (isAttachedToWindow()) {
            postInvalidateOnAnimation();
        }
    }
}
