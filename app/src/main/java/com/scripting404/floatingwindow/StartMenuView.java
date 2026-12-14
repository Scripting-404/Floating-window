package com.scripting404.floatingwindow;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Menu Start bergaya Windows 11 yang berupa JENDELA mengambang:
 * bisa digeser (title bar), diubah ukurannya (pegangan kanan-bawah),
 * dan TIDAK menutup sendiri saat menyentuh di luar jendela.
 */
final class StartMenuView extends FrameLayout {

    interface Host {
        void onClose();
        void setFocusable(boolean focusable);
        void onLaunch(AppInfo a);
        void onTogglePin(AppInfo a);
        void onDrag(int dx, int dy);
        void onResize(int dw, int dh);
        void onOpenSettings();
        void onExit();
    }

    private static final class Holder {
        ImageView icon;
        TextView label;
    }

    private final Theme t;
    private final AppRepo repo;
    private final Host host;
    private final List<AppInfo> shown = new ArrayList<>();

    private EditText search;
    private GridView grid;
    private TextView tabPinned, tabAll, empty;
    private BaseAdapter adapter;
    private boolean showAll = false;
    private float lastX, lastY;

    StartMenuView(Context c, Theme theme, AppRepo repo, Host host) {
        super(c);
        this.t = theme;
        this.repo = repo;
        this.host = host;
        build(c);
    }

