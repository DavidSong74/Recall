package io.recall.voice;

import android.annotation.SuppressLint;
import android.app.AppOpsManager;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Process;

/** MIUI and HyperOS add their own permissions, which standard Android APIs do not report. */
final class Xiaomi {
    static final int AUTOSTART = 10008, SHOW_WHEN_LOCKED = 10020, BACKGROUND_START = 10021;
    private static final String SECURITY = "com.miui.securitycenter";

    private Xiaomi() {}

    /** Also true for Redmi and POCO phones. */
    static boolean isXiaomi() {
        return "xiaomi".equalsIgnoreCase(Build.MANUFACTURER);
    }

    /**
     * Returns TRUE, FALSE, or null when the phone does not say. The codes are undocumented,
     * so use the result only to word the setup screen, never to skip a launch.
     */
    @SuppressLint("DiscouragedPrivateApi")
    static Boolean allowed(Context c, int op) {
        if (!isXiaomi()) return null;
        try {
            Object mode = AppOpsManager.class.getMethod("checkOpNoThrow", int.class, int.class, String.class)
                .invoke(c.getSystemService(AppOpsManager.class), op, Process.myUid(), c.getPackageName());
            if (Integer.valueOf(AppOpsManager.MODE_ALLOWED).equals(mode)) return true;
            if (Integer.valueOf(AppOpsManager.MODE_IGNORED).equals(mode)) return false;
        } catch (ReflectiveOperationException | RuntimeException e) {
            // Unknown code or blocked call.
        }
        return null;
    }

    static Intent[] permissions(Context c) {
        Intent editor = new Intent("miui.intent.action.APP_PERM_EDITOR").putExtra("extra_pkgname", c.getPackageName());
        return new Intent[]{
            new Intent(editor).setClassName(SECURITY, "com.miui.permcenter.permissions.PermissionsEditorActivity"),
            new Intent(editor).setPackage(SECURITY),
        };
    }

    static Intent[] autostart() {
        return new Intent[]{
            new Intent().setClassName(SECURITY, "com.miui.permcenter.autostart.AutoStartManagementActivity"),
        };
    }
}
