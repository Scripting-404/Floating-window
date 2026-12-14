package com.scripting404.floatingwindow;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ComponentCallbacks;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.graphics.drawable.Icon;
import android.graphics.PixelFormat;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * Taskbar mengambang bergaya Windows 11 + menu Start berupa jendela.
 * Semua aplikasi dibuka sebagai jendela freeform lewat {@link WindowLauncher}.
 */
public class TaskbarService extends Service implements StartMenuView.Host {
    static final String ACTION_STOP = "com.scripting404.floatingwindow.STOP";
    static final String ACTION_TOGGLE_START = "com.scripting404.floatingwindow.TOGGLE_START";
    static final String ACTION_REFRESH = "com.scripting404.floatingwindow.REFRESH";

    private static final String CHANNEL = "taskbar";
    private static final int NOTIF_ID = 101;

    static volatile boolean running = false;

    private final Handler main = new Handler(Looper.getMainLooper());
    private WindowManager wm;
    private AppRepo repo;
    private Theme theme;
    private boolean callbacksRegistered = false;

    // Taskbar
    private LinearLayout barRoot;
    private LinearLayout barExpanded;
    private LinearLayout iconsRow;
    private View handleView;
    private WindowManager.LayoutParams barLp;
    private boolean collapsed = false;
    private long barAddedAt = 0, startAddedAt = 0;
    private int lastW = -1, lastH = -1;
    private boolean lastNight = false;

    // Start menu (jendela)
    private StartMenuView startView;
    private WindowManager.LayoutParams startLp;
    private boolean startShown = false;
    private boolean startPositioned = false;
    /** true selama pengguna belum menutup Start sendiri; dipakai memulihkan jendela bila hilang. */
    private boolean startWanted = false;
    private int startX, startY, startW, startH;

