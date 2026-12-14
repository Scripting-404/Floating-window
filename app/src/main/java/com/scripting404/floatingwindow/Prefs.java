package com.scripting404.floatingwindow;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;

final class Prefs {
    private static final String FILE = "fw_prefs";

    private Prefs() {}

    static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    private static List<String> getList(Context c, String key) {
        List<String> out = new ArrayList<>();
        String raw = sp(c).getString(key, null);
        if (raw == null || raw.isEmpty()) return out;
        for (String s : raw.split("\\|")) {
            if (!s.isEmpty()) out.add(s);
        }
        return out;
    }

    private static void setList(Context c, String key, List<String> v) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < v.size(); i++) {
            if (i > 0) sb.append('|');
            sb.append(v.get(i));
        }
        sp(c).edit().putString(key, sb.toString()).apply();
    }

    // ----- Pinned / recent -----
    static boolean hasPinned(Context c) { return sp(c).contains("pinned"); }
    static List<String> pinned(Context c) { return getList(c, "pinned"); }
    static void setPinned(Context c, List<String> l) { setList(c, "pinned", l); }

    static boolean togglePinned(Context c, String flat) {
        List<String> l = pinned(c);
        boolean now;
        if (l.contains(flat)) {
            l.remove(flat);
            now = false;
        } else {
            l.add(flat);
            now = true;
        }
        setPinned(c, l);
        return now;
    }

    static List<String> recent(Context c) { return getList(c, "recent"); }

    static void addRecent(Context c, String flat) {
        List<String> l = recent(c);
        l.remove(flat);
        l.add(0, flat);
        while (l.size() > 6) l.remove(l.size() - 1);
        setList(c, "recent", l);
    }

    // ----- Settings -----
    static boolean centered(Context c) { return sp(c).getBoolean("centered", true); }
    static void setCentered(Context c, boolean v) { sp(c).edit().putBoolean("centered", v).apply(); }

    static boolean closeAfterLaunch(Context c) { return sp(c).getBoolean("close_after_launch", false); }
    static void setCloseAfterLaunch(Context c, boolean v) { sp(c).edit().putBoolean("close_after_launch", v).apply(); }

    static String windowSize(Context c) { return sp(c).getString("window_size", "standard"); }
    static void setWindowSize(Context c, String v) { sp(c).edit().putString("window_size", v).apply(); }

    static String theme(Context c) { return sp(c).getString("theme", "auto"); }
    static void setTheme(Context c, String v) { sp(c).edit().putString("theme", v).apply(); }

    static boolean enabled(Context c) { return sp(c).getBoolean("enabled", false); }
    static void setEnabled(Context c, boolean v) { sp(c).edit().putBoolean("enabled", v).apply(); }

    static boolean keepOnTop(Context c) { return sp(c).getBoolean("keep_on_top", true); }
    static void setKeepOnTop(Context c, boolean v) { sp(c).edit().putBoolean("keep_on_top", v).apply(); }

    static boolean showSystem(Context c) { return sp(c).getBoolean("show_system", false); }
    static void setShowSystem(Context c, boolean v) { sp(c).edit().putBoolean("show_system", v).apply(); }

    static int backend(Context c) { return sp(c).getInt("backend", 0); }
    static void setBackend(Context c, int v) { sp(c).edit().putInt("backend", v).apply(); }

    static boolean showAllActivities(Context c) { return sp(c).getBoolean("show_all_activities", false); }
    static void setShowAllActivities(Context c, boolean v) { sp(c).edit().putBoolean("show_all_activities", v).apply(); }

    static boolean startWanted(Context c) { return sp(c).getBoolean("start_wanted", false); }
    static void setStartWanted(Context c, boolean v) { sp(c).edit().putBoolean("start_wanted", v).apply(); }
}
