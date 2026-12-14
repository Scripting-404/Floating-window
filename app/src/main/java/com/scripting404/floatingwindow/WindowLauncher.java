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
        final int mode = Priv.effective(c);
        if (mode != Priv.DEFAULT) {
            Priv.async(() -> {
                boolean ok = shellLaunch(c, a);
                if (!ok) new Handler(Looper.getMainLooper()).post(() -> launchDefault(c, a));
            });
            return;
        }
        launchDefault(c, a);
    }

    private static boolean shellLaunch(Context c, AppInfo a) {
        StringBuilder cmd = new StringBuilder("am start -n '")
                .append(a.cn.flattenToShortString()).append("' --user ").append(a.userId);
        if (isFreeformEnabled(c)) cmd.append(" --windowingMode ").append(WINDOWING_MODE_FREEFORM);
        cmd.append(" -a android.intent.action.MAIN");
        String out = Priv.exec(c, cmd.toString());
        boolean ok = !(out.contains("Error") || out.contains("Exception") || out.contains("Permission Denial"));
        if (ok && Prefs.keepOnTop(c)) keepOnTop(c, a);
        return ok;
    }

    private static void keepOnTop(Context c, AppInfo a) {
        if (Build.VERSION.SDK_INT < 34) return;
        String cmd = "CLASSPATH='" + c.getApplicationInfo().sourceDir + "' app_process /system/bin "
                + TopHelper.class.getName() + " " + a.pkg + " " + a.userId;
        String out = Priv.exec(c, cmd);
        if (!out.contains("OK")) android.util.Log.w("FloatingWindow", "keepOnTop: " + out);
    }

    private static void launchDefault(Context c, AppInfo a) {
        if (a.shellClone) {
            Toast.makeText(c, "Aplikasi klon butuh Shizuku atau Root. Pilih mesin di Pengaturan.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        if (a.user != null) {
            try {
                Bundle opts = isFreeformEnabled(c) ? freeformOptions(c) : null;
                LauncherApps la = (LauncherApps) c.getSystemService(Context.LAUNCHER_APPS_SERVICE);
                la.startMainActivity(a.cn, a.user, null, opts);
            } catch (Throwable t) {
                Toast.makeText(c, "Tidak bisa membuka aplikasi klon", Toast.LENGTH_SHORT).show();
            }
            return;
        }
        launch(c, a.cn);
    }

    static void launch(Context c, ComponentName cn) {
        Intent i = new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(cn)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        Bundle opts = null;
        try {
            if (isFreeformEnabled(c)) opts = freeformOptions(c);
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

    private static Bundle freeformOptions(Context c) {
        ensureExemptions();
        ActivityOptions o = ActivityOptions.makeBasic();
        try {
            Method m = ActivityOptions.class.getMethod("setLaunchWindowingMode", int.class);
            m.invoke(o, WINDOWING_MODE_FREEFORM);
        } catch (Throwable ignored) {
        }
        o.setLaunchBounds(computeBounds(c, Prefs.windowSize(c)));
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
