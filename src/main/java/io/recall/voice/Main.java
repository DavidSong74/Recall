package io.recall.voice;

import android.annotation.SuppressLint;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.ScrollView;
import android.widget.EditText;
import android.widget.ImageView;
import java.util.Locale;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.window.OnBackInvokedCallback;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import org.json.JSONException;

/** Home: what is due, how to add a card, and the deck by folder. */
public class Main extends Setup {
    private static final int EXPORT = 1, IMPORT = 2;
    private static final int PRACTICE = 3;

    /** Filter value for archived cards. Folder names are trimmed, so none can equal it. */
    static final String ARCHIVED = " archived";

    ListView list;
    /** Null shows every active card. */
    String filter;
    final Set<String> selected = new LinkedHashSet<>();
    private LinearLayout filters, bar;
    private TextView count, tip;
    private Button archive;
    private String filtersShown;
    private OnBackInvokedCallback back;
    static final int CARDS = 0, FOLDERS = 1, LOCK = 2, SETTINGS = 3;
    int tab;
    private LinearLayout home, navigation, actions, page;
    private ScrollView other;
    private TextView example, title;
    private LinearLayout notices;
    private String query = "";
    Banner banner;
    private boolean shortScreen;
    private List<Card> cards = new ArrayList<>();
    private boolean resumed;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = this::render;

    private final BaseAdapter adapter = new BaseAdapter() {
        @Override public int getCount() { return cards.size(); }
        @Override public Card getItem(int position) { return cards.get(position); }
        @Override public long getItemId(int position) { return position; }
        @Override public View getView(int position, View old, ViewGroup parent) {
            LinearLayout row = old == null ? row() : (LinearLayout) old;
            LinearLayout tile = (LinearLayout) row.getChildAt(0);
            Card card = getItem(position);
            LinearLayout words = (LinearLayout) tile.getChildAt(0);
            ((TextView) words.getChildAt(0)).setText(card.front);
            ((TextView) words.getChildAt(1)).setText(withFolder(card.back, card));
            TextView time = (TextView) tile.getChildAt(1);
            time.setText(card.archived ? getString(R.string.archived_label) : due(card));
            time.setTextColor(card.isDue() ? TEAL : MUTED);
            time.setCompoundDrawablesRelative(icon(R.drawable.ic_clock_3, time.getCurrentTextColor(), 14), null,
                icon(R.drawable.ic_chevron_right, MUTED, 15), null);
            boolean chosen = selected.contains(card.id);
            float top = position == 0 ? dp(18) : 0, bottom = position == cards.size()-1 ? dp(18) : 0;
            android.graphics.drawable.GradientDrawable shade = box(chosen ? MINT : WHITE, 0);
            shade.setCornerRadii(new float[]{top,top,top,top,bottom,bottom,bottom,bottom});
            tile.setBackground(shade);
            tile.setForeground(ripple(NONE, 18));
            row.getChildAt(1).setVisibility(bottom == 0 ? View.VISIBLE : View.GONE);
            tile.setSelected(chosen);
            tile.setOnClickListener(v -> {
                if (selected.isEmpty()) startActivity(new Intent(Main.this, Editor.class).putExtra(Editor.ID, card.id));
                else toggle(card);
            });
            tile.setOnLongClickListener(v -> {
                toggle(card);
                return true;
            });
            return row;
        }
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) {
            filter = state.getString("filter");
            selected.addAll(state.getStringArrayList("selected"));
            query = state.getString("search", "");
            tab = state.getInt("tab");
        }
        shortScreen = getResources().getConfiguration().screenHeightDp < 600;
        LinearLayout root = column();
        root.setBackgroundColor(PAPER);
        home = column();
        root.addView(home, new LinearLayout.LayoutParams(MATCH, 0, 1));
        LinearLayout header = column();
        header.setPadding(dp(20), 0, dp(12), 0);
        LinearLayout top = line(header, 0);
        top.setMinimumHeight(dp(60));
        ImageView logo = new ImageView(this);
        logo.setBackground(box(TEAL, 11));
        logo.setPadding(dp(5),dp(5),dp(5),dp(5));
        logo.setImageDrawable(icon(R.drawable.ic_layers, WHITE, 24));
        top.addView(logo, dp(34), dp(34));
        TextView brand = label(top, "Recall", 26, INK, true, 10);
        brand.setLetterSpacing(-.045f);
        compact(brand, 26);
        action(top, R.drawable.ic_search, "Search cards", this::search);
        filters = chips(header, 0);
        filters.setPadding(0, dp(3), dp(8), dp(9));
        if (!shortScreen) add(home, header, 0);

