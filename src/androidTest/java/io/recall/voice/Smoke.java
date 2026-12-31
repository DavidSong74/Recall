package io.recall.voice;

import android.app.Activity;
import android.app.Instrumentation;
import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.os.PowerManager;
import android.os.SystemClock;
import android.service.notification.StatusBarNotification;
import android.speech.RecognizerIntent;
import android.util.Log;
import android.widget.LinearLayout;
import java.io.FileInputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.function.BooleanSupplier;

/**
 * Whole-app test for an empty disposable emulator with the PIN 1234, notification
 * permission and display-over-other-apps access. It locks and wakes the device itself.
 */
public class Smoke extends Instrumentation {
    private interface Step { void run() throws Exception; }

    private Context c;
    private final StringBuilder passed = new StringBuilder();

    private boolean layoutOnly;

    @Override public void onCreate(Bundle args) {
        layoutOnly = args != null && "true".equals(args.getString("layoutOnly"));
        super.onCreate(args);
        start();
    }

    @Override public void onStart() {
        super.onStart();
        c = getTargetContext();
        Bundle result = new Bundle();
        boolean owned = false;
        try {
            require(Card.db(c).getAll().isEmpty(), "Use an empty test installation");
            owned = true;
            Reviews.prefs(c).edit().remove("mode").putBoolean("large", true).commit();
            require(Reviews.large(c) && Reviews.enabled(c), "Grant overlay and notification permissions");
            if (layoutOnly) step("long text", this::longText);
            else fullSuite();
            result.putString("result", "PASS:" + passed);
        } catch (Throwable t) {
            result.putString("error", "After" + passed + "\n" + Log.getStackTraceString(t));
        } finally {
            if (owned) clear();
        }
        finish(result.containsKey("error") ? Activity.RESULT_CANCELED : Activity.RESULT_OK, result);
    }

    private void fullSuite() throws Exception {
        step("dictate and save", this::dictateAndSave);
        step("edit keeps schedule", this::editKeepsSchedule);
        step("alarm and notification", this::alarmAndNotification);
        step("add several", this::addSeveral);
        step("Atlas navigation", this::atlas);
        step("review preferences", this::preferences);
        step("organise", this::organise);
        step("archived stays quiet", this::archivedStaysQuiet);
        step("unreadable card", this::unreadableCard);
        step("review history", this::history);
        step("backup", this::backup);
        step("large backup", this::largeBackup);
        step("practice", this::practice);
        step("private reminders", this::privateReminders);
        step("due while asleep", this::dueWhileAsleep);
        step("due while in use", this::dueWhileInUse);
        step("queue", this::queue);
        step("undo", this::undo);
        step("remind later", this::remindLater);
        step("long text", this::longText);
        step("graded elsewhere", this::gradedElsewhere);
        step("close stays closed", this::closeStaysClosed);
        step("test card", this::testCard);
        step("unlocking does not open the app", this::unlockLeavesApp);
        step("visit Recall", this::visitRecall);
        step("notification tap", this::notificationTap);
    }

    private void step(String name, Step step) throws Exception {
        clear();
        step.run();
        passed.append(" [").append(name).append(']');
    }

    private void clear() {
        runOnMainSync(() -> {
            Card.db(c).edit().clear().commit();
            Reviews.refresh(c);
        });
    }

    private void dictateAndSave() throws Exception {
        unlock();
        Editor e = open(new Intent(c, Editor.class));
        runOnMainSync(() -> {
            e.onActivityResult(Editor.SPEECH, Activity.RESULT_OK, new Intent().putStringArrayListExtra(
                RecognizerIntent.EXTRA_RESULTS, new ArrayList<>(Arrays.asList(
                    "Question zero minus five and sir -5", "Question, zero minus five? Answer, -5"))));
            require(e.front.getText().toString().equals("zero minus five?"), "Front");
            require(e.back.getText().toString().equals("-5"), "Back");
            e.onActivityResult(Editor.SPEECH, Activity.RESULT_CANCELED, null);
            require(e.back.getText().toString().equals("-5"), "Cancelled speech erased the draft");
            e.save();
            e.save();
            require(e.isFinishing(), "Editor stayed open");
        });
        require(Card.all(c).size() == 1, "Not saved");
        require(near(Card.all(c).get(0).due, Logic.FIRST_REVIEW), "First review is not in ten minutes");
    }

