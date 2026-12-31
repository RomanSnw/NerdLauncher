package com.akhilmulpuri.nerdlauncher;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.Dialog;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.media.tv.TvContract;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.StatFs;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.util.TypedValue;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.TableLayout;
import android.widget.TableRow;
import android.widget.TextClock;
import android.widget.TextView;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** Nerd Launcher: a lightweight text-only TV home in the style of an instrument dashboard. */
public class MainActivity extends Activity implements AppsGridView.Listener {

    private static final long DAY = 24L * 60 * 60 * 1000L;

    private LauncherPrefs prefs;
    private UiKit ui;
    private AppColors colors;
    private SharedPreferences launches;
    private HiddenApps hiddenApps;
    private AppOrder order;

    private View rootView, line1, line2, line3, heroRow, heroSide;
    private TableLayout statsTable;
    private TextClock clock, ampm;
    private TextView date, dateLong, week, badge, info;
    private TextView btnProcesses, btnNet, btnSettings, btnInputs, btnPower;
    private AppsGridView appsGrid;
    private TextView statSelected, statLast, statOpened, statAndroid;
    private final List<TextView> statKeys = new ArrayList<>(4);
    private final List<View> headerButtons = new ArrayList<>(5);
    private boolean hasTvInputs;

    private final List<AppEntry> apps = new ArrayList<>();
    private final List<AppEntry> hiddenAppList = new ArrayList<>();

    private final ExecutorService bgExecutor = Executors.newSingleThreadExecutor();
    private final AtomicInteger loadGen = new AtomicInteger();
    private boolean destroyed;

    private String lastPkg;
    private String localIp;
    private int lastHeaderCol = -1;
    private boolean resumed;
    private boolean tickRegistered;
    private boolean pkgRegistered;

    private PopupWindow activePopup;
    private Dialog activeDialog;
    private String ramFeedback;
    private Runnable pendingRamRefresh;
    private final Runnable clearRamFeedback = () -> {
        ramFeedback = null;
        updateInfo();
    };

    // Reusable objects to keep periodic ticks allocation-free.
    private ActivityManager activityManager;
    private final ActivityManager.MemoryInfo memInfo = new ActivityManager.MemoryInfo();
    private StatFs dataStatFs;
    private final Calendar cal = Calendar.getInstance();
    private final Date nowDate = new Date();
    private Locale clockLocale;
    private SimpleDateFormat fmtDate, fmtDateLong;
    private final SpannableStringBuilder infoBuf = new SpannableStringBuilder();
    private ForegroundColorSpan spanRam, spanSpace, spanIp, spanApps;

    private ConnectivityManager cm;
    private final ConnectivityManager.NetworkCallback netCallback = new ConnectivityManager.NetworkCallback() {
        @Override
        public void onCapabilitiesChanged(Network n, NetworkCapabilities caps) {
            LinkProperties lp = cm != null ? cm.getLinkProperties(n) : null;
            runOnUiThread(() -> showNet(caps, lp));
        }

        @Override
        public void onLinkPropertiesChanged(Network n, LinkProperties lp) {
            NetworkCapabilities caps = cm != null ? cm.getNetworkCapabilities(n) : null;
            runOnUiThread(() -> showNet(caps, lp));
        }

        @Override
        public void onLost(Network n) {
            runOnUiThread(() -> showNet(null, null));
        }
    };

