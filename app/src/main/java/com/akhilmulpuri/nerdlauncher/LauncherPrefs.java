package com.akhilmulpuri.nerdlauncher;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;

/**
 * Lightweight SharedPreferences store for live launcher settings, theme palettes,
 * and per-app custom alias / accent color overrides.
 */
final class LauncherPrefs {

    static final int THEME_NERD = 0;
    static final int THEME_OLED = 1;
    static final int THEME_MATRIX = 2;
    static final int THEME_GRUVBOX = 3;
    static final int THEME_CATPPUCCIN = 4;
    static final int THEME_COUNT = 5;

    static final int SORT_MANUAL = 0;
    static final int SORT_AZ = 1;
    static final int SORT_MOST_USED = 2;
    static final int SORT_RECENT = 3;
    static final int SORT_COUNT = 4;

    static final int CLOCK_SYSTEM = 0;
    static final int CLOCK_24H = 1;
    static final int CLOCK_12H = 2;
    static final int CLOCK_COUNT = 3;

    static final int MIN_COLUMNS = 3;
    static final int MAX_COLUMNS = 6;

    static final class ThemePalette {
        final int id;
        final int nameRes;
        final int bg;
        final int line;
        final int text;
        final int mid;
        final int dim;
        final int accent;
        final int danger;
        final int btn;
        final int btnFocus;
        final int badgeText;

        ThemePalette(int id, int nameRes, int bg, int line, int text, int mid, int dim,
                     int accent, int danger, int btn, int btnFocus, int badgeText) {
            this.id = id;
            this.nameRes = nameRes;
            this.bg = bg;
            this.line = line;
            this.text = text;
            this.mid = mid;
            this.dim = dim;
            this.accent = accent;
            this.danger = danger;
            this.btn = btn;
            this.btnFocus = btnFocus;
            this.badgeText = badgeText;
        }

        ColorStateList headerColors() {
            return new ColorStateList(
                    new int[][]{{android.R.attr.state_focused}, {}},
                    new int[]{accent, mid});
        }

        ColorStateList dangerColors() {
            return new ColorStateList(
                    new int[][]{{android.R.attr.state_focused}, {}},
                    new int[]{danger, mid});
        }
    }

    private static final ThemePalette[] PALETTES = new ThemePalette[]{
            // 0: Nerd Amber (original dashboard aesthetic)
            new ThemePalette(THEME_NERD, R.string.theme_nerd,
                    0xFF14161B, 0xFF2A2E36, 0xFFE6E7EA, 0xFFA9ADB5, 0xFF7D828C,
                    0xFFF5B72F, 0xFFEF5B45, 0xFF23262D, 0xFF2E323A, 0xFF141414),
            // 1: OLED Pure Black
            new ThemePalette(THEME_OLED, R.string.theme_oled,
                    0xFF000000, 0xFF22252B, 0xFFEAECEF, 0xFFA6ABB5, 0xFF757B85,
                    0xFFF5B72F, 0xFFFF5A4E, 0xFF121418, 0xFF1F232A, 0xFF000000),
            // 2: Matrix Green
            new ThemePalette(THEME_MATRIX, R.string.theme_matrix,
                    0xFF070C08, 0xFF1B2E1E, 0xFFD9F7DE, 0xFF8AB592, 0xFF55785C,
                    0xFF39E66B, 0xFFFF5E57, 0xFF111C13, 0xFF192B1D, 0xFF070C08),
            // 3: Gruvbox Dark
            new ThemePalette(THEME_GRUVBOX, R.string.theme_gruvbox,
                    0xFF1D2021, 0xFF3C3836, 0xFFEBDBB2, 0xFFBDAE93, 0xFF928374,
                    0xFFFABD2F, 0xFFFB4934, 0xFF282828, 0xFF3C3836, 0xFF1D2021),
            // 4: Catppuccin Mocha
            new ThemePalette(THEME_CATPPUCCIN, R.string.theme_catppuccin,
                    0xFF181825, 0xFF313244, 0xFFCDD6F4, 0xFFA6ADC8, 0xFF7F849C,
                    0xFF89B4FA, 0xFFF38BA8, 0xFF1E1E2E, 0xFF313244, 0xFF11111B)
    };

    private static final String PREFS = "nerd_prefs";
    private static final String KEY_THEME = "theme";
    private static final String KEY_COLUMNS = "columns";
    private static final String KEY_SORT = "sort_mode";
    private static final String KEY_SIDELOAD = "show_sideloaded";
    private static final String KEY_CLOCK = "clock_mode";
    private static final String KEY_DREAM_OLED = "dream_oled";
    private static final String KEY_DREAM_DIM = "dream_dim";
    private static final String PREFIX_ALIAS = "alias_";
    private static final String PREFIX_COLOR = "color_";

    // Toggleable UI elements (all default to visible = true).
    static final String ELEM_HEADER_DATE = "show_header_date";
    static final String ELEM_HEADER_INPUTS = "show_header_inputs";
    static final String ELEM_HEADER_PROCESSES = "show_header_processes";
    static final String ELEM_HEADER_NETWORK = "show_header_network";
    static final String ELEM_HEADER_WIFI_PCT = "show_header_wifi_pct";
    static final String ELEM_HEADER_POWER = "show_header_power";
    static final String ELEM_BADGE = "show_badge";
    static final String ELEM_CLOCK = "show_clock";
    static final String ELEM_DATE_WEEK = "show_date_week";
    static final String ELEM_STATS = "show_stats";
    static final String ELEM_INFO_BAR = "show_info_bar";
    static final String ELEM_INFO_RAM = "show_info_ram";
    static final String ELEM_INFO_SPACE = "show_info_space";
    static final String ELEM_INFO_IP = "show_ip";
    static final String ELEM_INFO_APPS = "show_info_apps";
    static final String ELEM_DIVIDERS = "show_dividers";
    static final String ELEM_SIDELOAD_TAG = "show_sideload_tag";
    static final String ELEM_DREAM_INFO = "show_dream_info";
    static final String ELEM_DREAM_FOOTER = "show_dream_footer";

