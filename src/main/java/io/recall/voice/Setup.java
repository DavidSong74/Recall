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
        boolean large = Reviews.large(this);
        boolean notify = Reviews.enabled(this);
        LinearLayout top = heading(page, "Lock screen");
        TextView badge = new TextView(this);
        style(badge, large && !Reviews.needsSetup(this) ? "Ready" : large ? "Check setup" : "Off", 12, TEAL, true);
        badge.setBackground(box(MINT, 18));
        badge.setPadding(dp(12),dp(6),dp(12),dp(6));
        top.addView(badge);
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
        Button test = button(page, R.string.test, TEAL, WHITE, 12, () -> {
            if (!Reviews.large(this)) { toggleCard(); return; }
            Reviews.startTest(this);
            lockPage(page);
        });
        if (!large) test.setText(R.string.enable_lock);
        else if (testMessage() != R.string.test_text) {
            TextView result = label(page, getString(testMessage()), 14, TEAL, false, 8);
            result.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        }
        centeredIcon(test, R.drawable.ic_smartphone);
        LinearLayout options = group(page, null);
        LinearLayout toggle = item(options, R.drawable.ic_layers, "Show cards on wake", "", null, this::toggleCard);
        toggle.removeViewAt(toggle.getChildCount()-1);
        android.widget.Switch sw = new android.widget.Switch(this);
        sw.setChecked(large);
        sw.setContentDescription("Show cards on wake");
        sw.setOnClickListener(v -> toggleCard());
        toggle.addView(sw);
        item(options, R.drawable.ic_palette, "Appearance", appFont() ? "Atlas font" : "System font", null, () ->
            new android.app.AlertDialog.Builder(this).setTitle("Clock and controls")
                .setSingleChoiceItems(new String[]{"System font", "Atlas font"}, appFont() ? 1 : 0, (d,i) -> {
                    Reviews.prefs(this).edit().putBoolean("atlasFont", i == 1).apply();
                    d.dismiss();
                    lockPage(page);
                }).show());
        LinearLayout permissions = group(page, "Permissions");
        item(permissions, R.drawable.ic_bell, "Notifications", notify ? "Allowed" : "Allow", null, this::notifications);
        item(permissions, R.drawable.ic_app_window, "Display over other apps", Settings.canDrawOverlays(this) ? "Allowed" : "Allow",
            null, () -> openFirst(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, appUri())));
        android.app.AlarmManager am = getSystemService(android.app.AlarmManager.class);
        boolean exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms();
        item(permissions, R.drawable.ic_alarm_clock, "Alarms & reminders", exact ? "Allowed" : "Allow", null,
            exact ? null : () -> openFirst(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, appUri())));
        label(page, getString(R.string.setup_privacy), 13, MUTED, false, 10);
        if (!large && Reviews.prefs(this).getBoolean("large", true))
            button(page, R.string.notifications_only, NONE, TEAL, 8, () -> setCard(false));
        if (Xiaomi.isXiaomi()) {
            label(page, getString(R.string.xiaomi_title), 18, INK, true, 24);
            label(page, getString(R.string.xiaomi_text), 15, MUTED, false, 4);
            Boolean locked = Xiaomi.allowed(this, Xiaomi.SHOW_WHEN_LOCKED);
            Boolean background = Xiaomi.allowed(this, Xiaomi.BACKGROUND_START);
            Boolean both = locked == null || background == null ? null : (Boolean) (locked && background);
            row(R.string.xiaomi_permissions, R.string.xiaomi_permissions_text, guess(both),
                () -> openFirst(Xiaomi.permissions(this)));
            row(R.string.xiaomi_autostart, R.string.xiaomi_autostart_text, guess(Xiaomi.allowed(this, Xiaomi.AUTOSTART)),
                () -> openFirst(Xiaomi.autostart()));
            row(R.string.xiaomi_battery, R.string.xiaomi_battery_text, R.string.check, this::openFirst);
        }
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
            case Reviews.SHOWN: return R.string.test_shown;
            case Reviews.BLOCKED: return R.string.test_blocked;
            case Reviews.UNSEEN: return R.string.test_unseen;
            case Reviews.WAITING:
                boolean late = System.currentTimeMillis() - prefs.getLong(Reviews.TEST_TIME, 0) > Logic.MIN;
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

    private void toggleCard() {
        boolean on = !Reviews.large(this);
        setCard(on);
        if (on && !Settings.canDrawOverlays(this)) {
            openFirst(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, appUri()));
        }
    }

    private void setCard(boolean on) {
        Reviews.prefs(this).edit().putBoolean("large", on).apply();
        Reviews.refresh(this);
        lockPage(page);
    }
}
