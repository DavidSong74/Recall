package io.recall.voice;

import android.annotation.SuppressLint;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.Locale;

/** Crossfade the two Atlas illustrations as the deck's leading spacer scrolls away. */
@SuppressLint("ViewConstructor")
final class Banner extends FrameLayout {
    final int expanded, folded;
    private final ImageView image, mini;
    private final TextView name, count, next;
    private final Atlas host;
    private int artwork;

    static int art(String folder) {
        String key = folder.toLowerCase(Locale.ROOT);
        if (key.contains("french") || key.contains("français")) return R.drawable.paris;
        if (key.contains("biolog") || key.contains("nature")) return R.drawable.leaf;
        if (key.contains("design") || key.contains("math")) return R.drawable.shapes;
        return new int[]{R.drawable.leaf, R.drawable.shapes}[key.hashCode() & 1];
    }

    Banner(Atlas host) {
        super(host);
        this.host = host;
        expanded = host.dp(155);
        folded = host.dp(93);
        setBackground(host.box(Atlas.MINT, 21));
        setClipToOutline(true);
        image = layer();
        mini = layer();
        LinearLayout words = host.column();
        words.setPadding(host.dp(18), 0, 0, 0);
        count = host.label(words, "", 11, Atlas.DARK, true, 0);
        count.setLetterSpacing(.1f);
        name = host.label(words, "", 33, Atlas.DARK, true, 1);
        name.setLetterSpacing(-.04f);
        next = host.label(words, "", 13, Atlas.DARK, true, 6);
        host.compact(count, 11);
        host.compact(name, 33);
        host.compact(next, 13);
        addView(words, new LayoutParams(-1, -2, Gravity.CENTER_VERTICAL));
        fold(0);
    }

    private ImageView layer() {
        ImageView view = new ImageView(host);
        view.setScaleType(ImageView.ScaleType.FIT_XY);
        addView(view, -1, -1);
        return view;
    }

    void bind(String title, int total, String upcoming, boolean all, boolean due, Runnable review) {
        int art = all ? R.drawable.paris : art(title);
        if (art != artwork) {
            artwork = art;
            image.setImageResource(art);
            mini.setImageResource(art == R.drawable.paris ? R.drawable.mini : art);
        }
        count.setText(total == 1 ? "1 CARD" : total + " CARDS");
        name.setText(title);
        next.setText(upcoming);
        next.setBackground(due ? host.box(Atlas.DARK, 16) : null);
        next.setTextColor(due ? Atlas.WHITE : Atlas.DARK);
        host.glyph(next, due ? R.drawable.ic_layers : R.drawable.ic_clock_3, 15);
        next.setPadding(due ? host.dp(10) : 0, due ? host.dp(5) : 0, due ? host.dp(10) : 0, due ? host.dp(5) : 0);
        setOnClickListener(due ? v -> review.run() : null);
        setClickable(due);
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int width = (int) (MeasureSpec.getSize(widthSpec) * .57f);
        name.getLayoutParams().width = width;
        count.getLayoutParams().width = width;
        next.getLayoutParams().width = width;
        super.onMeasure(widthSpec, heightSpec);
    }

    private int scrollOffset;
    private final Runnable resize = () -> fold(scrollOffset);

    void follow(int offset) {
        scrollOffset = offset;
        removeCallbacks(resize);
        post(resize);
    }

    void fold(int offset) {
        int height = expanded - Math.min(expanded - folded, Math.max(0, offset));
        if (getLayoutParams() != null && getLayoutParams().height == height) return;
        float fraction = (expanded - height) / (float) (expanded - folded);
        mini.setAlpha(fraction);
        count.setAlpha(1 - fraction);
        count.getLayoutParams().height = Math.round(host.dp(17) * (1 - fraction));
        host.compact(name, Math.round(33 - 10 * fraction));
        if (getLayoutParams() != null) {
            getLayoutParams().height = height;
            requestLayout();
        }
    }
}
