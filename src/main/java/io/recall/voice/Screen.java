package io.recall.voice;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.provider.Settings;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.util.function.Consumer;

/** Colours and view helpers shared by every screen. */
abstract class Screen extends Activity {
    static final int INK = 0xff112f2b, TEAL = 0xff007665, MUTED = 0xff506961, MINT = 0xffd9f2ea, RED = 0xff8c3426;
    static final int PAPER = 0xfff8fbfa, WHITE = Color.WHITE;
    static final int NONE = Color.TRANSPARENT;

    boolean appFont() {
        return Reviews.prefs(this).getBoolean("atlasFont", false);
    }

    android.graphics.Typeface clockFont() {
        return appFont() ? getResources().getFont(R.font.inter_medium) : android.graphics.Typeface.DEFAULT;
    }

    int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    GradientDrawable box(int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setCornerRadius(dp(radius));
        shape.setColor(color);
        return shape;
    }

    RippleDrawable ripple(int color, int radius) {
        return new RippleDrawable(ColorStateList.valueOf(0x26000000), box(color, radius), box(WHITE, radius));
    }

    LinearLayout column() {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        return v;
    }

    /** Adds a full-width child to a column, or an equal share to a row. */
    <T extends View> T add(LinearLayout parent, T child, int gap) {
        boolean row = parent.getOrientation() == LinearLayout.HORIZONTAL;
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(row ? 0 : ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT, row ? 1 : 0);
        if (row) p.setMarginStart(dp(gap));
        else p.topMargin = dp(gap);
        parent.addView(child, p);
        return child;
    }

    LinearLayout panel(LinearLayout parent, int gap) {
        LinearLayout v = add(parent, column(), gap);
        v.setPadding(dp(18), dp(16), dp(18), dp(16));
        v.setBackground(ripple(WHITE, 20));
        return v;
    }

    void style(TextView v, CharSequence text, int size, int color, boolean bold) {
        v.setText(text);
        v.setTextSize(size);
        v.setTextColor(color);
        v.setTypeface(getResources().getFont(bold ? R.font.jakarta_bold : R.font.inter_medium));
    }

    TextView label(LinearLayout parent, CharSequence text, int size, int color, boolean bold, int gap) {
        TextView v = new TextView(this);
        style(v, text, size, color, bold);
        return add(parent, v, gap);
    }

    /** Most screens keep the app font. Lock-screen controls use the device default. */
    void controlFont(TextView v, boolean bold) {}

    Button button(LinearLayout parent, int text, int fill, int color, int gap, Runnable click) {
        Button v = new Button(this);
        style(v, getString(text), 16, color, true);
        controlFont(v, true);
        v.setAllCaps(false);
        v.setStateListAnimator(null);
        v.setGravity(Gravity.CENTER);
        v.setMinHeight(dp(52));
        v.setPadding(dp(8), dp(8), dp(8), dp(8));
        v.setBackground(ripple(fill, 16));
        v.setOnClickListener(x -> click.run());
        return add(parent, v, gap);
    }

    /** A row of choices that scrolls sideways. */
    LinearLayout chips(LinearLayout parent, int gap) {
        LinearLayout row = new LinearLayout(this);
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.addView(row);
        add(parent, scroll, gap);
        return row;
    }

    /** A selected chip scrolls into view. */
    void chip(LinearLayout row, CharSequence text, boolean selected, Runnable click) {
        Button v = new Button(this);
        style(v, text, 14, selected ? WHITE : INK, selected);
        v.setAllCaps(false);
        v.setStateListAnimator(null);
        v.setMinWidth(dp(48));
        v.setMinimumWidth(0);
        v.setMinHeight(dp(39));
        v.setPadding(dp(15), dp(6), dp(15), dp(6));
        v.setBackground(ripple(selected ? 0xff123d35 : WHITE, 24));
        v.setSelected(selected);
        v.setOnClickListener(x -> click.run());
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.setMarginEnd(dp(8));
        row.addView(v, p);
        if (selected) v.post(() -> ((View) row.getParent()).scrollTo(Math.max(0, v.getLeft() - dp(60)), 0));
    }

    /** Asks for a folder name. Reuses an existing folder that differs only in capitals. */
    void newFolder(Consumer<String> chosen) {
        folderName(getString(R.string.new_folder), "", chosen);
    }

    java.util.Set<String> pinned() {
        return new java.util.HashSet<>(Reviews.prefs(this).getStringSet("folders", java.util.Collections.emptySet()));
    }

    java.util.Set<String> folderNames(java.util.List<Card> cards) {
        java.util.Set<String> names = Card.folders(cards);
        names.addAll(pinned());
        return names;
    }

    void folderName(String title, String previous, Consumer<String> chosen) {
        EditText name = new EditText(this);
        name.setText(previous);
        name.selectAll();
        name.setHint(R.string.folder_name);
        name.setSingleLine();
        name.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        name.setFilters(new InputFilter[]{new InputFilter.LengthFilter(Card.MAX_FOLDER)});
        LinearLayout box = column();
        box.setPadding(dp(20), dp(8), dp(20), 0);
        add(box, name, 0);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(title).setView(box)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(previous.isEmpty() ? R.string.create : R.string.save_changes, (d, w) -> {
                String text = name.getText().toString().trim();
                for (String folder : folderNames(Card.all(this))) if (!folder.equals(previous) && folder.equalsIgnoreCase(text)) text = folder;
                if (!text.isEmpty()) chosen.accept(text);
            }).create();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        dialog.show();
        name.requestFocus();
    }

    /** Keeps scrolling content clear of the system bars, camera cutout and keyboard. */
    void pad(View scroll) {
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            v.setPadding(0, insets.getSystemWindowInsetTop(), 0, insets.getSystemWindowInsetBottom());
            return insets;
        });
    }

    CharSequence interval(int days) {
        return days == 0 ? getString(R.string.ten_minutes) : getResources().getQuantityString(R.plurals.days, days, days);
    }

    void toast(int text) {
        toast(getString(text));
    }

    void toast(CharSequence text) {
        Toast.makeText(this, text, Toast.LENGTH_LONG).show();
    }

    /** Opens the first settings page this phone has, ending with the app's own details page. */
    void openFirst(Intent... pages) {
        for (Intent page : pages) if (open(page)) return;
        open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, appUri()));
    }

    private boolean open(Intent page) {
        try {
            startActivity(page);
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            return false;
        }
    }

    Uri appUri() {
        return Uri.parse("package:" + getPackageName());
    }
}