    private void editKeepsSchedule() {
        Card card = add("Old", "Answer", Logic.DAY, 7);
        Editor e = open(new Intent(c, Editor.class).putExtra(Editor.ID, card.id));
        runOnMainSync(() -> {
            e.front.setText("New");
            e.save();
        });
        Card saved = Card.load(c, card.id);
        require(saved.front.equals("New") && saved.due == card.due && saved.interval == 7, "Edit changed the schedule");
    }

    private void alarmAndNotification() throws Exception {
        Card card = add("Capital of Australia?", "Canberra", 6000, 0);
        runOnMainSync(() -> Reviews.refresh(c));
        require(current() == null, "Shown before it was due");
        await("alarm", 20000, () -> current() != null);
        require(text().equals("Capital of Australia?"), "Question");
        current().actions[0].actionIntent.send();
        await("reveal", 5000, () -> "Canberra".equals(text()));
        runOnMainSync(() -> Reviews.refresh(c));
        SystemClock.sleep(300);
        require("Canberra".equals(text()), "Refresh hid the revealed answer");
        Notification answer = current();
        answer.actions[1].actionIntent.send();
        await("grade", 5000, () -> current() == null);
        Card saved = Card.load(c, card.id);
        require(saved.history.length() == 1 && saved.interval == 2 && near(saved.due, 2 * Logic.DAY), "Good");
        answer.actions[2].actionIntent.send();
        SystemClock.sleep(700);
        require(Card.load(c, card.id).interval == 2, "Stale button graded twice");
    }

    private void addSeveral() throws Exception {
        unlock();
        Reviews.prefs(c).edit().remove("folder").commit();
        Editor e = open(new Intent(c, Editor.class).putExtra(Editor.FOLDER, "Biology"));
        runOnMainSync(() -> {
            e.front.setText("One");
            e.saveAndAddAnother();
            require(Card.all(c).isEmpty() && !e.isFinishing(), "Saved half a card");
            e.back.setText("1");
            e.saveAndAddAnother();
            require(!e.isFinishing() && e.front.length() == 0 && e.back.length() == 0, "Not ready for another card");
            e.front.setText("Two");
            e.back.setText("2");
            e.save();
        });
        require(Card.all(c).size() == 2 && Card.folders(Card.all(c)).toString().equals("[Biology]"), "Folder not kept");
        Editor next = open(new Intent(c, Editor.class));
        runOnMainSync(() -> {
            next.front.setText("Three");
            next.back.setText("3");
            next.save();
        });
        for (Card card : Card.all(c)) require(card.folder.equals("Biology"), "Last folder not remembered");
    }

    private void atlas() throws Exception {
        Card french = add("Bonjour", "Hello", Logic.DAY, 1);
        french.folder = "French";
        french.save(c);
        for (int i = 0; i < 20; i++) add("Card " + i, "Text", 2 * Logic.DAY, 2);
        Main main = open(new Intent(c, Main.class));
        await("expanded banner", 3000, () -> main.banner.getHeight() == main.banner.expanded);
        runOnMainSync(() -> main.list.setSelection(6));
        await("compact banner", 3000, () -> main.banner.getHeight() == main.banner.folded);
        runOnMainSync(() -> main.show("French"));
        await("banner reset", 3000, () -> main.banner.getHeight() == main.banner.expanded);
        runOnMainSync(() -> main.searchFor("HELLO"));
        require(main.list.getAdapter().getCount() == 3, "Answer search");
        runOnMainSync(() -> main.searchFor("absent"));
        require(main.list.getAdapter().getCount() == 2, "Search filter");
        runOnMainSync(() -> {
            main.tab(Main.LOCK);
            main.tab(Main.SETTINGS);
            main.tab(Main.FOLDERS);
            main.rename("French", "Languages");
            main.show("Languages");
        });
        Card saved = Card.load(c, french.id);
        require(saved.folder.equals("Languages") && saved.due == french.due && saved.interval == 1, "Rename changed schedule");
        runOnMainSync(main::finish);
        Reviews.prefs(c).edit().remove("folders").apply();
    }

