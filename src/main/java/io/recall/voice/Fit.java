package io.recall.voice;

import android.annotation.SuppressLint;
import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ScrollView;

/** A page that shortens its card text to keep the buttons on screen. The text then scrolls by itself. */
@SuppressLint("ViewConstructor")
final class Fit extends ScrollView {
    private final int least;
    Body body;

    /** @param least the text never gets shorter than this. Below it, the whole page scrolls. */
    Fit(Context c, int least) {
        super(c);
        this.least = least;
        setFillViewport(true);
    }

    @Override protected void onMeasure(int width, int height) {
        limit(Integer.MAX_VALUE);
        super.onMeasure(width, height);
        if (body == null || getChildCount() == 0) return;
        int over = getChildAt(0).getMeasuredHeight() - (getMeasuredHeight() - getPaddingTop() - getPaddingBottom());
        if (over <= 0) return;
        limit(Math.max(least, body.getMeasuredHeight() - over));
        super.onMeasure(width, height);
    }

    private void limit(int limit) {
        if (body == null || body.limit == limit) return;
        body.limit = limit;
        // Every parent between here and the text must measure again.
        for (View v = body; v != this && v != null; v = v.getParent() instanceof ViewGroup ? (View) v.getParent() : null) {
            v.forceLayout();
        }
    }

    static final class Body extends ScrollView {
        private int limit = Integer.MAX_VALUE;

        Body(Context c) {
            super(c);
            setVerticalFadingEdgeEnabled(true);
            setScrollbarFadingEnabled(false);
        }

        @Override protected void onMeasure(int width, int height) {
            int most = MeasureSpec.getMode(height) == MeasureSpec.UNSPECIFIED ? limit
                : Math.min(limit, MeasureSpec.getSize(height));
            super.onMeasure(width, most == Integer.MAX_VALUE ? height : MeasureSpec.makeMeasureSpec(most, MeasureSpec.AT_MOST));
        }
    }
}
