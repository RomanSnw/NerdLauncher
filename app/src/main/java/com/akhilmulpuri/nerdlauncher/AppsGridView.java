package com.akhilmulpuri.nerdlauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import java.util.Collections;
import java.util.List;

/**
 * Single-View, Canvas-rendered app grid (dock + rows + empty state).
 * Eliminates per-app View/Drawable/RenderNode/Animator allocations for minimal RAM usage.
 */
public final class AppsGridView extends View {

    interface Listener {
        void onAppSelected(AppEntry app, int index);
        void onAppLaunched(AppEntry app);
        void onAppMenuRequested(AppEntry app, Rect anchorInWindow);
        void onShowHiddenApps();
        void onExitTop();
        void onAppOrderChanged();
        void onMoveStateChanged(boolean moving, AppEntry app);
    }

    private static final String IC_DOT = UiKit.IC_DOT;
    private static final long FOCUS_ANIM_MS = 120L;
    private static final long PULSE_HALF_MS = 650L;

    private final float dp;
    private int columns;
    private int cText, cMid, cDim, cAccent, cLine, cBtn, cBtnFocus;

    private final float padTop, padBottom, dockH, rowH, gapAfterDock, rowGap, colGap;
    private final float strokeFocus, strokeNormal, rowPadLeft, rowPadRight;
    private final float emptyTopMargin, emptyBtnGap, emptyBtnPadX;
    private final int longPressTimeoutMs;

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint dockTextPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint rowTextPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint dotPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint emptyMsgPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint emptyBtnPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);

    private final RectF tileRect = new RectF();
    private final RectF emptyBtnRect = new RectF();
    private final int[] locBuf = new int[2];

    private float dotAdvance;
    private float dockBaselineOffset, rowBaselineOffset, emptyMsgBaselineOffset, emptyBtnBaselineOffset;

    private List<AppEntry> apps = Collections.emptyList();
    private boolean hasHiddenApps;
    private Listener listener;

    private String[] cachedLabels;
    private int cachedWidth = -1;
    private int cachedColumns = -1;

    private int selectedIndex;
    private int lastDockCol;
    private int prevFocusIndex = -1;
    private long focusAnimStart;
    private float scrollY;
    private float targetScrollY;

    private int movingIndex = -1;
    private long movePulseStart;

    private boolean okDown;
    private boolean longPressTriggered;
    private boolean suppressNextUp;
    private int touchDownIndex = -1;
    private boolean touchMoved;
    private float touchDownX, touchDownY;
    private final int touchSlopSq;

    private final Runnable longPressRunnable = new Runnable() {
        @Override
        public void run() {
            if (movingIndex >= 0 || apps.isEmpty()) return;
            if (okDown && selectedIndex >= 0 && selectedIndex < apps.size()) {
                longPressTriggered = true;
                openMenuForSelected();
            } else if (touchDownIndex >= 0 && touchDownIndex < apps.size() && !touchMoved) {
                longPressTriggered = true;
                setSelectedIndex(touchDownIndex, true);
                openMenuForSelected();
            }
        }
    };

    public AppsGridView(Context context) {
        this(context, null);
    }

    public AppsGridView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setFocusable(true);
        setClickable(true);

        dp = getResources().getDisplayMetrics().density;
        columns = Math.max(1, getResources().getInteger(R.integer.columns));
        applyPalette(LauncherPrefs.paletteFor(LauncherPrefs.THEME_NERD));

        padTop = 18f * dp;
        padBottom = 18f * dp;
        dockH = 50f * dp;
        rowH = 36f * dp;
        gapAfterDock = 16f * dp;
        rowGap = 10f * dp;
        colGap = 12f * dp;
        strokeFocus = 2f * dp;
        strokeNormal = Math.max(1f, 1f * dp);
        rowPadLeft = 12f * dp;
        rowPadRight = 10f * dp;
        emptyTopMargin = 24f * dp;
        emptyBtnGap = 16f * dp;
        emptyBtnPadX = 28f * dp;

        ViewConfiguration vc = ViewConfiguration.get(context);
        longPressTimeoutMs = Math.min(450, Math.max(300, ViewConfiguration.getLongPressTimeout()));
        int slop = vc.getScaledTouchSlop();
        touchSlopSq = slop * slop;

        fillPaint.setStyle(Paint.Style.FILL);
        strokePaint.setStyle(Paint.Style.STROKE);

        configureTextPaint(dockTextPaint, 16f, 0.08f, Paint.Align.CENTER);
        configureTextPaint(rowTextPaint, 13.5f, 0.07f, Paint.Align.LEFT);
        configureTextPaint(dotPaint, 14f, 0.05f, Paint.Align.LEFT);
        configureTextPaint(emptyMsgPaint, 14.5f, 0.09f, Paint.Align.CENTER);
        configureTextPaint(emptyBtnPaint, 15.5f, 0.09f, Paint.Align.CENTER);
    }

    private void configureTextPaint(TextPaint p, float sp, float letterSpacing, Paint.Align align) {
        p.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, getResources().getDisplayMetrics()));
        p.setLetterSpacing(letterSpacing);
        p.setFontFeatureSettings("zero, tnum");
        p.setTextAlign(align);
    }

    void applyPalette(LauncherPrefs.ThemePalette p) {
        cText = p.text;
        cMid = p.mid;
        cDim = p.dim;
        cAccent = p.accent;
        cLine = p.line;
        cBtn = p.btn;
        cBtnFocus = p.btnFocus;
        invalidate();
    }

    void setColumns(int cols) {
        int clamped = Math.max(LauncherPrefs.MIN_COLUMNS, Math.min(LauncherPrefs.MAX_COLUMNS, cols));
        if (columns == clamped) return;
        columns = clamped;
        if (lastDockCol >= columns) lastDockCol = columns - 1;
        cachedLabels = null;
        ensureVisible(selectedIndex, true);
        invalidate();
    }

    int getColumns() {
        return columns;
    }

    void setTypefaces(Typeface regular, Typeface bold) {
        dockTextPaint.setTypeface(bold);
        rowTextPaint.setTypeface(regular);
        dotPaint.setTypeface(regular);
        emptyMsgPaint.setTypeface(regular);
        emptyBtnPaint.setTypeface(bold);

        dotAdvance = dotPaint.measureText(IC_DOT + "  ");
        dockBaselineOffset = baselineOffset(dockTextPaint);
        rowBaselineOffset = baselineOffset(rowTextPaint);
        emptyMsgBaselineOffset = baselineOffset(emptyMsgPaint);
        emptyBtnBaselineOffset = baselineOffset(emptyBtnPaint);

        cachedLabels = null;
        invalidate();
    }

    private static float baselineOffset(Paint p) {
        Paint.FontMetrics fm = p.getFontMetrics();
        return -(fm.ascent + fm.descent) * 0.5f;
    }

    void setListener(Listener l) {
        this.listener = l;
    }

    void setApps(List<AppEntry> apps, boolean hasHiddenApps, String selectPkg) {
        this.apps = apps;
        this.hasHiddenApps = hasHiddenApps;
        this.cachedLabels = null;
        if (apps.isEmpty()) {
            selectedIndex = 0;
            movingIndex = -1;
            scrollY = 0f;
            targetScrollY = 0f;
            invalidate();
            return;
        }
        int found = -1;
        if (selectPkg != null) {
            for (int i = 0; i < apps.size(); i++) {
                if (apps.get(i).pkg.equals(selectPkg)) {
                    found = i;
                    break;
                }
            }
        }
        if (found >= 0) {
            selectedIndex = found;
        } else if (selectedIndex >= apps.size()) {
            selectedIndex = apps.size() - 1;
        } else if (selectedIndex < 0) {
            selectedIndex = 0;
        }
        if (selectedIndex < columns) lastDockCol = selectedIndex;
        ensureVisible(selectedIndex, true);
        invalidate();
    }

    AppEntry getSelectedApp() {
        if (apps.isEmpty() || selectedIndex < 0 || selectedIndex >= apps.size()) return null;
        return apps.get(selectedIndex);
    }

    int getSelectedIndex() {
        return selectedIndex;
    }

    boolean isMoving() {
        return movingIndex >= 0;
    }

    void focusFirstDock() {
        if (!apps.isEmpty()) {
            setSelectedIndex(0, true);
        }
        targetScrollY = 0f;
        requestFocus();
        invalidate();
    }

    void focusFromHeader() {
        if (!apps.isEmpty()) {
            int col = Math.max(0, Math.min(lastDockCol, Math.min(columns, apps.size()) - 1));
            setSelectedIndex(col, true);
            targetScrollY = 0f;
        }
        requestFocus();
        invalidate();
    }

    void startMove(AppEntry app) {
        int idx = apps.indexOf(app);
        if (idx < 0) return;
        movingIndex = idx;
        selectedIndex = idx;
        if (idx < columns) lastDockCol = idx;
        movePulseStart = SystemClock.uptimeMillis();
        ensureVisible(idx, false);
        requestFocus();
        if (listener != null) listener.onMoveStateChanged(true, app);
        invalidate();
    }

    void endMove() {
        if (movingIndex < 0) return;
        AppEntry a = (movingIndex < apps.size()) ? apps.get(movingIndex) : null;
        movingIndex = -1;
        if (listener != null) listener.onMoveStateChanged(false, a);
        invalidate();
    }

    void cancelPendingInteractions() {
        removeCallbacks(longPressRunnable);
        okDown = false;
        longPressTriggered = false;
        suppressNextUp = false;
        touchDownIndex = -1;
    }

    void trimMemory() {
        cachedLabels = null;
        cachedWidth = -1;
        cachedColumns = -1;
    }

    private void setSelectedIndex(int idx, boolean animate) {
        if (apps.isEmpty()) return;
        idx = Math.max(0, Math.min(idx, apps.size() - 1));
        if (idx != selectedIndex) {
            prevFocusIndex = selectedIndex;
            selectedIndex = idx;
            if (animate) focusAnimStart = SystemClock.uptimeMillis();
        }
        if (selectedIndex < columns) lastDockCol = selectedIndex;
        ensureVisible(selectedIndex, false);
        if (listener != null) listener.onAppSelected(apps.get(selectedIndex), selectedIndex);
        invalidate();
    }

    private void openMenuForSelected() {
        if (listener == null || apps.isEmpty() || selectedIndex < 0 || selectedIndex >= apps.size()) return;
        scrollY = targetScrollY;
        Rect anchor = new Rect();
        getTileRectInWindow(selectedIndex, anchor);
        listener.onAppMenuRequested(apps.get(selectedIndex), anchor);
    }

    void getTileRectInWindow(int idx, Rect out) {
        getLocationInWindow(locBuf);
        computeTileRect(idx, tileRect);
        out.set(
                Math.round(locBuf[0] + tileRect.left),
                Math.round(locBuf[1] + tileRect.top - scrollY),
                Math.round(locBuf[0] + tileRect.right),
                Math.round(locBuf[1] + tileRect.bottom - scrollY)
        );
    }

    // ---- layout geometry ----------------------------------------------------------------------------

    private float tileWidth() {
        int w = getWidth();
        if (w <= 0) return 0f;
        return (w - (columns - 1) * colGap) / (float) columns;
    }

    private float rowTop(int row) {
        if (row <= 0) return padTop;
        return padTop + dockH + gapAfterDock + (row - 1) * (rowH + rowGap);
    }

    private float rowHeight(int row) {
        return row == 0 ? dockH : rowH;
    }

    private float totalContentHeight() {
        int n = apps.size();
        if (n == 0) return getHeight();
        int rows = (n + columns - 1) / columns;
        if (rows == 1) return padTop + dockH + padBottom;
        return padTop + dockH + gapAfterDock + (rows - 1) * rowH + (rows - 2) * rowGap + padBottom;
    }

    private float maxScroll() {
        return Math.max(0f, totalContentHeight() - getHeight());
    }

    private void computeTileRect(int index, RectF out) {
        int r = index / columns;
        int c = index % columns;
        float tw = tileWidth();
        float left = c * (tw + colGap);
        float top = rowTop(r);
        out.set(left, top, left + tw, top + rowHeight(r));
    }

    private void ensureVisible(int index, boolean immediate) {
        if (getHeight() <= 0 || apps.isEmpty()) {
            targetScrollY = 0f;
            if (immediate) scrollY = 0f;
            return;
        }
        int r = index / columns;
        if (r == 0) {
            targetScrollY = 0f;
        } else {
            float top = rowTop(r) - padTop;
            float bottom = rowTop(r) + rowHeight(r) + padBottom;
            float h = getHeight();
            if (top < targetScrollY) {
                targetScrollY = top;
            } else if (bottom > targetScrollY + h) {
                targetScrollY = bottom - h;
            }
            float max = maxScroll();
            if (targetScrollY > max) targetScrollY = max;
            if (targetScrollY < 0f) targetScrollY = 0f;
        }
        if (immediate) scrollY = targetScrollY;
    }

    private void rebuildLabelCacheIfNeeded() {
        int w = getWidth();
        if (w <= 0 || apps.isEmpty()) return;
        if (cachedLabels != null && cachedLabels.length == apps.size()
                && cachedWidth == w && cachedColumns == columns) return;
        cachedWidth = w;
        cachedColumns = columns;
        cachedLabels = new String[apps.size()];
        float tw = tileWidth();
        float dockAvail = Math.max(0f, tw - 12f * dp);
        float rowAvail = Math.max(0f, tw - rowPadLeft - rowPadRight - dotAdvance);
        for (int i = 0; i < apps.size(); i++) {
            String upper = apps.get(i).labelUpper;
            if (i < columns) {
                cachedLabels[i] = TextUtils.ellipsize(upper, dockTextPaint, dockAvail, TextUtils.TruncateAt.END).toString();
            } else {
                cachedLabels[i] = TextUtils.ellipsize(upper, rowTextPaint, rowAvail, TextUtils.TruncateAt.END).toString();
            }
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w != oldw) cachedLabels = null;
        ensureVisible(selectedIndex, true);
    }

    @Override
    protected void onFocusChanged(boolean gainFocus, int direction, Rect previouslyFocusedRect) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect);
        cancelPendingInteractions();
        if (gainFocus) {
            focusAnimStart = SystemClock.uptimeMillis();
            prevFocusIndex = -1;
            if (!apps.isEmpty() && listener != null && selectedIndex >= 0 && selectedIndex < apps.size()) {
                listener.onAppSelected(apps.get(selectedIndex), selectedIndex);
            }
        } else {
            endMove();
        }
        invalidate();
    }

    // ---- drawing ------------------------------------------------------------------------------------

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        if (apps.isEmpty()) {
            drawEmptyState(canvas, w);
            return;
        }

        rebuildLabelCacheIfNeeded();

        boolean needNextFrame = false;
        long now = SystemClock.uptimeMillis();

        // Smooth scroll interpolation
        float scrollDiff = targetScrollY - scrollY;
        if (Math.abs(scrollDiff) > 0.5f) {
            scrollY += scrollDiff * 0.35f;
            needNextFrame = true;
        } else {
            scrollY = targetScrollY;
        }

        // Focus scale animation progress
        float animT = 1f;
        if (focusAnimStart > 0L) {
            long elapsed = now - focusAnimStart;
            if (elapsed < FOCUS_ANIM_MS) {
                float raw = elapsed / (float) FOCUS_ANIM_MS;
                animT = 1f - (1f - raw) * (1f - raw);
                needNextFrame = true;
            } else {
                prevFocusIndex = -1;
            }
        }

        // Move-mode breathing alpha (0.35..1.0)
        float moveAlpha = 1f;
        if (movingIndex >= 0) {
            float phase = ((now - movePulseStart) % (PULSE_HALF_MS * 2L)) / (float) PULSE_HALF_MS;
            float tri = phase <= 1f ? phase : 2f - phase;
            moveAlpha = 1f - 0.65f * tri;
            needNextFrame = true;
        }

        int save = canvas.save();
        canvas.clipRect(-16f * dp, 0f, w + 16f * dp, h);
        canvas.translate(0f, -scrollY);

        int totalRows = (apps.size() + columns - 1) / columns;
        boolean focused = hasFocus();
        int drawLastIndex = -1;

        for (int r = 0; r < totalRows; r++) {
            float top = rowTop(r);
            float rh = rowHeight(r);
            if (top + rh < scrollY - 8f * dp) continue;
            if (top > scrollY + h + 8f * dp) break;

            int rowStart = r * columns;
            int rowEnd = Math.min(apps.size(), rowStart + columns);
            for (int i = rowStart; i < rowEnd; i++) {
                if (focused && i == selectedIndex) {
                    drawLastIndex = i;
                    continue;
                }
                float scale = (i == prevFocusIndex && animT < 1f) ? (1f + 0.04f * (1f - animT)) : 1f;
                drawTile(canvas, i, false, scale, 1f);
            }
        }

        if (drawLastIndex >= 0) {
            float scale = 1f + 0.04f * animT;
            float alpha = (drawLastIndex == movingIndex) ? moveAlpha : 1f;
            drawTile(canvas, drawLastIndex, true, scale, alpha);
        }

        canvas.restoreToCount(save);

        if (needNextFrame) {
            postInvalidateOnAnimation();
        }
    }

    private void drawTile(Canvas canvas, int index, boolean focused, float scale, float alphaFactor) {
        AppEntry app = apps.get(index);
        boolean dock = index < columns;
        computeTileRect(index, tileRect);

        int alpha = Math.round(255f * alphaFactor);
        boolean scaled = scale > 1.0005f;
        int save = 0;
        if (scaled) {
            save = canvas.save();
            canvas.scale(scale, scale, tileRect.centerX(), tileRect.centerY());
        }

        if (dock) {
            fillPaint.setColor(focused ? cBtnFocus : cBtn);
            fillPaint.setAlpha(alpha);
            canvas.drawRect(tileRect, fillPaint);

            if (focused) {
                strokePaint.setColor(app.color);
                strokePaint.setAlpha(alpha);
                strokePaint.setStrokeWidth(strokeFocus);
                float half = strokeFocus * 0.5f;
                canvas.drawRect(tileRect.left + half, tileRect.top + half,
                        tileRect.right - half, tileRect.bottom - half, strokePaint);
            }

            String label = (cachedLabels != null && index < cachedLabels.length) ? cachedLabels[index] : app.labelUpper;
            dockTextPaint.setColor(focused ? app.color : cText);
            dockTextPaint.setAlpha(alpha);
            canvas.drawText(label, tileRect.centerX(), tileRect.centerY() + dockBaselineOffset, dockTextPaint);
        } else {
            if (focused) {
                fillPaint.setColor(cBtnFocus);
                fillPaint.setAlpha(alpha);
                canvas.drawRect(tileRect, fillPaint);

                strokePaint.setColor(app.color);
                strokePaint.setAlpha(alpha);
                strokePaint.setStrokeWidth(strokeFocus);
                float half = strokeFocus * 0.5f;
                canvas.drawRect(tileRect.left + half, tileRect.top + half,
                        tileRect.right - half, tileRect.bottom - half, strokePaint);
            } else {
                strokePaint.setColor(cLine);
                strokePaint.setAlpha(alpha);
                strokePaint.setStrokeWidth(strokeNormal);
                float half = strokeNormal * 0.5f;
                canvas.drawRect(tileRect.left + half, tileRect.top + half,
                        tileRect.right - half, tileRect.bottom - half, strokePaint);
            }

            float baseline = tileRect.centerY() + rowBaselineOffset;
            float x = tileRect.left + rowPadLeft;
            dotPaint.setColor(app.color);
            dotPaint.setAlpha(alpha);
            canvas.drawText(IC_DOT, x, baseline, dotPaint);

            String label = (cachedLabels != null && index < cachedLabels.length) ? cachedLabels[index] : app.labelUpper;
            rowTextPaint.setColor(focused ? app.color : cMid);
            rowTextPaint.setAlpha(alpha);
            canvas.drawText(label, x + dotAdvance, baseline, rowTextPaint);
        }

        if (scaled) {
            canvas.restoreToCount(save);
        }
    }

    private void drawEmptyState(Canvas canvas, int w) {
        Context ctx = getContext();
        String msg = ctx.getString(hasHiddenApps ? R.string.empty_all_hidden : R.string.empty_no_apps);
        float cx = w * 0.5f;
        float msgY = padTop + emptyTopMargin + 10f * dp;
        emptyMsgPaint.setColor(cDim);
        canvas.drawText(msg, cx, msgY + emptyMsgBaselineOffset, emptyMsgPaint);

        String btnLabel = ctx.getString(R.string.empty_show_apps);
        float btnW = emptyBtnPaint.measureText(btnLabel) + emptyBtnPadX * 2f;
        float btnTop = msgY + 12f * dp + emptyBtnGap;
        emptyBtnRect.set(cx - btnW * 0.5f, btnTop, cx + btnW * 0.5f, btnTop + dockH);

        boolean focused = hasFocus();
        int save = 0;
        if (focused) {
            save = canvas.save();
            canvas.scale(1.04f, 1.04f, emptyBtnRect.centerX(), emptyBtnRect.centerY());
        }

        fillPaint.setColor(focused ? cBtnFocus : cBtn);
        fillPaint.setAlpha(255);
        canvas.drawRect(emptyBtnRect, fillPaint);

        strokePaint.setColor(focused ? cAccent : cLine);
        strokePaint.setAlpha(255);
        float sw = focused ? strokeFocus : strokeNormal;
        strokePaint.setStrokeWidth(sw);
        float half = sw * 0.5f;
        canvas.drawRect(emptyBtnRect.left + half, emptyBtnRect.top + half,
                emptyBtnRect.right - half, emptyBtnRect.bottom - half, strokePaint);

        emptyBtnPaint.setColor(focused ? cAccent : cText);
        canvas.drawText(btnLabel, emptyBtnRect.centerX(), emptyBtnRect.centerY() + emptyBtnBaselineOffset, emptyBtnPaint);

        if (focused) {
            canvas.restoreToCount(save);
        }
    }

    // ---- D-pad & key handling -----------------------------------------------------------------------

    boolean handleKeyEvent(KeyEvent event) {
        int k = event.getKeyCode();
        int action = event.getAction();

        if (movingIndex >= 0) {
            return handleMoveKey(k, action);
        }

        if (k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER) {
            if (action == KeyEvent.ACTION_DOWN) {
                if (event.getRepeatCount() == 0) {
                    okDown = true;
                    longPressTriggered = false;
                    if (!apps.isEmpty()) {
                        removeCallbacks(longPressRunnable);
                        postDelayed(longPressRunnable, longPressTimeoutMs);
                    }
                }
                return true;
            } else if (action == KeyEvent.ACTION_UP) {
                removeCallbacks(longPressRunnable);
                if (suppressNextUp) {
                    suppressNextUp = false;
                    okDown = false;
                    return true;
                }
                boolean wasLong = longPressTriggered;
                boolean wasDown = okDown;
                longPressTriggered = false;
                okDown = false;
                if (!wasLong && wasDown && listener != null) {
                    if (apps.isEmpty()) {
                        listener.onShowHiddenApps();
                    } else if (selectedIndex >= 0 && selectedIndex < apps.size()) {
                        listener.onAppLaunched(apps.get(selectedIndex));
                    }
                }
                return true;
            }
            return false;
        }

        if (k == KeyEvent.KEYCODE_MENU || k == KeyEvent.KEYCODE_INFO || k == KeyEvent.KEYCODE_BOOKMARK) {
            if (action == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0 && !apps.isEmpty()) {
                cancelPendingInteractions();
                openMenuForSelected();
                return true;
            }
            return action == KeyEvent.ACTION_UP;
        }

        if (action != KeyEvent.ACTION_DOWN) return false;

        switch (k) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
                if (!apps.isEmpty() && (selectedIndex % columns) > 0) {
                    setSelectedIndex(selectedIndex - 1, true);
                }
                return true;

            case KeyEvent.KEYCODE_DPAD_RIGHT:
                if (!apps.isEmpty()) {
                    int col = selectedIndex % columns;
                    if (col < columns - 1 && selectedIndex + 1 < apps.size()) {
                        setSelectedIndex(selectedIndex + 1, true);
                    }
                }
                return true;

            case KeyEvent.KEYCODE_DPAD_UP:
                if (apps.isEmpty() || selectedIndex < columns) {
                    if (listener != null) listener.onExitTop();
                } else {
                    setSelectedIndex(selectedIndex - columns, true);
                }
                return true;

            case KeyEvent.KEYCODE_DPAD_DOWN:
                if (!apps.isEmpty()) {
                    int curRow = selectedIndex / columns;
                    int nextRowStart = (curRow + 1) * columns;
                    if (nextRowStart < apps.size()) {
                        int col = selectedIndex % columns;
                        int target = Math.min(nextRowStart + col, apps.size() - 1);
                        setSelectedIndex(target, true);
                    }
                }
                return true;

            default:
                return false;
        }
    }

    private boolean handleMoveKey(int k, int action) {
        int step = 0;
        switch (k) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
                step = -1;
                break;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                step = 1;
                break;
            case KeyEvent.KEYCODE_DPAD_UP:
                step = -columns;
                break;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                step = columns;
                break;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_BACK:
                if (action == KeyEvent.ACTION_DOWN) {
                    suppressNextUp = (k != KeyEvent.KEYCODE_BACK);
                    endMove();
                }
                return true;
            default:
                return false;
        }
        if (action != KeyEvent.ACTION_DOWN) return true;
        int j = movingIndex + step;
        if (movingIndex < 0 || j < 0 || j >= apps.size()) return true;
        AppEntry moved = apps.remove(movingIndex);
        apps.add(j, moved);
        movingIndex = j;
        selectedIndex = j;
        if (j < columns) lastDockCol = j;
        cachedLabels = null;
        ensureVisible(j, false);
        if (listener != null) listener.onAppOrderChanged();
        invalidate();
        return true;
    }

    // ---- pointer / mouse & scroll wheel support -----------------------------------------------------

    @Override
    public boolean onGenericMotionEvent(MotionEvent event) {
        if ((event.getSource() & InputDevice.SOURCE_CLASS_POINTER) != 0
                && event.getAction() == MotionEvent.ACTION_SCROLL && !apps.isEmpty()) {
            float vScroll = event.getAxisValue(MotionEvent.AXIS_VSCROLL);
            if (vScroll != 0f) {
                float delta = -vScroll * (rowH + rowGap) * 1.5f;
                targetScrollY = Math.max(0f, Math.min(maxScroll(), targetScrollY + delta));
                postInvalidateOnAnimation();
                return true;
            }
        }
        return super.onGenericMotionEvent(event);
    }

    private int hitTest(float x, float y) {
        if (apps.isEmpty()) return -1;
        float contentY = y + scrollY;
        int totalRows = (apps.size() + columns - 1) / columns;
        for (int r = 0; r < totalRows; r++) {
            float top = rowTop(r);
            float bottom = top + rowHeight(r);
            if (contentY >= top && contentY <= bottom) {
                int start = r * columns;
                int end = Math.min(apps.size(), start + columns);
                for (int i = start; i < end; i++) {
                    computeTileRect(i, tileRect);
                    if (x >= tileRect.left && x <= tileRect.right) return i;
                }
                return -1;
            }
        }
        return -1;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        float x = event.getX();
        float y = event.getY();
        switch (action) {
            case MotionEvent.ACTION_DOWN:
                requestFocus();
                touchDownX = x;
                touchDownY = y;
                touchMoved = false;
                longPressTriggered = false;
                if (apps.isEmpty()) {
                    touchDownIndex = emptyBtnRect.contains(x, y) ? -2 : -1;
                } else {
                    touchDownIndex = hitTest(x, y);
                    if (touchDownIndex >= 0) {
                        setSelectedIndex(touchDownIndex, true);
                        removeCallbacks(longPressRunnable);
                        postDelayed(longPressRunnable, longPressTimeoutMs);
                    }
                }
                return true;

            case MotionEvent.ACTION_MOVE:
                float dx = x - touchDownX;
                float dy = y - touchDownY;
                if (dx * dx + dy * dy > touchSlopSq) {
                    touchMoved = true;
                    removeCallbacks(longPressRunnable);
                }
                return true;

            case MotionEvent.ACTION_UP:
                removeCallbacks(longPressRunnable);
                if (!touchMoved && !longPressTriggered && listener != null) {
                    if (touchDownIndex == -2 && emptyBtnRect.contains(x, y)) {
                        listener.onShowHiddenApps();
                    } else if (touchDownIndex >= 0 && touchDownIndex < apps.size() && hitTest(x, y) == touchDownIndex) {
                        listener.onAppLaunched(apps.get(touchDownIndex));
                    }
                }
                touchDownIndex = -1;
                longPressTriggered = false;
                return true;

            case MotionEvent.ACTION_CANCEL:
                removeCallbacks(longPressRunnable);
                touchDownIndex = -1;
                longPressTriggered = false;
                return true;
        }
        return super.onTouchEvent(event);
    }
}