    private void preferences() {
        Reviews.prefs(c).edit().putInt("first", 5).putInt("retention", 95).putInt("maximum", 30).apply();
        try {
            Editor editor = open(new Intent(c, Editor.class));
            runOnMainSync(() -> {
                editor.front.setText("First");
                editor.back.setText("Second");
                editor.save();
            });
            require(near(Card.all(c).get(0).due, 5 * Logic.MIN), "First review preference");
            Card card = add("Due", "Yes", -1000, 0);
            int expected = Reviews.interval(c, card.predict("Easy", System.currentTimeMillis()), 4);
            runOnMainSync(() -> Reviews.grade(c, card, "Easy"));
            require(expected < 8 && near(Card.load(c, card.id).due, expected * Logic.DAY), "Retention mismatch");
        } finally {
            Reviews.prefs(c).edit().remove("first").remove("retention").remove("maximum").apply();
        }
    }

    private void organise() {
        Card a = add("A", "1", Logic.DAY, 5), b = add("B", "2", 2 * Logic.DAY, 6), other = add("C", "3", 3 * Logic.DAY, 7);
        // Cards from before 1.3 have four fields.
        Card.db(c).edit().putString(a.id, "[\"A\",\"1\"," + a.due + ",5]").commit();
        require(Card.load(c, a.id).folder.isEmpty() && !Card.load(c, a.id).archived, "Old card");
        Main main = open(new Intent(c, Main.class));
        runOnMainSync(() -> {
            main.selected.add(a.id);
            main.selected.add(b.id);
            main.moveTo("French");
            require(main.selected.isEmpty(), "Selection kept");
            main.show("French");
            require(main.list.getAdapter().getCount() == 4, "Expected two cards in the folder");
            main.selected.add(a.id);
            main.setArchived(true);
            require(main.list.getAdapter().getCount() == 3, "Archived card still in its folder");
            main.show(Main.ARCHIVED);
            require(main.list.getAdapter().getCount() == 3, "Archived card is not listed");
            main.selected.add(a.id);
            main.setArchived(false);
            require(main.filter == null && main.list.getAdapter().getCount() == 5, "Empty archive still shown");
            main.finish();
        });
        Card saved = Card.load(c, a.id);
        require(saved.folder.equals("French") && !saved.archived && saved.due == a.due && saved.interval == 5, "Organising changed progress");
        require(Card.load(c, other.id).folder.isEmpty(), "Moved the wrong card");
    }

    private void archivedStaysQuiet() throws Exception {
        Card card = add("Archived", "Yes", -1000, 3);
        runOnMainSync(() -> Reviews.refresh(c));
        await("notification", 3000, () -> current() != null);
        Notification old = current();
        card.archived = true;
        card.save(c);
        runOnMainSync(() -> Reviews.refresh(c));
        await("notification gone", 3000, () -> current() == null);
        require(Card.firstDue(c) == null, "Archived card is due");
        old.actions[1].actionIntent.send();
        SystemClock.sleep(500);
        require(Card.load(c, card.id).due == card.due, "Old button changed an archived card");
        Card later = add("Later", "Yes", Logic.DAY, 0);
        require(Card.firstActive(Card.all(c)).id.equals(later.id), "Archived card hides the next one");
    }

    private void unreadableCard() {
        Card good = add("Readable", "Yes", -1000, 0);
        Card.db(c).edit().putString("broken", "[\"only\"").putInt("number", 4).commit();
        require(Card.all(c).size() == 1 && Card.firstDue(c).id.equals(good.id), "Broken entry hid the deck");
        Main main = open(new Intent(c, Main.class));
        runOnMainSync(() -> {
            require(main.list.getAdapter().getCount() == 3, "Expected header, one card and footer");
            main.finish();
        });
        require(Card.db(c).contains("broken") && Card.db(c).contains("number"), "Broken entry was deleted");
    }

