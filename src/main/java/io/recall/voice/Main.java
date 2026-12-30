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
import android.text.format.DateUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.window.OnBackInvokedCallback;
import java.io.ByteArrayOutputStream;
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
public class Main extends Screen {
    private static final int EXPORT = 1, IMPORT = 2;
    private static final int MAX_FILE = 5_000_000;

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
    Button review;
    private Button setup, dictate;
    private TextView example, title;
    private View export;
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
            ((TextView) tile.getChildAt(0)).setText(card.front);
            ((TextView) tile.getChildAt(1)).setText(card.back);
            ((TextView) tile.getChildAt(2)).setText(when(card));
            boolean chosen = selected.contains(card.id);
            tile.setBackground(ripple(chosen ? MINT : WHITE, 20));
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
        LinearLayout header = column();
        header.setPadding(dp(20), dp(20), dp(20), 0);
        label(header, getString(R.string.app_name), 34, INK, true, 0);
        setup = button(header, R.string.finish_setup, WHITE, TEAL, 16, () -> startActivity(new Intent(this, Setup.class)));
        review = button(header, R.string.due_now, TEAL, WHITE, 16, () -> startActivity(new Intent(this, Review.class)));
        example = label(header, getString(R.string.example), 18, MUTED, false, 20);
        dictate = button(header, R.string.dictate, MINT, INK, 16, () -> newCard(true));
        button(header, R.string.type, NONE, TEAL, 0, () -> newCard(false));
        filters = chips(header, 12);
        title = label(header, "", 20, INK, true, 16);
        tip = label(header, getString(R.string.hold_tip), 14, MUTED, false, 2);

        LinearLayout footer = new LinearLayout(this);
        footer.setPadding(dp(20), dp(12), dp(20), dp(24));
        button(footer, R.string.setup, NONE, TEAL, 0, () -> startActivity(new Intent(this, Setup.class)));
        export = button(footer, R.string.export, NONE, TEAL, 0, () -> pick(EXPORT));
        button(footer, R.string.import_deck, NONE, TEAL, 0, () -> pick(IMPORT));

        list = new ListView(this);
        list.setBackgroundColor(PAPER);
        list.setDivider(null);
        list.setSelector(android.R.color.transparent);
        list.addHeaderView(header, null, false);
        list.addFooterView(footer, null, false);
        list.setItemsCanFocus(true);
        list.setAdapter(adapter);
        LinearLayout page = column();
        page.setBackgroundColor(PAPER);
        page.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        add(page, bar = selectionBar(), 0);
        pad(page);
        setContentView(page);

