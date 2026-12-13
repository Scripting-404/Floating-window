package com.scripting404.floatingwindow;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.hardware.display.DisplayManager;
import android.util.DisplayMetrics;
import android.view.Display;
import android.view.View;
import android.widget.TextView;

final class UI {
    private UI() {}

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    /** Ukuran layar sebenarnya (termasuk area system bar). */
    static DisplayMetrics real(Context c) {
        DisplayMetrics dm = new DisplayMetrics();
        try {
            DisplayManager dmg = (DisplayManager) c.getSystemService(Context.DISPLAY_SERVICE);
            Display d = dmg.getDisplay(Display.DEFAULT_DISPLAY);
            if (d != null) {
                d.getRealMetrics(dm);
                return dm;
            }
        } catch (Throwable ignored) {
        }
        return c.getResources().getDisplayMetrics();
    }

    static GradientDrawable shape(int fill, float radius, int stroke, int strokeW) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(radius);
        if (strokeW > 0) g.setStroke(strokeW, stroke);
        return g;
    }

    static Drawable ripple(int color, Drawable content, float radius) {
        GradientDrawable mask = shape(0xFFFFFFFF, radius, 0, 0);
        return new RippleDrawable(ColorStateList.valueOf(color), content, mask);
    }

    static TextView text(Context c, String s, float sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }

    /** View kecil yang menggambar ikon vektor sederhana (tanpa font / emoji). */
    static final class GlyphView extends View {
        static final int LOGO = 0, SEARCH = 1, CHEVRON = 2, CLOSE = 3, GRIP = 4;

        private final int type;
        private int color;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        GlyphView(Context c, int type, int color) {
            super(c);
            this.type = type;
            this.color = color;
        }

        void setColor(int color) {
            this.color = color;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            float s = Math.min(w, h);
            float ox = (w - s) / 2f, oy = (h - s) / 2f;
            p.setColor(color);
            switch (type) {
                case LOGO: {
                    p.setStyle(Paint.Style.FILL);
                    float gap = s * 0.07f;
                    float cell = (s - gap) / 2f;
                    float r = s * 0.05f;
                    c.drawRoundRect(ox, oy, ox + cell, oy + cell, r, r, p);
                    c.drawRoundRect(ox + cell + gap, oy, ox + s, oy + cell, r, r, p);
                    c.drawRoundRect(ox, oy + cell + gap, ox + cell, oy + s, r, r, p);
                    c.drawRoundRect(ox + cell + gap, oy + cell + gap, ox + s, oy + s, r, r, p);
                    break;
                }
                case SEARCH: {
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeCap(Paint.Cap.ROUND);
                    p.setStrokeWidth(s * 0.1f);
                    c.drawCircle(ox + s * 0.42f, oy + s * 0.42f, s * 0.27f, p);
                    c.drawLine(ox + s * 0.62f, oy + s * 0.62f, ox + s * 0.88f, oy + s * 0.88f, p);
                    break;
                }
                case CHEVRON: {
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeCap(Paint.Cap.ROUND);
                    p.setStrokeJoin(Paint.Join.ROUND);
                    p.setStrokeWidth(s * 0.12f);
                    path.reset();
                    path.moveTo(ox + s * 0.2f, oy + s * 0.35f);
                    path.lineTo(ox + s * 0.5f, oy + s * 0.65f);
                    path.lineTo(ox + s * 0.8f, oy + s * 0.35f);
                    c.drawPath(path, p);
                    break;
                }
                case CLOSE: {
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeCap(Paint.Cap.ROUND);
                    p.setStrokeWidth(s * 0.1f);
                    c.drawLine(ox + s * 0.25f, oy + s * 0.25f, ox + s * 0.75f, oy + s * 0.75f, p);
                    c.drawLine(ox + s * 0.75f, oy + s * 0.25f, ox + s * 0.25f, oy + s * 0.75f, p);
                    break;
                }
                case GRIP: {
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeCap(Paint.Cap.ROUND);
                    p.setStrokeWidth(s * 0.09f);
                    c.drawLine(ox + s * 0.85f, oy + s * 0.35f, ox + s * 0.35f, oy + s * 0.85f, p);
                    c.drawLine(ox + s * 0.85f, oy + s * 0.62f, ox + s * 0.62f, oy + s * 0.85f, p);
                    break;
                }
                default:
                    break;
            }
        }
    }
}