    private void build(Context c) {
        final float r = UI.dp(c, 8);
        setBackground(UI.shape(t.panel, r, t.stroke, UI.dp(c, 1)));
        setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View v, Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), r);
            }
        });
        setClipToOutline(true);

        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        addView(col, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        // ---- Title bar (pegangan untuk menggeser jendela) ----
        LinearLayout title = new LinearLayout(c);
        title.setOrientation(LinearLayout.HORIZONTAL);
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.setPadding(UI.dp(c, 14), 0, 0, 0);
        
        UI.GlyphView logo = new UI.GlyphView(c, UI.GlyphView.LOGO, t.logo);
        title.addView(logo, new LinearLayout.LayoutParams(0, 0));
        TextView tt = UI.text(c, "", 13, t.text);
        tt.setPadding(UI.dp(c, 10), 0, 0, 0);
        title.addView(tt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        FrameLayout closeBtn = new FrameLayout(c);
        closeBtn.setBackground(UI.ripple(t.hover, null, UI.dp(c, 4)));
        closeBtn.setClickable(true);
        closeBtn.addView(new UI.GlyphView(c, UI.GlyphView.CLOSE, t.text),
                new FrameLayout.LayoutParams(UI.dp(c, 12), UI.dp(c, 12), Gravity.CENTER));
        closeBtn.setOnClickListener(v -> host.onClose());
        title.addView(closeBtn, new LinearLayout.LayoutParams(UI.dp(c, 44), UI.dp(c, 40)));
        title.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    lastX = e.getRawX();
                    lastY = e.getRawY();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    int dx = Math.round(e.getRawX() - lastX);
                    int dy = Math.round(e.getRawY() - lastY);
                    if (dx != 0 || dy != 0) {
                        lastX += dx;
                        lastY += dy;
                        host.onDrag(dx, dy);
                    }
                    return true;
                default:
                    return true;
            }
        });
        col.addView(title, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UI.dp(c, 40)));

        // ---- Kotak pencarian ----
        search = new EditText(c);
        search.setSingleLine(true);
        search.setHint("Ketik di sini untuk mencari");
        search.setTextColor(t.text);
        search.setHintTextColor(t.sub);
        search.setTextSize(14);
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        search.setBackground(UI.shape(t.input, UI.dp(c, 20), t.stroke, UI.dp(c, 1)));
        search.setPadding(UI.dp(c, 16), 0, UI.dp(c, 16), 0);
        search.setOnTouchListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_DOWN) openSearch();
            return false;
        });
        search.setOnEditorActionListener((v, actionId, ev) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                hideKeyboard();
                if (!shown.isEmpty()) host.onLaunch(shown.get(0));
                return true;
            }
            return false;
        });
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int d) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int d) {}
            @Override public void afterTextChanged(Editable s) { refreshData(); }
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, UI.dp(c, 40));
        slp.setMargins(UI.dp(c, 14), UI.dp(c, 12), UI.dp(c, 14), UI.dp(c, 8));
        col.addView(search, slp);

        // ---- Tab: Disematkan | Semua aplikasi ----
        LinearLayout tabs = new LinearLayout(c);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setPadding(UI.dp(c, 14), 0, UI.dp(c, 14), UI.dp(c, 4));
        tabPinned = makeTab(c, "Disematkan");
        tabAll = makeTab(c, "Semua aplikasi");
        tabPinned.setOnClickListener(v -> { showAll = false; refreshData(); grid.startLayoutAnimation(); });
        tabAll.setOnClickListener(v -> { showAll = true; refreshData(); grid.startLayoutAnimation(); });
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, UI.dp(c, 32));
        tlp.rightMargin = UI.dp(c, 6);
        tabs.addView(tabPinned, tlp);
        tabs.addView(tabAll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, UI.dp(c, 32)));
        col.addView(tabs, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // ---- Grid aplikasi ----
        FrameLayout gridBox = new FrameLayout(c);
        grid = new GridView(c);
        grid.setNumColumns(GridView.AUTO_FIT);
        grid.setColumnWidth(UI.dp(c, 78));
        grid.setLayoutAnimation(new android.view.animation.LayoutAnimationController(
                android.view.animation.AnimationUtils.loadAnimation(c, android.R.anim.fade_in), 0.03f));
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setVerticalSpacing(UI.dp(c, 4));
        grid.setSelector(new ColorDrawable(Color.TRANSPARENT));
        grid.setPadding(UI.dp(c, 8), UI.dp(c, 4), UI.dp(c, 8), UI.dp(c, 12));
        grid.setClipToPadding(false);
        grid.setVerticalScrollBarEnabled(false);
        adapter = new BaseAdapter() {
            @Override public int getCount() { return shown.size(); }
            @Override public Object getItem(int p) { return shown.get(p); }
            @Override public long getItemId(int p) { return p; }
            @Override
            public View getView(int pos, View cv, ViewGroup parent) {
                Context ctx = parent.getContext();
                Holder h;
                if (cv == null) {
                    LinearLayout item = new LinearLayout(ctx);
                    item.setOrientation(LinearLayout.VERTICAL);
                    item.setGravity(Gravity.CENTER_HORIZONTAL);
                    item.setPadding(UI.dp(ctx, 2), UI.dp(ctx, 6), UI.dp(ctx, 2), UI.dp(ctx, 2));
                    item.setBackground(UI.ripple(t.hover, null, UI.dp(ctx, 6)));
                    item.setLayoutParams(new AbsListView.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, UI.dp(ctx, 94)));
                    h = new Holder();
                    h.icon = new ImageView(ctx);
                    h.icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
                    item.addView(h.icon, new LinearLayout.LayoutParams(UI.dp(ctx, 40), UI.dp(ctx, 40)));
                    h.label = new TextView(ctx);
                    h.label.setTextSize(11);
                    h.label.setTextColor(t.text);
                    h.label.setGravity(Gravity.CENTER);
                    h.label.setMaxLines(2);
                    h.label.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    llp.topMargin = UI.dp(ctx, 6);
                    item.addView(h.label, llp);
                    item.setTag(h);
                    cv = item;
                } else {
                    h = (Holder) cv.getTag();
                }
                AppInfo a = shown.get(pos);
                h.label.setText(a.label);
                repo.loadIcon(a, h.icon);
                return cv;
            }
        };
        grid.setAdapter(adapter);
        grid.setOnItemClickListener((p, v, pos, id) -> {
            if (pos >= 0 && pos < shown.size()) host.onLaunch(shown.get(pos));
        });
        grid.setOnItemLongClickListener((p, v, pos, id) -> {
            if (pos >= 0 && pos < shown.size()) host.onTogglePin(shown.get(pos));
            return true;
        });
        gridBox.addView(grid, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        empty = UI.text(c, "", 13, t.sub);
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(UI.dp(c, 24), 0, UI.dp(c, 24), 0);
        gridBox.addView(empty, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        col.addView(gridBox, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // ---- Footer ----
        LinearLayout footer = new LinearLayout(c);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        footer.setPadding(UI.dp(c, 10), 0, UI.dp(c, 30), 0);
        footer.setBackgroundColor(t.input);
        TextView set = footerButton(c, "Pengaturan");
        set.setOnClickListener(v -> host.onOpenSettings());
        footer.addView(set, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, UI.dp(c, 34)));
        View sp = new View(c);
        footer.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));
        TextView exit = footerButton(c, "\u23FB  Keluar");
        exit.setOnClickListener(v -> host.onExit());
        footer.addView(exit, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, UI.dp(c, 34)));
        col.addView(footer, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, UI.dp(c, 46)));

        // ---- Pegangan resize (kanan-bawah) ----
        FrameLayout grip = new FrameLayout(c);
        grip.addView(new UI.GlyphView(c, UI.GlyphView.GRIP, t.sub),
                new FrameLayout.LayoutParams(UI.dp(c, 16), UI.dp(c, 16), Gravity.CENTER));
        grip.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    lastX = e.getRawX();
                    lastY = e.getRawY();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    int dx = Math.round(e.getRawX() - lastX);
                    int dy = Math.round(e.getRawY() - lastY);
                    if (dx != 0 || dy != 0) {
                        lastX += dx;
                        lastY += dy;
                        host.onResize(dx, dy);
                    }
                    return true;
                default:
                    return true;
            }
        });
        addView(grip, new FrameLayout.LayoutParams(UI.dp(c, 30), UI.dp(c, 30),
                Gravity.END | Gravity.BOTTOM));

        refreshData();
    }

    private TextView makeTab(Context c, String s) {
        TextView tv = UI.text(c, s, 13, t.text);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(UI.dp(c, 14), 0, UI.dp(c, 14), 0);
        tv.setClickable(true);
        return tv;
    }

    private TextView footerButton(Context c, String s) {
        TextView tv = UI.text(c, s, 13, t.text);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(UI.dp(c, 12), 0, UI.dp(c, 12), 0);
        tv.setClickable(true);
        tv.setBackground(UI.ripple(t.hover, null, UI.dp(c, 6)));
        return tv;
    }

    private void styleTab(TextView tv, boolean sel) {
        Context c = tv.getContext();
        tv.setTextColor(sel ? t.accent : t.text);
        tv.setTypeface(sel ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        tv.setBackground(UI.ripple(t.hover,
                sel ? UI.shape(Theme.alpha(t.accent, 0x2E), UI.dp(c, 6), 0, 0) : null,
                UI.dp(c, 6)));
    }

    /** Hitung ulang daftar yang tampil (pencarian / tab) dan segarkan grid. */
    void refreshData() {
        Context c = getContext();
        String q = search.getText().toString().trim().toLowerCase(Locale.getDefault());
        shown.clear();
        if (!q.isEmpty()) {
            for (AppInfo a : repo.apps()) {
                if (a.label.toLowerCase(Locale.getDefault()).contains(q) || a.pkg.contains(q)) shown.add(a);
            }
        } else if (showAll) {
            shown.addAll(repo.apps());
        } else {
            for (String f : Prefs.pinned(c)) {
                AppInfo a = repo.find(f);
                if (a != null) shown.add(a);
            }
        }
        styleTab(tabPinned, !showAll && q.isEmpty());
        styleTab(tabAll, showAll || !q.isEmpty());
        tabAll.setText(q.isEmpty() ? "Semua aplikasi" : "Hasil pencarian");
        adapter.notifyDataSetChanged();
        if (shown.isEmpty()) {
            if (!q.isEmpty()) empty.setText("Tidak ada hasil");
            else if (showAll) empty.setText("Memuat aplikasi…");
            else empty.setText("Belum ada aplikasi tersemat.\nBuka \"Semua aplikasi\" lalu tekan lama sebuah aplikasi untuk menyematkannya ke taskbar.");
            empty.setVisibility(View.VISIBLE);
        } else {
            empty.setVisibility(View.GONE);
        }
    }

    /** Fokus ke kotak pencarian dan tampilkan keyboard. */
    void openSearch() {
        host.setFocusable(true);
        postDelayed(() -> {
            search.requestFocus();
            InputMethodManager imm = (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(search, InputMethodManager.SHOW_IMPLICIT);
        }, 150);
    }

    void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(search.getWindowToken(), 0);
        search.clearFocus();
        host.setFocusable(false);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getKeyCode() == KeyEvent.KEYCODE_BACK) {
            if (e.getAction() == KeyEvent.ACTION_UP) hideKeyboard();
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    @Override
    public void onWindowFocusChanged(boolean hasWindowFocus) {
        super.onWindowFocusChanged(hasWindowFocus);
        // Menyentuh di luar hanya melepas fokus keyboard; jendela TIDAK ditutup.
        if (!hasWindowFocus) post(this::hideKeyboard);
    }
}
