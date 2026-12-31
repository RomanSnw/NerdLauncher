package com.akhilmulpuri.nerdlauncher;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

/** Lazy-created dialogs for Launcher Settings, App Customization, and Hidden Apps. */
final class LauncherDialogs {

    interface SettingsCallbacks {
        void onThemeChanged();
        void onColumnsChanged(int columns);
        void onSortChanged();
        void onSideloadedChanged();
        void onClockChanged();
        void onOpenElements();
        void onOpenHiddenApps();
        void onDismiss();
    }

    private LauncherDialogs() {
    }

    // ---- Launcher Settings Dialog -------------------------------------------------------------------

    static Dialog showSettings(Context ctx, UiKit ui, LauncherPrefs prefs, int hiddenCount,
                               SettingsCallbacks cb, int focusRowIndex) {
        Dialog d = new Dialog(ctx);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        final boolean[] reopening = new boolean[1];
        d.setOnDismissListener(di -> {
            if (!reopening[0] && cb != null) cb.onDismiss();
        });

        LauncherPrefs.ThemePalette p = ui.palette;

        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(ui.fill(p.bg, p.line, 1));
        root.setPadding(ui.dp(24), ui.dp(20), ui.dp(24), ui.dp(20));

        TextView title = new TextView(ctx);
        title.setTypeface(ui.fontBold);
        title.setFontFeatureSettings("zero, tnum");
        title.setAllCaps(true);
        title.setSingleLine(true);
        title.setIncludeFontPadding(false);
        title.setLetterSpacing(0.10f);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        title.setTextColor(p.accent);
        title.setText(UiKit.IC_SLIDERS + " " + ctx.getString(R.string.settings_title));
        root.addView(title, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView hint = new TextView(ctx);
        hint.setTypeface(ui.fontRegular);
        hint.setFontFeatureSettings("zero, tnum");
        hint.setAllCaps(true);
        hint.setSingleLine(true);
        hint.setEllipsize(TextUtils.TruncateAt.END);
        hint.setIncludeFontPadding(false);
        hint.setLetterSpacing(0.06f);
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        hint.setTextColor(p.dim);
        hint.setText(ctx.getString(R.string.settings_hint));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = ui.dp(6);
        root.addView(hint, hlp);

        root.addView(ui.divider(10, 10));

        ScrollView sv = new ScrollView(ctx) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                int maxH = (int) (getResources().getDisplayMetrics().heightPixels * 0.56f);
                super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(maxH, MeasureSpec.AT_MOST));
            }
        };
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.setVerticalScrollBarEnabled(false);

        LinearLayout list = new LinearLayout(ctx);
        list.setOrientation(LinearLayout.VERTICAL);
        sv.addView(list, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 0: Theme (reopens dialog immediately with new palette while keeping focus on row 0)
        addOptionRow(ctx, ui, list, ctx.getString(R.string.setting_theme),
                () -> ctx.getString(prefs.getPalette().nameRes),
                delta -> {
                    prefs.setThemeId(prefs.getThemeId() + delta);
                    reopening[0] = true;
                    d.dismiss();
                    if (cb != null) cb.onThemeChanged();
                });

        // 1: Columns (3..6)
        addOptionRow(ctx, ui, list, ctx.getString(R.string.setting_columns),
                () -> String.valueOf(prefs.getColumns()),
                delta -> {
                    int span = LauncherPrefs.MAX_COLUMNS - LauncherPrefs.MIN_COLUMNS + 1;
                    int next = LauncherPrefs.MIN_COLUMNS + (((prefs.getColumns() - LauncherPrefs.MIN_COLUMNS + delta) % span) + span) % span;
                    prefs.setColumns(next);
                    if (cb != null) cb.onColumnsChanged(next);
                });

        // 2: Sort order
        addOptionRow(ctx, ui, list, ctx.getString(R.string.setting_sort),
                () -> sortLabel(ctx, prefs.getSortMode()),
                delta -> {
                    prefs.setSortMode(prefs.getSortMode() + delta);
                    if (cb != null) cb.onSortChanged();
                });

        // 3: Sideloaded apps
        addOptionRow(ctx, ui, list, ctx.getString(R.string.setting_sideloaded),
                () -> ctx.getString(prefs.isShowSideloaded() ? R.string.state_on : R.string.state_off),
                delta -> {
                    prefs.setShowSideloaded(!prefs.isShowSideloaded());
                    if (cb != null) cb.onSideloadedChanged();
                });

        // 4: Clock format
        addOptionRow(ctx, ui, list, ctx.getString(R.string.setting_clock),
                () -> clockLabel(ctx, prefs.getClockMode()),
                delta -> {
                    prefs.setClockMode(prefs.getClockMode() + delta);
                    if (cb != null) cb.onClockChanged();
                });

        // 5: Show / Hide Elements submenu
        addOptionRow(ctx, ui, list, ctx.getString(R.string.setting_elements),
                () -> ctx.getString(R.string.setting_elements_count_fmt,
                        prefs.visibleElementCount(), LauncherPrefs.ALL_ELEMENTS.length),
                delta -> {
                    reopening[0] = true;
                    d.dismiss();
                    if (cb != null) cb.onOpenElements();
                });

        // 6: Dream OLED pure black
        addOptionRow(ctx, ui, list, ctx.getString(R.string.setting_dream_oled),
                () -> ctx.getString(prefs.isDreamOled() ? R.string.state_on : R.string.state_off),
                delta -> prefs.setDreamOled(!prefs.isDreamOled()));

        // 7: Dream night dim
        addOptionRow(ctx, ui, list, ctx.getString(R.string.setting_dream_dim),
                () -> ctx.getString(prefs.isDreamDim() ? R.string.state_on : R.string.state_off),
                delta -> prefs.setDreamDim(!prefs.isDreamDim()));

        // 8: Hidden apps shortcut
        addOptionRow(ctx, ui, list, ctx.getString(R.string.setting_manage_hidden),
                () -> String.valueOf(hiddenCount),
                delta -> {
                    reopening[0] = true;
                    d.dismiss();
                    if (cb != null) cb.onOpenHiddenApps();
                });

        root.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        root.addView(ui.divider(12, 12));

        TextView btnClose = ui.dialogButton(ctx.getString(R.string.btn_close));
        btnClose.setOnClickListener(v -> d.dismiss());
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.gravity = Gravity.END;
        root.addView(btnClose, clp);

        d.setContentView(root);
        d.show();
        ui.styleDialogWindow(d, 640, 0.80f);
        int idx = Math.max(0, Math.min(focusRowIndex, list.getChildCount() - 1));
        if (list.getChildCount() > 0) list.getChildAt(idx).requestFocus();
        return d;
    }

    private static void addOptionRow(Context ctx, UiKit ui, LinearLayout parent, String label,
                                     Supplier<String> valueSupplier, IntConsumer onStep) {
        LauncherPrefs.ThemePalette p = ui.palette;

        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(ui.dp(14), ui.dp(10), ui.dp(14), ui.dp(10));
        row.setFocusable(true);
        row.setClickable(true);
        row.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        row.setBackground(UiKit.states(ui.fill(p.btnFocus, p.accent, 2), ui.fill(Color.TRANSPARENT, p.line, 1)));

        TextView k = new TextView(ctx);
        k.setTypeface(ui.fontRegular);
        k.setFontFeatureSettings("zero, tnum");
        k.setAllCaps(true);
        k.setSingleLine(true);
        k.setEllipsize(TextUtils.TruncateAt.END);
        k.setIncludeFontPadding(false);
        k.setLetterSpacing(0.07f);
        k.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        k.setText(label);
        row.addView(k, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView v = new TextView(ctx);
        v.setTypeface(ui.fontBold);
        v.setFontFeatureSettings("zero, tnum");
        v.setAllCaps(true);
        v.setSingleLine(true);
        v.setIncludeFontPadding(false);
        v.setLetterSpacing(0.07f);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        vlp.leftMargin = ui.dp(12);
        row.addView(v, vlp);

        Runnable render = () -> {
            boolean focused = row.hasFocus();
            k.setTextColor(focused ? p.text : p.mid);
            v.setTextColor(focused ? p.accent : p.text);
            v.setText(focused ? "< " + valueSupplier.get() + " >" : valueSupplier.get());
        };
        render.run();

        row.setOnFocusChangeListener((view, has) -> render.run());
        row.setOnClickListener(view -> {
            onStep.accept(1);
            render.run();
        });
        row.setOnKeyListener((view, keyCode, event) -> {
            if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
            if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                onStep.accept(-1);
                render.run();
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
                onStep.accept(1);
                render.run();
                return true;
            }
            return false;
        });

        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (parent.getChildCount() > 0) rlp.topMargin = ui.dp(7);
        parent.addView(row, rlp);
    }

    private static String sortLabel(Context ctx, int mode) {
        switch (mode) {
            case LauncherPrefs.SORT_AZ:
                return ctx.getString(R.string.sort_az);
            case LauncherPrefs.SORT_MOST_USED:
                return ctx.getString(R.string.sort_most_used);
            case LauncherPrefs.SORT_RECENT:
                return ctx.getString(R.string.sort_recent);
            default:
                return ctx.getString(R.string.sort_manual);
        }
    }

    private static String clockLabel(Context ctx, int mode) {
        switch (mode) {
            case LauncherPrefs.CLOCK_24H:
                return ctx.getString(R.string.clock_24h);
            case LauncherPrefs.CLOCK_12H:
                return ctx.getString(R.string.clock_12h);
            default:
                return ctx.getString(R.string.clock_system);
        }
    }

    // ---- Show / Hide Elements Dialog ----------------------------------------------------------------

    static Dialog showElements(Context ctx, UiKit ui, LauncherPrefs prefs,
                               Runnable onChanged, Runnable onBackToSettings) {
        Dialog d = new Dialog(ctx);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        d.setOnDismissListener(di -> {
            if (onBackToSettings != null) onBackToSettings.run();
        });

        LauncherPrefs.ThemePalette p = ui.palette;

        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(ui.fill(p.bg, p.line, 1));
        root.setPadding(ui.dp(24), ui.dp(20), ui.dp(24), ui.dp(20));

        TextView title = new TextView(ctx);
        title.setTypeface(ui.fontBold);
        title.setFontFeatureSettings("zero, tnum");
        title.setAllCaps(true);
        title.setSingleLine(true);
        title.setIncludeFontPadding(false);
        title.setLetterSpacing(0.10f);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        title.setTextColor(p.accent);
        title.setText(UiKit.IC_COG + " " + ctx.getString(R.string.elements_title));
        root.addView(title, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView hint = new TextView(ctx);
        hint.setTypeface(ui.fontRegular);
        hint.setFontFeatureSettings("zero, tnum");
        hint.setAllCaps(true);
        hint.setSingleLine(true);
        hint.setEllipsize(TextUtils.TruncateAt.END);
        hint.setIncludeFontPadding(false);
        hint.setLetterSpacing(0.06f);
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        hint.setTextColor(p.dim);
        hint.setText(ctx.getString(R.string.elements_hint));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = ui.dp(6);
        root.addView(hint, hlp);

        root.addView(ui.divider(10, 10));

        ScrollView sv = new ScrollView(ctx) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                int maxH = (int) (getResources().getDisplayMetrics().heightPixels * 0.56f);
                super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(maxH, MeasureSpec.AT_MOST));
            }
        };
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.setVerticalScrollBarEnabled(false);

        LinearLayout list = new LinearLayout(ctx);
        list.setOrientation(LinearLayout.VERTICAL);
        sv.addView(list, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        java.util.List<Runnable> refreshers = new java.util.ArrayList<>(LauncherPrefs.ALL_ELEMENTS.length);
        View firstRow = null;

        // Section 1: Header
        addSectionHeader(ctx, ui, list, ctx.getString(R.string.elem_sec_header), false);
        firstRow = addElementToggle(ctx, ui, list, prefs, LauncherPrefs.ELEM_HEADER_DATE, R.string.elem_header_date, onChanged, refreshers);
        addElementToggle(ctx, ui, list, prefs, LauncherPrefs.ELEM_HEADER_INPUTS, R.string.elem_header_inputs, onChanged, refreshers);
        addElementToggle(ctx, ui, list, prefs, LauncherPrefs.ELEM_HEADER_PROCESSES, R.string.elem_header_processes, onChanged, refreshers);
        addElementToggle(ctx, ui, list, prefs, LauncherPrefs.ELEM_HEADER_NETWORK, R.string.elem_header_network, onChanged, refreshers);
        addElementToggle(ctx, ui, list, prefs, LauncherPrefs.ELEM_HEADER_WIFI_PCT, R.string.elem_header_wifi_pct, onChanged, refreshers);
        addElementToggle(ctx, ui, list, prefs, LauncherPrefs.ELEM_HEADER_POWER, R.string.elem_header_power, onChanged, refreshers);

        // Section 2: Dashboard / Hero
        addSectionHeader(ctx, ui, list, ctx.getString(R.string.elem_sec_dashboard), true);
        addElementToggle(ctx, ui, list, prefs, LauncherPrefs.ELEM_BADGE, R.string.elem_badge, onChanged, refreshers);
        addElementToggle(ctx, ui, list, prefs, LauncherPrefs.ELEM_CLOCK, R.string.elem_clock, onChanged, refreshers);
        addElementToggle(ctx, ui, list, prefs, LauncherPrefs.ELEM_DATE_WEEK, R.string.elem_date_week, onChanged, refreshers);
        addElementToggle(ctx, ui, list, prefs, LauncherPrefs.ELEM_STATS, R.string.elem_stats, onChanged, refreshers);

        // Section 3: System info bar
        addSectionHeader(ctx, ui, list, ctx.getString(R.string.elem_sec_info), true);
        addElementToggle(ctx, ui, list, prefs, LauncherPrefs.ELEM_INFO_BAR, R.string.elem_info_bar, onChanged, refreshers);
        addElementToggle(ctx, ui, list, prefs, LauncherPrefs.ELEM_INFO_RAM, R.string.elem_info_ram, onChanged, refreshers);
        addElementToggle(ctx, ui, list, prefs, LauncherPrefs.ELEM_INFO_SPACE, R.string.elem_info_space, onChanged, refreshers);
        addElementToggle(ctx, ui, list, prefs, LauncherPrefs.ELEM_INFO_IP, R.string.elem_info_ip, onChanged, refreshers);
        addElementToggle(ctx, ui, list, prefs, LauncherPrefs.ELEM_INFO_APPS, R.string.elem_info_apps, onChanged, refreshers);

        // Section 4: Extra visuals & Screensaver
        addSectionHeader(ctx, ui, list, ctx.getString(R.string.elem_sec_extra), true);
        addElementToggle(ctx, ui, list, prefs, LauncherPrefs.ELEM_DIVIDERS, R.string.elem_dividers, onChanged, refreshers);
        addElementToggle(ctx, ui, list, prefs, LauncherPrefs.ELEM_SIDELOAD_TAG, R.string.elem_sideload_tag, onChanged, refreshers);
        addElementToggle(ctx, ui, list, prefs, LauncherPrefs.ELEM_DREAM_INFO, R.string.elem_dream_info, onChanged, refreshers);
        addElementToggle(ctx, ui, list, prefs, LauncherPrefs.ELEM_DREAM_FOOTER, R.string.elem_dream_footer, onChanged, refreshers);

        root.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        root.addView(ui.divider(12, 12));

        LinearLayout actions = new LinearLayout(ctx);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.END);

        TextView btnShowAll = ui.dialogButton(ctx.getString(R.string.elements_show_all));
        TextView btnBack = ui.dialogButton(ctx.getString(R.string.btn_back));

        btnShowAll.setOnClickListener(v -> {
            prefs.showAllElements();
            for (Runnable r : refreshers) r.run();
            if (onChanged != null) onChanged.run();
        });
        btnBack.setOnClickListener(v -> d.dismiss());

        actions.addView(btnShowAll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.leftMargin = ui.dp(10);
        actions.addView(btnBack, blp);

        root.addView(actions, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        d.setContentView(root);
        d.show();
        ui.styleDialogWindow(d, 640, 0.80f);
        if (firstRow != null) firstRow.requestFocus();
        return d;
    }

    private static void addSectionHeader(Context ctx, UiKit ui, LinearLayout parent, String text, boolean topSpace) {
        TextView tv = new TextView(ctx);
        tv.setTypeface(ui.fontBold);
        tv.setAllCaps(true);
        tv.setSingleLine(true);
        tv.setIncludeFontPadding(false);
        tv.setLetterSpacing(0.12f);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        tv.setTextColor(ui.palette.accent);
        tv.setText("// " + text);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = ui.dp(topSpace ? 14 : 2);
        lp.bottomMargin = ui.dp(6);
        parent.addView(tv, lp);
    }

    private static View addElementToggle(Context ctx, UiKit ui, LinearLayout parent, LauncherPrefs prefs,
                                         String key, int labelRes, Runnable onChanged,
                                         java.util.List<Runnable> refreshers) {
        LauncherPrefs.ThemePalette p = ui.palette;

        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(ui.dp(14), ui.dp(9), ui.dp(14), ui.dp(9));
        row.setFocusable(true);
        row.setClickable(true);
        row.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        row.setBackground(UiKit.states(ui.fill(p.btnFocus, p.accent, 2), ui.fill(Color.TRANSPARENT, p.line, 1)));

        TextView k = new TextView(ctx);
        k.setTypeface(ui.fontRegular);
        k.setFontFeatureSettings("zero, tnum");
        k.setAllCaps(true);
        k.setSingleLine(true);
        k.setEllipsize(TextUtils.TruncateAt.END);
        k.setIncludeFontPadding(false);
        k.setLetterSpacing(0.07f);
        k.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        k.setText(ctx.getString(labelRes));
        row.addView(k, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView v = new TextView(ctx);
        v.setTypeface(ui.fontBold);
        v.setFontFeatureSettings("zero, tnum");
        v.setAllCaps(true);
        v.setSingleLine(true);
        v.setIncludeFontPadding(false);
        v.setLetterSpacing(0.07f);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        vlp.leftMargin = ui.dp(12);
        row.addView(v, vlp);

        Runnable render = () -> {
            boolean vis = prefs.isVisible(key);
            boolean focused = row.hasFocus();
            k.setTextColor(focused ? p.text : (vis ? p.mid : p.dim));
            v.setTextColor(vis ? (focused ? p.accent : p.text) : p.dim);
            String state = ctx.getString(vis ? R.string.state_visible : R.string.state_hidden);
            v.setText(focused ? "< " + state + " >" : state);
        };
        render.run();
        refreshers.add(render);

        Runnable toggle = () -> {
            prefs.toggleVisible(key);
            render.run();
            if (onChanged != null) onChanged.run();
        };

        row.setOnFocusChangeListener((view, has) -> render.run());
        row.setOnClickListener(view -> toggle.run());
        row.setOnKeyListener((view, keyCode, event) -> {
            if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
            if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
                toggle.run();
                return true;
            }
            return false;
        });

        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.bottomMargin = ui.dp(6);
        parent.addView(row, rlp);
        return row;
    }

    // ---- Customize App Dialog (Rename + Accent Color) -----------------------------------------------

    static Dialog showCustomizeApp(Context ctx, UiKit ui, LauncherPrefs prefs, AppEntry app,
                                   Runnable onSaved, Runnable onDismiss) {
        Dialog d = new Dialog(ctx);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        d.setOnDismissListener(di -> {
            if (onDismiss != null) onDismiss.run();
        });

        LauncherPrefs.ThemePalette p = ui.palette;
        final int[] pickedColor = new int[]{prefs.getCustomColor(app.pkg)};

        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(ui.fill(p.bg, p.line, 1));
        root.setPadding(ui.dp(24), ui.dp(20), ui.dp(24), ui.dp(20));

        TextView title = new TextView(ctx);
        title.setTypeface(ui.fontBold);
        title.setFontFeatureSettings("zero, tnum");
        title.setAllCaps(true);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setIncludeFontPadding(false);
        title.setLetterSpacing(0.10f);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        title.setTextColor(pickedColor[0] != 0 ? pickedColor[0] : app.color);
        title.setText(ctx.getString(R.string.customize_title) + " · " + app.originalLabel);
        root.addView(title, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        root.addView(ui.divider(12, 12));

        // Alias field
        TextView nameLabel = new TextView(ctx);
        nameLabel.setTypeface(ui.fontRegular);
        nameLabel.setAllCaps(true);
        nameLabel.setSingleLine(true);
        nameLabel.setIncludeFontPadding(false);
        nameLabel.setLetterSpacing(0.08f);
        nameLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        nameLabel.setTextColor(p.dim);
        nameLabel.setText(ctx.getString(R.string.customize_name_label));
        root.addView(nameLabel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        EditText editName = new EditText(ctx);
        editName.setTypeface(ui.fontBold);
        editName.setSingleLine(true);
        editName.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        editName.setImeOptions(EditorInfo.IME_ACTION_DONE);
        editName.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        editName.setTextColor(p.text);
        editName.setHintTextColor(p.dim);
        editName.setHint(app.originalLabel);
        String existingAlias = prefs.getAlias(app.pkg);
        if (existingAlias != null) {
            editName.setText(existingAlias);
            editName.setSelection(existingAlias.length());
        }
        editName.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));
        editName.setBackground(UiKit.states(ui.fill(p.btnFocus, p.accent, 2), ui.fill(p.btn, p.line, 1)));
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        elp.topMargin = ui.dp(8);
        root.addView(editName, elp);

        // Accent color picker (AUTO + 12 swatches split into 2 neat rows for TV D-pad navigation)
        TextView colorLabel = new TextView(ctx);
        colorLabel.setTypeface(ui.fontRegular);
        colorLabel.setAllCaps(true);
        colorLabel.setSingleLine(true);
        colorLabel.setIncludeFontPadding(false);
        colorLabel.setLetterSpacing(0.08f);
        colorLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        colorLabel.setTextColor(p.dim);
        colorLabel.setText(ctx.getString(R.string.customize_color_label));
        LinearLayout.LayoutParams clblLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clblLp.topMargin = ui.dp(16);
        root.addView(colorLabel, clblLp);

        int[] paletteOptions = new int[AppColors.PRESETS.length + 1];
        paletteOptions[0] = 0; // AUTO
        System.arraycopy(AppColors.PRESETS, 0, paletteOptions, 1, AppColors.PRESETS.length);

        TextView[] swatchViews = new TextView[paletteOptions.length];
        Runnable refreshSwatches = () -> {
            title.setTextColor(pickedColor[0] != 0 ? pickedColor[0] : app.color);
            for (int i = 0; i < swatchViews.length; i++) {
                TextView sw = swatchViews[i];
                int c = paletteOptions[i];
                boolean selected = (pickedColor[0] == c);
                boolean focused = sw.hasFocus();
                int borderColor = focused ? p.text : (selected ? (c == 0 ? p.accent : c) : p.line);
                int strokeW = (focused || selected) ? 2 : 1;
                if (c == 0) {
                    sw.setBackground(ui.fill(focused ? p.btnFocus : p.btn, borderColor, strokeW));
                    sw.setTextColor(selected || focused ? p.accent : p.mid);
                    sw.setText(selected ? "[" + ctx.getString(R.string.customize_auto_color) + "]"
                            : ctx.getString(R.string.customize_auto_color));
                } else {
                    sw.setBackground(ui.fill(c, borderColor, strokeW));
                    sw.setTextColor(0xFF141414);
                    sw.setText(selected ? "X" : "");
                }
            }
        };

        int perRow = 7;
        for (int rowStart = 0; rowStart < paletteOptions.length; rowStart += perRow) {
            LinearLayout swRow = new LinearLayout(ctx);
            swRow.setOrientation(LinearLayout.HORIZONTAL);
            int rowEnd = Math.min(paletteOptions.length, rowStart + perRow);
            for (int i = rowStart; i < rowEnd; i++) {
                final int colorVal = paletteOptions[i];
                TextView sw = new TextView(ctx);
                sw.setTypeface(ui.fontBold);
                sw.setAllCaps(true);
                sw.setSingleLine(true);
                sw.setIncludeFontPadding(false);
                sw.setGravity(Gravity.CENTER);
                sw.setTextSize(TypedValue.COMPLEX_UNIT_SP, colorVal == 0 ? 10.5f : 13f);
                sw.setFocusable(true);
                sw.setClickable(true);
                sw.setOnFocusChangeListener((v, has) -> refreshSwatches.run());
                sw.setOnClickListener(v -> {
                    pickedColor[0] = colorVal;
                    refreshSwatches.run();
                });
                swatchViews[i] = sw;
                LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, ui.dp(34), 1f);
                if (i > rowStart) slp.leftMargin = ui.dp(8);
                swRow.addView(sw, slp);
            }
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rowLp.topMargin = ui.dp(8);
            root.addView(swRow, rowLp);
        }
        refreshSwatches.run();

        root.addView(ui.divider(16, 14));

        LinearLayout actions = new LinearLayout(ctx);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.END);

        TextView btnSave = ui.dialogButton(ctx.getString(R.string.btn_save));
        TextView btnReset = ui.dialogButton(ctx.getString(R.string.btn_reset));
        TextView btnClose = ui.dialogButton(ctx.getString(R.string.btn_close));

        btnSave.setOnClickListener(v -> {
            prefs.setAppCustomization(app.pkg, editName.getText().toString(), pickedColor[0]);
            d.dismiss();
            if (onSaved != null) onSaved.run();
        });
        btnReset.setOnClickListener(v -> {
            prefs.clearAppCustomization(app.pkg);
            d.dismiss();
            if (onSaved != null) onSaved.run();
        });
        btnClose.setOnClickListener(v -> d.dismiss());

        actions.addView(btnSave, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.leftMargin = ui.dp(10);
        actions.addView(btnReset, rlp);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.leftMargin = ui.dp(10);
        actions.addView(btnClose, clp);

        root.addView(actions, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        d.setContentView(root);
        d.show();
        ui.styleDialogWindow(d, 580, 0.78f);
        swatchViews[0].requestFocus();
        return d;
    }

    // ---- Hidden Apps Dialog -------------------------------------------------------------------------

    static Dialog showHiddenApps(Context ctx, UiKit ui, List<AppEntry> hiddenAppList,
                                 Consumer<Collection<String>> onShowSelected,
                                 Runnable onShowAll, Runnable onDismiss) {
        Dialog d = new Dialog(ctx);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        d.setOnDismissListener(di -> {
            if (onDismiss != null) onDismiss.run();
        });

        LauncherPrefs.ThemePalette p = ui.palette;

        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(ui.fill(p.bg, p.line, 1));
        root.setPadding(ui.dp(24), ui.dp(20), ui.dp(24), ui.dp(20));

        TextView title = new TextView(ctx);
        title.setTypeface(ui.fontBold);
        title.setAllCaps(true);
        title.setSingleLine(true);
        title.setIncludeFontPadding(false);
        title.setLetterSpacing(0.12f);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        title.setTextColor(p.accent);
        title.setText(ctx.getString(R.string.hidden_title));
        root.addView(title, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        root.addView(ui.divider(12, 12));

        View initialFocus;
        if (hiddenAppList.isEmpty()) {
            TextView empty = new TextView(ctx, null, 0, R.style.Nerd_Small);
            empty.setTypeface(ui.fontRegular);
            empty.setTextColor(p.dim);
            empty.setText(ctx.getString(R.string.hidden_empty));
            empty.setPadding(0, ui.dp(10), 0, ui.dp(20));
            root.addView(empty, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            TextView btnClose = ui.dialogButton(ctx.getString(R.string.btn_close));
            btnClose.setOnClickListener(v -> d.dismiss());
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.gravity = Gravity.END;
            root.addView(btnClose, clp);
            initialFocus = btnClose;
        } else {
            Set<String> selected = new LinkedHashSet<>();

            ScrollView sv = new ScrollView(ctx) {
                @Override
                protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                    int maxH = (int) (getResources().getDisplayMetrics().heightPixels * 0.52f);
                    super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(maxH, MeasureSpec.AT_MOST));
                }
            };
            sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
            sv.setVerticalScrollBarEnabled(false);

            LinearLayout list = new LinearLayout(ctx);
            list.setOrientation(LinearLayout.VERTICAL);
            sv.addView(list, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            TextView btnApply = ui.dialogButton(ctx.getString(R.string.hidden_show_selected));
            TextView btnAll = ui.dialogButton(ctx.getString(R.string.hidden_show_all));
            TextView btnClose = ui.dialogButton(ctx.getString(R.string.btn_close));

            Runnable updateApply = () -> {
                int n = selected.size();
                btnApply.setText(n > 0
                        ? ctx.getString(R.string.hidden_show_count, n)
                        : ctx.getString(R.string.hidden_show_selected));
            };

            for (int i = 0; i < hiddenAppList.size(); i++) {
                AppEntry app = hiddenAppList.get(i);
                TextView row = new TextView(ctx);
                row.setTypeface(ui.fontRegular);
                row.setAllCaps(true);
                row.setSingleLine(true);
                row.setEllipsize(TextUtils.TruncateAt.END);
                row.setIncludeFontPadding(false);
                row.setLetterSpacing(0.10f);
                row.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(ui.dp(14), ui.dp(10), ui.dp(14), ui.dp(10));
                row.setFocusable(true);
                row.setClickable(true);
                row.setBackground(UiKit.states(ui.fill(p.btnFocus, app.color, 2), ui.fill(Color.TRANSPARENT, p.line, 1)));

                Runnable renderRow = () -> {
                    boolean checked = selected.contains(app.pkg);
                    boolean focused = row.hasFocus();
                    String box = checked ? "[X]  " : "[ ]  ";
                    SpannableStringBuilder sb = new SpannableStringBuilder(box + app.labelUpper);
                    sb.setSpan(new ForegroundColorSpan(checked ? p.accent : p.dim), 0, 3, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    int labelColor = focused ? app.color : (checked ? p.text : p.mid);
                    sb.setSpan(new ForegroundColorSpan(labelColor), box.length(), sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    row.setText(sb);
                };
                renderRow.run();

                row.setOnClickListener(v -> {
                    if (!selected.remove(app.pkg)) selected.add(app.pkg);
                    renderRow.run();
                    updateApply.run();
                });
                row.setOnFocusChangeListener((v, has) -> renderRow.run());

                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (i > 0) rlp.topMargin = ui.dp(8);
                list.addView(row, rlp);
            }

            root.addView(sv, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            root.addView(ui.divider(14, 14));

            LinearLayout actions = new LinearLayout(ctx);
            actions.setOrientation(LinearLayout.HORIZONTAL);
            actions.setGravity(Gravity.END);

            btnApply.setOnClickListener(v -> {
                if (selected.isEmpty()) return;
                d.dismiss();
                if (onShowSelected != null) onShowSelected.accept(selected);
            });
            btnAll.setOnClickListener(v -> {
                d.dismiss();
                if (onShowAll != null) onShowAll.run();
            });
            btnClose.setOnClickListener(v -> d.dismiss());

            actions.addView(btnApply, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            LinearLayout.LayoutParams allLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            allLp.leftMargin = ui.dp(10);
            actions.addView(btnAll, allLp);

            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.leftMargin = ui.dp(10);
            actions.addView(btnClose, clp);

            root.addView(actions, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            initialFocus = list.getChildAt(0);
        }

        d.setContentView(root);
        d.show();
        ui.styleDialogWindow(d, 600, 0.78f);
        if (initialFocus != null) initialFocus.requestFocus();
        return d;
    }
}
