package com.akhilmulpuri.nerdlauncher;

import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.TextView;

import java.util.List;
import java.util.Locale;

/** Shared minimal UI primitives, Nerd Font glyphs, and formatting helpers. */
final class UiKit {

    // Nerd Font glyphs (Material Design Icons range).
    static final String IC_WIFI = glyph(0xF05A9);
    static final String IC_WIFI_OFF = glyph(0xF05AA);
    static final String IC_ETH = glyph(0xF0200);
    static final String IC_COG = glyph(0xF0493);
    static final String IC_HDMI = glyph(0xF0841);
    static final String IC_MEM = glyph(0xF035B);
    static final String IC_BOLT = glyph(0xF140B);
    static final String IC_DOT = glyph(0xF0765);
    static final String IC_POWER = glyph(0xF0425);
    static final String IC_SLIDERS = IC_COG;

    final Context ctx;
    final float dp;
    final Typeface fontRegular;
    final Typeface fontBold;
    LauncherPrefs.ThemePalette palette;
    ColorStateList headerColors;
    ColorStateList dangerColors;

    UiKit(Context ctx, Typeface regular, Typeface bold, LauncherPrefs.ThemePalette palette) {
        this.ctx = ctx;
        this.dp = ctx.getResources().getDisplayMetrics().density;
        this.fontRegular = regular;
        this.fontBold = bold;
        setPalette(palette);
    }

    void setPalette(LauncherPrefs.ThemePalette p) {
        this.palette = p;
        this.headerColors = p.headerColors();
        this.dangerColors = p.dangerColors();
    }

    int dp(float v) {
        return Math.round(v * dp);
    }

    GradientDrawable fill(int color, int stroke, int strokeDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        if (strokeDp > 0) g.setStroke(Math.max(1, (int) (strokeDp * dp)), stroke);
        return g;
    }

    static StateListDrawable states(Drawable focused, Drawable normal) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, focused);
        s.addState(new int[]{}, normal);
        return s;
    }

    void styleHeaderButton(TextView b, boolean danger) {
        b.setTextColor(danger ? dangerColors : headerColors);
        b.setBackground(states(fill(palette.btnFocus, 0, 0), new ColorDrawable(Color.TRANSPARENT)));
        b.setClickable(true);
    }

    TextView dialogButton(String text) {
        TextView b = new TextView(ctx);
        b.setTypeface(fontBold);
        b.setFontFeatureSettings("zero, tnum");
        b.setAllCaps(true);
        b.setSingleLine(true);
        b.setEllipsize(TextUtils.TruncateAt.END);
        b.setIncludeFontPadding(false);
        b.setLetterSpacing(0.08f);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(14), dp(10), dp(14), dp(10));
        b.setText(text);
        b.setFocusable(true);
        b.setClickable(true);
        b.setTextColor(headerColors);
        b.setBackground(states(fill(palette.btnFocus, palette.accent, 2), fill(palette.btn, palette.line, 1)));
        return b;
    }

    TextView menuRow(LinearLayout list, PopupWindow pop, String text, Runnable action) {
        TextView row = new TextView(ctx);
        row.setTypeface(fontRegular);
        row.setFontFeatureSettings("zero, tnum");
        row.setAllCaps(true);
        row.setSingleLine(true);
        row.setEllipsize(TextUtils.TruncateAt.END);
        row.setIncludeFontPadding(false);
        row.setLetterSpacing(0.06f);
        row.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setText(text);
        row.setPadding(dp(10), dp(6), dp(10), dp(6));
        row.setFocusable(true);
        styleHeaderButton(row, false);
        row.setOnClickListener(v -> {
            pop.dismiss();
            action.run();
        });
        list.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return row;
    }

    TextView popupTitle(LinearLayout list, String text, int color) {
        TextView title = new TextView(ctx);
        title.setTypeface(fontBold);
        title.setFontFeatureSettings("zero, tnum");
        title.setAllCaps(true);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setIncludeFontPadding(false);
        title.setLetterSpacing(0.10f);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        title.setTextColor(color);
        title.setText(text);
        title.setPadding(dp(10), dp(4), dp(10), dp(5));
        list.addView(title, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        View sep = new View(ctx);
        sep.setBackgroundColor(palette.line);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, (int) dp));
        slp.bottomMargin = dp(2);
        list.addView(sep, slp);
        return title;
    }

    void wireCompactMenuKeys(List<TextView> items, PopupWindow pop) {
        int count = items.size();
        for (int i = 0; i < count; i++) {
            final int idx = i;
            items.get(i).setOnKeyListener((v, keyCode, event) -> {
                if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
                if (keyCode == KeyEvent.KEYCODE_DPAD_UP) {
                    items.get((idx - 1 + count) % count).requestFocus();
                    return true;
                }
                if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                    items.get((idx + 1) % count).requestFocus();
                    return true;
                }
                if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
                        || keyCode == KeyEvent.KEYCODE_BACK) {
                    pop.dismiss();
                    return true;
                }
                return false;
            });
        }
    }

    /** Places a popup below, above, or centered vertically so every item stays 100% visible on screen. */
    void showPopupSmart(View rootView, PopupWindow pop, View content, Rect anchorRect, int popWidth) {
        content.measure(
                View.MeasureSpec.makeMeasureSpec(popWidth, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int popH = content.getMeasuredHeight();
        int rootW = rootView.getWidth();
        int rootH = rootView.getHeight();
        int margin = dp(14);
        int gap = dp(6);

        int spaceBelow = rootH - margin - (anchorRect.bottom + gap);
        int spaceAbove = (anchorRect.top - gap) - margin;
        int y;
        if (popH <= spaceBelow) {
            y = anchorRect.bottom + gap;
        } else if (popH <= spaceAbove) {
            y = anchorRect.top - gap - popH;
        } else {
            y = Math.max(margin, Math.min((rootH - popH) / 2, rootH - margin - popH));
        }

        int x = Math.max(margin, Math.min(anchorRect.left, rootW - margin - popWidth));
        pop.showAtLocation(rootView, Gravity.NO_GRAVITY, x, y);
    }

    void styleDialogWindow(Dialog d, int maxWidthDp, float widthFraction) {
        Window w = d.getWindow();
        if (w == null) return;
        w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        int width = Math.min(dp(maxWidthDp),
                (int) (ctx.getResources().getDisplayMetrics().widthPixels * widthFraction));
        w.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
        WindowManager.LayoutParams lp = w.getAttributes();
        lp.dimAmount = 0.72f;
        w.setAttributes(lp);
        w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
    }

    View divider(int topMarginDp, int bottomMarginDp) {
        View v = new View(ctx);
        v.setBackgroundColor(palette.line);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, (int) dp));
        lp.topMargin = dp(topMarginDp);
        lp.bottomMargin = dp(bottomMarginDp);
        v.setLayoutParams(lp);
        return v;
    }

    static String formatSize(long bytes) {
        double gb = bytes / (1024.0 * 1024.0 * 1024.0);
        return gb >= 1.0 ? String.format(Locale.ROOT, "%.1f GB", gb) : (bytes / (1024L * 1024L)) + " MB";
    }

    static String ago(Context ctx, long ms) {
        long m = ms / 60000L;
        if (m < 1) return ctx.getString(R.string.ago_now);
        if (m < 60) return ctx.getString(R.string.ago_min_fmt, m);
        long h = m / 60L;
        if (h < 24) return ctx.getString(R.string.ago_hour_fmt, h);
        return ctx.getString(R.string.ago_day_fmt, h / 24L);
    }

    static String glyph(int cp) {
        return new String(Character.toChars(cp));
    }
}