    private void history() throws Exception {
        Card old = Card.read("legacy", "[\"A\",\"B\",100,5]");
        require(old != null && old.history.length() == 0 && old.interval == 5, "Legacy card");
        long now = System.currentTimeMillis();
        old.record("Good", now - 2 * Logic.DAY, Fsrs.first(3), 2);
        old.save(c);
        String original = old.json().toString();
        runOnMainSync(() -> require(Reviews.grade(c, old, "Again"), "Forgotten"));
        Card rated = Card.load(c, old.id);
        require(rated.history.length() == 2 && near(rated.due, Logic.FIRST_REVIEW), "Relearning");
        String file = exportDeck();
        clear();
        require(merge(file) == 1 && Card.load(c, old.id).json().toString().equals(rated.json().toString()), "History backup");
        runOnMainSync(() -> Reviews.undo(c, old, rated.due));
        require(original.equals(Card.load(c, old.id).json().toString()), "Undo lost state");
    }

    private String exportDeck() throws Exception {
        java.io.StringWriter out = new java.io.StringWriter();
        Backup.write(out, Card.all(c));
        return out.toString();
    }

    private int merge(String file) throws Exception {
        Backup.Restore restore = Backup.read(new java.io.StringReader(file));
        runOnMainSync(() -> restore.apply(c));
        return restore.added;
    }

    private void backup() throws Exception {
        Card card = add("Front", "Back", Logic.DAY, 9);
        card.folder = "Biology";
        card.archived = true;
        card.save(c);
        String file = exportDeck();
        require(merge(file) == 0, "Import duplicated a card");
        String mixed = file.replace("\"cards\":{", "\"cards\":{\"invalid\":[],\"bad/id\":{},");
        Backup.Restore report = Backup.read(new java.io.StringReader(mixed));
        runOnMainSync(() -> report.apply(c));
        require(report.added == 0 && report.duplicates == 1 && report.skipped == 2, "Import counts");
        Card.db(c).edit().clear().commit();
        require(merge(file) == 1, "Import");
        Card saved = Card.load(c, card.id);
        require(saved.front.equals("Front") && saved.back.equals("Back") && saved.due == card.due && saved.interval == 9
            && saved.folder.equals("Biology") && saved.archived, "Round trip");
        try {
            merge("{\"other\":1}");
            throw new AssertionError("Accepted a foreign file");
        } catch (org.json.JSONException expected) {
            require(Card.all(c).size() == 1, "Foreign file changed the deck");
        }
    }

    private void largeBackup() throws Exception {
        String side = new String(new char[500]).replace('\0', '語');
        java.util.List<Card> cards = new ArrayList<>();
        for (int i = 0; i < 1700; i++) cards.add(new Card(side, side));
        java.io.StringWriter out = new java.io.StringWriter();
        Backup.write(out, cards);
        String json = out.toString();
        require(json.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 5000000, "Small fixture");
        require(merge(json) == cards.size(), "Incomplete large restore");
        require(Card.load(c, cards.get(1699).id).back.equals(side), "Lost Unicode");
        clear();
        try {
            merge(json.substring(0, json.length() - 1));
            throw new AssertionError("Accepted truncated backup");
        } catch (org.json.JSONException expected) {
            require(Card.db(c).getAll().isEmpty(), "Partial restore");
        }
    }

    private void practice() throws Exception {
        unlock();
        Card first = add("Practice", "Unsaved", Logic.DAY, 0);
        Review preview = open(new Intent(c, Review.class).putExtra(Review.PRACTICE, first.id));
        require(preview.later.getVisibility() == android.view.View.GONE, "Later on practice");
        runOnMainSync(preview::flip);
        await("practice answer", 3000, () -> preview.answer && !preview.busy);
        runOnMainSync(() -> preview.rate("Easy"));
        require(preview.isFinishing() && first.json().toString().equals(Card.load(c, first.id).json().toString()),
            "Practice changed schedule or log");
    }

