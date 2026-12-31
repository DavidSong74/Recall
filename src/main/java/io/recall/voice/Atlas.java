package io.recall.voice;

import android.app.AlertDialog;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Shared controls for the four home tabs. */
abstract class Atlas extends Screen {
    static final int LINE = 0xffe2ebe7, DARK = 0xff123d35;
    static final int MATCH = -1, WRAP = -2;

    Drawable icon(int resource, int color, int size) {
        Drawable d = getDrawable(resource).mutate();
        d.setTint(color);
        d.setBounds(0, 0, dp(size), dp(size));
        return d;
    }

    void glyph(TextView v, int resource, int size) {
        v.setCompoundDrawablesRelative(icon(resource, v.getCurrentTextColor(), size), null, null, null);
        v.setCompoundDrawablePadding(dp(7));
    }

    // Span keeps the icon and text centred together even on full-width buttons.
    void centeredIcon(Button button, int resource) {
        android.text.SpannableString caption = new android.text.SpannableString("  " + button.getText());
        caption.setSpan(new android.text.style.ImageSpan(icon(resource, button.getCurrentTextColor(), 19)),
            0, 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        button.setText(caption);
    }

    ImageView action(LinearLayout row, int resource, String name, Runnable click) {
        ImageView v = new ImageView(this);
        row.addView(v, dp(48), dp(48));
        v.setImageDrawable(icon(resource, INK, 22));
        v.setPadding(dp(13), dp(13), dp(13), dp(13));
        v.setContentDescription(name);
        v.setBackground(ripple(NONE, 24));
        v.setOnClickListener(b -> click.run());
        return v;
    }

    void compact(TextView v, int size) {
        v.setMaxLines(1);
        v.setEllipsize(TextUtils.TruncateAt.END);
        v.setTextSize(TypedValue.COMPLEX_UNIT_PX, dp(size) * Math.min(1.25f,
            getResources().getConfiguration().fontScale));
    }

    LinearLayout line(LinearLayout parent, int gap) {
        LinearLayout v = add(parent, new LinearLayout(this), gap);
        v.setGravity(Gravity.CENTER_VERTICAL);
        return v;
    }

    LinearLayout heading(LinearLayout parent, String name) {
        LinearLayout h = line(parent, 0);
        h.setMinimumHeight(dp(60));
        TextView title = label(h, name, 28, INK, true, 0);
        title.setLetterSpacing(-.04f);
        return h;
    }

    LinearLayout group(LinearLayout page, String title) {
        if (title != null) label(page, title, 17, INK, true, 18);
        LinearLayout g = add(page, column(), 10);
        android.graphics.drawable.GradientDrawable shape = box(WHITE, 20);
        shape.setStroke(dp(1), LINE);
        g.setBackground(shape);
        g.setPadding(dp(14), dp(2), dp(14), dp(2));
        return g;
    }

    LinearLayout item(LinearLayout group, int image, String name, String value, String detail, Runnable click) {
        if (group.getChildCount() > 0) {
            View divider = new View(this);
            divider.setBackgroundColor(LINE);
            group.addView(divider, MATCH, 1);
        }
        LinearLayout row = line(group, 0);
        row.setMinimumHeight(dp(60));
        row.setPadding(0, dp(10), 0, dp(10));
        ImageView img = new ImageView(this);
        img.setImageDrawable(icon(image, TEAL, 20));
        row.addView(img, dp(20), dp(20));
        LinearLayout words = add(row, column(), 12);
        label(words, name, 15, INK, true, 0);
        if (detail != null) label(words, detail, 13, MUTED, false, 3);
        TextView end = new TextView(this);
        style(end, value, 13, TEAL, false);
        end.setPadding(dp(6), 0, 0, 0);
        if (click != null) {
            end.setCompoundDrawablesRelative(null, null, icon(R.drawable.ic_chevron_right, MUTED, 16), null);
            row.setBackground(ripple(NONE, 12));
            row.setOnClickListener(v -> click.run());
        }
        row.addView(end, WRAP, WRAP);
        return row;
    }

    void info(String title, String message) {
        new AlertDialog.Builder(this).setTitle(title).setMessage(message)
            .setPositiveButton(android.R.string.ok, null).show();
    }

    void dock(LinearLayout row, int active, java.util.function.IntConsumer choose) {
        row.removeAllViews();
        row.setBackgroundColor(WHITE);
        row.setElevation(dp(3));
        boolean shortScreen = getResources().getConfiguration().screenHeightDp < 500;
        int[] icons = {R.drawable.ic_layers, R.drawable.ic_folder, R.drawable.ic_lock_keyhole, R.drawable.ic_settings};
        String[] names = {"Cards", "Folders", "Lock screen", "Settings"};
        for (int i = 0; i < icons.length; i++) {
            int index = i;
            boolean on = active == i;
            int color = on ? TEAL : MUTED;
            LinearLayout cell = add(row, column(), 0);
            cell.setGravity(Gravity.CENTER);
            cell.setMinimumHeight(dp(shortScreen ? 48 : 72));
            cell.setSelected(on);
            cell.setBackground(ripple(NONE, 18));
            cell.setOnClickListener(v -> choose.accept(index));
            ImageView img = new ImageView(this);
            img.setImageDrawable(icon(icons[i], color, 22));
            img.setPadding(dp(17), dp(5), dp(17), dp(5));
            if (on) img.setBackground(box(MINT, 22));
            cell.addView(img, dp(56), dp(32));
            if (shortScreen) cell.setContentDescription(names[i]);
            else {
                TextView text = label(cell, names[i], 12, color, on, 3);
                text.setGravity(Gravity.CENTER);
                compact(text, 12);
                text.setAutoSizeTextTypeUniformWithConfiguration(10, 13, 1, TypedValue.COMPLEX_UNIT_DIP);
            }
        }
    }
}