        list = new ListView(this);
        list.setDivider(null);
        list.setSelector(android.R.color.transparent);
        list.setItemsCanFocus(true);
        FrameLayout deck = new FrameLayout(this);
        home.addView(deck, new LinearLayout.LayoutParams(MATCH, 0, 1));
        LinearLayout cover = column();
        cover.setPadding(dp(20), 0, dp(20), 0);
        banner = new Banner(this);
        cover.addView(banner, MATCH, banner.expanded);
        LinearLayout section = line(cover, 0);
        section.getLayoutParams().height = dp(51);
        title = label(section, "Flashcards", 18, INK, true, 0);
        compact(title, 18);
        TextView order = new TextView(this);
        style(order, "Due time", 13, MUTED, false);
        compact(order, 13);
        glyph(order, R.drawable.ic_arrow_down_wide_narrow, 16);
        section.addView(order, WRAP, WRAP);
        LinearLayout lead = column();
        if (shortScreen) {
            add(lead, header, 0);
            add(lead, cover, 0);
            banner.fold(banner.expanded);
            deck.addView(list);
        } else {
            // Only the spacer scrolls out. The compact illustration stays above the rows.
            lead.setMinimumHeight(banner.expanded - banner.folded);
            FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(MATCH, MATCH);
            params.topMargin = banner.folded + dp(51);
            deck.addView(list, params);
            deck.addView(cover, MATCH, WRAP);
            list.setOnScrollListener(new android.widget.AbsListView.OnScrollListener() {
                public void onScrollStateChanged(android.widget.AbsListView v, int state) {}
                public void onScroll(android.widget.AbsListView v, int first, int shown, int total) {
                    // ListView also calls this while laying out a replacement adapter.
                    // Resize the sibling after that pass so its layout request is honoured.
                    if (shown > 0) banner.follow(first == 0 ? -v.getChildAt(0).getTop() : banner.expanded);
                }
            });
        }
        LinearLayout intro = column();
        intro.addView(lead);
        notices = add(intro, column(), 0);
        notices.setPadding(dp(20), 0, dp(20), 0);
        list.addHeaderView(intro, null, false);
        LinearLayout footer = column();
        footer.setPadding(dp(20), 0, dp(20), dp(10));
        example = label(footer, "", 16, MUTED, false, 6);

        tip = label(footer, getString(R.string.hold_tip), 13, MUTED, false, 12);
        list.addFooterView(footer, null, false);
        list.setAdapter(adapter);