        if (state != null) {
            filter = state.getString("filter");
            selected.addAll(state.getStringArrayList("selected"));
        }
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
        List<String> names = new ArrayList<>(Card.folders(Card.all(this)));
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
        state.putStringArrayList("selected", new ArrayList<>(selected));
    }

    /** While cards are selected, Back ends the selection instead of leaving the app. */
    private void catchBack(boolean on) {
        if (Build.VERSION.SDK_INT < 33 || on == (back != null)) return;
        if (on) getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, back = this::endSelection);
        else {
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(back);
            back = null;
        }
    }

    /** Used before Android 13. */
    @SuppressLint("GestureBackNavigation")
    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() {
        if (selected.isEmpty()) super.onBackPressed();
        else endSelection();
    }

    private LinearLayout row() {
        LinearLayout row = column();
        row.setPadding(dp(20), dp(10), dp(20), 0);
        LinearLayout tile = panel(row, 0);
        TextView front = label(tile, "", 17, INK, true, 0);
        front.setMaxLines(2);
        front.setEllipsize(TextUtils.TruncateAt.END);
        TextView back = label(tile, "", 15, MUTED, false, 2);
        back.setMaxLines(1);
        back.setEllipsize(TextUtils.TruncateAt.END);
        TextView due = label(tile, "", 13, TEAL, true, 8);
        due.setMaxLines(1);
        due.setEllipsize(TextUtils.TruncateAt.END);
        return row;
    }

    private CharSequence when(Card card) {
        if (card.archived) return withFolder(getString(R.string.archived_label), card);
        return withFolder(due(card), card);
    }

    private CharSequence withFolder(CharSequence text, Card card) {
        return card.folder.isEmpty() || card.folder.equals(filter) ? text : text + " · " + card.folder;
    }

    private CharSequence due(Card card) {
        long now = System.currentTimeMillis(), wait = card.due - now;
        if (wait <= 0) return getString(R.string.due_now);
        if (wait < Logic.MIN) return getString(R.string.due_soon);
        return DateUtils.getRelativeTimeSpanString(card.due, now, wait < Logic.DAY ? Logic.MIN : Logic.DAY);
    }

    private void newCard(boolean speak) {
        startActivity(new Intent(this, Editor.class).putExtra(Editor.SPEAK, speak)
            .putExtra(Editor.FOLDER, ARCHIVED.equals(filter) ? null : filter));
    }

    void show(String choice) {
        filter = choice;
        selected.clear();
        render();
    }

    /** Hidden until there is something to filter by. */
    private void drawFilters(Set<String> folders, boolean archived) {
        String shown = filter + "\n" + folders + "\n" + archived;
        if (shown.equals(filtersShown)) return;
        filtersShown = shown;
        filters.removeAllViews();
        ((View) filters.getParent()).setVisibility(folders.isEmpty() && !archived ? View.GONE : View.VISIBLE);
        chip(filters, getString(R.string.all), filter == null, () -> show(null));
        for (String folder : folders) chip(filters, folder, folder.equals(filter), () -> show(folder));
        if (archived) chip(filters, getString(R.string.archived_label), ARCHIVED.equals(filter), () -> show(ARCHIVED));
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
        folders.addAll(Card.folders(active));
        // The last card may have left the folder being shown.
        if (ARCHIVED.equals(filter) ? !anyArchived : filter != null && !folders.contains(filter)) filter = null;
        cards = new ArrayList<>();
        for (Card card : all) {
            boolean shown = card.archived ? ARCHIVED.equals(filter) : filter == null || filter.equals(card.folder);
            if (!shown) continue;
            cards.add(card);
            ids.add(card.id);
        }
        selected.retainAll(ids);
        drawFilters(folders, anyArchived);
        boolean empty = all.isEmpty(), selecting = !selected.isEmpty();
        catchBack(selecting);
        bar.setVisibility(selecting ? View.VISIBLE : View.GONE);
        count.setText(getString(R.string.selected, selected.size()));
        archive.setText(ARCHIVED.equals(filter) ? R.string.restore : R.string.archive);
        tip.setVisibility(cards.size() > 1 && !Reviews.prefs(this).getBoolean("held", false) ? View.VISIBLE : View.GONE);
        setup.setVisibility(!empty && Reviews.needsSetup(this) ? View.VISIBLE : View.GONE);
        review.setVisibility(due > 0 ? View.VISIBLE : View.GONE);
        review.setText(getResources().getQuantityString(R.plurals.review, due, due));
        example.setVisibility(empty ? View.VISIBLE : View.GONE);
        dictate.setBackground(ripple(due > 0 ? MINT : TEAL, 16));
        dictate.setTextColor(due > 0 ? INK : WHITE);
        export.setVisibility(empty ? View.GONE : View.VISIBLE);
        title.setVisibility(empty ? View.GONE : View.VISIBLE);
        title.setText(getString(R.string.card_count, filter == null ? getString(R.string.your_cards)
            : ARCHIVED.equals(filter) ? getString(R.string.archived_label) : filter, cards.size()));
        title.setGravity(Gravity.START);
        adapter.notifyDataSetChanged();
        handler.removeCallbacks(tick);
        if (resumed) handler.postDelayed(tick, Math.max(1000, next));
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
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        Uri file = data.getData();
        // The file may live in cloud storage, so keep it off the main thread.
        new Thread(() -> {
            try {
                if (request == EXPORT) {
                    write(file, Backup.export(Card.all(this)));
                    runOnUiThread(() -> toast(R.string.exported));
                } else {
                    String text = read(file);
                    runOnUiThread(() -> merge(text));
                }
            } catch (IOException | JSONException | RuntimeException e) {
                runOnUiThread(() -> toast(request == EXPORT ? R.string.export_failed : R.string.import_failed));
            }
        }).start();
    }

    private void merge(String text) {
        try {
            int added = Backup.merge(this, text);
            toast(getResources().getQuantityString(R.plurals.imported, added, added));
            Reviews.refresh(this);
            render();
        } catch (JSONException e) {
            toast(R.string.import_failed);
        }
    }

    private void write(Uri file, String text) throws IOException {
        try (OutputStream out = getContentResolver().openOutputStream(file, "wt")) {
            if (out == null) throw new IOException();
            out.write(text.getBytes(StandardCharsets.UTF_8));
        }
    }

    private String read(Uri file) throws IOException {
        try (InputStream in = getContentResolver().openInputStream(file)) {
            if (in == null) throw new IOException();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] part = new byte[8192];
            for (int n; (n = in.read(part)) > 0; ) {
                out.write(part, 0, n);
                if (out.size() > MAX_FILE) throw new IOException();
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