    private final BroadcastReceiver tick = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            if (Intent.ACTION_TIMEZONE_CHANGED.equals(i.getAction())) {
                TimeZone tz = TimeZone.getDefault();
                cal.setTimeZone(tz);
                fmtDate.setTimeZone(tz);
                fmtDateLong.setTimeZone(tz);
            }
            updateClockTexts();
            updateInfo();
            refreshSelected();
        }
    };

    private final BroadcastReceiver packages = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            appsGrid.endMove();
            loadAppsAsync(null);
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_main);

        prefs = new LauncherPrefs(this);
        Typeface fontRegular = getResources().getFont(R.font.jetbrains_mono_nerd_regular);
        Typeface fontBold = getResources().getFont(R.font.jetbrains_mono_nerd_bold);
        ui = new UiKit(this, fontRegular, fontBold, prefs.getPalette());

        activityManager = getSystemService(ActivityManager.class);
        dataStatFs = new StatFs(Environment.getDataDirectory().getPath());
        clockLocale = Locale.getDefault();
        fmtDate = new SimpleDateFormat("EEE dd MMM", clockLocale);
        fmtDateLong = new SimpleDateFormat("dd MMM yyyy", clockLocale);

        colors = new AppColors(this);
        launches = getSharedPreferences("launches", MODE_PRIVATE);
        hiddenApps = new HiddenApps(this);
        order = new AppOrder(this);

        rootView = findViewById(R.id.root);
        line1 = findViewById(R.id.line1);
        line2 = findViewById(R.id.line2);
        line3 = findViewById(R.id.line3);
        heroRow = findViewById(R.id.heroRow);
        heroSide = findViewById(R.id.heroSide);
        statsTable = findViewById(R.id.stats);
        clock = findViewById(R.id.clock);
        ampm = findViewById(R.id.ampm);
        date = findViewById(R.id.date);
        dateLong = findViewById(R.id.dateLong);
        week = findViewById(R.id.week);
        badge = findViewById(R.id.badge);
        info = findViewById(R.id.info);
        btnProcesses = findViewById(R.id.btnProcesses);
        btnNet = findViewById(R.id.btnNet);
        btnSettings = findViewById(R.id.btnSettings);
        btnInputs = findViewById(R.id.btnInputs);
        btnPower = findViewById(R.id.btnPower);
        appsGrid = findViewById(R.id.appsGrid);
        appsGrid.setTypefaces(fontRegular, fontBold);
        appsGrid.setColumns(prefs.getColumns());
        appsGrid.setListener(this);

        btnProcesses.setText(UiKit.IC_MEM + " " + getString(R.string.header_processes));
        btnProcesses.setOnClickListener(v -> showProcessesDialog());
        btnSettings.setText(UiKit.IC_COG + " " + getString(R.string.header_settings));
        btnSettings.setOnClickListener(v -> showSettingsPopup());
        btnPower.setText(UiKit.IC_POWER + " " + getString(R.string.header_power));
        btnPower.setOnClickListener(v -> showPowerMenu());
        btnNet.setOnClickListener(v -> {
            if (!open(new Intent(Settings.ACTION_WIFI_SETTINGS))) open(new Intent(Settings.ACTION_SETTINGS));
        });
        btnInputs.setText(UiKit.IC_HDMI + " " + getString(R.string.header_inputs));
        btnInputs.setOnClickListener(v -> showInputs());
        hasTvInputs = !passthroughInputs().isEmpty();

        buildStats();
        applyTheme();
        applyClockFormat();
        applyElementVisibility();

        cm = getSystemService(ConnectivityManager.class);
        refreshNetwork();
        if (cm != null) {
            try {
                cm.registerDefaultNetworkCallback(netCallback);
            } catch (RuntimeException ignored) {
            }
        }

        IntentFilter pf = new IntentFilter();
        pf.addAction(Intent.ACTION_PACKAGE_ADDED);
        pf.addAction(Intent.ACTION_PACKAGE_REMOVED);
        pf.addAction(Intent.ACTION_PACKAGE_CHANGED);
        pf.addDataScheme("package");
        registerReceiver(packages, pf);
        pkgRegistered = true;

        lastPkg = launches.getString("last_pkg", null);
        loadAppsAsync(null);
    }

    private void rebuildHeaderList() {
        headerButtons.clear();
        if (btnInputs.getVisibility() == View.VISIBLE) headerButtons.add(btnInputs);
        if (btnProcesses.getVisibility() == View.VISIBLE) headerButtons.add(btnProcesses);
        if (btnNet.getVisibility() == View.VISIBLE) headerButtons.add(btnNet);
        if (btnSettings.getVisibility() == View.VISIBLE) headerButtons.add(btnSettings);
        if (btnPower.getVisibility() == View.VISIBLE) headerButtons.add(btnPower);
        if (lastHeaderCol >= headerButtons.size()) {
            lastHeaderCol = headerButtons.size() - 1;
        }
    }

    private void applyElementVisibility() {
        // Header (date uses INVISIBLE so layout_weight keeps right-side buttons right-aligned).
        date.setVisibility(prefs.isVisible(LauncherPrefs.ELEM_HEADER_DATE) ? View.VISIBLE : View.INVISIBLE);
        btnInputs.setVisibility(hasTvInputs && prefs.isVisible(LauncherPrefs.ELEM_HEADER_INPUTS) ? View.VISIBLE : View.GONE);
        btnProcesses.setVisibility(prefs.isVisible(LauncherPrefs.ELEM_HEADER_PROCESSES) ? View.VISIBLE : View.GONE);
        btnNet.setVisibility(prefs.isVisible(LauncherPrefs.ELEM_HEADER_NETWORK) ? View.VISIBLE : View.GONE);
        btnPower.setVisibility(prefs.isVisible(LauncherPrefs.ELEM_HEADER_POWER) ? View.VISIBLE : View.GONE);
        rebuildHeaderList();

        // Dashboard / Hero
        boolean showBadge = prefs.isVisible(LauncherPrefs.ELEM_BADGE);
        boolean showClock = prefs.isVisible(LauncherPrefs.ELEM_CLOCK);
        boolean showDateWeek = prefs.isVisible(LauncherPrefs.ELEM_DATE_WEEK);
        boolean showStats = prefs.isVisible(LauncherPrefs.ELEM_STATS);
        boolean showHero = showClock || showDateWeek || showStats;

        badge.setVisibility(showBadge ? View.VISIBLE : View.GONE);
        clock.setVisibility(showClock ? View.VISIBLE : View.GONE);
        ampm.setVisibility(showClock ? View.VISIBLE : View.GONE);
        dateLong.setVisibility(showDateWeek ? View.VISIBLE : View.GONE);
        week.setVisibility(showDateWeek ? View.VISIBLE : View.GONE);
        heroSide.setVisibility((showClock || showDateWeek) ? View.VISIBLE : View.GONE);
        if (heroSide.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) heroSide.getLayoutParams();
            int wantStart = showClock ? ui.dp(14) : 0;
            if (mlp.getMarginStart() != wantStart) {
                mlp.setMarginStart(wantStart);
                heroSide.setLayoutParams(mlp);
            }
        }
        statsTable.setVisibility(showStats ? View.VISIBLE : View.GONE);
        heroRow.setVisibility(showHero ? View.VISIBLE : View.GONE);

        // Info bar & dividers (avoid duplicate adjacent horizontal lines when sections are hidden).
        updateInfo();
        updateDividers();
        refreshNetwork();
        refreshSelected();
    }

    private void updateDividers() {
        boolean showDividers = prefs.isVisible(LauncherPrefs.ELEM_DIVIDERS);
        boolean hasUpper = badge.getVisibility() == View.VISIBLE || heroRow.getVisibility() == View.VISIBLE;
        boolean hasInfo = info.getVisibility() == View.VISIBLE;

        line1.setVisibility(showDividers ? View.VISIBLE : View.GONE);
        line2.setVisibility((showDividers && hasUpper && hasInfo) ? View.VISIBLE : View.GONE);
        line3.setVisibility((showDividers && (hasUpper || hasInfo)) ? View.VISIBLE : View.GONE);
    }

    private void applyTheme() {
        LauncherPrefs.ThemePalette p = prefs.getPalette();
        ui.setPalette(p);

        rootView.setBackgroundColor(p.bg);
        if (getWindow() != null) {
            getWindow().setBackgroundDrawable(new ColorDrawable(p.bg));
        }
        line1.setBackgroundColor(p.line);
        line2.setBackgroundColor(p.line);
        line3.setBackgroundColor(p.line);

        badge.setBackgroundColor(p.accent);
        badge.setTextColor(p.badgeText);

        date.setTextColor(p.mid);
        clock.setTextColor(p.text);
        ampm.setTextColor(p.text);
        dateLong.setTextColor(p.dim);
        week.setTextColor(p.dim);
        info.setTextColor(p.mid);

        for (TextView k : statKeys) k.setTextColor(p.dim);
        statLast.setTextColor(p.text);
        statOpened.setTextColor(p.text);
        statAndroid.setTextColor(p.text);

        spanRam = new ForegroundColorSpan(p.accent);
        spanSpace = new ForegroundColorSpan(p.accent);
        spanIp = new ForegroundColorSpan(p.accent);
        spanApps = new ForegroundColorSpan(p.accent);

        ui.styleHeaderButton(btnProcesses, false);
        ui.styleHeaderButton(btnNet, false);
        ui.styleHeaderButton(btnSettings, false);
        ui.styleHeaderButton(btnInputs, false);
        ui.styleHeaderButton(btnPower, true);

        appsGrid.applyPalette(p);
        updateInfo();
        refreshSelected();
    }

    private void applyClockFormat() {
        int mode = prefs.getClockMode();
        if (mode == LauncherPrefs.CLOCK_24H) {
            clock.setFormat12Hour("HH:mm");
            clock.setFormat24Hour("HH:mm");
            ampm.setFormat12Hour("");
            ampm.setFormat24Hour("");
        } else if (mode == LauncherPrefs.CLOCK_12H) {
            clock.setFormat12Hour("h:mm");
            clock.setFormat24Hour("h:mm");
            ampm.setFormat12Hour("a");
            ampm.setFormat24Hour("a");
        } else {
            clock.setFormat12Hour("h:mm");
            clock.setFormat24Hour("HH:mm");
            ampm.setFormat12Hour("a");
            ampm.setFormat24Hour("");
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        if (!tickRegistered) {
            IntentFilter f = new IntentFilter(Intent.ACTION_TIME_TICK);
            f.addAction(Intent.ACTION_TIME_CHANGED);
            f.addAction(Intent.ACTION_TIMEZONE_CHANGED);
            registerReceiver(tick, f);
            tickRegistered = true;
        }
        refreshNetwork();
        updateClockTexts();
        updateInfo();
        restoreFocus();
        refreshSelected();
    }

    private void refreshSelected() {
        if (appsGrid.isMoving()) return;
        AppEntry a = appsGrid.getSelectedApp();
        if (a != null) select(a);
    }

    @Override
    protected void onPause() {
        appsGrid.cancelPendingInteractions();
        appsGrid.endMove();
        if (rootView != null) {
            rootView.removeCallbacks(clearRamFeedback);
            if (pendingRamRefresh != null) {
                rootView.removeCallbacks(pendingRamRefresh);
                pendingRamRefresh = null;
            }
        }
        dismissOverlays();
        resumed = false;
        if (tickRegistered) {
            try {
                unregisterReceiver(tick);
            } catch (IllegalArgumentException ignored) {
            }
            tickRegistered = false;
        }
        super.onPause();
    }

    private void dismissOverlays() {
        if (activePopup != null && activePopup.isShowing()) activePopup.dismiss();
        activePopup = null;
        if (activeDialog != null && activeDialog.isShowing()) activeDialog.dismiss();
        activeDialog = null;
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level >= TRIM_MEMORY_UI_HIDDEN && appsGrid != null) {
            appsGrid.trimMemory();
        }
    }

    @Override
    protected void onDestroy() {
        destroyed = true;
        bgExecutor.shutdownNow();
        if (pkgRegistered) {
            try {
                unregisterReceiver(packages);
            } catch (IllegalArgumentException ignored) {
            }
            pkgRegistered = false;
        }
        if (cm != null) {
            try {
                cm.unregisterNetworkCallback(netCallback);
            } catch (RuntimeException ignored) {
            }
        }
        super.onDestroy();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (resumed) {
            appsGrid.focusFirstDock();
        }
    }

    @Override
    public void onBackPressed() {
        if (appsGrid.isMoving()) {
            appsGrid.endMove();
        }
    }

    // ---- apps (async loading to keep UI thread stutter-free) ----------------------------------------

    private static final class LoadSnapshot {
        final List<AppEntry> visible;
        final List<AppEntry> hidden;

        LoadSnapshot(List<AppEntry> visible, List<AppEntry> hidden) {
            this.visible = visible;
            this.hidden = hidden;
        }
    }

    private void loadAppsAsync(String selectPkgOverride) {
        final int gen = loadGen.incrementAndGet();
        final boolean includeSideloaded = prefs.isShowSideloaded();
        final int sortMode = prefs.getSortMode();

        bgExecutor.execute(() -> {
            LoadSnapshot snap = scanApps(includeSideloaded, sortMode);
            runOnUiThread(() -> {
                if (destroyed || gen != loadGen.get()) return;
                apps.clear();
                apps.addAll(snap.visible);
                hiddenAppList.clear();
                hiddenAppList.addAll(snap.hidden);
                if (selectPkgOverride != null) lastPkg = selectPkgOverride;
                syncGrid();
                restoreFocus();
            });
        });
    }

    private LoadSnapshot scanApps(boolean includeSideloaded, int sortMode) {
        List<AppEntry> visible = new ArrayList<>();
        List<AppEntry> hidden = new ArrayList<>();
        PackageManager pm = getPackageManager();
        Set<String> configHidden = new HashSet<>(Arrays.asList(getResources().getStringArray(R.array.hidden_apps)));
        Set<String> userHidden = hiddenApps.all();
        Set<String> seen = new HashSet<>();
        String selfPkg = getPackageName();

        // 1) Native Android TV (Leanback) apps first.
        Intent tvQuery = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        collectFromIntent(pm, tvQuery, false, selfPkg, configHidden, userHidden, seen, visible, hidden);

        // 2) Optional sideloaded / standard mobile apps not already listed above.
        if (includeSideloaded) {
            Intent stdQuery = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            collectFromIntent(pm, stdQuery, true, selfPkg, configHidden, userHidden, seen, visible, hidden);
        }

        colors.endBatch();

        sortVisibleApps(visible, sortMode);
        Collections.sort(hidden, (a, b) -> a.label.compareToIgnoreCase(b.label));
        return new LoadSnapshot(visible, hidden);
    }

    private void collectFromIntent(PackageManager pm, Intent query, boolean sideloaded, String selfPkg,
                                   Set<String> configHidden, Set<String> userHidden, Set<String> seen,
                                   List<AppEntry> visible, List<AppEntry> hidden) {
        for (ResolveInfo ri : pm.queryIntentActivities(query, 0)) {
            ActivityInfo ai = ri.activityInfo;
            String pkg = ai.packageName;
            if (pkg.equals(selfPkg) || configHidden.contains(pkg) || !seen.add(pkg)) continue;
            String originalLabel = String.valueOf(ri.loadLabel(pm)).trim();
            if (originalLabel.isEmpty()) originalLabel = pkg;
            String alias = prefs.getAlias(pkg);
            String label = alias != null ? alias : originalLabel;

            int customColor = prefs.getCustomColor(pkg);
            int color = customColor != 0 ? customColor : colors.forApp(pkg, () -> {
                Drawable b = ai.loadBanner(pm);
                return b != null ? b : ai.loadIcon(pm);
            });

            AppEntry entry = new AppEntry(pkg, originalLabel, label, new ComponentName(pkg, ai.name), color, sideloaded);
            if (userHidden.contains(pkg)) {
                hidden.add(entry);
            } else {
                visible.add(entry);
            }
        }
    }

    private void sortVisibleApps(List<AppEntry> list, int sortMode) {
        Collections.sort(list, (a, b) -> a.label.compareToIgnoreCase(b.label));
        if (sortMode == LauncherPrefs.SORT_MANUAL) {
            order.apply(list, a -> a.pkg);
        } else if (sortMode == LauncherPrefs.SORT_RECENT) {
            Collections.sort(list, (a, b) -> {
                long la = launches.getLong("last_" + a.pkg, 0L);
                long lb = launches.getLong("last_" + b.pkg, 0L);
                if (la != lb) return Long.compare(lb, la);
                return a.label.compareToIgnoreCase(b.label);
            });
        } else if (sortMode == LauncherPrefs.SORT_MOST_USED) {
            long now = System.currentTimeMillis();
            Map<String, Integer> counts = new HashMap<>(list.size() * 2);
            for (AppEntry a : list) counts.put(a.pkg, countLaunches7d(a.pkg, now));
            Collections.sort(list, (a, b) -> {
                int ca = counts.getOrDefault(a.pkg, 0);
                int cb = counts.getOrDefault(b.pkg, 0);
                if (ca != cb) return Integer.compare(cb, ca);
                long la = launches.getLong("last_" + a.pkg, 0L);
                long lb = launches.getLong("last_" + b.pkg, 0L);
                if (la != lb) return Long.compare(lb, la);
                return a.label.compareToIgnoreCase(b.label);
            });
        }
    }

    private void syncGrid() {
        appsGrid.setApps(apps, !hiddenAppList.isEmpty(), lastPkg);
        if (apps.isEmpty()) {
            statSelected.setText("—");
            statSelected.setTextColor(ui.palette.text);
            statLast.setText("—");
            statOpened.setText("—");
        } else {
            AppEntry sel = appsGrid.getSelectedApp();
            if (sel != null) select(sel);
        }
        updateInfo();
    }

    private void launch(AppEntry app) {
        long now = System.currentTimeMillis();
        StringBuilder hist = new StringBuilder(String.valueOf(now));
        for (String t : launches.getString("hist_" + app.pkg, "").split(",")) {
            if (t.isEmpty()) continue;
            try {
                if (now - Long.parseLong(t) < 7 * DAY && hist.length() < 600) hist.append(',').append(t);
            } catch (NumberFormatException ignored) {
            }
        }
        launches.edit().putLong("last_" + app.pkg, now).putString("hist_" + app.pkg, hist.toString())
                .putString("last_pkg", app.pkg).apply();
        Intent i = new Intent(Intent.ACTION_MAIN)
                .addCategory(app.sideloaded ? Intent.CATEGORY_LAUNCHER : Intent.CATEGORY_LEANBACK_LAUNCHER)
                .setComponent(app.cn)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        if (!open(i) && app.sideloaded) {
            Intent fallback = getPackageManager().getLaunchIntentForPackage(app.pkg);
            if (fallback != null) open(fallback);
        }
    }

    private boolean open(Intent i) {
        try {
            startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    // ---- AppsGridView.Listener -----------------------------------------------------------------------

    @Override
    public void onAppSelected(AppEntry app, int index) {
        select(app);
    }

    @Override
    public void onAppLaunched(AppEntry app) {
        launch(app);
    }

    @Override
    public void onAppMenuRequested(AppEntry app, Rect anchorInWindow) {
        showMenu(app, anchorInWindow);
    }

    @Override
    public void onShowHiddenApps() {
        showHiddenAppsDialog();
    }

    @Override
    public void onExitTop() {
        if (headerButtons.isEmpty()) return;
        int col = (lastHeaderCol >= 0 && lastHeaderCol < headerButtons.size())
                ? lastHeaderCol : headerButtons.size() - 1;
        headerButtons.get(col).requestFocus();
    }

    @Override
    public void onAppOrderChanged() {
        order.save(apps, a -> a.pkg);
        statLast.setText(getString(R.string.stat_move_arrows));
        statOpened.setText(getString(R.string.stat_move_done));
    }

    @Override
    public void onMoveStateChanged(boolean moving, AppEntry app) {
        if (moving) {
            if (app != null) {
                lastPkg = app.pkg;
                statSelected.setText(app.label);
                statSelected.setTextColor(app.color);
            }
            statLast.setText(getString(R.string.stat_move_arrows));
            statOpened.setText(getString(R.string.stat_move_done));
        } else if (app != null) {
            select(app);
        }
    }

    // ---- focus & D-pad -------------------------------------------------------------------------------

    private void restoreFocus() {
        View cur = getCurrentFocus();
        if (cur == null || (cur != appsGrid && !headerButtons.contains(cur))) {
            appsGrid.requestFocus();
        }
    }

    private int countLaunches7d(String pkg, long now) {
        int n = 0;
        String hist = launches.getString("hist_" + pkg, "");
        if (!hist.isEmpty()) {
            int start = 0;
            int len = hist.length();
            while (start < len) {
                int comma = hist.indexOf(',', start);
                if (comma < 0) comma = len;
                if (comma > start) {
                    try {
                        long ts = Long.parseLong(hist.substring(start, comma));
                        if (now - ts < 7 * DAY) n++;
                    } catch (NumberFormatException ignored) {
                    }
                }
                start = comma + 1;
            }
        }
        return n;
    }

    private void select(AppEntry app) {
        lastPkg = app.pkg;
        boolean showTag = app.sideloaded && prefs.isVisible(LauncherPrefs.ELEM_SIDELOAD_TAG);
        statSelected.setText(showTag ? app.label + " " + getString(R.string.stat_sideload_tag) : app.label);
        statSelected.setTextColor(app.color);
        long now = System.currentTimeMillis();
        long last = launches.getLong("last_" + app.pkg, 0L);
        statLast.setText(last == 0L ? getString(R.string.stat_never) : UiKit.ago(this, now - last));
        statOpened.setText(getString(R.string.stat_opened_fmt, countLaunches7d(app.pkg, now)));
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (appsGrid.isMoving()) {
            if (appsGrid.handleKeyEvent(e)) return true;
        }
        View cur = getCurrentFocus();
        if (cur == appsGrid) {
            if (appsGrid.handleKeyEvent(e)) return true;
            return super.dispatchKeyEvent(e);
        }
        int headerIdx = headerButtons.indexOf(cur);
        if (headerIdx >= 0) {
            if (e.getAction() != KeyEvent.ACTION_DOWN) return super.dispatchKeyEvent(e);
            switch (e.getKeyCode()) {
                case KeyEvent.KEYCODE_DPAD_LEFT:
                    if (headerIdx > 0) {
                        lastHeaderCol = headerIdx - 1;
                        headerButtons.get(lastHeaderCol).requestFocus();
                    }
                    return true;
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                    if (headerIdx < headerButtons.size() - 1) {
                        lastHeaderCol = headerIdx + 1;
                        headerButtons.get(lastHeaderCol).requestFocus();
                    }
                    return true;
                case KeyEvent.KEYCODE_DPAD_UP:
                    return true;
                case KeyEvent.KEYCODE_DPAD_DOWN:
                    lastHeaderCol = headerIdx;
                    appsGrid.focusFromHeader();
                    return true;
                default:
                    return super.dispatchKeyEvent(e);
            }
        }
        return super.dispatchKeyEvent(e);
    }

    // ---- app context submenu & quick actions --------------------------------------------------------

    private void showMenu(AppEntry app, Rect anchorRect) {
        if (activePopup != null && activePopup.isShowing()) return;

        LauncherPrefs.ThemePalette p = ui.palette;
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setBackground(ui.fill(p.btn, p.line, 1));
        int padV = ui.dp(4);
        list.setPadding(0, padV, 0, padV);

        ui.popupTitle(list, app.labelUpper, app.color);

        int popWidth = Math.max(ui.dp(200), Math.min(anchorRect.width(), ui.dp(236)));
        PopupWindow pop = new PopupWindow(list, popWidth, ViewGroup.LayoutParams.WRAP_CONTENT, true);
        pop.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        pop.setElevation(ui.dp(8));
        pop.setClippingEnabled(true);
        pop.setOnDismissListener(() -> {
            if (activePopup == pop) activePopup = null;
            appsGrid.cancelPendingInteractions();
            appsGrid.requestFocus();
        });

        int idx = apps.indexOf(app);
        boolean inDock = idx >= 0 && idx < appsGrid.getColumns();
        List<TextView> items = new ArrayList<>(8);

        items.add(ui.menuRow(list, pop,
                getString(inDock ? R.string.menu_unpin_dock : R.string.menu_pin_dock),
                () -> togglePinDock(app)));
        items.add(ui.menuRow(list, pop, getString(R.string.menu_move), () -> startManualMove(app)));
        items.add(ui.menuRow(list, pop, getString(R.string.menu_customize), () -> showCustomizeDialog(app)));
        items.add(ui.menuRow(list, pop, getString(R.string.menu_close_app), () -> closeAppInBackground(app)));
        items.add(ui.menuRow(list, pop, getString(R.string.menu_force_stop), () -> ProcessCleaner.openAppDetails(this, app.pkg)));
        items.add(ui.menuRow(list, pop, getString(R.string.menu_hide_app), () -> hideApp(app)));
        if (!hiddenAppList.isEmpty()) {
            items.add(ui.menuRow(list, pop,
                    getString(R.string.menu_show_hidden_count, hiddenAppList.size()),
                    this::showHiddenAppsDialog));
        }
        if (AppOrder.removable(this, app.pkg)) {
            items.add(ui.menuRow(list, pop, getString(R.string.menu_uninstall), () -> AppOrder.uninstall(this, app.pkg)));
        }
        ui.wireCompactMenuKeys(items, pop);

        activePopup = pop;
        ui.showPopupSmart(rootView, pop, list, anchorRect, popWidth);
        if (!items.isEmpty()) items.get(0).requestFocus();
    }

    private void startManualMove(AppEntry app) {
        if (prefs.getSortMode() != LauncherPrefs.SORT_MANUAL) {
            prefs.setSortMode(LauncherPrefs.SORT_MANUAL);
            order.save(apps, a -> a.pkg);
        }
        appsGrid.startMove(app);
    }

    private void togglePinDock(AppEntry app) {
        int idx = apps.indexOf(app);
        if (idx < 0) return;
        int cols = appsGrid.getColumns();
        if (prefs.getSortMode() != LauncherPrefs.SORT_MANUAL) {
            prefs.setSortMode(LauncherPrefs.SORT_MANUAL);
        }
        apps.remove(idx);
        int target = (idx < cols) ? Math.min(cols, apps.size()) : 0;
        apps.add(target, app);
        order.save(apps, a -> a.pkg);
        lastPkg = app.pkg;
        syncGrid();
        appsGrid.requestFocus();
    }

    private void hideApp(AppEntry app) {
        appsGrid.endMove();
        int idx = apps.indexOf(app);
        hiddenApps.hide(app.pkg);
        String nextSelect = null;
        if (apps.size() > 1) {
            int nextIdx = idx < apps.size() - 1 ? idx + 1 : idx - 1;
            if (nextIdx >= 0 && nextIdx < apps.size()) nextSelect = apps.get(nextIdx).pkg;
        }
        loadAppsAsync(nextSelect);
    }

    // ---- settings popup & modular dialogs -----------------------------------------------------------

    private void showSettingsPopup() {
        if (activePopup != null && activePopup.isShowing()) activePopup.dismiss();
        LauncherPrefs.ThemePalette p = ui.palette;

        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setBackground(ui.fill(p.btn, p.line, 1));
        int padV = ui.dp(4);
        list.setPadding(0, padV, 0, padV);

        ui.popupTitle(list, UiKit.IC_COG + " " + getString(R.string.header_settings), p.accent);

        int popWidth = ui.dp(236);
        PopupWindow pop = new PopupWindow(list, popWidth, ViewGroup.LayoutParams.WRAP_CONTENT, true);
        pop.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        pop.setElevation(ui.dp(8));
        pop.setClippingEnabled(true);
        pop.setOnDismissListener(() -> {
            if (activePopup == pop) activePopup = null;
            if (activeDialog == null) btnSettings.requestFocus();
        });

        List<TextView> items = new ArrayList<>(3);
        items.add(ui.menuRow(list, pop, UiKit.IC_SLIDERS + "  " + getString(R.string.menu_launcher_settings),
                () -> showLauncherSettingsDialog(0)));
        items.add(ui.menuRow(list, pop, UiKit.IC_COG + "  " + getString(R.string.menu_system_settings),
                () -> open(new Intent(Settings.ACTION_SETTINGS))));
        if (!hiddenAppList.isEmpty()) {
            items.add(ui.menuRow(list, pop,
                    UiKit.IC_DOT + "  " + getString(R.string.menu_show_hidden_count, hiddenAppList.size()),
                    this::showHiddenAppsDialog));
        }
        ui.wireCompactMenuKeys(items, pop);

        activePopup = pop;
        int[] loc = new int[2];
        btnSettings.getLocationInWindow(loc);
        Rect anchor = new Rect(loc[0] + btnSettings.getWidth() - popWidth, loc[1],
                loc[0] + btnSettings.getWidth(), loc[1] + btnSettings.getHeight());
        ui.showPopupSmart(rootView, pop, list, anchor, popWidth);
        if (!items.isEmpty()) items.get(0).requestFocus();
    }

    private void showLauncherSettingsDialog(int focusRow) {
        if (activeDialog != null && activeDialog.isShowing()) activeDialog.dismiss();
        activeDialog = LauncherDialogs.showSettings(this, ui, prefs, hiddenAppList.size(),
                new LauncherDialogs.SettingsCallbacks() {
                    @Override
                    public void onThemeChanged() {
                        applyTheme();
                        showLauncherSettingsDialog(0);
                    }

                    @Override
                    public void onColumnsChanged(int columns) {
                        appsGrid.setColumns(columns);
                    }

                    @Override
                    public void onSortChanged() {
                        sortVisibleApps(apps, prefs.getSortMode());
                        syncGrid();
                    }

                    @Override
                    public void onSideloadedChanged() {
                        loadAppsAsync(lastPkg);
                    }

                    @Override
                    public void onClockChanged() {
                        applyClockFormat();
                    }

                    @Override
                    public void onOpenElements() {
                        activeDialog = null;
                        showElementsDialog();
                    }

                    @Override
                    public void onOpenHiddenApps() {
                        activeDialog = null;
                        showHiddenAppsDialog();
                    }

                    @Override
                    public void onDismiss() {
                        activeDialog = null;
                        if (btnSettings != null) btnSettings.requestFocus();
                    }
                }, focusRow);
    }

    private void showElementsDialog() {
        if (activeDialog != null && activeDialog.isShowing()) activeDialog.dismiss();
        activeDialog = LauncherDialogs.showElements(this, ui, prefs,
                this::applyElementVisibility,
                () -> {
                    activeDialog = null;
                    if (resumed && !destroyed) showLauncherSettingsDialog(5);
                });
    }

    private void showCustomizeDialog(AppEntry app) {
        if (activeDialog != null && activeDialog.isShowing()) activeDialog.dismiss();
        activeDialog = LauncherDialogs.showCustomizeApp(this, ui, prefs, app,
                () -> loadAppsAsync(app.pkg),
                () -> {
                    activeDialog = null;
                    appsGrid.requestFocus();
                });
    }

    private void showHiddenAppsDialog() {
        if (activeDialog != null && activeDialog.isShowing()) activeDialog.dismiss();
        activeDialog = LauncherDialogs.showHiddenApps(this, ui, hiddenAppList,
                (Collection<String> selected) -> {
                    String firstRestored = selected.isEmpty() ? null : selected.iterator().next();
                    hiddenApps.show(selected);
                    loadAppsAsync(firstRestored);
                },
                () -> {
                    String firstRestored = hiddenAppList.isEmpty() ? null : hiddenAppList.get(0).pkg;
                    hiddenApps.showAll();
                    loadAppsAsync(firstRestored);
                },
                () -> {
                    activeDialog = null;
                    appsGrid.requestFocus();
                });
    }

    private void showProcessesDialog() {
        if (activeDialog != null && activeDialog.isShowing()) activeDialog.dismiss();
        activeDialog = ProcessesDialog.show(this, ui, activityManager, launches, apps, hiddenAppList,
                this::showRamFeedback,
                () -> {
                    activeDialog = null;
                    updateInfo();
                    if (btnProcesses != null && btnProcesses.getVisibility() == View.VISIBLE) {
                        btnProcesses.requestFocus();
                    } else {
                        appsGrid.requestFocus();
                    }
                });
    }

    private void showRamFeedback(String msg) {
        ramFeedback = msg;
        updateInfo();
        if (rootView != null) {
            rootView.removeCallbacks(clearRamFeedback);
            rootView.postDelayed(clearRamFeedback, 4500L);
        }
    }

    private void closeAppInBackground(AppEntry app) {
        long before = ProcessCleaner.availMemBytes(activityManager);
        ProcessCleaner.killOne(this, app.pkg);
        showRamFeedback(getString(R.string.proc_closing_fmt, app.labelUpper));
        if (rootView == null) return;
        if (pendingRamRefresh != null) rootView.removeCallbacks(pendingRamRefresh);
        pendingRamRefresh = () -> {
            pendingRamRefresh = null;
            long after = ProcessCleaner.availMemBytes(activityManager);
            long freedMb = Math.max(0L, (after - before) / (1024L * 1024L));
            showRamFeedback(freedMb > 0 ? "+" + freedMb + " MB" : getString(R.string.proc_closed));
        };
        rootView.postDelayed(pendingRamRefresh, 350L);
    }

    // ---- header, telemetry, stats, info -------------------------------------------------------------

    private void refreshNetwork() {
        if (cm == null) {
            showNet(null, null);
            return;
        }
        try {
            Network active = cm.getActiveNetwork();
            if (active == null) {
                showNet(null, null);
            } else {
                showNet(cm.getNetworkCapabilities(active), cm.getLinkProperties(active));
            }
        } catch (RuntimeException e) {
            showNet(null, null);
        }
    }

    private void showNet(NetworkCapabilities caps, LinkProperties lp) {
        String text;
        if (caps == null) {
            text = UiKit.IC_WIFI_OFF + " " + getString(R.string.net_offline);
            localIp = null;
        } else {
            localIp = extractIpv4(lp);
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) {
                text = UiKit.IC_ETH + " " + getString(R.string.net_ethernet);
            } else if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                text = UiKit.IC_WIFI + " " + wifiLabel();
            } else {
                text = UiKit.IC_WIFI + " " + getString(R.string.net_online);
            }
        }
        btnNet.setText(text);
        updateInfo();
    }

    private static String extractIpv4(LinkProperties lp) {
        if (lp == null) return null;
        for (LinkAddress la : lp.getLinkAddresses()) {
            InetAddress addr = la.getAddress();
            if (addr instanceof Inet4Address && !addr.isLoopbackAddress()) {
                return addr.getHostAddress();
            }
        }
        return null;
    }

    @SuppressWarnings("deprecation")
    private String wifiLabel() {
        try {
            WifiManager wm = getApplicationContext().getSystemService(WifiManager.class);
            WifiInfo wi = wm == null ? null : wm.getConnectionInfo();
            if (wi == null) return getString(R.string.net_wifi);
            String s = wi.getSSID();
            if (s == null || s.contains("unknown ssid")) {
                s = getString(R.string.net_wifi);
            } else {
                if (s.length() > 1 && s.startsWith("\"") && s.endsWith("\"")) {
                    s = s.substring(1, s.length() - 1);
                }
                if (s.length() > 14) s = s.substring(0, 13) + "…";
            }
            int rssi = wi.getRssi();
            if (prefs.isVisible(LauncherPrefs.ELEM_HEADER_WIFI_PCT) && rssi > -120 && rssi < 0) {
                int pct = Math.max(0, Math.min(100, (rssi + 100) * 2));
                return s + " " + pct + "%";
            }
            return s;
        } catch (RuntimeException e) {
            return getString(R.string.net_wifi);
        }
    }

    private void buildStats() {
        TableLayout t = findViewById(R.id.stats);
        statSelected = statRow(t, getString(R.string.stat_selected));
        statLast = statRow(t, getString(R.string.stat_last));
        statOpened = statRow(t, getString(R.string.stat_opened));
        statAndroid = statRow(t, getString(R.string.stat_android));
        statAndroid.setText(Build.VERSION.RELEASE + " · API " + Build.VERSION.SDK_INT);
        statSelected.setText("—");
        statLast.setText("—");
        statOpened.setText("—");
    }

    private TextView statRow(TableLayout t, String key) {
        TableRow row = new TableRow(this);
        row.setPadding(0, 0, 0, ui.dp(12));
        TextView k = new TextView(this, null, 0, R.style.Nerd_Key);
        k.setText(key);
        statKeys.add(k);
        TextView v = new TextView(this, null, 0, R.style.Nerd_Value);
        row.addView(k);
        row.addView(v);
        t.addView(row);
        return v;
    }

    private void updateClockTexts() {
        long now = System.currentTimeMillis();
        nowDate.setTime(now);
        cal.setTimeInMillis(now);
        date.setText(fmtDate.format(nowDate));
        dateLong.setText(fmtDateLong.format(nowDate));
        week.setText(getString(R.string.week_day_fmt,
                cal.get(Calendar.WEEK_OF_YEAR), cal.get(Calendar.DAY_OF_YEAR)));
        long up = SystemClock.elapsedRealtime() / 60000L;
        long d = up / (60 * 24), h = (up / 60) % 24, m = up % 60;
        String upVal = d > 0 ? d + "D " + h + "H" : h > 0 ? h + "H " + m + "M" : m + "M";
        badge.setText(getString(R.string.uptime_fmt, upVal));
    }

    private void updateInfo() {
        if (!prefs.isVisible(LauncherPrefs.ELEM_INFO_BAR)) {
            info.setVisibility(View.GONE);
            updateDividers();
            return;
        }
        infoBuf.clear();
        infoBuf.clearSpans();

        if (prefs.isVisible(LauncherPrefs.ELEM_INFO_RAM)) {
            if (activityManager != null) activityManager.getMemoryInfo(memInfo);
            String ramText = getString(R.string.info_ram_free_fmt, memInfo.availMem / (1024L * 1024L));
            if (ramFeedback != null && !ramFeedback.isEmpty()) {
                ramText += " (" + ramFeedback + ")";
            }
            pair(infoBuf, getString(R.string.info_ram_label) + " ", ramText, spanRam);
        }

        if (prefs.isVisible(LauncherPrefs.ELEM_INFO_SPACE)) {
            dataStatFs.restat(Environment.getDataDirectory().getPath());
            if (infoBuf.length() > 0) infoBuf.append("  /  ");
            pair(infoBuf, getString(R.string.info_space_label) + " ",
                    getString(R.string.info_space_free_fmt, UiKit.formatSize(dataStatFs.getAvailableBytes())), spanSpace);
        }

        if (prefs.isVisible(LauncherPrefs.ELEM_INFO_IP) && localIp != null) {
            if (infoBuf.length() > 0) infoBuf.append("  /  ");
            pair(infoBuf, getString(R.string.info_ip_label) + " ", localIp, spanIp);
        }

        if (prefs.isVisible(LauncherPrefs.ELEM_INFO_APPS)) {
            if (infoBuf.length() > 0) infoBuf.append("  /  ");
            pair(infoBuf, getString(R.string.info_apps_label) + " ", String.valueOf(apps.size()), spanApps);
        }

        if (infoBuf.length() == 0) {
            info.setVisibility(View.GONE);
        } else {
            info.setVisibility(View.VISIBLE);
            info.setText(infoBuf);
        }
        updateDividers();
    }

    private static void pair(SpannableStringBuilder s, String key, String value, ForegroundColorSpan span) {
        s.append(key);
        int start = s.length();
        s.append(value);
        s.setSpan(span, start, s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    // ---- power menu ----------------------------------------------------------------------------------

    private void showPowerMenu() {
        if (activePopup != null && activePopup.isShowing()) activePopup.dismiss();
        LauncherPrefs.ThemePalette p = ui.palette;

        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setBackground(ui.fill(p.btn, p.line, 1));
        int padV = ui.dp(4);
        list.setPadding(0, padV, 0, padV);

        ui.popupTitle(list, UiKit.IC_POWER + " " + getString(R.string.power_title), p.danger);

        int popWidth = ui.dp(236);
        PopupWindow pop = new PopupWindow(list, popWidth, ViewGroup.LayoutParams.WRAP_CONTENT, true);
        pop.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        pop.setElevation(ui.dp(8));
        pop.setClippingEnabled(true);
        pop.setOnDismissListener(() -> {
            if (activePopup == pop) activePopup = null;
            btnPower.requestFocus();
        });

        List<TextView> items = new ArrayList<>(2);
        if (NerdPowerService.isEnabled()) {
            items.add(ui.menuRow(list, pop, UiKit.IC_POWER + "  " + getString(R.string.power_sleep), () -> {
                if (!NerdPowerService.sleep()) {
                    NerdPowerService.openPowerDialog();
                }
            }));
            items.add(ui.menuRow(list, pop, UiKit.IC_COG + "  " + getString(R.string.power_dialog),
                    NerdPowerService::openPowerDialog));
        } else {
            TextView hint = new TextView(this);
            hint.setTypeface(ui.fontRegular);
            hint.setAllCaps(true);
            hint.setIncludeFontPadding(false);
            hint.setLetterSpacing(0.05f);
            hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
            hint.setTextColor(p.dim);
            hint.setText(getString(R.string.power_enable_hint));
            hint.setPadding(ui.dp(10), ui.dp(4), ui.dp(10), ui.dp(6));
            list.addView(hint, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            items.add(ui.menuRow(list, pop, UiKit.IC_COG + "  " + getString(R.string.power_open_accessibility), () -> {
                if (!open(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))) {
                    open(new Intent(Settings.ACTION_SETTINGS));
                }
            }));
        }
        ui.wireCompactMenuKeys(items, pop);

        activePopup = pop;
        int[] loc = new int[2];
        btnPower.getLocationInWindow(loc);
        Rect anchor = new Rect(loc[0] + btnPower.getWidth() - popWidth, loc[1],
                loc[0] + btnPower.getWidth(), loc[1] + btnPower.getHeight());
        ui.showPopupSmart(rootView, pop, list, anchor, popWidth);
        if (!items.isEmpty()) items.get(0).requestFocus();
    }

    // ---- inputs --------------------------------------------------------------------------------------

    private List<TvInputInfo> passthroughInputs() {
        List<TvInputInfo> out = new ArrayList<>();
        TvInputManager tim = (TvInputManager) getSystemService(TV_INPUT_SERVICE);
        if (tim == null) return out;
        for (TvInputInfo i : tim.getTvInputList()) {
            boolean arc = i.getType() != TvInputInfo.TYPE_HDMI && i.getId().matches("(?i).*[./]ARC[A-Za-z]*Service.*");
            if (i.isPassthroughInput() && !arc) out.add(i);
        }
        return out;
    }

    private void showInputs() {
        List<TvInputInfo> inputs = passthroughInputs();
        if (inputs.isEmpty()) return;
        if (activePopup != null && activePopup.isShowing()) activePopup.dismiss();
        LauncherPrefs.ThemePalette p = ui.palette;

        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setBackground(ui.fill(p.btn, p.line, 1));
        int padV = ui.dp(4);
        list.setPadding(0, padV, 0, padV);
        int popWidth = ui.dp(200);
        PopupWindow pop = new PopupWindow(list, popWidth, ViewGroup.LayoutParams.WRAP_CONTENT, true);
        pop.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        pop.setElevation(ui.dp(8));
        pop.setOnDismissListener(() -> {
            if (activePopup == pop) activePopup = null;
            btnInputs.requestFocus();
        });
        List<TextView> items = new ArrayList<>(inputs.size());
        for (TvInputInfo in : inputs) {
            CharSequence label = in.loadLabel(this);
            String id = in.getId();
            items.add(ui.menuRow(list, pop, UiKit.IC_HDMI + "  " + (label == null ? id : label),
                    () -> open(new Intent(Intent.ACTION_VIEW, TvContract.buildChannelUriForPassthroughInput(id)))));
        }
        ui.wireCompactMenuKeys(items, pop);
        activePopup = pop;
        int[] loc = new int[2];
        btnInputs.getLocationInWindow(loc);
        Rect anchor = new Rect(loc[0], loc[1], loc[0] + btnInputs.getWidth(), loc[1] + btnInputs.getHeight());
        ui.showPopupSmart(rootView, pop, list, anchor, popWidth);
        if (!items.isEmpty()) items.get(0).requestFocus();
    }
}
