package io.recall.voice;

import android.Manifest;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;

import android.provider.Settings;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.Button;
import android.widget.TextView;

/** One place to allow lock-screen reviews and to prove that they work on this phone. */
abstract class Setup extends Atlas {
    private LinearLayout page;

    void lockPage(LinearLayout parent) {
        page = parent;
        page.removeAllViews();
        String mode = Reviews.mode(this);
        boolean wake = Reviews.WAKE.equals(mode);
        boolean manual = Reviews.MANUAL.equals(mode);
        boolean notify = Reviews.enabled(this);
        heading(page, "Lock screen");
        String status = mode.isEmpty() ? "Choose your reminders" : manual ? "In-app only"
            : !notify ? "Notifications blocked" : !wake ? (Reviews.PRIVATE.equals(mode)
            ? "Private reminders" : "Notifications only") : !Reviews.large(this) ? "Permission needed" : testStatus();
        TextView badge = label(page, status, 15, TEAL, true, 4);
        badge.setBackground(box(MINT, 16));
        badge.setPadding(dp(14), dp(10), dp(14), dp(10));
        badge.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        if (wake || Reviews.PUBLIC.equals(mode))
            label(page, getString(R.string.setup_privacy), 14, INK, false, 12);
        if (wake && Reviews.ready(this)) {
            label(page, getString(testMessage()), 15, INK, false, 12);
            Button test = button(page, R.string.test, TEAL, WHITE, 12, () -> {
                Reviews.startTest(this);
                redrawSetup();
            });
            centeredIcon(test, R.drawable.ic_smartphone);
            label(page, "Wake without unlocking. Avoid the fingerprint sensor and face unlock. Test ratings don’t count. Any due cards follow as real reviews.", 14, MUTED, false, 10);
            if (testMessage() == R.string.test_late || testMessage() == R.string.test_unseen
                    || testMessage() == R.string.test_blocked)
                label(page, "Check lock-screen notification visibility and battery restrictions. Retry or choose private reminders below.", 14, INK, false, 8);
        } else if (!manual && !mode.isEmpty()) {
            if (!notify) {
                item(group(page, null), R.drawable.ic_bell, "Allow notifications", "",
                    "Enable Recall and its review channel in Android settings, then return here.", this::notifications);
            } else if (wake && !Settings.canDrawOverlays(this)) {
                item(group(page, null), R.drawable.ic_app_window, "Display over other apps", "",
                    "This lets a card appear over the lock screen. Find Recall in Android’s list, allow it, then come back.",
                    () -> openFirst(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, appUri())));
            } else if (wake && Build.VERSION.SDK_INT >= 31) {
                item(group(page, null), R.drawable.ic_alarm_clock, "Allow alarms & reminders", "",
                    "For on-time wake cards, allow Recall, then return here.",
                    () -> openFirst(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, appUri())));
            } else {
                label(page, "Android may delay reminders. Check lock-screen visibility in notification settings.", 14, MUTED, false, 10);
            }
        }
        LinearLayout modes = group(page, "How to review");
        choice(modes, Reviews.PRIVATE, R.drawable.ic_shield_check, "Private reminders",
            "“3 cards due” · Unlock to see and rate cards.");
        choice(modes, Reviews.WAKE, R.drawable.ic_layers, "Cards on wake",
            "Anyone can read and rate cards on your lock screen and in notifications.");
        choice(modes, Reviews.PUBLIC, R.drawable.ic_bell, "Notifications only",
            "“Bonjour” · Anyone can reveal and rate cards in notifications. No pop-up.");
        choice(modes, Reviews.MANUAL, R.drawable.ic_book_open, "In-app only",
            "Tap the review banner in Recall. No reminders or permissions needed.");
        if (!manual && !mode.isEmpty()) {
            LinearLayout permissions = group(page, "Android settings");
            item(permissions, R.drawable.ic_bell, "Notifications", notify ? "Allowed" : "Blocked", null, this::notifications);
            if (wake) {
                item(permissions, R.drawable.ic_app_window, "Display over other apps", Settings.canDrawOverlays(this) ? "Allowed" : "Off",
                    "Choose Recall from the app list.", () -> openFirst(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, appUri())));
                item(permissions, R.drawable.ic_alarm_clock, "Alarms & reminders", Reviews.exact(this) ? "Allowed" : "Off", null,
                    Reviews.exact(this) ? null : () -> openFirst(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, appUri())));
            }
        }
        if (Xiaomi.isXiaomi() && !manual && !mode.isEmpty()) {
            label(page, getString(R.string.xiaomi_title), 18, INK, true, 24);
            label(page, getString(R.string.xiaomi_text), 15, MUTED, false, 4);
            item(group(page, null), R.drawable.ic_bell, "Lock-screen visibility", "",
                "Settings → Notifications & status bar → Lock screen. Allow Recall there.", this::notifications);
            if (wake) {
                Boolean locked = Xiaomi.allowed(this, Xiaomi.SHOW_WHEN_LOCKED);
                Boolean background = Xiaomi.allowed(this, Xiaomi.BACKGROUND_START);
                Boolean both = locked == null || background == null ? null : (Boolean) (locked && background);
                row(R.string.xiaomi_permissions, R.string.xiaomi_permissions_text, guess(both),
                    () -> openFirst(Xiaomi.permissions(this)));
            }
            row(R.string.xiaomi_autostart, R.string.xiaomi_autostart_text, guess(Xiaomi.allowed(this, Xiaomi.AUTOSTART)),
                () -> openFirst(Xiaomi.autostart()));
            row(R.string.xiaomi_battery, R.string.xiaomi_battery_text, R.string.check, this::openFirst);
        }
        if (!wake) return;
        LinearLayout options = group(page, "Preview");
        item(options, R.drawable.ic_palette, "Appearance", appFont() ? "Atlas font" : "System font", null, () ->
            new android.app.AlertDialog.Builder(this).setTitle("Clock and controls")
                .setSingleChoiceItems(new String[]{"System font", "Atlas font"}, appFont() ? 1 : 0, (d,i) -> {
                    Reviews.prefs(this).edit().putBoolean("atlasFont", i == 1).apply();
                    d.dismiss();
                    lockPage(page);
                }).show());
        LinearLayout preview = add(page, column(), 6);
        preview.setClipToOutline(true);
        preview.setBackgroundResource(R.drawable.scenery);
        preview.setOutlineProvider(new android.view.ViewOutlineProvider() {
            public void getOutline(View v, android.graphics.Outline outline) {
                outline.setRoundRect(0, 0, v.getWidth(), v.getHeight(), dp(22));
            }
        });
        preview.setPadding(dp(46), dp(10), dp(46), dp(14));
        android.widget.TextClock clock = add(preview, new android.widget.TextClock(this), 0);
        clock.setTextColor(WHITE);
        clock.setTextSize(27);
        clock.setGravity(android.view.Gravity.CENTER);
        clock.setTypeface(clockFont());
        TextView date = label(preview, android.text.format.DateFormat.format("EEEE, MMMM d", new java.util.Date()), 12, WHITE, false, 0);
        date.setGravity(android.view.Gravity.CENTER);
        date.setTypeface(clockFont());
        LinearLayout sample = panel(preview, 10);
        sample.setPadding(dp(14), dp(9), dp(14), dp(10));
        TextView side = label(sample, "Question · 1 left", 11, TEAL, false, 0);
        TextView word = label(sample, "Bonjour", 20, INK, true, 5);
        word.setGravity(android.view.Gravity.CENTER);
        TextView flip = label(sample, getString(R.string.show_answer), 12, DARK, true, 10);
        flip.setGravity(android.view.Gravity.CENTER);
        flip.setPadding(0,dp(7),0,dp(7));
        flip.setBackground(box(MINT, 12));
        sample.setOnClickListener(v -> {
            boolean answer = !v.isSelected();
            v.setSelected(answer);
            word.setText(answer ? "Hello" : "Bonjour");
            side.setText(answer ? "Answer · 1 left" : "Question · 1 left");
            flip.setText(answer ? "Show question" : getString(R.string.show_answer));
        });
    }

    abstract void redrawSetup();

    private void choice(LinearLayout modes, String value, int icon, String title, String detail) {
        boolean selected = value.equals(Reviews.mode(this));
        item(modes, icon, title, selected ? "✓" : "", detail, () -> {
            if (!selected) Reviews.choose(this, value);
            redrawSetup();
            if (!Reviews.MANUAL.equals(value) && !Reviews.enabled(this)) notifications();
        });
    }

    private String testStatus() {
        int message = testMessage();
        if (message == R.string.test_shown) {
            long time = Reviews.prefs(this).getLong(Reviews.TEST_TIME, 0);
            return "Test passed · " + java.text.DateFormat.getDateTimeInstance(3, 3).format(new java.util.Date(time));
        }
        if (message == R.string.test_waiting) return "Waiting for wake";
        if (message == R.string.test_text) return "Ready to test";
        return "Test incomplete";
    }

    /** Xiaomi's codes are undocumented, so never claim more than a guess. */
    private int guess(Boolean allowed) {
        return allowed == null ? R.string.check : allowed ? R.string.looks_on : R.string.allow;
    }

    private void row(int title, int text, int state, Runnable click) {
        LinearLayout tile = panel(page, 12);
        LinearLayout top = add(tile, new LinearLayout(this), 0);
        label(top, getString(title), 17, INK, true, 0);
        TextView status = new TextView(this);
        status.setText(state);
        status.setTextSize(15);
        status.setTextColor(state == R.string.on || state == R.string.looks_on ? MUTED : TEAL);
        status.setPadding(dp(12), 0, 0, 0);
        top.addView(status);
        label(tile, getString(text), 14, MUTED, false, 4);
        tile.setOnClickListener(v -> click.run());
    }

    private int testMessage() {
        SharedPreferences prefs = Reviews.prefs(this);
        switch (prefs.getString(Reviews.TEST_RESULT, "")) {
            case Reviews.SHOWN: return prefs.getLong(Reviews.TEST_TIME, 0) > 0 ? R.string.test_shown : R.string.test_text;
            case Reviews.BLOCKED: return R.string.test_blocked;
            case Reviews.UNSEEN: return R.string.test_unseen;
            case Reviews.WAITING:
                boolean late = !Reviews.testing(this);
                return late ? R.string.test_late : R.string.test_waiting;
            default: return R.string.test_text;
        }
    }

    private void notifications() {
        SharedPreferences prefs = Reviews.prefs(this);
        if (Build.VERSION.SDK_INT >= 33 && !prefs.getBoolean("asked", false)
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            prefs.edit().putBoolean("asked", true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 7);
        } else {
            openFirst(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
        }
    }

}