    private void privateReminders() throws Exception {
        Card due = add("Secret question", "Secret answer", -1000, 0);
        runOnMainSync(() -> Reviews.choose(c, Reviews.PUBLIC));
        await("public notification", 3000, () -> due.front.equals(text()));
        Notification old = current();
        runOnMainSync(() -> {
            Reviews.testResult(c, Reviews.SHOWN);
            Reviews.choose(c, Reviews.PRIVATE);
        });
        require(!Reviews.prefs(c).contains(Reviews.TEST_RESULT), "Stale test result");
        await("private notification", 3000, () -> "Open Recall to review".equals(text()));
        Notification n = current();
        require("1 card due".contentEquals(n.extras.getCharSequence(Notification.EXTRA_TITLE))
            && (n.actions == null || n.actions.length == 0) && n.deleteIntent == null
            && n.contentIntent.isActivity() && !Reviews.large(c), "Private leak");
        old.actions[1].actionIntent.send();
        SystemClock.sleep(300);
        require(Card.load(c, due.id).due == due.due, "Stale Later postponed a private card");
        runOnMainSync(() -> Reviews.choose(c, Reviews.MANUAL));
        await("manual mode", 3000, () -> current() == null && !Reviews.needsSetup(c));
        runOnMainSync(() -> Reviews.choose(c, Reviews.WAKE));
        require(Reviews.needsSetup(c), "Untested wake mode marked ready");
    }

    /** The card must open while the display is off and be the same one seen on waking. */
    private void dueWhileAsleep() throws Exception {
        ActivityMonitor monitor = addMonitor(LockCard.class.getName(), null, false);
        lock();
        add("Asleep", "Yes", 6000, 0);
        runOnMainSync(() -> Reviews.refresh(c));
        LockCard card = (LockCard) monitor.waitForActivityWithTimeout(20000);
        require(card != null, "Card did not open while asleep");
        SystemClock.sleep(1500);
        require(!awake(), "Card woke the display");
        require(!card.isFinishing() && !card.isDestroyed(), "Card closed before anyone saw it");
        wake();
        await("card on wake", 5000, card::hasWindowFocus);
        // The watcher asks for the card again on waking, which must reuse the one already open.
        SystemClock.sleep(1000);
        require(card.hasWindowFocus() && !card.isFinishing(), "Card was replaced after waking");
        require(Reviews.isLocked(c), "Keyguard dismissed");
        removeMonitor(monitor);
        runOnMainSync(card::finish);
    }

    /** Comes due with another app in front, then the phone is locked and woken. */
    private void dueWhileInUse() throws Exception {
        unlock();
        shell("input keyevent KEYCODE_HOME");
        ActivityMonitor monitor = addMonitor(LockCard.class.getName(), null, false);
        add("In use", "Yes", 6000, 0);
        runOnMainSync(() -> Reviews.refresh(c));
        await("alarm", 20000, () -> current() != null);
        await("watcher", 5000, () -> current() != null && (current().flags & Notification.FLAG_FOREGROUND_SERVICE) != 0);
        require(monitor.getHits() == 0, "Card interrupted the unlocked phone");
        lock();
        SystemClock.sleep(1500);
        wake();
        LockCard card = (LockCard) monitor.waitForActivityWithTimeout(5000);
        require(card != null, "Card missed the next wake");
        // If the display becomes interactive during onStop, the watcher opens a replacement.
        await("card on wake", 5000, () -> card.hasWindowFocus() || card.isFinishing());
        LockCard visible = card.isFinishing() ? (LockCard) monitor.waitForActivityWithTimeout(5000) : card;
        require(visible != null && visible.card.front.equals("In use"), "Wrong card on wake");
        await("visible question on wake", 5000, visible::hasWindowFocus);
        removeMonitor(monitor);
        runOnMainSync(() -> visible.rate("Good"));
        await("watcher stopped", 5000, () -> current() == null);
    }

