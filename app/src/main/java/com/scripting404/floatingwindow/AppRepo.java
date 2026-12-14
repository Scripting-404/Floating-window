package com.scripting404.floatingwindow;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.LauncherActivityInfo;
import android.content.pm.LauncherApps;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.os.UserHandle;
import android.util.LruCache;
import android.widget.ImageView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Daftar semua aplikasi (semua profil, klon, tanpa ikon launcher) + cache ikon. */
final class AppRepo {
    private final Context ctx;
    private final PackageManager pm;
    private final ExecutorService io = Executors.newFixedThreadPool(3);
    private final Handler main = new Handler(Looper.getMainLooper());
    private final int iconPx;
    private final LruCache<String, Bitmap> icons =
            new LruCache<String, Bitmap>(16 * 1024 * 1024) {
                @Override
                protected int sizeOf(String key, Bitmap value) {
                    return value.getByteCount();
                }
            };

    private volatile List<AppInfo> apps = new ArrayList<>();
    private volatile Map<String, AppInfo> byFlat = new HashMap<>();

    AppRepo(Context ctx) {
        this.ctx = ctx.getApplicationContext();
        this.pm = this.ctx.getPackageManager();
        this.iconPx = UI.dp(this.ctx, 48);
    }

    List<AppInfo> apps() {
        return apps;
    }

    AppInfo find(String flat) {
        return byFlat.get(flat);
    }

    AppInfo firstByPackage(String pkg) {
        for (AppInfo a : apps) {
            if (a.pkg.equals(pkg) && a.userId == Process.myUserHandle().hashCode()) return a;
        }
        return null;
    }

    private static void add(List<AppInfo> list, Map<String, AppInfo> map, AppInfo a) {
        if (map.containsKey(a.flat)) return;
        list.add(a);
        map.put(a.flat, a);
    }

    void load(final Runnable done) {
        io.execute(() -> {
            List<AppInfo> list = new ArrayList<>();
            Map<String, AppInfo> map = new HashMap<>();
            UserHandle meH = Process.myUserHandle();
            int me = meH.hashCode();
            Set<String> pkgsWithEntry = new HashSet<>();

            // 1) Semua profil lewat LauncherApps (utama, kerja, klon, ruang privat)
            try {
                LauncherApps la = (LauncherApps) ctx.getSystemService(Context.LAUNCHER_APPS_SERVICE);
                for (UserHandle uh : la.getProfiles()) {
                    int uid = uh.hashCode();
                    boolean other = !uh.equals(meH);
                    for (LauncherActivityInfo li : la.getActivityList(null, uh)) {
                        ComponentName cn = li.getComponentName();
                        String l = String.valueOf(li.getLabel()) + (other ? " (Klon)" : "");
                        add(list, map, new AppInfo(l, cn, other ? uh : null, uid, false,
                                other ? li : null, other ? "@" + uid : ""));
                        if (!other) pkgsWithEntry.add(cn.getPackageName());
                    }
                }
            } catch (Throwable ignored) {
            }

            // 2) Pengguna utama lewat PackageManager (menambah yang terlewat)
            try {
                Intent q = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
                for (ResolveInfo ri : pm.queryIntentActivities(q, PackageManager.MATCH_DISABLED_UNTIL_USED_COMPONENTS)) {
                    if (ri.activityInfo == null) continue;
                    ComponentName cn = new ComponentName(ri.activityInfo.packageName, ri.activityInfo.name);
                    CharSequence l = ri.loadLabel(pm);
                    add(list, map, new AppInfo(l == null ? cn.getPackageName() : l.toString(),
                            cn, null, me, false, null, ""));
                    pkgsWithEntry.add(cn.getPackageName());
                }
            } catch (Throwable ignored) {
            }

            // 3) Aplikasi tanpa ikon launcher (aktivitas MAIN apa pun)
            if (Prefs.showAllActivities(ctx)) {
                try {
                    Intent q = new Intent(Intent.ACTION_MAIN);
                    for (ResolveInfo ri : pm.queryIntentActivities(q, 0)) {
                        if (ri.activityInfo == null) continue;
                        if (!ri.activityInfo.exported && !ri.activityInfo.packageName.equals(ctx.getPackageName())) continue;
                        if (!ri.activityInfo.enabled) continue;
                        ComponentName cn = new ComponentName(ri.activityInfo.packageName, ri.activityInfo.name);
                        if (map.containsKey(cn.flattenToString())) continue;
                        CharSequence l = ri.loadLabel(pm);
                        String label = l == null ? cn.getPackageName() : l.toString();
                        if (pkgsWithEntry.contains(cn.getPackageName())) {
                            label = label + " · " + cn.getShortClassName().replaceFirst("^\\.", "");
                        }
                        add(list, map, new AppInfo(label, cn, null, me, false, null, ""));
                        pkgsWithEntry.add(cn.getPackageName());
                    }
                } catch (Throwable ignored) {
                }
            }

            // 4) Klon lain yang tidak terlihat oleh API biasa (butuh Shizuku / Root)
            try {
                if (Priv.effective(ctx) != Priv.DEFAULT) {
                    List<AppInfo> base = new ArrayList<>(list);
                    String users = Priv.exec(ctx, "pm list users");
                    Matcher m = Pattern.compile("UserInfo\\{(\\d+):([^:}]*)").matcher(users);
                    while (m.find()) {
                        int id = Integer.parseInt(m.group(1));
                        String name = m.group(2).trim();
                        if (id == me) continue;
                        boolean covered = false;
                        for (AppInfo a : base) {
                            if (a.userId == id) {
                                covered = true;
                                break;
                            }
                        }
                        if (covered) continue;
                        Set<String> inUser = new HashSet<>();
                        for (String line : Priv.exec(ctx, "pm list packages --user " + id).split("\n")) {
                            line = line.trim();
                            if (line.startsWith("package:")) inUser.add(line.substring(8));
                        }
                        for (AppInfo a : base) {
                            if (a.userId == me && inUser.contains(a.pkg)) {
                                add(list, map, new AppInfo(a.label + " (" + (name.isEmpty() ? "Klon" : name) + ")",
                                        a.cn, null, id, true, null, "@" + id));
                            }
                        }
                    }
                }
            } catch (Throwable ignored) {
            }

            // Sembunyikan aplikasi bawaan sistem (yang tersemat tetap tampil)
            if (!Prefs.showSystem(ctx)) {
                List<String> keep = Prefs.pinned(ctx);
                for (java.util.Iterator<AppInfo> it = list.iterator(); it.hasNext(); ) {
                    AppInfo a = it.next();
                    if (!keep.contains(a.flat) && !a.pkg.equals(ctx.getPackageName()) && isSystem(a.pkg)) {
                        it.remove();
                        map.remove(a.flat);
                    }
                }
            }

            Collections.sort(list, (x, y) -> x.label.compareToIgnoreCase(y.label));
            apps = list;
            byFlat = map;
            main.post(done);
        });
    }

