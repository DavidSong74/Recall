package io.recall.voice;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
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
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONException;

/** Home: what is due, how to add a card, and the deck. */
public class Main extends Screen {
    private static final int EXPORT = 1, IMPORT = 2;
    private static final int MAX_FILE = 5_000_000;

    ListView list;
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
            tile.setOnClickListener(v -> startActivity(new Intent(Main.this, Editor.class).putExtra(Editor.ID, card.id)));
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
        title = label(header, "", 20, INK, true, 16);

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
        pad(list);
        setContentView(list);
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
        label(tile, "", 13, TEAL, true, 8);
        return row;
    }

    private CharSequence when(Card card) {
        long now = System.currentTimeMillis(), wait = card.due - now;
        if (wait <= 0) return getString(R.string.due_now);
        if (wait < Logic.MIN) return getString(R.string.due_soon);
        return DateUtils.getRelativeTimeSpanString(card.due, now, wait < Logic.DAY ? Logic.MIN : Logic.DAY);
    }

    private void newCard(boolean speak) {
        startActivity(new Intent(this, Editor.class).putExtra(Editor.SPEAK, speak));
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
        cards = Card.all(this);
        int due = 0;
        long next = Logic.MIN;
        for (Card card : cards) {
            if (card.isDue()) due++;
            else {
                next = Math.min(next, card.due - System.currentTimeMillis());
                break;
            }
        }
        boolean empty = cards.isEmpty();
        setup.setVisibility(!empty && Reviews.needsSetup(this) ? View.VISIBLE : View.GONE);
        review.setVisibility(due > 0 ? View.VISIBLE : View.GONE);
        review.setText(getResources().getQuantityString(R.plurals.review, due, due));
        example.setVisibility(empty ? View.VISIBLE : View.GONE);
        dictate.setBackground(ripple(due > 0 ? MINT : TEAL, 16));
        dictate.setTextColor(due > 0 ? INK : WHITE);
        export.setVisibility(empty ? View.GONE : View.VISIBLE);
        title.setVisibility(empty ? View.GONE : View.VISIBLE);
        title.setText(getString(R.string.your_cards, cards.size()));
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
