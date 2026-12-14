package com.scripting404.floatingwindow;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;

/** Dijalankan lewat app_process (Shizuku/Root): menandai jendela aplikasi "selalu di atas". Android 14+. */
public final class TopHelper {
    private TopHelper() {}

    private static boolean onTop;
    private static String bounds;

    public static void main(String[] args) {
        try {
            String pkg = args[0];
            int user = Integer.parseInt(args[1]);
            onTop = Boolean.parseBoolean(args[2]);
            bounds = args[3];
            for (int i = 0; i < 15; i++) {
                if (apply(pkg, user)) {
                    System.out.println("OK");
                    System.exit(0);
                }
                Thread.sleep(200);
            }
            System.out.println("Error: jendela tidak ditemukan");
        } catch (Throwable t) {
            System.out.println("Error: " + t);
        }
        System.exit(1);
    }

    private static boolean apply(String pkg, int user) throws Exception {
        Object atm = Class.forName("android.app.ActivityTaskManager").getMethod("getService").invoke(null);
        for (Method m : atm.getClass().getMethods()) {
            if (!m.getName().equals("getTasks")) continue;
            Class<?>[] types = m.getParameterTypes();
            Object[] a = new Object[types.length];
            boolean firstInt = true;
            for (int i = 0; i < types.length; i++) {
                if (types[i] == int.class) {
                    a[i] = firstInt ? 100 : -1; // jumlah maksimum, lalu displayId (-1 = semua)
                    firstInt = false;
                } else if (types[i] == boolean.class) {
                    a[i] = false;
                }
            }
            for (Object task : (List<?>) m.invoke(atm, a)) {
                android.content.ComponentName base =
                        (android.content.ComponentName) field(task, "baseActivity");
                if (base == null || !base.getPackageName().equals(pkg)) continue;
                if ((Integer) field(task, "userId") != user) continue;
                setOnTop(field(task, "token"));
                return true;
            }
            return false;
        }
        throw new NoSuchMethodException("getTasks");
    }

    private static Object field(Object o, String name) throws Exception {
        Field f = o.getClass().getField(name);
        return f.get(o);
    }

    private static void setOnTop(Object token) throws Exception {
        Class<?> tokenClass = Class.forName("android.window.WindowContainerToken");
        Class<?> wctClass = Class.forName("android.window.WindowContainerTransaction");
        Object wct = wctClass.getConstructor().newInstance();
        boolean full = "full".equals(bounds);
        android.graphics.Rect r = new android.graphics.Rect();
        if (full) {
            wctClass.getMethod("setWindowingMode", tokenClass, int.class).invoke(wct, token, 1);
        } else {
            String[] p = bounds.split(",");
            r.set(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3]));
        }
        wctClass.getMethod("setBounds", tokenClass, android.graphics.Rect.class).invoke(wct, token, r);
        if (onTop) wctClass.getMethod("setAlwaysOnTop", tokenClass, boolean.class).invoke(wct, token, true);
        Class<?> organizer = Class.forName("android.window.WindowOrganizer");
        organizer.getMethod("applyTransaction", wctClass).invoke(organizer.getConstructor().newInstance(), wct);
    }
}
