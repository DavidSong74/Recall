package io.recall.voice;

import android.annotation.SuppressLint;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.text.InputFilter;
import android.text.InputType;
import android.text.Spanned;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.List;
import java.util.Set;

/** Creates a card from speech or typing, or edits a saved one without touching its schedule. */
public class Editor extends Screen {
    static final String ID = "id", SPEAK = "speak", FOLDER = "folder";
    static final int SPEECH = 8;

    EditText front, back;
    private TextView hint;
    private boolean noSpeech, spoken;
    private String folder;
    private LinearLayout folders;
    private Card card;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        String id = getIntent().getStringExtra(ID);
        card = id == null ? null : Card.load(this, id);
        if (id != null && card == null) {
            finish();
            return;
        }
        boolean isNew = card == null;
        spoken = getIntent().getBooleanExtra(SPEAK, false);
        folder = state != null ? state.getString(FOLDER) : isNew ? startFolder() : card.folder;

        LinearLayout page = column();
        page.setPadding(dp(20), dp(20), dp(20), dp(24));
        label(page, getString(isNew ? R.string.new_card : R.string.edit_card), 28, INK, true, 0);
        hint = label(page, getString(isNew ? (spoken ? R.string.hint_new : R.string.hint_type) : card.archived ? R.string.hint_archived : R.string.hint_edit), 15, MUTED, false, 4);
        hint.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        front = field(page, R.string.question, 101);
        back = field(page, R.string.answer, 102);
        label(page, getString(R.string.folder), 14, TEAL, true, 20);
        folders = chips(page, 6);
        drawFolders();
        button(page, isNew ? R.string.save : R.string.save_changes, TEAL, WHITE, 24, this::save);
        if (isNew) {
            button(page, R.string.save_another, MINT, INK, 10, this::saveAndAddAnother);
            button(page, R.string.dictate_again, NONE, TEAL, 4, this::confirmSpeak);
        } else {
            button(page, R.string.review_history, NONE, TEAL, 4, this::history);
            button(page, card.archived ? R.string.restore_card : R.string.archive_card, MINT, INK, 10,
                () -> { if (store(!card.archived)) finish(); });
            button(page, R.string.delete, NONE, RED, 4, this::delete);
        }

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(PAPER);
        scroll.addView(page);
        pad(scroll);
        setContentView(scroll);

