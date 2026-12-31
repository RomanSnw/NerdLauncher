package com.akhilmulpuri.nerdlauncher;

import android.app.ActivityManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.StatFs;
import android.os.SystemClock;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.View;
import android.widget.TextClock;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.Random;
import java.util.TimeZone;

/** The screensaver's content (layout/dream.xml): readouts, blinking cursor, drift each minute. */
final class DreamView {
    private final Context ctx;
    private final LauncherPrefs prefs;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random random = new Random();
    private final View rootView, block, dreamLine, footerPrompt;
    private final TextClock clock;
    private final TextView badge, date, info, cursor, footerBrand, promptText;

    private final ActivityManager am;
    private final ActivityManager.MemoryInfo memInfo = new ActivityManager.MemoryInfo();
    private final StatFs statFs = new StatFs(Environment.getDataDirectory().getPath());
    private final Calendar cal = Calendar.getInstance();
    private final Date nowDate = new Date();
    private final Locale locale;
    private final SimpleDateFormat fmtDate;
    private final SpannableStringBuilder infoBuf = new SpannableStringBuilder();
    private ForegroundColorSpan spanRam, spanSpace;
    private boolean registered;

    private final Runnable blink = new Runnable() {
        @Override
        public void run() {
            cursor.setVisibility(cursor.getVisibility() == View.VISIBLE ? View.INVISIBLE : View.VISIBLE);
            handler.postDelayed(this, 600);
        }
    };

