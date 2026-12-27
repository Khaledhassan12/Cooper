/*
 * COOPER(voice words): new for the voice words screen. Lays chips out one after another, wrapping.
 */
package banzema.productions.cooper.ui.settings;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;

/**
 * A row of chips that wraps to the next line when it runs out of width, in either direction.
 *
 * <p>Written here rather than taken from Material's {@code ChipGroup} because these chips are
 * plain glass pills of the app's own ({@code bg_glass_pill}) that turn into an {@code EditText}
 * when one is changed in place, and a {@code Chip} draws its own shape over any background.</p>
 */
public final class ChipFlow extends ViewGroup {

    private final int mGap;

    public ChipFlow(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        mGap = Math.round(6 * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int available = Math.max(0, width - getPaddingLeft() - getPaddingRight());
        int x = 0;
        int y = 0;
        int lineHeight = 0;
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child.getVisibility() == GONE) {
                continue;
            }
            measureChild(child, widthMeasureSpec, heightMeasureSpec);
            int childWidth = child.getMeasuredWidth();
            int childHeight = child.getMeasuredHeight();
            if (x > 0 && x + childWidth > available) {
                x = 0;
                y += lineHeight + mGap;
                lineHeight = 0;
            }
            x += childWidth + mGap;
            lineHeight = Math.max(lineHeight, childHeight);
        }
        int height = y + lineHeight + getPaddingTop() + getPaddingBottom();
        setMeasuredDimension(width, resolveSize(height, heightMeasureSpec));
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        boolean rtl = ViewCompat.getLayoutDirection(this) == ViewCompat.LAYOUT_DIRECTION_RTL;
        int available = Math.max(0, getWidth() - getPaddingLeft() - getPaddingRight());
        int x = 0;
        int y = getPaddingTop();
        int lineHeight = 0;
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child.getVisibility() == GONE) {
                continue;
            }
            int childWidth = child.getMeasuredWidth();
            int childHeight = child.getMeasuredHeight();
            if (x > 0 && x + childWidth > available) {
                x = 0;
                y += lineHeight + mGap;
                lineHeight = 0;
            }
            int childLeft = rtl
                    ? getWidth() - getPaddingRight() - x - childWidth
                    : getPaddingLeft() + x;
            child.layout(childLeft, y, childLeft + childWidth, y + childHeight);
            x += childWidth + mGap;
            lineHeight = Math.max(lineHeight, childHeight);
        }
    }

    @Override
    protected LayoutParams generateDefaultLayoutParams() {
        return new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
    }
}