        if (Build.VERSION.SDK_INT >= 33) getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, this::leave);
        if (state != null) return;
        if (!isNew) {
            front.setText(card.front);
            back.setText(card.back);
        } else if (getIntent().getBooleanExtra(SPEAK, false)) {
            speak();
        } else {
            front.requestFocus();
            getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                | WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        }
    }

    /** The folder being viewed on Home, or else the last one used if it still exists. */
    private String startFolder() {
        String shown = getIntent().getStringExtra(FOLDER);
        if (shown != null) return shown;
        String last = Reviews.prefs(this).getString(FOLDER, "");
        return folderNames(Card.all(this)).contains(last) ? last : "";
    }

    private void drawFolders() {
        folders.removeAllViews();
        Set<String> names = folderNames(Card.all(this));
        if (!folder.isEmpty()) names.add(folder);
        chip(folders, getString(R.string.no_folder), folder.isEmpty(), () -> choose(""));
        for (String name : names) {
            chip(folders, name, name.equals(folder), () -> choose(name));
        }
        chip(folders, getString(R.string.new_folder_chip), false, () -> newFolder(this::choose));
    }

    private void choose(String name) {
        folder = name;
        drawFolders();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString(FOLDER, folder);
    }

    private EditText field(LinearLayout page, int name, int id) {
        TextView label = label(page, getString(name), 14, TEAL, true, 20);
        EditText v = new EditText(this);
        v.setId(id);
        label.setLabelFor(id);
        v.setTextSize(18);
        v.setTextColor(INK);
        v.setMinHeight(dp(56));
        v.setTypeface(getResources().getFont(R.font.inter_medium));
        v.setPadding(dp(16), dp(14), dp(16), dp(14));
        v.setBackground(box(WHITE, 16));
        v.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        v.setFilters(new InputFilter[]{new InputFilter.LengthFilter(Card.MAX_TEXT) {
            @Override public CharSequence filter(CharSequence in, int start, int end, Spanned text, int from, int to) {
                CharSequence kept = super.filter(in, start, end, text, from, to);
                if (kept != null) hint.setText(R.string.limit);
                return kept;
            }
        }});
        return add(page, v, 6);
    }

    private String text(EditText v) {
        return v.getText().toString().trim();
    }

    private boolean changed() {
        return !text(front).equals(card == null ? "" : card.front.trim())
            || !text(back).equals(card == null ? "" : card.back.trim())
            || card != null && !folder.equals(card.folder);
    }

    private void confirmSpeak() {
        if (!changed()) speak();
        else new AlertDialog.Builder(this).setMessage(R.string.replace_draft)
            .setPositiveButton(R.string.dictate, (d, w) -> speak()).setNegativeButton(R.string.cancel, null).show();
    }

    private void speak() {
        noSpeech = false;
        spoken = true;
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US")
            .putExtra(RecognizerIntent.EXTRA_PROMPT, getString(R.string.speech_prompt));
        try {
            startActivityForResult(i, SPEECH);
        } catch (ActivityNotFoundException | SecurityException e) {
            noSpeech = true;
            hint.setText(R.string.no_speech_service);
        }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        // Android also reports a cancelled result after a failed launch.
        if (request != SPEECH || noSpeech) return;
        List<String> heard = data == null ? null : data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
        if (result != RESULT_OK || heard == null || heard.isEmpty()) {
            hint.setText(R.string.not_heard);
            return;
        }
        String[] pair = Logic.parse(heard.get(0));
        // The best guess sometimes mishears the divider that another guess caught.
        for (int i = 1; i < heard.size() && pair[1].isEmpty(); i++) {
            String[] other = Logic.parse(heard.get(i));
            if (!other[1].isEmpty()) pair = other;
        }
        front.setText(pair[0]);
        back.setText(pair[1]);
        boolean cut = pair[0].length() > Card.MAX_TEXT || pair[1].length() > Card.MAX_TEXT;
        hint.setText(cut ? R.string.shortened : pair[1].isEmpty() ? R.string.no_divider : R.string.check_card);
        if (pair[1].isEmpty()) back.requestFocus();
    }

    void save() {
        if (isFinishing() || !store(card != null && card.archived)) return;
        if (card == null && !Reviews.prefs(this).contains(Reviews.FIRST_PRACTICE)) toast(savedMessage());
        finish();
    }

    /** Keeps the folder and goes straight on in the same way, by voice or keyboard. */
    void saveAndAddAnother() {
        if (!store(false)) return;
        front.setText("");
        back.setText("");
        front.requestFocus();
        hint.setText(savedMessage());
        drawFolders();
        if (spoken && !noSpeech) speak();
    }

    private String savedMessage() {
        return getString(R.string.saved, Reviews.prefs(this).getInt("first", 10));
    }

    /** Saves both sides and the folder without touching the schedule. Returns false if a side is empty. */
    private boolean store(boolean archived) {
        String f = text(front), b = text(back);
        if (f.isEmpty() || b.isEmpty()) {
            hint.setText(R.string.both_sides);
            (f.isEmpty() ? front : back).requestFocus();
            return false;
        }
        // Read again: the card may have been graded from the notification while it was open here.
        Card saved = card == null ? null : Card.load(this, card.id);
        if (saved == null) {
            saved = new Card(f, b);
            saved.due = System.currentTimeMillis() + Reviews.prefs(this).getInt("first", 10) * Logic.MIN;
        }
        saved.front = f;
        saved.back = b;
        saved.folder = folder;
        saved.archived = archived;
        if (card == null) {
            android.content.SharedPreferences prefs = Reviews.prefs(this);
            Reviews.mode(this); // Resolve any pre-1.7 preference before setting NEWEST.
            android.content.SharedPreferences.Editor edit = prefs.edit()
                .putString(FOLDER, folder).putString(Reviews.NEWEST, saved.id);
            if (!prefs.contains(Reviews.NEWEST) && Card.db(this).getAll().isEmpty())
                edit.putString(Reviews.FIRST_PRACTICE, saved.id);
            edit.apply();
        }
        saved.save(this);
        Reviews.refresh(this);
        return true;
    }

    private void history() {
        Card saved = Card.load(this, card.id);
        if (saved == null) return;
        AlertDialog.Builder dialog = new AlertDialog.Builder(this).setTitle(R.string.review_history)
            .setPositiveButton(android.R.string.ok, null);
        int count = saved.history.length();
        if (count == 0) dialog.setMessage(R.string.no_history);
        else {
            java.text.DateFormat date = android.text.format.DateFormat.getMediumDateFormat(this);
            java.text.DateFormat time = android.text.format.DateFormat.getTimeFormat(this);
            String[] rows = new String[count];
            for (int i = 0; i < count; i++) {
                org.json.JSONArray entry = saved.history.optJSONArray(count - 1 - i);
                java.util.Date when = new java.util.Date(entry.optLong(0));
                rows[i] = date.format(when) + " · " + time.format(when) + "\n"
                    + entry.optString(1) + "  →  " + interval(entry.optInt(2));
            }
            dialog.setView(historyList(rows));
        }
        dialog.show();
    }

    private android.widget.ListView historyList(String[] rows) {
        android.widget.ListView list = new android.widget.ListView(this);
        list.setAdapter(new android.widget.ArrayAdapter<>(this, android.R.layout.simple_list_item_1, rows));
        return list;
    }

    private void delete() {
        new AlertDialog.Builder(this).setMessage(R.string.delete_question)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.delete, (d, w) -> {
                Card.db(this).edit().remove(card.id).apply();
                Reviews.refresh(this);
                finish();
            }).show();
    }

    private void leave() {
        if (!changed()) finish();
        else new AlertDialog.Builder(this).setMessage(R.string.discard_question)
            .setNegativeButton(R.string.keep_editing, null)
            .setPositiveButton(R.string.discard, (d, w) -> finish()).show();
    }

    /** Used before Android 13. Later versions call the callback registered in onCreate. */
    @SuppressLint("GestureBackNavigation")
    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() {
        leave();
    }
}