    static final String[] ALL_ELEMENTS = new String[]{
            ELEM_HEADER_DATE, ELEM_HEADER_INPUTS, ELEM_HEADER_PROCESSES,
            ELEM_HEADER_NETWORK, ELEM_HEADER_WIFI_PCT, ELEM_HEADER_POWER,
            ELEM_BADGE, ELEM_CLOCK, ELEM_DATE_WEEK, ELEM_STATS,
            ELEM_INFO_BAR, ELEM_INFO_RAM, ELEM_INFO_SPACE, ELEM_INFO_IP, ELEM_INFO_APPS,
            ELEM_DIVIDERS, ELEM_SIDELOAD_TAG, ELEM_DREAM_INFO, ELEM_DREAM_FOOTER
    };

    private final SharedPreferences prefs;
    private final int defaultColumns;

    LauncherPrefs(Context ctx) {
        prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        defaultColumns = clampColumns(ctx.getResources().getInteger(R.integer.columns));
    }

    static ThemePalette paletteFor(int id) {
        if (id < 0 || id >= PALETTES.length) return PALETTES[0];
        return PALETTES[id];
    }

    ThemePalette getPalette() {
        return paletteFor(getThemeId());
    }

    int getThemeId() {
        int id = prefs.getInt(KEY_THEME, THEME_NERD);
        return (id >= 0 && id < THEME_COUNT) ? id : THEME_NERD;
    }

    void setThemeId(int id) {
        int v = ((id % THEME_COUNT) + THEME_COUNT) % THEME_COUNT;
        prefs.edit().putInt(KEY_THEME, v).apply();
    }

    int getColumns() {
        return clampColumns(prefs.getInt(KEY_COLUMNS, defaultColumns));
    }

    void setColumns(int cols) {
        prefs.edit().putInt(KEY_COLUMNS, clampColumns(cols)).apply();
    }

    private static int clampColumns(int cols) {
        return Math.max(MIN_COLUMNS, Math.min(MAX_COLUMNS, cols));
    }

    int getSortMode() {
        int m = prefs.getInt(KEY_SORT, SORT_MANUAL);
        return (m >= 0 && m < SORT_COUNT) ? m : SORT_MANUAL;
    }

    void setSortMode(int mode) {
        int v = ((mode % SORT_COUNT) + SORT_COUNT) % SORT_COUNT;
        prefs.edit().putInt(KEY_SORT, v).apply();
    }

    boolean isShowSideloaded() {
        return prefs.getBoolean(KEY_SIDELOAD, true);
    }

    void setShowSideloaded(boolean show) {
        prefs.edit().putBoolean(KEY_SIDELOAD, show).apply();
    }

    int getClockMode() {
        int m = prefs.getInt(KEY_CLOCK, CLOCK_SYSTEM);
        return (m >= 0 && m < CLOCK_COUNT) ? m : CLOCK_SYSTEM;
    }

    void setClockMode(int mode) {
        int v = ((mode % CLOCK_COUNT) + CLOCK_COUNT) % CLOCK_COUNT;
        prefs.edit().putInt(KEY_CLOCK, v).apply();
    }

    boolean isVisible(String elemKey) {
        return prefs.getBoolean(elemKey, true);
    }

    void setVisible(String elemKey, boolean visible) {
        prefs.edit().putBoolean(elemKey, visible).apply();
    }

    void toggleVisible(String elemKey) {
        setVisible(elemKey, !isVisible(elemKey));
    }

    void showAllElements() {
        SharedPreferences.Editor ed = prefs.edit();
        for (String k : ALL_ELEMENTS) ed.putBoolean(k, true);
        ed.apply();
    }

    int visibleElementCount() {
        int n = 0;
        for (String k : ALL_ELEMENTS) {
            if (isVisible(k)) n++;
        }
        return n;
    }

    boolean isDreamOled() {
        return prefs.getBoolean(KEY_DREAM_OLED, true);
    }

    void setDreamOled(boolean oled) {
        prefs.edit().putBoolean(KEY_DREAM_OLED, oled).apply();
    }

    boolean isDreamDim() {
        return prefs.getBoolean(KEY_DREAM_DIM, false);
    }

    void setDreamDim(boolean dim) {
        prefs.edit().putBoolean(KEY_DREAM_DIM, dim).apply();
    }

    String getAlias(String pkg) {
        String a = prefs.getString(PREFIX_ALIAS + pkg, null);
        return (a == null || a.trim().isEmpty()) ? null : a.trim();
    }

    int getCustomColor(String pkg) {
        return prefs.getInt(PREFIX_COLOR + pkg, 0);
    }

    void setAppCustomization(String pkg, String alias, int color) {
        SharedPreferences.Editor ed = prefs.edit();
        String trimmed = alias == null ? "" : alias.trim();
        if (trimmed.isEmpty()) {
            ed.remove(PREFIX_ALIAS + pkg);
        } else {
            ed.putString(PREFIX_ALIAS + pkg, trimmed);
        }
        if (color == 0) {
            ed.remove(PREFIX_COLOR + pkg);
        } else {
            ed.putInt(PREFIX_COLOR + pkg, color);
        }
        ed.apply();
    }

    void clearAppCustomization(String pkg) {
        prefs.edit().remove(PREFIX_ALIAS + pkg).remove(PREFIX_COLOR + pkg).apply();
    }
}
