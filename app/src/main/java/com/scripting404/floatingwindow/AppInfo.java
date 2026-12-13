package com.scripting404.floatingwindow;

import android.content.ComponentName;

final class AppInfo {
    final String label;
    final String pkg;
    final ComponentName cn;
    final String flat;

    AppInfo(String label, String pkg, ComponentName cn) {
        this.label = label;
        this.pkg = pkg;
        this.cn = cn;
        this.flat = cn.flattenToString();
    }
}
