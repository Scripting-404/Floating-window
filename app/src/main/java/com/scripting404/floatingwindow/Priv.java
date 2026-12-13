package com.scripting404.floatingwindow;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Mesin peluncur: 0 = Default (API biasa), 1 = Shizuku, 2 = Root. */
final class Priv {
    static final int DEFAULT = 0, SHIZUKU = 1, ROOT = 2;

    private static final ExecutorService EX = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static volatile boolean rootOk = false;

    private Priv() {}

    static void async(Runnable r) {
        EX.execute(r);
    }

    // ---------------------------------------------------------------- Shizuku (refleksi)

    private static Class<?> shz() {
        try {
            return Class.forName("rikka.shizuku.Shizuku");
        } catch (Throwable t) {
            return null;
        }
    }

    static boolean shizukuRunning() {
        try {
            Class<?> k = shz();
            return k != null && (Boolean) k.getMethod("pingBinder").invoke(null);
        } catch (Throwable t) {
            return false;
        }
    }

    static boolean shizukuGranted() {
        try {
            Class<?> k = shz();
            if (k == null || !shizukuRunning()) return false;
            Object r = k.getMethod("checkSelfPermission").invoke(null);
            return r instanceof Integer && (Integer) r == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            return false;
        }
    }

    static void shizukuRequest(int code) {
        try {
            shz().getMethod("requestPermission", int.class).invoke(null, code);
        } catch (Throwable ignored) {
        }
    }

    // ---------------------------------------------------------------- Root

    static boolean rootReady() {
        return rootOk;
    }

    /** Uji akses root di thread latar; {@code after} dipanggil di thread utama. */
    static void probeRoot(final Runnable after) {
        async(() -> {
            boolean ok = false;
            try {
                Process p = Runtime.getRuntime().exec(new String[]{"su", "-c", "id"});
                String out = read(p.getInputStream());
                p.waitFor();
                ok = out.contains("uid=0");
            } catch (Throwable ignored) {
            }
            rootOk = ok;
            if (after != null) MAIN.post(after);
        });
    }

    // ---------------------------------------------------------------- umum

    /** Mesin yang benar-benar dipakai (kembali ke Default bila yang dipilih belum siap). */
    static int effective(Context c) {
        int m = Prefs.backend(c);
        if (m == SHIZUKU && shizukuGranted()) return SHIZUKU;
        if (m == ROOT && rootReady()) return ROOT;
        return DEFAULT;
    }

    /** Jalankan perintah shell lewat mesin terpilih. Blocking — panggil dari thread latar. */
    static String exec(Context c, String cmd) {
        int m = effective(c);
        try {
            Process p;
            if (m == SHIZUKU) {
                Method nm = shz().getDeclaredMethod("newProcess", String[].class, String[].class, String.class);
                nm.setAccessible(true);
                p = (Process) nm.invoke(null, new String[]{"sh", "-c", cmd}, null, null);
            } else if (m == ROOT) {
                p = Runtime.getRuntime().exec(new String[]{"su", "-c", cmd});
            } else {
                return "";
            }
            String out = read(p.getInputStream());
            String err = read(p.getErrorStream());
            p.waitFor();
            return out + err;
        } catch (Throwable t) {
            return "Exception: " + t;
        }
    }

    private static String read(InputStream is) throws Exception {
        StringBuilder sb = new StringBuilder();
        BufferedReader br = new BufferedReader(new InputStreamReader(is));
        String line;
        while ((line = br.readLine()) != null) sb.append(line).append('\n');
        br.close();
        return sb.toString();
    }

    /** Aktifkan freeform + izin WRITE_SECURE_SETTINGS lewat shell. */
    static String setupFreeform(Context c) {
        String pkg = c.getPackageName();
        return exec(c, "settings put global enable_freeform_support 1;"
                + " settings put global force_resizable_activities 1;"
                + " settings put global freeform_window_management 1;"
                + " pm grant " + pkg + " android.permission.WRITE_SECURE_SETTINGS");
    }
}
