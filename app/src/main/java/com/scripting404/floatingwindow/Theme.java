package com.scripting404.floatingwindow;

import android.content.Context;
import android.content.res.Configuration;

/** Palet warna bergaya Windows 11 (gelap / terang). */
final class Theme {
    final boolean dark;
    final int bar, panel, text, sub, accent, hover, stroke, input, logo, surface, card;

    Theme(Context c) {
        this(c, false);
    }

    Theme(Context c, boolean systemOnly) {
        String mode = systemOnly ? "auto" : Prefs.theme(c);
        boolean sysDark = (c.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        dark = "dark".equals(mode) || ("auto".equals(mode) && sysDark);
        if (dark) {
            bar = 0xEB202020;
            panel = 0xF22B2B2B;
            text = 0xFFFFFFFF;
            sub = 0xFFC5C5C5;
            accent = 0xFF60CDFF;
            hover = 0x26FFFFFF;
            stroke = 0x33FFFFFF;
            input = 0x1AFFFFFF;
            logo = 0xFF4CC2FF;
            surface = 0xFF202020;
            card = 0xFF2D2D2D;
        } else {
            bar = 0xEBF3F3F3;
            panel = 0xF2F9F9F9;
            text = 0xFF1A1A1A;
            sub = 0xFF5F5F5F;
            accent = 0xFF0067C0;
            hover = 0x1A000000;
            stroke = 0x26000000;
            input = 0xCCFFFFFF;
            logo = 0xFF0078D4;
            surface = 0xFFF3F3F3;
            card = 0xFFFFFFFF;
        }
    }

    static int alpha(int color, int a) {
        return (color & 0x00FFFFFF) | (a << 24);
    }
}
