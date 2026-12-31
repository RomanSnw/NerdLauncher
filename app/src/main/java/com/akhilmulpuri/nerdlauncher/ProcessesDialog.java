package com.akhilmulpuri.nerdlauncher;

import android.app.ActivityManager;
import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/** Lazy-created background processes & RAM cleaner dialog. */
final class ProcessesDialog {

    private static final long DAY = 24L * 60 * 60 * 1000L;

    private ProcessesDialog() {
    }

    static Dialog show(Context ctx, UiKit ui, ActivityManager am, SharedPreferences launches,
                       List<AppEntry> visibleApps, List<AppEntry> hiddenApps,
                       Consumer<String> onRamFeedback, Runnable onDismiss) {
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

        // Header: title left, live RAM readout right.
        LinearLayout header = new LinearLayout(ctx);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = new TextView(ctx);
        title.setTypeface(ui.fontBold);
        title.setFontFeatureSettings("zero, tnum");
        title.setAllCaps(true);
        title.setSingleLine(true);
        title.setIncludeFontPadding(false);
        title.setLetterSpacing(0.10f);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        title.setTextColor(p.accent);
        title.setText(UiKit.IC_MEM + " " + ctx.getString(R.string.proc_title));
        header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView ramReadout = new TextView(ctx);
        ramReadout.setTypeface(ui.fontBold);
        ramReadout.setFontFeatureSettings("zero, tnum");
        ramReadout.setAllCaps(true);
        ramReadout.setSingleLine(true);
        ramReadout.setIncludeFontPadding(false);
        ramReadout.setLetterSpacing(0.06f);
        ramReadout.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        ramReadout.setTextColor(p.mid);
        header.addView(ramReadout, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        Runnable updateRamHeader = () -> {
            long availMb = ProcessCleaner.availMemBytes(am) / (1024L * 1024L);
            long totalMb = ProcessCleaner.totalMemBytes(am) / (1024L * 1024L);
            SpannableStringBuilder sb = new SpannableStringBuilder(ctx.getString(R.string.proc_ram_free_prefix) + " ");
            int start = sb.length();
            sb.append(String.valueOf(availMb)).append(" MB");
            sb.setSpan(new ForegroundColorSpan(p.accent), start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            if (totalMb > 0) {
                int pct = (int) Math.min(100L, (availMb * 100L) / totalMb);
                sb.append(" / ").append(String.valueOf(totalMb)).append(" MB (").append(String.valueOf(pct)).append("%)");
            }
            ramReadout.setText(sb);
        };
        updateRamHeader.run();

        root.addView(ui.divider(12, 12));

        // Top action bar: focus lands directly on Purge for 1-click remote use.
        LinearLayout actions = new LinearLayout(ctx);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER_VERTICAL);

        TextView btnPurgeAll = ui.dialogButton(UiKit.IC_BOLT + " " + ctx.getString(R.string.proc_purge_all));
        TextView btnClose = ui.dialogButton(ctx.getString(R.string.btn_close));

        actions.addView(btnPurgeAll, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.leftMargin = ui.dp(10);
        actions.addView(btnClose, clp);
        root.addView(actions, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView statusLine = new TextView(ctx);
        statusLine.setTypeface(ui.fontRegular);
        statusLine.setFontFeatureSettings("zero, tnum");
        statusLine.setAllCaps(true);
        statusLine.setSingleLine(true);
        statusLine.setEllipsize(TextUtils.TruncateAt.END);
        statusLine.setIncludeFontPadding(false);
        statusLine.setLetterSpacing(0.06f);
        statusLine.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        statusLine.setTextColor(p.dim);
        statusLine.setText(ctx.getString(R.string.proc_hint));
        LinearLayout.LayoutParams stlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        stlp.topMargin = ui.dp(10);
        root.addView(statusLine, stlp);

        root.addView(ui.divider(10, 10));

        // Combine all apps and sort by most recently used first.
        List<AppEntry> allApps = new ArrayList<>(visibleApps.size() + hiddenApps.size());
        Set<String> seen = new HashSet<>();
        for (AppEntry a : visibleApps) if (seen.add(a.pkg)) allApps.add(a);
        for (AppEntry a : hiddenApps) if (seen.add(a.pkg)) allApps.add(a);
        Collections.sort(allApps, (a, b) -> {
            long la = launches.getLong("last_" + a.pkg, 0L);
            long lb = launches.getLong("last_" + b.pkg, 0L);
            if (la != lb) return Long.compare(lb, la);
            return a.label.compareToIgnoreCase(b.label);
        });

        Set<String> closedInSession = new HashSet<>();
        List<Runnable> rowRenderers = new ArrayList<>(allApps.size());

        if (allApps.isEmpty()) {
            TextView empty = new TextView(ctx, null, 0, R.style.Nerd_Small);
            empty.setTypeface(ui.fontRegular);
            empty.setTextColor(p.dim);
            empty.setText(ctx.getString(R.string.proc_empty));
            empty.setPadding(0, ui.dp(8), 0, ui.dp(8));
            root.addView(empty, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        } else {
            ScrollView sv = new ScrollView(ctx) {
                @Override
                protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                    int maxH = (int) (getResources().getDisplayMetrics().heightPixels * 0.46f);
                    super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(maxH, MeasureSpec.AT_MOST));
                }
            };
            sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
            sv.setVerticalScrollBarEnabled(false);

            LinearLayout list = new LinearLayout(ctx);
            list.setOrientation(LinearLayout.VERTICAL);
            sv.addView(list, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            long now = System.currentTimeMillis();
            for (int i = 0; i < allApps.size(); i++) {
                AppEntry app = allApps.get(i);
                long lastUsed = launches.getLong("last_" + app.pkg, 0L);
                boolean recent = lastUsed > 0L && (now - lastUsed) < DAY;

                LinearLayout row = new LinearLayout(ctx);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(ui.dp(14), ui.dp(9), ui.dp(14), ui.dp(9));
                row.setFocusable(true);
                row.setClickable(true);
                row.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
                row.setBackground(UiKit.states(ui.fill(p.btnFocus, app.color, 2), ui.fill(Color.TRANSPARENT, p.line, 1)));

                TextView nameTv = new TextView(ctx);
                nameTv.setTypeface(ui.fontRegular);
                nameTv.setFontFeatureSettings("zero, tnum");
                nameTv.setAllCaps(true);
                nameTv.setSingleLine(true);
                nameTv.setEllipsize(TextUtils.TruncateAt.END);
                nameTv.setIncludeFontPadding(false);
                nameTv.setLetterSpacing(0.07f);
                nameTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
                row.addView(nameTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                TextView metaTv = new TextView(ctx);
                metaTv.setTypeface(ui.fontBold);
                metaTv.setFontFeatureSettings("zero, tnum");
                metaTv.setAllCaps(true);
                metaTv.setSingleLine(true);
                metaTv.setIncludeFontPadding(false);
                metaTv.setLetterSpacing(0.06f);
                metaTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
                LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                mlp.leftMargin = ui.dp(12);
                row.addView(metaTv, mlp);

                Runnable renderRow = () -> {
                    boolean closed = closedInSession.contains(app.pkg);
                    boolean focused = row.hasFocus();
                    SpannableStringBuilder sb = new SpannableStringBuilder(UiKit.IC_DOT + "  " + app.labelUpper);
                    int dotEnd = UiKit.IC_DOT.length();
                    sb.setSpan(new ForegroundColorSpan(closed ? p.dim : app.color), 0, dotEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    int labelColor = focused ? app.color : (closed ? p.dim : (recent ? p.text : p.mid));
                    sb.setSpan(new ForegroundColorSpan(labelColor), dotEnd, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    nameTv.setText(sb);

                    if (closed) {
                        metaTv.setText(ctx.getString(focused ? R.string.proc_ok_force : R.string.proc_closed));
                        metaTv.setTextColor(focused ? p.accent : p.dim);
                    } else if (lastUsed > 0L) {
                        metaTv.setText(UiKit.ago(ctx, System.currentTimeMillis() - lastUsed));
                        metaTv.setTextColor(recent ? p.accent : p.mid);
                    } else {
                        metaTv.setText(ctx.getString(R.string.proc_unused));
                        metaTv.setTextColor(p.dim);
                    }
                };
                renderRow.run();
                rowRenderers.add(renderRow);

                row.setOnFocusChangeListener((v, has) -> renderRow.run());
                row.setOnClickListener(v -> {
                    if (closedInSession.contains(app.pkg)) {
                        ProcessCleaner.openAppDetails(ctx, app.pkg);
                        return;
                    }
                    long before = ProcessCleaner.availMemBytes(am);
                    ProcessCleaner.killOne(ctx, app.pkg);
                    closedInSession.add(app.pkg);
                    renderRow.run();
                    statusLine.setTextColor(p.accent);
                    statusLine.setTypeface(ui.fontBold);
                    statusLine.setText(ctx.getString(R.string.proc_closed_hint_fmt, app.labelUpper));
                    updateRamHeader.run();
                    root.postDelayed(() -> {
                        if (!d.isShowing()) return;
                        long after = ProcessCleaner.availMemBytes(am);
                        long freedMb = Math.max(0L, (after - before) / (1024L * 1024L));
                        updateRamHeader.run();
                        if (freedMb > 0) {
                            statusLine.setText(ctx.getString(R.string.proc_closed_freed_fmt, app.labelUpper, freedMb));
                            if (onRamFeedback != null) onRamFeedback.accept("+" + freedMb + " MB");
                        } else if (onRamFeedback != null) {
                            onRamFeedback.accept(ctx.getString(R.string.proc_closed));
                        }
                    }, 350L);
                });
                row.setOnLongClickListener(v -> {
                    ProcessCleaner.openAppDetails(ctx, app.pkg);
                    return true;
                });

                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (i > 0) rlp.topMargin = ui.dp(7);
                list.addView(row, rlp);
            }

            root.addView(sv, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        btnPurgeAll.setOnClickListener(v -> {
            List<String> targets = new ArrayList<>(allApps.size());
            for (AppEntry a : allApps) targets.add(a.pkg);
            ProcessCleaner.PurgeResult res = ProcessCleaner.purgeAll(ctx, targets);
            closedInSession.addAll(targets);
            for (Runnable r : rowRenderers) r.run();
            updateRamHeader.run();
            statusLine.setTextColor(p.accent);
            statusLine.setTypeface(ui.fontBold);
            statusLine.setText(ctx.getString(R.string.proc_purging_fmt, res.count));
            root.postDelayed(() -> {
                if (!d.isShowing()) return;
                long after = ProcessCleaner.availMemBytes(am);
                long freedMb = Math.max(0L, (after - res.beforeAvailBytes) / (1024L * 1024L));
                updateRamHeader.run();
                if (freedMb > 0) {
                    statusLine.setText(ctx.getString(R.string.proc_purged_freed_fmt, res.count, freedMb));
                    if (onRamFeedback != null) onRamFeedback.accept("+" + freedMb + " MB");
                } else {
                    statusLine.setText(ctx.getString(R.string.proc_purged_ok_fmt, res.count));
                    if (onRamFeedback != null) onRamFeedback.accept(ctx.getString(R.string.proc_feedback_purge_ok));
                }
            }, 350L);
        });
        btnClose.setOnClickListener(v -> d.dismiss());

        d.setContentView(root);
        d.show();
        ui.styleDialogWindow(d, 660, 0.82f);
        btnPurgeAll.requestFocus();
        return d;
    }
}
