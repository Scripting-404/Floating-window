package com.scripting404.floatingwindow;

import android.content.ComponentName;
import android.content.pm.LauncherActivityInfo;
import android.os.UserHandle;

final class AppInfo {
    final String label;
    final String pkg;
    final ComponentName cn;
    final String flat;
    /** Profil lain (klon / kerja) yang bisa dibuka lewat LauncherApps; null = pengguna utama. */
    final UserHandle user;
    final int userId;
    /** Klon yang hanya bisa dibuka lewat Shizuku / Root. */
    final boolean shellClone;
    final LauncherActivityInfo lai;

    AppInfo(String label, ComponentName cn, UserHandle user, int userId,
            boolean shellClone, LauncherActivityInfo lai, String keySuffix) {
        this.label = label;
        this.pkg = cn.getPackageName();
        this.cn = cn;
        this.user = user;
        this.userId = userId;
        this.shellClone = shellClone;
        this.lai = lai;
        this.flat = cn.flattenToString() + keySuffix;
    }
}
