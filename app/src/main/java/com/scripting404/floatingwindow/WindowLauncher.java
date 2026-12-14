package com.scripting404.floatingwindow;

import android.app.ActivityOptions;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.LauncherApps;
import android.os.Handler;
import android.os.Looper;
import android.graphics.Rect;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.widget.Toast;

import org.lsposed.hiddenapibypass.HiddenApiBypass;

import java.lang.reflect.Method;

/** Membuka aplikasi apa pun sebagai jendela freeform (mengambang). */
final class WindowLauncher {
    private static final int WINDOWING_MODE_FREEFORM = 5;
    private static boolean exemptionsDone = false;
    private static int counter = 0;

    private WindowLauncher() {}

    static boolean isFreeformEnabled(Context c) {
        try {
            ContentResolver cr = c.getContentResolver();
            boolean a = Settings.Global.getInt(cr, "enable_freeform_support", 0) == 1;
            boolean b = c.getPackageManager().hasSystemFeature("android.software.freeform_window_management");
            return a || b;
        } catch (Throwable t) {
            return false;
        }
    }

    static boolean isForceResizable(Context c) {
        try {
            return Settings.Global.getInt(c.getContentResolver(), "force_resizable_activities", 0) == 1;
        } catch (Throwable t) {
            return false;
        }
    }

    private static void ensureExemptions() {
        if (exemptionsDone) return;
        exemptionsDone = true;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                HiddenApiBypass.addHiddenApiExemptions("L");
            } catch (Throwable ignored) {
            }
        }
    }

    /** Buka aplikasi sesuai mesin terpilih (Default / Shizuku / Root). */
    static void launch(final Context c, final AppInfo a) {
        launch(c, a, Prefs.windowSize(c));
    }

    static void launch(final Context c, final AppInfo a, final String size) {
        final int mode = Priv.effective(c);
        if (mode != Priv.DEFAULT) {
            Priv.async(() -> {
                boolean ok = shellLaunch(c, a, size);
                if (!ok) new Handler(Looper.getMainLooper()).post(() -> launchDefault(c, a, size));
            });
            return;
        }
        launchDefault(c, a, size);
    }

    private static boolean shellLaunch(Context c, AppInfo a, String size) {
        StringBuilder cmd = new StringBuilder("am start -n '")
                .append(a.cn.flattenToShortString()).append("' --user ").append(a.userId);
        boolean full = "fullscreen".equals(size);
        if (isFreeformEnabled(c)) cmd.append(" --windowingMode ").append(full ? 1 : WINDOWING_MODE_FREEFORM);
        cmd.append(" -a android.intent.action.MAIN");
        String out = Priv.exec(c, cmd.toString());
        boolean ok = !(out.contains("Error") || out.contains("Exception") || out.contains("Permission Denial"));
        if (ok && isFreeformEnabled(c)) arrange(c, a, size);
        return ok;
    }

    /** Atur ukuran / mode jendela lewat TopHelper (Android 11+; selalu di atas 14+). */
    private static void arrange(Context c, AppInfo a, String size) {
        if (Build.VERSION.SDK_INT < 30) return;
        boolean full = "fullscreen".equals(size);
        boolean top = !full && Build.VERSION.SDK_INT >= 34 && Prefs.keepOnTop(c);
        String bounds = "full";
        if (!full) {
            Rect r = computeBounds(c, size);
            bounds = r.left + "," + r.top + "," + r.right + "," + r.bottom;
        }
        String out = Priv.exec(c, "CLASSPATH='" + c.getApplicationInfo().sourceDir + "' app_process /system/bin "
                + TopHelper.class.getName() + " " + a.pkg + " " + a.userId + " " + top + " " + bounds);
        if (!out.contains("OK")) android.util.Log.w("FloatingWindow", "arrange: " + out);
    }

    private static void launchDefault(Context c, AppInfo a, String size) {
        if (a.shellClone) {
            Toast.makeText(c, "Aplikasi klon butuh Shizuku atau Root. Pilih mesin di Pengaturan.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        if (a.user != null) {
            try {
                Bundle opts = isFreeformEnabled(c) ? freeformOptions(c, size) : null;
                LauncherApps la = (LauncherApps) c.getSystemService(Context.LAUNCHER_APPS_SERVICE);
                la.startMainActivity(a.cn, a.user, null, opts);
            } catch (Throwable t) {
                Toast.makeText(c, "Tidak bisa membuka aplikasi klon", Toast.LENGTH_SHORT).show();
            }
            return;
        }
        launch(c, a.cn, size);
    }

    static void launch(Context c, ComponentName cn) {
        launch(c, cn, Prefs.windowSize(c));
    }

    private static void launch(Context c, ComponentName cn, String size) {
        Intent i = new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(cn)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        Bundle opts = null;
        try {
            if (isFreeformEnabled(c)) opts = freeformOptions(c, size);
        } catch (Throwable ignored) {
        }
        try {
            if (opts != null) c.startActivity(i, opts);
            else c.startActivity(i);
        } catch (Throwable t) {
            try {
                c.startActivity(i);
            } catch (Throwable t2) {
                Toast.makeText(c, "Tidak bisa membuka aplikasi", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private static Bundle freeformOptions(Context c, String size) {
        ensureExemptions();
        ActivityOptions o = ActivityOptions.makeBasic();
        try {
            Method m = ActivityOptions.class.getMethod("setLaunchWindowingMode", int.class);
            m.invoke(o, "fullscreen".equals(size) ? 1 : WINDOWING_MODE_FREEFORM);
        } catch (Throwable ignored) {
        }
        if (!"fullscreen".equals(size)) o.setLaunchBounds(computeBounds(c, size));
        return o.toBundle();
    }

    private static Rect computeBounds(Context c, String size) {
        DisplayMetrics dm = UI.real(c);
        int W = dm.widthPixels, H = dm.heightPixels;
        int top = UI.dp(c, 28);
        int bottom = H - UI.dp(c, 48 + 24);
        int availH = Math.max(bottom - top, UI.dp(c, 200));
        boolean wide = W >= UI.dp(c, 600) && W > H * 0.9f;

        int l, t, w, h;
        switch (size) {
            case "large":
                w = (int) (W * (wide ? 0.82f : 0.97f));
                h = (int) (availH * 0.92f);
                l = (W - w) / 2;
                t = top + (availH - h) / 2;
                break;
            case "fullscreen":
                return new Rect(0, top, W, bottom);
            case "half_left":
                return new Rect(0, top, W / 2, bottom);
            case "half_right":
                return new Rect(W / 2, top, W, bottom);
            case "phone":
                w = Math.min(UI.dp(c, 360), W);
                h = Math.min(UI.dp(c, 640), availH);
                l = (W - w) / 2;
                t = top + (availH - h) / 2;
                break;
            default: // standard
                w = (int) (W * (wide ? 0.58f : 0.92f));
                h = (int) (availH * (wide ? 0.82f : 0.62f));
                l = (W - w) / 2;
                t = top + (availH - h) / 2;
                break;
        }
        int off = (counter++ % 5) * UI.dp(c, 28);
        l = Math.max(0, Math.min(l + off - UI.dp(c, 56), W - w));
        t = Math.max(top, Math.min(t + off - UI.dp(c, 56), bottom - h));
        return new Rect(l, t, l + w, t + h);
    }
}