    private void queue() throws Exception {
        Card[] cards = new Card[5];
        for (int i = 0; i < 5; i++) cards[i] = add("Question " + i, "Answer " + i, i == 4 ? Logic.DAY : i - 10000, 0);
        LockCard a = lockCard();
        for (int i = 0; i < 4; i++) {
            int index = i;
            await("question " + i, 3000, () -> !a.busy && !a.answer && a.card.id.equals(cards[index].id));
            runOnMainSync(() -> a.face.performClick());
            await("flip", 3000, () -> !a.busy && a.answer);
            runOnMainSync(() -> {
                LinearLayout row = (LinearLayout) a.face.getChildAt(a.face.getChildCount() - 1);
                LinearLayout button = (LinearLayout) row.getChildAt(index);
                android.widget.TextView preview = (android.widget.TextView) button.getChildAt(1);
                require(preview.getText().equals(a.interval(new int[]{0, 1, 2, 8}[index])), "Wrong preview");
                button.performClick();
            });
            Card saved = Card.load(c, cards[i].id);
            require(saved.interval == new int[]{0, 1, 2, 8}[i] && saved.history.length() == 1 && !saved.isDue(), "Rating " + i);
            require(Reviews.isLocked(c), "Keyguard dismissed");
        }
        require(a.done && !a.isFinishing(), "No chance to undo the last rating");
        await("close after the last due card", 9000, a::isFinishing);
        require(Card.load(c, cards[4].id).due == cards[4].due, "Future card changed");
    }

    private void undo() throws Exception {
        Card first = add("First", "1", -2000, 6), second = add("Second", "2", -1000, 0);
        LockCard a = lockCard();
        runOnMainSync(() -> a.rate("Easy"));
        await("second card", 3000, () -> !a.busy && a.card.id.equals(second.id));
        runOnMainSync(a::undo);
        await("first card again", 3000, () -> !a.busy && a.card.id.equals(first.id) && a.answer);
        Card saved = Card.load(c, first.id);
        require(saved.due == first.due && saved.interval == 6 && saved.history.length() == 0, "Undo did not restore the schedule");
        runOnMainSync(() -> a.rate("Good"));
        await("second card", 3000, () -> !a.busy && a.card.id.equals(second.id));
        runOnMainSync(() -> a.rate("Again"));
        require(a.done, "Expected the finished state");
        runOnMainSync(a::undo);
        await("last card again", 3000, () -> !a.busy && !a.done && a.card.id.equals(second.id));
        SystemClock.sleep(Review.UNDO_TIME + 500);
        require(!a.isFinishing() && Card.load(c, second.id).isDue(), "Card closed after undo");
        require(Card.load(c, first.id).interval == first.predict("Good", System.currentTimeMillis()).days(3) && Reviews.isLocked(c), "Second rating");
        runOnMainSync(a::finish);
    }

    private void remindLater() throws Exception {
        Card first = add("First", "1", -2000, 6), second = add("Second", "2", -1000, 0);
        LockCard a = lockCard();
        runOnMainSync(() -> a.rate("Later"));
        await("next card", 3000, () -> !a.busy && a.card.id.equals(second.id));
        Card saved = Card.load(c, first.id);
        require(near(saved.due, 60 * Logic.MIN) && saved.interval == 6 && saved.history.length() == 0, "Reminder");
        require(!a.isFinishing(), "Reminder hid the other card");
        runOnMainSync(a::finish);
    }

    /** The buttons must stay on screen however long either side is. */
    private void longText() throws Exception {
        StringBuilder words = new StringBuilder(), lines = new StringBuilder(), solid = new StringBuilder();
        while (words.length() < 490) words.append("several words ");
        while (lines.length() < 498) lines.append("a\n");
        while (solid.length() < 500) solid.append('W');
        for (StringBuilder text : Arrays.asList(words, lines, solid)) {
            clear();
            add(text.toString(), text.toString(), -1000, 100);
            LockCard a = lockCard();
            for (boolean answer : new boolean[]{false, true}) {
                if (answer) runOnMainSync(a::flip);
                await("side", 3000, () -> !a.busy && a.answer == answer);
                SystemClock.sleep(200);
                runOnMainSync(() -> {
                    require(!a.scroll.canScrollVertically(1), "Buttons pushed off screen");
                    require(a.scroll.body.getChildAt(0).getHeight() <= a.scroll.body.getHeight()
                        || a.scroll.body.canScrollVertically(1), "Text is cut off without scrolling");
                });
            }
            runOnMainSync(a::finish);
        }
    }