    private final ComponentCallbacks callbacks = new ComponentCallbacks() {
        @Override
        public void onConfigurationChanged(Configuration newConfig) {
            // Hanya bangun ulang bila ukuran layar / mode gelap benar-benar berubah
            // (membuka jendela freeform memicu callback ini tanpa perubahan berarti).
            DisplayMetrics dm = UI.real(TaskbarService.this);
            boolean night = (newConfig.uiMode & Configuration.UI_MODE_NIGHT_MASK)
                    == Configuration.UI_MODE_NIGHT_YES;
            if (dm.widthPixels == lastW && dm.heightPixels == lastH && night == lastNight) return;
            main.post(() -> rebuildAll(true));
        }

        @Override
        public void onLowMemory() {}
    };

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        createChannel();
        Notification n = buildNotification();
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIF_ID, n);
        }
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Izin \"Tampil di atas aplikasi lain\" belum diberikan", Toast.LENGTH_LONG).show();
            stopSelf();
            return;
        }
        running = true;
        Prefs.setEnabled(this, true);
        repo = new AppRepo(this);
        registerComponentCallbacks(callbacks);
        callbacksRegistered = true;
        startWanted = Prefs.startWanted(this);
        rebuildAll(true);
        reloadApps();
        if (Prefs.backend(this) == Priv.ROOT && !Priv.rootReady()) Priv.probeRoot(this::reloadApps);
        main.postDelayed(watchdog, 1500);
    }

    private void reloadApps() {
        if (repo == null) return;
        repo.load(() -> {
            seedDefaultsIfNeeded();
            refreshIcons();
            if (startView != null) startView.refreshData();
        });
    }

    /** Pastikan taskbar & Start tidak pernah hilang sendiri (mis. dibuang sistem/OEM). */
    private final Runnable watchdog = new Runnable() {
        @Override
        public void run() {
            if (repo == null || !running) return;
            long now = SystemClock.uptimeMillis();
            try {
                if ((barRoot == null || !barRoot.isAttachedToWindow()) && now - barAddedAt > 1000) {
                    rebuildAll(false);
                } else if (startWanted && (startView == null || !startView.isAttachedToWindow())
                        && now - startAddedAt > 1000) {
                    removeStart();
                    showStart(false);
                }
            } catch (Throwable ignored) {
            }
            main.postDelayed(this, 1500);
        }
    };

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (repo == null) return START_NOT_STICKY;
        String a = intent == null ? null : intent.getAction();
        if (ACTION_STOP.equals(a)) {
            Prefs.setEnabled(this, false);
            Prefs.setStartWanted(this, false);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (ACTION_TOGGLE_START.equals(a)) {
            toggleStart(false);
        } else if (ACTION_REFRESH.equals(a)) {
            main.post(() -> {
                rebuildAll(false);
                reloadApps();
            });
        }
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        running = false;
        main.removeCallbacks(watchdog);
        if (callbacksRegistered) {
            try {
                unregisterComponentCallbacks(callbacks);
            } catch (Throwable ignored) {
            }
        }
        removeStart();
        removeBar();
        if (repo != null) repo.shutdown();
        super.onDestroy();
    }

    // ------------------------------------------------------------------ notifikasi

    private void createChannel() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        NotificationChannel ch = new NotificationChannel(CHANNEL, "Taskbar", NotificationManager.IMPORTANCE_LOW);
        ch.setShowBadge(false);
        nm.createNotificationChannel(ch);
    }

    private PendingIntent svcIntent(String action, int req) {
        Intent i = new Intent(this, TaskbarService.class).setAction(action);
        return PendingIntent.getService(this, req, i,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private Notification buildNotification() {
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        Notification.Action startAct = new Notification.Action.Builder(
                Icon.createWithResource(this, R.drawable.ic_start), "Buka Start",
                svcIntent(ACTION_TOGGLE_START, 1)).build();
        Notification.Action stopAct = new Notification.Action.Builder(
                Icon.createWithResource(this, R.drawable.ic_start), "Hentikan",
                svcIntent(ACTION_STOP, 2)).build();
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_start)
                .setContentTitle("Taskbar aktif")
                .setContentText("Ketuk untuk membuka pengaturan")
                .setContentIntent(open)
                .setOngoing(true)
                .addAction(startAct)
                .addAction(stopAct)
                .build();
    }

    // ------------------------------------------------------------------ build UI

    private void rebuildAll(boolean resetStartPosition) {
        if (repo == null) return;
        theme = new Theme(this);
        boolean wasShown = startWanted;
        removeStart();
        removeBar();
        if (resetStartPosition) startPositioned = false;
        buildBar();
        refreshIcons();
        DisplayMetrics cur = UI.real(this);
        lastW = cur.widthPixels;
        lastH = cur.heightPixels;
        lastNight = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        if (wasShown) {
            main.postDelayed(() -> showStart(false), 120);
        }
    }

    private void removeBar() {
        if (barRoot != null) {
            try {
                wm.removeViewImmediate(barRoot);
            } catch (Throwable ignored) {
            }
            barRoot = null;
        }
    }

    private void removeStart() {
        if (startView != null) {
            try {
                wm.removeViewImmediate(startView);
            } catch (Throwable ignored) {
            }
            startView = null;
        }
        startShown = false;
    }

    private void buildBar() {
        final Context c = this;
        barRoot = new LinearLayout(c);
        barRoot.setOrientation(LinearLayout.VERTICAL);
        barRoot.setGravity(Gravity.CENTER_HORIZONTAL);

        barExpanded = new LinearLayout(c);
        barExpanded.setOrientation(LinearLayout.VERTICAL);
        barExpanded.setBackgroundColor(theme.bar);

        View divider = new View(c);
        divider.setBackgroundColor(theme.stroke);
        barExpanded.addView(divider, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, UI.dp(c, 1)));

        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(UI.dp(c, 6), 0, UI.dp(c, 8), 0);
        barExpanded.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, UI.dp(c, 48)));

        HorizontalScrollView scroll = new HorizontalScrollView(c);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setFillViewport(true);
        iconsRow = new LinearLayout(c);
        iconsRow.setOrientation(LinearLayout.HORIZONTAL);
        iconsRow.setGravity(Prefs.centered(c) ? Gravity.CENTER : (Gravity.CENTER_VERTICAL | Gravity.START));
        scroll.addView(iconsRow, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        row.addView(scroll, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        // Tray kanan: tombol sembunyikan + jam
        LinearLayout tray = new LinearLayout(c);
        tray.setOrientation(LinearLayout.HORIZONTAL);
        tray.setGravity(Gravity.CENTER_VERTICAL);

        FrameLayout hide = new FrameLayout(c);
        hide.setBackground(UI.ripple(theme.hover, null, UI.dp(c, 6)));
        hide.setClickable(true);
        hide.addView(new UI.GlyphView(c, UI.GlyphView.CHEVRON, theme.sub),
                new FrameLayout.LayoutParams(UI.dp(c, 14), UI.dp(c, 14), Gravity.CENTER));
        hide.setOnClickListener(v -> setCollapsed(true));
        tray.addView(hide, new LinearLayout.LayoutParams(UI.dp(c, 30), UI.dp(c, 36)));

        TextClock clock = new TextClock(c);
        clock.setFormat12Hour("h:mm a\nd/M/yyyy");
        clock.setFormat24Hour("HH:mm\nd/M/yyyy");
        clock.setTextColor(theme.text);
        clock.setTextSize(11.5f);
        clock.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        clock.setPadding(UI.dp(c, 6), 0, UI.dp(c, 4), 0);
        tray.addView(clock, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
        row.addView(tray, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));

        barRoot.addView(barExpanded, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Handle saat taskbar disembunyikan
        FrameLayout handle = new FrameLayout(c);
        handle.setBackground(UI.shape(theme.bar, UI.dp(c, 10), theme.stroke, UI.dp(c, 1)));
        handle.setClickable(true);
        View pill = new View(c);
        pill.setBackground(UI.shape(theme.sub, UI.dp(c, 2), 0, 0));
        handle.addView(pill, new FrameLayout.LayoutParams(UI.dp(c, 36), UI.dp(c, 4), Gravity.CENTER));
        handle.setOnClickListener(v -> setCollapsed(false));
        handleView = handle;
        handleView.setVisibility(View.GONE);
        barRoot.addView(handleView, new LinearLayout.LayoutParams(UI.dp(c, 76), UI.dp(c, 22)));

        int flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL;
        barLp = new WindowManager.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, flags, PixelFormat.TRANSLUCENT);
        barLp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        if (Build.VERSION.SDK_INT >= 31) {
            barLp.flags |= WindowManager.LayoutParams.FLAG_BLUR_BEHIND;
            barLp.setBlurBehindRadius(30);
        }
        try {
            wm.addView(barRoot, barLp);
        } catch (Throwable t) {
            Toast.makeText(this, "Gagal menampilkan taskbar: " + t.getMessage(), Toast.LENGTH_LONG).show();
            stopSelf();
            return;
        }
        barAddedAt = SystemClock.uptimeMillis();
        if (collapsed) applyCollapsed();
    }

    private void setCollapsed(boolean v) {
        collapsed = v;
        applyCollapsed();
    }

    private void applyCollapsed() {
        if (barRoot == null) return;
        barExpanded.setVisibility(collapsed ? View.GONE : View.VISIBLE);
        handleView.setVisibility(collapsed ? View.VISIBLE : View.GONE);
        barLp.width = collapsed ? ViewGroup.LayoutParams.WRAP_CONTENT : ViewGroup.LayoutParams.MATCH_PARENT;
        try {
            wm.updateViewLayout(barRoot, barLp);
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------------ ikon taskbar

    private FrameLayout slot(View glyph, int glyphDp, boolean dot) {
        FrameLayout f = new FrameLayout(this);
        f.setBackground(UI.ripple(theme.hover, null, UI.dp(this, 6)));
        f.setClickable(true);
        f.setOnTouchListener((v, e) -> {
            int act = e.getActionMasked();
            float s = act == android.view.MotionEvent.ACTION_DOWN ? 0.82f : 1f;
            if (act != android.view.MotionEvent.ACTION_MOVE) v.animate().scaleX(s).scaleY(s).setDuration(100).start();
            return false;
        });
        f.addView(glyph, new FrameLayout.LayoutParams(
                UI.dp(this, glyphDp), UI.dp(this, glyphDp), Gravity.CENTER));
        if (dot) {
            View d = new View(this);
            d.setBackground(UI.shape(theme.accent, UI.dp(this, 2), 0, 0));
            FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(
                    UI.dp(this, 10), UI.dp(this, 3), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            dlp.bottomMargin = UI.dp(this, 2);
            f.addView(d, dlp);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(UI.dp(this, 42), UI.dp(this, 42));
        lp.setMargins(UI.dp(this, 2), 0, UI.dp(this, 2), 0);
        f.setLayoutParams(lp);
        return f;
    }

    private View appSlot(final AppInfo a, boolean recent) {
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        repo.loadIcon(a, iv);
        FrameLayout f = slot(iv, 26, recent);
        f.setOnClickListener(v -> onLaunch(a));
        f.setOnLongClickListener(v -> {
            showJumpList(v, a);
            return true;
        });
        return f;
    }

    /** Menu tekan-lama pada ikon taskbar, seperti jump list Windows. */
    private void showJumpList(View anchor, final AppInfo a) {
        final LinearLayout menu = new LinearLayout(this);
        menu.setOrientation(LinearLayout.VERTICAL);
        menu.setBackground(UI.shape(theme.panel, UI.dp(this, 8), theme.stroke, UI.dp(this, 1)));
        String[] labels = {"Layar penuh", "Setengah kiri", "Setengah kanan", "Jendela normal",
                Prefs.pinned(this).contains(a.flat) ? "Lepas dari taskbar" : "Sematkan ke taskbar"};
        String[] sizes = {"fullscreen", "half_left", "half_right", "standard", null};
        final Runnable close = () -> {
            if (menu.isAttachedToWindow()) wm.removeViewImmediate(menu);
        };
        for (int i = 0; i < labels.length; i++) {
            final String size = sizes[i];
            android.widget.TextView item = UI.text(this, labels[i], 13, theme.text);
            item.setPadding(UI.dp(this, 16), UI.dp(this, 10), UI.dp(this, 16), UI.dp(this, 10));
            item.setBackground(UI.ripple(theme.hover, null, UI.dp(this, 6)));
            item.setOnClickListener(v -> {
                close.run();
                if (size == null) onTogglePin(a);
                else WindowLauncher.launch(this, a, size);
            });
            menu.addView(item);
        }
        menu.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() == android.view.MotionEvent.ACTION_OUTSIDE) close.run();
            return false;
        });
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                UI.dp(this, 190), ViewGroup.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH, PixelFormat.TRANSLUCENT);
        int[] loc = new int[2];
        anchor.getLocationOnScreen(loc);
        lp.gravity = Gravity.BOTTOM | Gravity.START;
        lp.x = Math.max(0, loc[0] - UI.dp(this, 74));
        lp.y = UI.dp(this, 54);
        wm.addView(menu, lp);
        menu.setAlpha(0f);
        menu.setTranslationY(UI.dp(this, 16));
        menu.animate().alpha(1f).translationY(0).setDuration(150).start();
    }

    private void refreshIcons() {
        if (iconsRow == null || repo == null) return;
        iconsRow.removeAllViews();

        FrameLayout start = slot(new UI.GlyphView(this, UI.GlyphView.LOGO, theme.logo), 22, false);
        start.setOnClickListener(v -> toggleStart(false));
        iconsRow.addView(start);

        FrameLayout search = slot(new UI.GlyphView(this, UI.GlyphView.SEARCH, theme.text), 20, false);
        search.setOnClickListener(v -> toggleStart(true));
        iconsRow.addView(search);

        List<String> pinned = Prefs.pinned(this);
        for (String flat : pinned) {
            AppInfo a = repo.find(flat);
            if (a != null) iconsRow.addView(appSlot(a, false));
        }
        for (String flat : Prefs.recent(this)) {
            if (pinned.contains(flat)) continue;
            AppInfo a = repo.find(flat);
            if (a != null) iconsRow.addView(appSlot(a, true));
        }
    }

    private void seedDefaultsIfNeeded() {
        if (Prefs.hasPinned(this)) return;
        PackageManager pm = getPackageManager();
        List<String> out = new ArrayList<>();
        Intent[] probes = new Intent[]{
                new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")),
                new Intent(Intent.ACTION_DIAL),
                new Intent(MediaStore.ACTION_IMAGE_CAPTURE),
                new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")),
                new Intent(Settings.ACTION_SETTINGS)
        };
        for (Intent p : probes) {
            try {
                ResolveInfo ri = pm.resolveActivity(p, PackageManager.MATCH_DEFAULT_ONLY);
                if (ri == null || ri.activityInfo == null) continue;
                String pkg = ri.activityInfo.packageName;
                if ("android".equals(pkg)) continue;
                AppInfo a = repo.firstByPackage(pkg);
                if (a != null && !out.contains(a.flat)) out.add(a.flat);
            } catch (Throwable ignored) {
            }
        }
        Prefs.setPinned(this, out);
    }

    // ------------------------------------------------------------------ menu Start (jendela)

    private void toggleStart(boolean focusSearch) {
        if (startShown) {
            if (focusSearch && startView != null) startView.openSearch();
            else hideStart();
        } else {
            showStart(focusSearch);
        }
    }

    private void showStart(boolean focusSearch) {
        if (startShown || repo == null) return;
        DisplayMetrics dm = UI.real(this);
        int W = dm.widthPixels, H = dm.heightPixels;

        if (!startPositioned) {
            startW = Math.min(W - UI.dp(this, 24), UI.dp(this, 520));
            startH = Math.min((int) (H * 0.68f), UI.dp(this, 620));
            int barTop = H - UI.dp(this, 49 + 24);
            if (barRoot != null && barRoot.getHeight() > 0) {
                int[] loc = new int[2];
                barRoot.getLocationOnScreen(loc);
                barTop = loc[1];
            }
            startX = (W - startW) / 2;
            startY = Math.max(UI.dp(this, 28), barTop - startH - UI.dp(this, 8));
            startPositioned = true;
        }
        startW = Math.min(startW, W);
        startH = Math.min(startH, H);

        startView = new StartMenuView(this, theme, repo, this);
        int flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS;
        startLp = new WindowManager.LayoutParams(startW, startH,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, flags, PixelFormat.TRANSLUCENT);
        startLp.gravity = Gravity.TOP | Gravity.START;
        startLp.x = startX;
        startLp.y = startY;
        startLp.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN;
        if (Build.VERSION.SDK_INT >= 31) {
            startLp.flags |= WindowManager.LayoutParams.FLAG_BLUR_BEHIND;
            startLp.setBlurBehindRadius(40);
        }
        try {
            wm.addView(startView, startLp);
            startShown = true;
            startWanted = true;
            startAddedAt = SystemClock.uptimeMillis();
            Prefs.setStartWanted(this, true);
        } catch (Throwable t) {
            startView = null;
            Toast.makeText(this, "Gagal membuka Start: " + t.getMessage(), Toast.LENGTH_SHORT).show();
            return;
        }
        startView.setAlpha(0f);
        startView.setTranslationY(UI.dp(this, 48));
        startView.animate().alpha(1f).translationY(0).setDuration(220)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(2f)).start();
        if (focusSearch) startView.openSearch();
    }

    private void hideStart() {
        startWanted = false;
        Prefs.setStartWanted(this, false);
        if (!startShown || startView == null) return;
        if (startLp != null) {
            startX = startLp.x;
            startY = startLp.y;
            startW = startLp.width;
            startH = startLp.height;
        }
        final View old = startView;
        startView = null;
        startShown = false;
        old.animate().alpha(0f).translationY(UI.dp(this, 48)).setDuration(150).withEndAction(() -> {
            try {
                wm.removeViewImmediate(old);
            } catch (Throwable ignored) {
            }
        }).start();
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    // ------------------------------------------------------------------ StartMenuView.Host

    @Override
    public void onClose() {
        hideStart();
    }

    @Override
    public void setFocusable(boolean focusable) {
        if (startLp == null || startView == null || !startShown) return;
        if (focusable) startLp.flags &= ~WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
        else startLp.flags |= WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
        try {
            wm.updateViewLayout(startView, startLp);
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onLaunch(AppInfo a) {
        WindowLauncher.launch(this, a);
        Prefs.addRecent(this, a.flat);
        refreshIcons();
        if (Prefs.closeAfterLaunch(this)) hideStart();
    }

    @Override
    public void onTogglePin(AppInfo a) {
        boolean now = Prefs.togglePinned(this, a.flat);
        Toast.makeText(this, now ? a.label + " disematkan ke taskbar" : a.label + " dilepas dari taskbar",
                Toast.LENGTH_SHORT).show();
        refreshIcons();
        if (startView != null) startView.refreshData();
    }

    @Override
    public void onDrag(int dx, int dy) {
        if (startLp == null || startView == null || !startShown) return;
        DisplayMetrics dm = UI.real(this);
        int keep = UI.dp(this, 80);
        startLp.x = clamp(startLp.x + dx, -startLp.width + keep, dm.widthPixels - keep);
        startLp.y = clamp(startLp.y + dy, 0, dm.heightPixels - UI.dp(this, 48));
        startX = startLp.x;
        startY = startLp.y;
        try {
            wm.updateViewLayout(startView, startLp);
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onResize(int dw, int dh) {
        if (startLp == null || startView == null || !startShown) return;
        DisplayMetrics dm = UI.real(this);
        int minW = UI.dp(this, 300), minH = UI.dp(this, 320);
        startLp.width = clamp(startLp.width + dw, minW, Math.max(minW, dm.widthPixels - Math.max(0, startLp.x)));
        startLp.height = clamp(startLp.height + dh, minH, Math.max(minH, dm.heightPixels - Math.max(0, startLp.y)));
        startW = startLp.width;
        startH = startLp.height;
        try {
            wm.updateViewLayout(startView, startLp);
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onOpenSettings() {
        WindowLauncher.launch(this, new ComponentName(this, MainActivity.class));
    }

    @Override
    public void onExit() {
        Prefs.setEnabled(this, false);
        Prefs.setStartWanted(this, false);
        stopSelf();
    }
}
