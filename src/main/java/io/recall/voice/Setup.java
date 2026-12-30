package io.recall.voice;

import android.Manifest;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** One place to allow lock-screen reviews and to prove that they work on this phone. */
public class Setup extends Screen {
    private LinearLayout page;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        page = column();
        page.setPadding(dp(20), dp(20), dp(20), dp(24));
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(PAPER);
        scroll.addView(page);
        pad(scroll);
        setContentView(scroll);
    }

    @Override protected void onResume() {
        super.onResume();
        Reviews.refresh(this);
        render();
    }

    private void render() {
        page.removeAllViews();
        label(page, getString(R.string.setup_title), 28, INK, true, 0);
        label(page, getString(R.string.setup_privacy), 15, MUTED, false, 6);

        boolean large = Reviews.large(this);
        row(R.string.notifications, R.string.notifications_text, state(Reviews.enabled(this)), this::notifications);
        boolean declined = !Reviews.prefs(this).getBoolean("large", true);
        row(R.string.card, R.string.card_text, declined ? R.string.off : state(large), this::toggleCard);
        if (!large) {
            if (!declined) button(page, R.string.notifications_only, NONE, TEAL, 8, () -> setCard(false));
            return;
        }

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
        TextView result = label(page, getString(testMessage()), 15, INK, false, 24);
        result.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        button(page, R.string.test, TEAL, WHITE, 12, () -> {
            Reviews.startTest(this);
            render();
        });
    }

    private int state(boolean on) {
        return on ? R.string.on : R.string.allow;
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
            case Reviews.UNLOCKED: return R.string.test_unlocked;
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
        render();
    }
}