    private void gradedElsewhere() throws Exception {
        Card first = add("First", "1", -2000, 0), second = add("Second", "2", -1000, 0);
        runOnMainSync(() -> Reviews.refresh(c));
        LockCard a = lockCard();
        await("notification", 3000, () -> "First".equals(text()));
        current().actions[1].actionIntent.send();
        await("next card", 3000, () -> !a.busy && a.card.id.equals(second.id));
        require(near(Card.load(c, first.id).due, 60 * Logic.MIN), "Later");
        await("notification", 3000, () -> "Second".equals(text()));
        current().actions[1].actionIntent.send();
        await("close", 3000, a::isFinishing);
    }

    private void closeStaysClosed() throws Exception {
        add("Closed", "Yes", -1000, 0);
        LockCard a = lockCard();
        ActivityMonitor monitor = addMonitor(LockCard.class.getName(), null, false);
        runOnMainSync(a::close);
        sleepDisplay();
        wake();
        SystemClock.sleep(1500);
        require(monitor.getHits() == 0, "Card returned straight after it was closed");
        require(current() != null, "Notification was lost");
        removeMonitor(monitor);
    }

    private void testCard() throws Exception {
        add("Real", "Card", Logic.DAY, 3);
        Card due = add("Due", "Card", -1000, 3), newest = add("Newest", "Card", Logic.DAY, 0);
        Reviews.prefs(c).edit().putString(Reviews.NEWEST, newest.id).commit();
        runOnMainSync(() -> Reviews.refresh(c));
        String before = Card.db(c).getAll().toString();
        ActivityMonitor monitor = addMonitor(LockCard.class.getName(), null, false);
        runOnMainSync(() -> Reviews.startTest(c));
        lock();
        LockCard card = (LockCard) monitor.waitForActivityWithTimeout(3000);
        require(card != null && card.demo, "Test card did not open straight away");
        require(card.later.getVisibility() == android.view.View.GONE, "Test showed Later");
        require(card.card.id.equals(newest.id), "Test did not show the newest card");
        wake();
        SystemClock.sleep(1000);
        require(card.demo && !card.isDestroyed(), "A real card replaced the test card");
        await("result", 5000, () -> Reviews.SHOWN.equals(Reviews.prefs(c).getString(Reviews.TEST_RESULT, "")));
        runOnMainSync(() -> card.rate("Easy"));
        await("real card after the test card", 3000, () -> !card.busy && !card.demo && card.card.id.equals(due.id));
        require(!card.isFinishing() && !card.answer, "Real card did not start on its question");
        require(Card.db(c).getAll().toString().equals(before), "Test card changed the deck");
        runOnMainSync(() -> card.rate("Good"));
        require(Card.load(c, due.id).interval == due.predict("Good", System.currentTimeMillis()).days(3), "Real card was not rated");
        await("close after the last due card", 9000, card::isFinishing);
        removeMonitor(monitor);
    }

    private void unlockLeavesApp() throws Exception {
        add("Due", "Yes", -1000, 0);
        LockCard a = lockCard();
        ActivityMonitor review = addMonitor(Review.class.getName(), null, false);
        unlock();
        await("close on unlock", 5000, a::isFinishing);
        SystemClock.sleep(700);
        require(review.getHits() == 0, "Unlocking opened the app");
        removeMonitor(review);
    }

    private void visitRecall() throws Exception {
        add("Final question", "Yes", -1000, 0);
        LockCard a = lockCard();
        ActivityMonitor home = addMonitor(Main.class.getName(), null, false);
        runOnMainSync(() -> a.rate("Good"));
        waitForIdleSync();
        require(a.done && a.undo.isShown(), "Completion lost Undo");
        android.widget.Button visit = (android.widget.Button) a.face.getChildAt(a.face.getChildCount() - 1);
        require(visit.isShown() && visit.getText().equals(c.getString(R.string.visit_recall)), "Missing Visit Recall");
        runOnMainSync(visit::performClick);
        await("leave completion", 3000, a::isFinishing);
        SystemClock.sleep(500);
        require(Reviews.isLocked(c), "Visit Recall dismissed the keyguard");
        unlock();
        Activity opened = home.waitForActivityWithTimeout(5000);
        require(opened != null, "Visit Recall missed the app");
        await("home after unlock", 5000, opened::hasWindowFocus);
        removeMonitor(home);
        runOnMainSync(opened::finish);
    }