        actions = line(home, 0);
        actions.setPadding(dp(20), dp(9), dp(20), dp(12));
        Button dictate = button(actions, R.string.dictate, TEAL, WHITE, 0, () -> newCard(true));
        Button type = button(actions, R.string.type, MINT, DARK, 10, () -> newCard(false));
        ((LinearLayout.LayoutParams) dictate.getLayoutParams()).weight = 1.9f;
        compact(dictate, 16);
        compact(type, 16);
        centeredIcon(dictate, R.drawable.ic_mic);
        centeredIcon(type, R.drawable.ic_keyboard);
        add(home, bar = selectionBar(), 0);
        other = new ScrollView(this);
        page = column();
        page.setPadding(dp(20), 0, dp(20), dp(24));
        other.addView(page);
        root.addView(other, new LinearLayout.LayoutParams(MATCH, 0, 1));
        navigation = add(root, new LinearLayout(this), 0);
        pad(root);
        setContentView(root);
    }

    void tab(int index) {
        tab = index;
        other.scrollTo(0, 0);
        render();
    }

    private void search() {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setHint("Question or answer");
        input.setText(query);
        input.selectAll();
        LinearLayout box = column();
        box.setPadding(dp(20), dp(8), dp(20), 0);
        add(box, input, 0);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Search this deck").setView(box)
            .setPositiveButton("Search", (d,w) -> searchFor(input.getText().toString().trim()))
            .setNeutralButton("Clear", (d,w) -> searchFor(""))
            .setNegativeButton(R.string.cancel, null).create();
        input.setOnEditorActionListener((v, action, event) -> {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            return true;
        });
        dialog.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        dialog.show();
        input.requestFocus();
    }

    void searchFor(String text) {
        query = text;
        render();
        list.setSelection(0);
    }

    private LinearLayout selectionBar() {
        LinearLayout v = column();
        v.setBackgroundColor(WHITE);
        v.setElevation(dp(8));
        v.setPadding(dp(12), dp(4), dp(12), dp(8));
        LinearLayout top = add(v, new LinearLayout(this), 0);
        top.setGravity(Gravity.CENTER_VERTICAL);
        count = label(top, "", 16, INK, true, 0);
        count.setPadding(dp(8), 0, 0, 0);
        button(top, R.string.select_all, NONE, TEAL, 0, () -> {
            for (Card card : cards) selected.add(card.id);
            render();
        });
        button(top, R.string.cancel, NONE, TEAL, 0, this::endSelection);
        LinearLayout actions = add(v, new LinearLayout(this), 0);
        button(actions, R.string.move, MINT, INK, 0, this::move);
        archive = button(actions, R.string.archive, MINT, INK, 8, () -> setArchived(!ARCHIVED.equals(filter)));
        button(actions, R.string.delete_short, MINT, RED, 8, this::delete);
        return v;
    }

    private void toggle(Card card) {
        if (!selected.remove(card.id)) selected.add(card.id);
        Reviews.prefs(this).edit().putBoolean("held", true).apply();
        render();
    }

    private void endSelection() {
        selected.clear();
        render();
    }

    /** Applies a change to every selected card as it is stored now, then ends the selection. */
    private int change(Consumer<Card> change) {
        int changed = 0;
        for (String id : selected) {
            Card card = Card.load(this, id);
            if (card == null) continue;
            change.accept(card);
            card.save(this);
            changed++;
        }
        Reviews.refresh(this);
        endSelection();
        return changed;
    }

    private void move() {
        List<String> names = new ArrayList<>(folderNames(Card.all(this)));
        List<String> choices = new ArrayList<>(names);
        choices.add(0, getString(R.string.no_folder));
        choices.add(getString(R.string.new_folder_chip));
        new AlertDialog.Builder(this).setTitle(R.string.move_to)
            .setItems(choices.toArray(new String[0]), (d, i) -> {
                if (i > names.size()) newFolder(this::moveTo);
                else moveTo(i == 0 ? "" : names.get(i - 1));
            }).show();
    }

    void moveTo(String folder) {
        int n = change(card -> card.folder = folder);
        toast(getResources().getQuantityString(R.plurals.moved, n, n));
    }

    void setArchived(boolean on) {
        int n = change(card -> card.archived = on);
        toast(getResources().getQuantityString(on ? R.plurals.archived : R.plurals.restored, n, n));
    }

    private void delete() {
        int n = selected.size();
        new AlertDialog.Builder(this).setMessage(getResources().getQuantityString(R.plurals.delete_cards, n, n))
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.delete_short, (d, w) -> {
                SharedPreferences.Editor edit = Card.db(this).edit();
                for (String id : selected) edit.remove(id);
                edit.apply();
                Reviews.refresh(this);
                endSelection();
            }).show();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("filter", filter);
        state.putInt("tab", tab);
        state.putString("search", query);
        state.putStringArrayList("selected", new ArrayList<>(selected));
    }

    /** While cards are selected, Back ends the selection instead of leaving the app. */
    private void catchBack(boolean on) {
        if (Build.VERSION.SDK_INT < 33 || on == (back != null)) return;
        if (on) getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, back = this::goBack);
        else {
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(back);
            back = null;
        }
    }

    /** Used before Android 13. */
    @SuppressLint("GestureBackNavigation")
    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() {
        if (selected.isEmpty() && query.isEmpty() && tab == CARDS) super.onBackPressed();
        else goBack();
    }

    private void goBack() {
        if (tab != CARDS) tab(CARDS);
        else if (!selected.isEmpty()) endSelection();
        else searchFor("");
    }

    private LinearLayout row() {
        LinearLayout row = column();
        row.setPadding(dp(20), 0, dp(20), 0);
        LinearLayout tile = line(row, 0);
        tile.setMinimumHeight(dp(70));
        tile.setPadding(dp(15), dp(10), dp(10), dp(10));
        LinearLayout words = add(tile, column(), 0);
        TextView front = label(words, "", 16, INK, true, 0);
        front.setMaxLines(2);
        front.setEllipsize(TextUtils.TruncateAt.END);
        TextView back = label(words, "", 14, MUTED, false, 3);
        back.setMaxLines(1);
        back.setEllipsize(TextUtils.TruncateAt.END);
        TextView time = new TextView(this);
        style(time, "", 12, MUTED, false);
        compact(time, 12);
        time.setPadding(dp(6), 0, 0, 0);
        time.setCompoundDrawablePadding(dp(5));
        tile.addView(time, WRAP, WRAP);
        View divider = new View(this);
        divider.setBackgroundColor(LINE);
        row.addView(divider, MATCH, 1);
        return row;
    }

    private CharSequence withFolder(CharSequence text, Card card) {
        return card.folder.isEmpty() || card.folder.equals(filter) ? text : text + " · " + card.folder;
    }

    private CharSequence due(Card card) {
        long now = System.currentTimeMillis(), wait = card.due - now;
        if (wait <= 0) return getString(R.string.due_now);
        if (wait < Logic.MIN) return getString(R.string.due_soon);
        long unit = wait < 60 * Logic.MIN ? Logic.MIN : wait < Logic.DAY ? 60 * Logic.MIN : Logic.DAY;
        long n = 1 + (wait - 1) / unit;
        return "In " + n + (unit == Logic.MIN ? " min" : (unit == Logic.DAY ? " day" : " hour") + (n == 1 ? "" : "s"));
    }

    private void newCard(boolean speak) {
        startActivity(new Intent(this, Editor.class).putExtra(Editor.SPEAK, speak)
            .putExtra(Editor.FOLDER, ARCHIVED.equals(filter) ? null : filter));
    }

    void show(String choice) {
        tab = CARDS;
        query = "";
        filter = choice;
        selected.clear();
        render();
        list.setSelection(0);
        if (!shortScreen) banner.follow(0);
    }

    /** Hidden until there is something to filter by. */
    private void drawFilters(Set<String> folders, boolean archived) {
        String shown = filter + "\n" + folders + "\n" + archived;
        if (shown.equals(filtersShown)) return;
        filtersShown = shown;
        filters.removeAllViews();
        ((View) filters.getParent()).setVisibility(folders.isEmpty() && !archived ? View.GONE : View.VISIBLE);
        chip(filters, getString(R.string.all), filter == null, () -> show(null));
        for (String folder : folders) chip(filters, folder.isEmpty() ? "Unfiled" : folder, folder.equals(filter), () -> show(folder));
        if (archived) chip(filters, getString(R.string.archived_label), ARCHIVED.equals(filter), () -> show(ARCHIVED));
    }

    @Override void redrawSetup() {
        other.scrollTo(0, 0);
        render();
    }

    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(request, permissions, results);
        Reviews.refresh(this);
        render();
    }

    private void notices(List<Card> all) {
        notices.removeAllViews();
        SharedPreferences prefs = Reviews.prefs(this);
        String id = prefs.getString(Reviews.FIRST_PRACTICE, null);
        Card first = id == null ? null : Card.load(this, id);
        if (first != null && !first.archived && !first.isDue() && first.history.length() == 0) {
            LinearLayout box = panel(notices, 4);
            label(box, "First card saved", 18, INK, true, 0);
            String time = android.text.format.DateFormat.getTimeFormat(this).format(new java.util.Date(first.due));
            label(box, "First review at " + time + ". Practice won’t change the schedule.", 14, MUTED, false, 6);
            button(box, R.string.try_now, TEAL, WHITE, 12, () ->
                startActivityForResult(new Intent(this, Review.class).putExtra(Review.PRACTICE, id), PRACTICE));
            button(box, R.string.reminders, MINT, TEAL, 6, () -> {
                prefs.edit().remove(Reviews.FIRST_PRACTICE).apply();
                tab(LOCK);
            });
            button(box, R.string.add_more, NONE, TEAL, 4, () -> {
                prefs.edit().remove(Reviews.FIRST_PRACTICE).apply();
                newCard(false);
            });
        } else {
            if (id != null) prefs.edit().remove(Reviews.FIRST_PRACTICE).apply();
            if (Reviews.needsSetup(this) && Card.firstActive(all) != null)
                button(notices, R.string.reminders, MINT, TEAL, 4, () -> tab(LOCK));
        }
        if (all.size() >= 20 && !prefs.contains("lastExport") && !prefs.getBoolean("backupDismissed", false)) {
            item(group(notices, null), R.drawable.ic_upload, "Back up your deck", "",
                "Uninstalling deletes local cards. Save a copy.", () ->
                    new AlertDialog.Builder(this).setTitle("Save a backup?")
                        .setMessage("Choose a private location. The file contains readable cards and review history.")
                        .setPositiveButton("Export", (d,i) -> pick(EXPORT))
                        .setNegativeButton("Dismiss", (d,i) -> {
                            prefs.edit().putBoolean("backupDismissed", true).apply();
                            render();
                        }).show());
        }
    }

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        Reviews.refresh(this);
        render();
    }

    @Override protected void onPause() {
        resumed = false;
        handler.removeCallbacks(tick);
        super.onPause();
    }

    /** Updates views in place, so the list keeps its scroll position. */
    void render() {
        handler.removeCallbacks(tick);

        home.setVisibility(tab == CARDS ? View.VISIBLE : View.GONE);
        other.setVisibility(tab == CARDS ? View.GONE : View.VISIBLE);
        if (!Integer.valueOf(tab).equals(navigation.getTag())) {
            navigation.setTag(tab);
            dock(navigation, tab, this::tab);
        }
        if (tab != CARDS) {
            catchBack(true);
            page.removeAllViews();
            if (tab == LOCK) {
                lockPage(page);
                if (resumed && Reviews.testing(this)) {
                    long end = Reviews.prefs(this).getLong(Reviews.TEST_TIME, 0) + Logic.MIN;
                    handler.postDelayed(tick, Math.max(100, end - System.currentTimeMillis() + 50));
                }
            }
            if (tab == FOLDERS) foldersPage();
            if (tab == SETTINGS) settingsPage();
            return;
        }
        List<Card> all = Card.all(this);
        int due = 0;
        long next = Logic.MIN;
        boolean anyArchived = false;
        Set<String> folders = new LinkedHashSet<>(), ids = new HashSet<>();
        List<Card> active = new ArrayList<>();
        for (Card card : all) {
            anyArchived |= card.archived;
            if (card.archived) continue;
            active.add(card);
            if (card.isDue()) due++;
            else next = Math.min(next, card.due - System.currentTimeMillis());
        }
        folders.addAll(folderNames(active));
        if ("".equals(filter)) folders.add("");
        // The last card may have left the folder being shown.
        if (ARCHIVED.equals(filter) ? !anyArchived : filter != null && !folders.contains(filter)) filter = null;
        cards = new ArrayList<>();
        String needle = query.toLowerCase(Locale.ROOT);
        for (Card card : all) {
            boolean shown = card.archived ? ARCHIVED.equals(filter) : filter == null || filter.equals(card.folder);
            if (!shown || (!needle.isEmpty() && !(card.front + "\n" + card.back)
                    .toLowerCase(Locale.ROOT).contains(needle))) continue;
            cards.add(card);
            ids.add(card.id);
        }
        selected.retainAll(ids);
        drawFilters(folders, anyArchived);
        boolean selecting = !selected.isEmpty();
        catchBack(selecting || !query.isEmpty());
        actions.setVisibility(selecting ? View.GONE : View.VISIBLE);
        navigation.setVisibility(selecting ? View.GONE : View.VISIBLE);
        bar.setVisibility(selecting ? View.VISIBLE : View.GONE);
        count.setText(getString(R.string.selected, selected.size()));
        archive.setText(ARCHIVED.equals(filter) ? R.string.restore : R.string.archive);
        tip.setVisibility(cards.size() > 1 && !Reviews.prefs(this).getBoolean("held", false) ? View.VISIBLE : View.GONE);
        notices(all);
        String heading = filter == null ? "All cards" : ARCHIVED.equals(filter) ? "Archived"
            : filter.isEmpty() ? "Unfiled" : filter;
        String summary = cards.isEmpty() ? "Add a card" : ARCHIVED.equals(filter) ? "Reviews paused"
            : "Next " + due(cards.get(0)).toString().toLowerCase(Locale.ROOT);
        if (!query.isEmpty() && cards.isEmpty()) summary = "No matches";
        if (due > 0) summary = filter == null && query.isEmpty()
            ? getResources().getQuantityString(R.plurals.review, due, due) : "Review all · " + due;
        boolean add = due == 0 && cards.isEmpty() && query.isEmpty();
        banner.bind(all.isEmpty() ? "Welcome" : heading, cards.size(), summary, filter == null, due > 0 || add,
            () -> { if (add) newCard(false); else startActivity(new Intent(this, Review.class)); });
        example.setVisibility(cards.isEmpty() ? View.VISIBLE : View.GONE);
        example.setText(!query.isEmpty() ? "No matching cards in this deck." : all.isEmpty()
            ? "Remember a little at a time. Recall brings cards back when they’re due, in the app or on your lock screen.\n\n"
                + "Tap Type to write both sides, or dictate in English.\n“Question, what is the capital of Australia? Answer, Canberra.”\n\n"
                + "Try it immediately. First review in " + Reviews.prefs(this).getInt("first", 10) + " min."
            : getString(R.string.example));
        title.setText(query.isEmpty() ? "Flashcards" : "×  " + query);
        title.setOnClickListener(query.isEmpty() ? null : v -> searchFor(""));
        adapter.notifyDataSetChanged();
        handler.removeCallbacks(tick);
        if (resumed) handler.postDelayed(tick, Math.max(1000, next));
    }

    private void foldersPage() {
        List<Card> all = Card.all(this);
        java.util.Map<String,Integer> totals = new java.util.HashMap<>();
        int archived = 0;
        for (Card c : all) {
            if (c.archived) archived++;
            else totals.merge(c.folder, 1, Integer::sum);
        }
        Set<String> names = folderNames(all);
        names.removeIf(name -> !totals.containsKey(name) && !pinned().contains(name));
        LinearLayout top = heading(page, "Folders");
        Button create = button(top, R.string.new_folder, TEAL, WHITE, 4, () -> newFolder(name -> {
            Set<String> saved = pinned();
            saved.add(name);
            Reviews.prefs(this).edit().putStringSet("folders", saved).apply();
            show(name);
        }));
        create.setLayoutParams(new LinearLayout.LayoutParams(WRAP, WRAP));
        create.setPadding(dp(15), dp(8), dp(15), dp(8));
        compact(create, 14);
        create.setMinHeight(dp(42));
        glyph(create, R.drawable.ic_plus, 17);
        int filed = all.size() - archived - totals.getOrDefault("", 0);
        label(page, names.size() + (names.size() == 1 ? " folder" : " folders") + " · " + quantity(filed), 14, MUTED, false, 0);
        for (String name : names) {
            LinearLayout tile = add(page, column(), 14);
            tile.setBackground(box(MINT, 20));
            tile.setClipToOutline(true);
            tile.setForeground(ripple(NONE, 20));
            tile.setOnClickListener(v -> show(name));
            android.widget.FrameLayout cover = new FrameLayout(this);
            tile.addView(cover, MATCH, dp(120));
            ImageView image = new ImageView(this);
            image.setImageResource(Banner.art(name));
            image.setScaleType(ImageView.ScaleType.FIT_XY);
            cover.addView(image, MATCH, MATCH);
            LinearLayout words = column();
            words.setPadding(dp(18), 0, 0, 0);
            cover.addView(words, MATCH, MATCH);
            LinearLayout menu = line(words, 0);
            action(menu, R.drawable.ic_ellipsis, "Manage " + name, () -> folderMenu(name));
            TextView title = label(words, name, 22, DARK, true, 0);
            compact(title, 22);
            title.getLayoutParams().width = dp(getResources().getConfiguration().screenWidthDp / 2 - 28);
            label(words, quantity(totals.getOrDefault(name, 0)), 13, DARK, false, 2);
        }
        LinearLayout more = group(page, null);
        item(more, R.drawable.ic_folder_open, "Unfiled", quantity(totals.getOrDefault("", 0)), null, () -> show(""));
        item(more, R.drawable.ic_archive, "Archived", quantity(archived), null,
            archived == 0 ? () -> toast("No archived cards") : () -> show(ARCHIVED));
    }

    private String quantity(int n) {
        return n + (n == 1 ? " card" : " cards");
    }

    private void folderMenu(String name) {
        new AlertDialog.Builder(this).setTitle(name)
            .setItems(new String[]{"Rename", "Move cards", "Archive active cards", "Remove folder"}, (dialog, option) -> {
                if (option == 0) {
                    folderName("Rename folder", name, newName -> {
                        if (!newName.equals(name) && folderNames(Card.all(this)).contains(newName)) {
                            toast("That folder already exists");
                        } else rename(name, newName);
                    });
                } else if (option == 3) {
                    new AlertDialog.Builder(this).setTitle("Remove " + name + "?")
                        .setMessage("Cards will become unfiled. Archived cards will stay archived.")
                        .setPositiveButton("Remove", (d,w) -> rename(name, ""))
                        .setNegativeButton(R.string.cancel, null).show();
                } else {
                    Runnable apply = () -> {
                        show(name);
                        for (Card card : cards) selected.add(card.id);
                        if (selected.isEmpty()) { toast("No active cards"); return; }
                        if (option == 2) setArchived(true);
                        else { render(); move(); }
                    };
                    if (option == 1) apply.run();
                    else new AlertDialog.Builder(this).setMessage("Archive all active cards in " + name + "?")
                        .setPositiveButton(R.string.archive, (d,w) -> apply.run())
                        .setNegativeButton(R.string.cancel, null).show();
                }
            }).show();
    }

    void rename(String old, String name) {
        Set<String> saved = pinned();
        saved.remove(old);
        if (!name.isEmpty()) saved.add(name);
        SharedPreferences prefs = Reviews.prefs(this);
        SharedPreferences.Editor preference = prefs.edit().putStringSet("folders", saved);
        if (old.equals(prefs.getString(Editor.FOLDER, null))) preference.putString(Editor.FOLDER, name);
        preference.apply();
        SharedPreferences.Editor edit = Card.db(this).edit();
        for (Card c : Card.all(this)) if (c.folder.equals(old)) {
            c.folder = name;
            edit.putString(c.id, c.json().toString());
        }
        edit.apply();
        if (old.equals(filter)) filter = name.isEmpty() ? null : name;
        render();
    }

    private void settingsPage() {
        heading(page, "Settings");
        LinearLayout reviews = group(page, "Reviews");
        option(reviews, R.drawable.ic_clock_3, "First review", "first", 10, " min", new int[]{1,5,10,15,30,60});
        option(reviews, R.drawable.ic_brain, "Target retention", "retention", 90, "%", new int[]{80,85,90,95});
        option(reviews, R.drawable.ic_calendar_days, "Maximum interval", "maximum", 365, " days", new int[]{30,60,90,180,365});
        long last = Reviews.prefs(this).getLong("lastExport", 0);
        LinearLayout data = group(page, "Your data");
        label(page, "Uninstalling deletes your local deck. Keep backups private. They include readable questions, answers and history.", 14, MUTED, false, 10);
        label(page, last == 0 ? "No backup exported yet" : "Last export · "
            + java.text.DateFormat.getDateTimeInstance(2, 3).format(new java.util.Date(last)), 14, TEAL, true, 6);
        item(data, R.drawable.ic_upload, "Export deck", "", "Save cards and review history", () -> pick(EXPORT));
        item(data, R.drawable.ic_download, "Import deck", "", "Add missing cards from a backup", () -> pick(IMPORT));
        LinearLayout about = group(page, "About");
        item(about, R.drawable.ic_book_open, "How Recall works", "", null, () -> info("How Recall works",
            "Dictate “Question … Answer …” or type both sides. Hold a card to move or archive it.\n\n"
            + "FSRS adapts to each rating. Higher retention means more frequent reviews. Again returns in 10 minutes. "
            + "Changing settings leaves current due dates intact.\n\nTap a folder’s menu to organise all its cards."));
        item(about, R.drawable.ic_shield_check, "Privacy", "", null, () -> info("Privacy",
            "Your deck stays on this phone unless you export it. Your speech service may process audio online. "
            + getString(R.string.setup_privacy)));
        label(page, "Recall 1.7 for Android", 13, MUTED, false, 18).setGravity(Gravity.CENTER);
    }

    private void option(LinearLayout group, int icon, String title, String key, int fallback, String unit, int[] values) {
        int current = Reviews.prefs(this).getInt(key, fallback);
        String[] choices = new String[values.length];
        int selectedIndex = 0;
        for (int i = 0; i < values.length; i++) {
            choices[i] = values[i] + unit;
            if (values[i] == current) selectedIndex = i;
        }
        int checked = selectedIndex;
        item(group, icon, title, current + unit, key.equals("retention") ? "FSRS scheduling" : null,
            () -> new AlertDialog.Builder(this).setTitle(title).setSingleChoiceItems(choices, checked, (d, i) -> {
                Reviews.prefs(this).edit().putInt(key, values[i]).apply();
                d.dismiss();
                render();
            }).setNegativeButton(R.string.cancel, null).show());
    }

    private void pick(int request) {
        Intent i = new Intent(request == EXPORT ? Intent.ACTION_CREATE_DOCUMENT : Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE);
        // Some file managers label JSON as plain or binary data, so import accepts any file and checks it.
        if (request == EXPORT) i.setType("application/json").putExtra(Intent.EXTRA_TITLE, "recall-cards.json");
        else i.setType("*/*");
        try {
            startActivityForResult(i, request);
        } catch (ActivityNotFoundException e) {
            toast(R.string.no_files);
        }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == PRACTICE) {
            if (result == RESULT_OK) {
                Reviews.prefs(this).edit().remove(Reviews.FIRST_PRACTICE).apply();
                new AlertDialog.Builder(this).setTitle("Practice complete")
                    .setMessage("Your rating wasn’t saved. Your first review is still on schedule.")
                    .setPositiveButton("Set up reminders", (d,i) -> tab(LOCK))
                    .setNegativeButton("Done", null).show();
            }
            return;
        }
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        Uri file = data.getData();
        // The file may live in cloud storage, so keep it off the main thread.
        new Thread(() -> {
            try {
                if (request == EXPORT) {
                    List<Card> snapshot = Card.all(this);
                    try (OutputStream out = getContentResolver().openOutputStream(file, "wt")) {
                        if (out == null) throw new IOException();
                        try (OutputStreamWriter writer = new OutputStreamWriter(out, StandardCharsets.UTF_8)) {
                            Backup.write(writer, snapshot);
                        }
                    }
                    Reviews.prefs(this).edit().putLong("lastExport", System.currentTimeMillis()).apply();
                    runOnUiThread(() -> {
                        if (!isDestroyed()) {
                            render();
                            toast("Exported " + snapshot.size() + " cards");
                        }
                    });
                } else {
                    Backup.Restore restore;
                    try (InputStream in = getContentResolver().openInputStream(file)) {
                        if (in == null) throw new IOException();
                        restore = Backup.read(new InputStreamReader(in, StandardCharsets.UTF_8));
                    }
                    runOnUiThread(() -> {
                        restore.apply(this);
                        Reviews.refresh(this);
                        if (!isDestroyed() && !isFinishing()) {
                            render();
                            info("Import complete", "Added " + restore.added + "  ·  Already present " + restore.duplicates
                                + "  ·  Invalid " + restore.skipped + "\n\nExisting cards were left unchanged.");
                        }
                    });
                }
            } catch (JSONException e) {
                runOnUiThread(() -> toast(e.getMessage() + ". Choose a Recall backup."));
            } catch (IOException | RuntimeException e) {
                runOnUiThread(() -> toast(request == EXPORT ? "Couldn’t write backup. Check storage and file access."
                    : "Couldn’t read backup. Check file access and try again."));
            }
        }).start();
    }
}
