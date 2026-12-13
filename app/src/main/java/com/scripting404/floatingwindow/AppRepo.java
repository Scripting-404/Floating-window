package com.scripting404.floatingwindow;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Daftar semua aplikasi ber-launcher + cache ikon (dimuat di thread latar). */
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
            if (a.pkg.equals(pkg)) return a;
        }
        return null;
    }

    void load(final Runnable done) {
        io.execute(() -> {
            List<AppInfo> list = new ArrayList<>();
            Map<String, AppInfo> map = new HashMap<>();
            try {
                Intent q = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
                List<ResolveInfo> ris = pm.queryIntentActivities(q, 0);
                for (ResolveInfo ri : ris) {
                    if (ri.activityInfo == null) continue;
                    String pkg = ri.activityInfo.packageName;
                    if (pkg.equals(ctx.getPackageName())) continue;
                    ComponentName cn = new ComponentName(pkg, ri.activityInfo.name);
                    String flat = cn.flattenToString();
                    if (map.containsKey(flat)) continue;
                    CharSequence l = ri.loadLabel(pm);
                    AppInfo a = new AppInfo(l == null ? pkg : l.toString(), pkg, cn);
                    list.add(a);
                    map.put(flat, a);
                }
            } catch (Throwable ignored) {
            }
            Collections.sort(list, (x, y) -> x.label.compareToIgnoreCase(y.label));
            apps = list;
            byFlat = map;
            main.post(done);
        });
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
                bm = toBitmap(pm.getActivityIcon(a.cn));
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

    void shutdown() {
        io.shutdownNow();
    }
}