    private void notificationTap() throws Exception {
        unlock();
        add("Due", "Yes", -1000, 0);
        runOnMainSync(() -> Reviews.refresh(c));
        Activity home = open(new Intent(c, Main.class));
        ActivityMonitor review = addMonitor(Review.class.getName(), null, false);
        await("notification", 3000, () -> current() != null);
        Intent tap = new Intent(c, LockCard.class).putExtra(LockCard.TAPPED, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        runOnMainSync(() -> home.startActivity(tap));
        Activity opened = review.waitForActivityWithTimeout(5000);
        require(opened != null && !(opened instanceof LockCard), "Tap did not open the review");
        removeMonitor(review);
        runOnMainSync(() -> {
            opened.finish();
            home.finish();
        });
    }

    private void require(boolean ok, String reason) {
        if (!ok) throw new AssertionError(reason);
    }

    private void await(String what, long timeout, BooleanSupplier ready) {
        long end = SystemClock.uptimeMillis() + timeout;
        while (!ready.getAsBoolean()) {
            require(SystemClock.uptimeMillis() < end, "Timed out: " + what);
            SystemClock.sleep(50);
        }
    }

    private boolean near(long due, long delay) {
        return Math.abs(due - System.currentTimeMillis() - delay) < 10000;
    }

    private Card add(String front, String back, long delay, int interval) {
        Card card = new Card(front, back);
        card.due = System.currentTimeMillis() + delay;
        card.interval = interval;
        card.save(c);
        return card;
    }

    @SuppressWarnings("unchecked")
    private <T extends Activity> T open(Intent intent) {
        return (T) startActivitySync(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    private LockCard lockCard() throws Exception {
        // The watcher may open the card first, so accept whichever launch creates it.
        ActivityMonitor monitor = addMonitor(LockCard.class.getName(), null, false);
        lock();
        SystemClock.sleep(1000); // Android stalls for seconds if woken in the middle of going to sleep.
        wake();
        SystemClock.sleep(400); // Launching during the wake-up itself stalls in the same way.
        c.startActivity(new Intent(c, LockCard.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP));
        LockCard a = (LockCard) monitor.waitForActivityWithTimeout(5000);
        removeMonitor(monitor);
        require(a != null, "Lock card did not open");
        await("card on screen", 5000, a::hasWindowFocus);
        return a;
    }

    private Notification current() {
        for (StatusBarNotification n : c.getSystemService(NotificationManager.class).getActiveNotifications()) {
            if (n.getId() == Reviews.ID) return n.getNotification();
        }
        return null;
    }

    private String text() {
        Notification n = current();
        return n == null ? null : String.valueOf(n.extras.getCharSequence(Notification.EXTRA_TEXT));
    }

    private boolean awake() {
        return c.getSystemService(PowerManager.class).isInteractive();
    }

    private void shell(String command) throws Exception {
        try (ParcelFileDescriptor out = getUiAutomation().executeShellCommand(command);
             FileInputStream in = new FileInputStream(out.getFileDescriptor())) {
            byte[] part = new byte[1024];
            while (in.read(part) > 0) { /* Wait for the command to end. */ }
        }
    }

    private void sleepDisplay() throws Exception {
        shell("input keyevent KEYCODE_SLEEP");
        await("sleep", 5000, () -> !awake());
    }

    private void lock() throws Exception {
        sleepDisplay();
        await("lock", 10000, () -> Reviews.isLocked(c));
    }

    private void wake() throws Exception {
        shell("input keyevent KEYCODE_WAKEUP");
        await("wake", 5000, this::awake);
    }

    private void unlock() throws Exception {
        wake();
        if (!Reviews.isLocked(c)) return;
        shell("wm dismiss-keyguard");
        SystemClock.sleep(1000);
        shell("input text 1234");
        shell("input keyevent KEYCODE_ENTER");
        await("unlock; the emulator PIN must be 1234", 5000, () -> !Reviews.isLocked(c));
    }
}