    private final BroadcastReceiver tick = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            if (Intent.ACTION_TIMEZONE_CHANGED.equals(i.getAction())) {
                TimeZone tz = TimeZone.getDefault();
                cal.setTimeZone(tz);
                fmtDate.setTimeZone(tz);
            }
            update();
            drift();
        }
    };

    DreamView(Context ctx, View root) {
        this.ctx = ctx;
        this.prefs = new LauncherPrefs(ctx);
        rootView = root.findViewById(R.id.dreamRoot);
        block = root.findViewById(R.id.block);
        clock = root.findViewById(R.id.clock);
        cursor = root.findViewById(R.id.cursor);
        badge = root.findViewById(R.id.badge);
        date = root.findViewById(R.id.date);
        info = root.findViewById(R.id.info);
        dreamLine = root.findViewById(R.id.dreamLine);
        footerBrand = root.findViewById(R.id.dreamFooterBrand);
        footerPrompt = root.findViewById(R.id.dreamFooterPrompt);
        promptText = root.findViewById(R.id.dreamPromptText);

        am = ctx.getSystemService(ActivityManager.class);
        locale = Locale.getDefault();
        fmtDate = new SimpleDateFormat("EEE dd MMM yyyy", locale);
        applyAppearance();
    }

    private void applyAppearance() {
        LauncherPrefs.ThemePalette p = prefs.getPalette();
        boolean oled = prefs.isDreamOled();
        boolean dim = prefs.isDreamDim();

        if (rootView != null) rootView.setBackgroundColor(oled ? Color.BLACK : p.bg);
        badge.setBackgroundColor(p.accent);
        badge.setTextColor(p.badgeText);
        clock.setTextColor(p.text);
        date.setTextColor(p.mid);
        info.setTextColor(p.mid);
        if (dreamLine != null) dreamLine.setBackgroundColor(p.line);
        if (footerBrand != null) footerBrand.setTextColor(p.dim);
        if (promptText != null) promptText.setTextColor(p.dim);
        cursor.setTextColor(p.accent);

        spanRam = new ForegroundColorSpan(p.accent);
        spanSpace = new ForegroundColorSpan(p.accent);

        int clockMode = prefs.getClockMode();
        if (clockMode == LauncherPrefs.CLOCK_24H) {
            clock.setFormat12Hour("HH:mm");
            clock.setFormat24Hour("HH:mm");
        } else if (clockMode == LauncherPrefs.CLOCK_12H) {
            clock.setFormat12Hour("h:mm");
            clock.setFormat24Hour("h:mm");
        } else {
            clock.setFormat12Hour("h:mm");
            clock.setFormat24Hour("HH:mm");
        }

        float blockAlpha = dim ? 0.45f : 1f;
        float footerAlpha = dim ? 0.30f : 1f;
        block.setAlpha(blockAlpha);
        if (footerBrand != null) footerBrand.setAlpha(footerAlpha);
        if (footerPrompt != null) footerPrompt.setAlpha(footerAlpha);

        boolean showInfo = prefs.isVisible(LauncherPrefs.ELEM_DREAM_INFO);
        boolean showFooter = prefs.isVisible(LauncherPrefs.ELEM_DREAM_FOOTER);
        boolean showDividers = prefs.isVisible(LauncherPrefs.ELEM_DIVIDERS);
        if (dreamLine != null) dreamLine.setVisibility((showInfo && showDividers) ? View.VISIBLE : View.GONE);
        info.setVisibility(showInfo ? View.VISIBLE : View.GONE);
        if (footerBrand != null) footerBrand.setVisibility(showFooter ? View.VISIBLE : View.GONE);
        if (footerPrompt != null) footerPrompt.setVisibility(showFooter ? View.VISIBLE : View.GONE);
    }

    void start() {
        applyAppearance();
        update();
        if (!registered) {
            IntentFilter f = new IntentFilter(Intent.ACTION_TIME_TICK);
            f.addAction(Intent.ACTION_TIME_CHANGED);
            f.addAction(Intent.ACTION_TIMEZONE_CHANGED);
            ctx.registerReceiver(tick, f);
            registered = true;
        }
        handler.removeCallbacks(blink);
        handler.post(blink);
    }

    void stop() {
        handler.removeCallbacks(blink);
        block.animate().cancel();
        if (registered) {
            try {
                ctx.unregisterReceiver(tick);
            } catch (IllegalArgumentException ignored) {
            }
            registered = false;
        }
    }

    private void update() {
        long now = System.currentTimeMillis();
        nowDate.setTime(now);
        cal.setTimeInMillis(now);
        date.setText(fmtDate.format(nowDate) + " · "
                + ctx.getString(R.string.dream_week_fmt, cal.get(Calendar.WEEK_OF_YEAR)));
        long up = SystemClock.elapsedRealtime() / 60000L;
        long d = up / (60 * 24), h = (up / 60) % 24, m = up % 60;
        String upVal = d > 0 ? d + "D " + h + "H" : h > 0 ? h + "H " + m + "M" : m + "M";
        badge.setText(ctx.getString(R.string.uptime_fmt, upVal));

        if (am != null) am.getMemoryInfo(memInfo);
        statFs.restat(Environment.getDataDirectory().getPath());
        long free = statFs.getAvailableBytes();
        infoBuf.clear();
        infoBuf.clearSpans();
        pair(infoBuf, ctx.getString(R.string.info_ram_label) + " ",
                ctx.getString(R.string.info_ram_free_fmt, memInfo.availMem / (1024L * 1024L)), spanRam);
        infoBuf.append("  /  ");
        pair(infoBuf, ctx.getString(R.string.info_space_label) + " ",
                ctx.getString(R.string.info_space_free_fmt, UiKit.formatSize(free)), spanSpace);
        info.setText(infoBuf);
    }

    private static void pair(SpannableStringBuilder s, String key, String value, ForegroundColorSpan span) {
        s.append(key);
        int start = s.length();
        s.append(value);
        s.setSpan(span, start, s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    /** Moves the block up to ~6% of the screen in any direction (burn-in protection). */
    void drift() {
        View root = (View) block.getParent();
        float maxX = root.getWidth() * 0.06f, maxY = root.getHeight() * 0.06f;
        block.animate()
                .translationX((random.nextFloat() * 2 - 1) * maxX)
                .translationY((random.nextFloat() * 2 - 1) * maxY)
                .setDuration(1500).start();
    }
}
