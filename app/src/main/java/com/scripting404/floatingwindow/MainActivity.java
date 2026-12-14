package com.scripting404.floatingwindow;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.function.Consumer;

/** Layar pengaturan / setup: izin, mode freeform, mulai-hentikan taskbar. */
public class MainActivity extends Activity {
    private static final String PKG = "com.scripting404.floatingwindow";
    private Theme t;
    private final Handler handler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    private int dp(float v) {
        return UI.dp(this, v);
    }

    private void render() {
        t = new Theme(this, true);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(t.surface);
        sv.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(24), dp(16), dp(32));
        sv.addView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // ---- Header ----
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(new UI.GlyphView(this, UI.GlyphView.LOGO, t.logo), new LinearLayout.LayoutParams(dp(40), dp(40)));
        LinearLayout ht = new LinearLayout(this);
        ht.setOrientation(LinearLayout.VERTICAL);
        ht.setPadding(dp(14), 0, 0, 0);
        TextView h1 = UI.text(this, "Floating Window", 22, t.text);
        h1.setTypeface(Typeface.DEFAULT_BOLD);
        ht.addView(h1);
        ht.addView(UI.text(this, "Taskbar & jendela mengambang ala Windows terbaru", 13, t.sub));
        head.addView(ht, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(head);

        // ---- Tombol utama ----
        final boolean running = TaskbarService.running;
        TextView main = button(running ? "Hentikan Taskbar" : "Mulai Taskbar", true, v -> toggleService());
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
        mlp.topMargin = dp(20);
        root.addView(main, mlp);

        // ---- Status ----
        LinearLayout status = card(root, "Persiapan");
        boolean overlay = Settings.canDrawOverlays(this);
        statusRow(status, "Tampil di atas aplikasi lain", overlay,
                overlay ? "Diizinkan" : "Wajib diizinkan", "Izinkan",
                v -> startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + PKG))));

        boolean ff = WindowLauncher.isFreeformEnabled(this);
        boolean fr = WindowLauncher.isForceResizable(this);
        statusRow(status, "Mode jendela freeform", ff && fr,
                ff && fr ? "Aktif" : (ff ? "Freeform aktif, 'paksa resizable' belum" : "Belum aktif — aplikasi akan terbuka layar penuh"),
                "Aktifkan otomatis", v -> enableFreeform());
        TextView dev = button("Buka Opsi Pengembang", false, v -> {
            try {
                startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
            } catch (Throwable e) {
                toast("Opsi pengembang belum aktif. Ketuk 'Nomor build' 7x di Tentang ponsel.");
            }
        });
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(40));
        dlp.topMargin = dp(10);
        status.addView(dev, dlp);

        PowerManager pmgr = (PowerManager) getSystemService(Context.POWER_SERVICE);
        boolean ign = pmgr != null && pmgr.isIgnoringBatteryOptimizations(PKG);
        statusRow(status, "Bebas penghemat baterai", ign,
                ign ? "Aktif" : "Disarankan agar taskbar tidak dimatikan sistem", "Izinkan",
                v -> startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        Uri.parse("package:" + PKG))));

        // ---- Mesin peluncur ----
        LinearLayout eng = card(root, "Mesin peluncur aplikasi");
        eng.addView(body("Default memakai API Android biasa. Shizuku / Root dipakai untuk membuka aplikasi klon "
                + "dan mengaktifkan freeform otomatis. Jika mesin belum siap, otomatis kembali ke Default."));
        final View.OnClickListener engineAction = v -> {
            int m = Prefs.backend(this);
            if (m == Priv.ROOT) {
                Priv.probeRoot(() -> {
                    sendRefresh();
                    render();
                });
            } else if (m == Priv.SHIZUKU) {
                if (!Priv.shizukuRunning()) toast("Shizuku belum berjalan. Buka aplikasi Shizuku dan mulai dulu.");
                else if (!Priv.shizukuGranted()) Priv.shizukuRequest(100);
            }
            handler.postDelayed(() -> {
                sendRefresh();
                render();
            }, 1200);
        };
        radio(eng, new String[]{"Default", "Shizuku", "Root"}, new String[]{"0", "1", "2"},
                String.valueOf(Prefs.backend(this)), val -> {
                    Prefs.setBackend(this, Integer.parseInt(val));
                    engineAction.onClick(null);
                });
        int sel = Prefs.backend(this);
        int eff = Priv.effective(this);
        boolean engOk;
        String engSt;
        if (sel == Priv.DEFAULT) {
            engOk = true;
            engSt = "Default aktif";
        } else if (sel == Priv.SHIZUKU) {
            engOk = eff == Priv.SHIZUKU;
            engSt = engOk ? "Shizuku siap" : (Priv.shizukuRunning()
                    ? "Shizuku berjalan, izin belum diberikan" : "Shizuku tidak berjalan");
        } else {
            engOk = eff == Priv.ROOT;
            engSt = engOk ? "Root siap" : "Akses root belum diberikan / tidak tersedia";
        }
        statusRow(eng, "Status mesin", engOk, engSt, "Izinkan / Tes", engineAction);
        // ---- Ukuran jendela ----
        LinearLayout size = card(root, "Ukuran jendela aplikasi");
        radio(size,
                new String[]{"Standar", "Besar", "Layar penuh", "Separuh kiri", "Separuh kanan", "Ukuran ponsel"},
                new String[]{"standard", "large", "fullscreen", "half_left", "half_right", "phone"},
                Prefs.windowSize(this), v -> Prefs.setWindowSize(this, v));

        // ---- Tampilan & perilaku ----
        LinearLayout look = card(root, "Tampilan & perilaku");
        toggle(look, "Ikon taskbar di tengah (gaya Windows 11)", Prefs.centered(this), v -> {
            Prefs.setCentered(this, v);
            sendRefresh();
        });
        toggle(look, "Tampilkan juga aplikasi tanpa ikon launcher", Prefs.showAllActivities(this), v -> {
            Prefs.setShowAllActivities(this, v);
            sendRefresh();
        });
        toggle(look, "Tampilkan aplikasi sistem", Prefs.showSystem(this), v -> {
            Prefs.setShowSystem(this, v);
            if (TaskbarService.running) {
                startService(new android.content.Intent(this, TaskbarService.class)
                        .setAction(TaskbarService.ACTION_REFRESH));
            }
        });
        toggle(look, "Jendela selalu di atas (Android 14+, Shizuku/Root)", Prefs.keepOnTop(this),
                v -> Prefs.setKeepOnTop(this, v));
        toggle(look, "Tutup menu Start setelah membuka aplikasi", Prefs.closeAfterLaunch(this),
                v -> Prefs.setCloseAfterLaunch(this, v));
        TextView th = UI.text(this, "Tema", 14, t.text);
        th.setPadding(0, dp(12), 0, dp(2));
        look.addView(th);
        radio(look, new String[]{"Otomatis (ikut sistem)", "Gelap", "Terang"},
                new String[]{"auto", "dark", "light"}, Prefs.theme(this), v -> {
                    Prefs.setTheme(this, v);
                    sendRefresh();
                });

        // ---- Panduan ----
        LinearLayout help = card(root, "Cara pakai");
        help.addView(body("• Tombol Start membuka jendela menu. Geser lewat bilah judulnya, ubah ukuran lewat pegangan kanan-bawah, tutup lewat tombol X. Menyentuh di luar jendela TIDAK menutupnya."));
        help.addView(body("• Ketuk aplikasi di Start untuk membukanya sebagai jendela mengambang. Tekan lama untuk menyematkan / melepas dari taskbar."));
        help.addView(body("• Panah kecil di kanan taskbar menyembunyikannya; ketuk pil kecil di bawah untuk menampilkan lagi."));

        LinearLayout adb = card(root, "Lewat ADB / Termux (opsional)");
        adb.addView(body("Jika tombol 'Aktifkan otomatis' ditolak, jalankan dari komputer atau adb wireless di Termux:"));
        TextView code = UI.text(this,
                "adb shell pm grant " + PKG + " android.permission.WRITE_SECURE_SETTINGS\n"
                        + "adb shell settings put global enable_freeform_support 1\n"
                        + "adb shell settings put global force_resizable_activities 1",
                12, t.text);
        code.setTypeface(Typeface.MONOSPACE);
        code.setTextIsSelectable(true);
        code.setPadding(dp(10), dp(10), dp(10), dp(10));
        code.setBackground(UI.shape(t.input, dp(6), t.stroke, dp(1)));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(8);
        adb.addView(code, clp);
        adb.addView(body("Setelah itu restart perangkat agar mode freeform berlaku."));

        setContentView(sv);
    }

    // ------------------------------------------------------------------ aksi

    private void toggleService() {
        if (TaskbarService.running) {
            startService(new Intent(this, TaskbarService.class).setAction(TaskbarService.ACTION_STOP));
        } else {
            if (!Settings.canDrawOverlays(this)) {
                toast("Berikan izin 'Tampil di atas aplikasi lain' dulu");
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + PKG)));
                return;
            }
            startForegroundService(new Intent(this, TaskbarService.class));
        }
        handler.postDelayed(this::render, 500);
    }

    private void sendRefresh() {
        if (TaskbarService.running) {
            startService(new Intent(this, TaskbarService.class).setAction(TaskbarService.ACTION_REFRESH));
        }
    }

    private void enableFreeform() {
        if (Priv.effective(this) != Priv.DEFAULT) {
            Priv.async(() -> {
                Priv.setupFreeform(this);
                runOnUiThread(() -> {
                    toast("Freeform diaktifkan lewat Shizuku/Root. Restart perangkat bila perlu.");
                    render();
                });
            });
            return;
        }
        try {
            Settings.Global.putInt(getContentResolver(), "enable_freeform_support", 1);
            Settings.Global.putInt(getContentResolver(), "force_resizable_activities", 1);
            toast("Berhasil. Restart perangkat bila jendela belum mengambang.");
            render();
        } catch (Throwable e) {
            toast("Ditolak sistem. Jalankan perintah ADB di bagian bawah halaman ini.");
        }
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }

    // ------------------------------------------------------------------ helper UI

    private LinearLayout card(LinearLayout parent, String title) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        c.setBackground(UI.shape(t.card, dp(8), t.stroke, dp(1)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(14);
        parent.addView(c, lp);
        TextView h = UI.text(this, title, 15, t.text);
        h.setTypeface(Typeface.DEFAULT_BOLD);
        c.addView(h);
        return c;
    }

    private TextView body(String s) {
        TextView tv = UI.text(this, s, 13, t.sub);
        tv.setPadding(0, dp(8), 0, 0);
        return tv;
    }

    private TextView button(String label, boolean primary, View.OnClickListener l) {
        TextView b = UI.text(this, label, 14, primary ? (t.dark ? 0xFF000000 : 0xFFFFFFFF) : t.text);
        b.setGravity(Gravity.CENTER);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setClickable(true);
        b.setPadding(dp(14), 0, dp(14), 0);
        int fill = primary ? t.accent : t.input;
        b.setBackground(UI.ripple(t.hover, UI.shape(fill, dp(6), t.stroke, primary ? 0 : dp(1)), dp(6)));
        b.setOnClickListener(l);
        return b;
    }

    private void statusRow(LinearLayout card, String label, boolean ok, String statusText,
                           String btn, View.OnClickListener action) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(12), 0, 0);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(UI.text(this, label, 14, t.text));
        TextView st = UI.text(this, "● " + statusText, 12, ok ? 0xFF4CAF50 : 0xFFE5534B);
        col.addView(st);
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (!ok) {
            TextView b = button(btn, false, action);
            row.addView(b, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(38)));
        }
        card.addView(row);
    }

    private void toggle(LinearLayout card, String label, boolean on, Consumer<Boolean> cb) {
        Switch sw = new Switch(this);
        sw.setText(label);
        sw.setTextColor(t.text);
        sw.setTextSize(14);
        sw.setChecked(on);
        sw.setPadding(0, dp(10), 0, dp(10));
        sw.setOnCheckedChangeListener((b, v) -> cb.accept(v));
        card.addView(sw, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private void radio(LinearLayout card, String[] labels, String[] values, String current,
                       Consumer<String> onPick) {
        RadioGroup rg = new RadioGroup(this);
        rg.setOrientation(RadioGroup.VERTICAL);
        for (int i = 0; i < labels.length; i++) {
            final String value = values[i];
            RadioButton rb = new RadioButton(this);
            rb.setId(View.generateViewId());
            rb.setText(labels[i]);
            rb.setTextColor(t.text);
            rb.setTextSize(14);
            rb.setButtonTintList(ColorStateList.valueOf(t.accent));
            rb.setChecked(value.equals(current));
            rb.setOnClickListener(v -> onPick.accept(value));
            rg.addView(rb, new RadioGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));
        }
        card.addView(rg, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }
}