    private boolean isSystem(String pkg) {
        try {
            int f = pm.getApplicationInfo(pkg, 0).flags;
            return (f & android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0
                    && (f & android.content.pm.ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0;
        } catch (Throwable t) {
            return false;
        }
    }

    void loadIcon(final AppInfo a, final ImageView v) {
        v.setTag(a.flat);
        Bitmap cached = icons.get(a.flat);
        if (cached != null) {
            v.setImageBitmap(cached);
            return;
        }
        v.setImageDrawable(null);
        io.execute(() -> {
            Bitmap bm = null;
            try {
                Drawable d = a.lai != null ? a.lai.getBadgedIcon(0) : pm.getActivityIcon(a.cn);
                bm = toBitmap(d);
                if (a.shellClone) badge(bm);
            } catch (Throwable t) {
                try {
                    bm = toBitmap(pm.getDefaultActivityIcon());
                } catch (Throwable ignored) {
                }
            }
            if (bm != null) icons.put(a.flat, bm);
            final Bitmap fin = bm;
            main.post(() -> {
                if (fin != null && a.flat.equals(v.getTag())) v.setImageBitmap(fin);
            });
        });
    }

    private Bitmap toBitmap(Drawable d) {
        Bitmap b = Bitmap.createBitmap(iconPx, iconPx, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        d.setBounds(0, 0, iconPx, iconPx);
        d.draw(cv);
        return b;
    }

    /** Lencana oranye kecil di pojok kanan-bawah untuk ikon klon. */
    private void badge(Bitmap b) {
        Canvas cv = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float r = iconPx * 0.2f;
        float cx = iconPx - r - 1, cy = iconPx - r - 1;
        p.setColor(0xFFFFFFFF);
        cv.drawCircle(cx, cy, r + 2, p);
        p.setColor(0xFFFF8A00);
        cv.drawCircle(cx, cy, r, p);
        p.setColor(0xFFFFFFFF);
        cv.drawCircle(cx, cy, r * 0.35f, p);
    }

    void shutdown() {
        io.shutdownNow();
    }
}
