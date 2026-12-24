package com.ahheng.latt2d.demo.util.android;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Debug;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Locale;

// 应用内悬浮内存监控:小球/折线面板两种形态,位置跨页面保留,拖动时不走布局
public final class MemoryOverlay {

    private static final long SAMPLE_MS = 1000;
    private static final int HISTORY = 60;
    private static final float BALL_DP = 25.6f * 1.3f * 1.1f;
    private static final float PANEL_W_DP = 236f;
    private static final float PANEL_H_DP = 208f;
    private static final int SNAP_MS = 160;

    private static final Handler mainHandler = new Handler(Looper.getMainLooper());
    private static Handler samplerHandler;
    private static boolean installed;
    private static volatile boolean sampling;
    private static volatile int sampleToken;
    private static Runnable sampleTask;

    private static Activity owner;
    private static OverlayView view;
    private static FrameLayout.LayoutParams lp;
    private static int x, y;
    private static boolean positioned;
    private static boolean expanded;
    private static boolean snapRight = true;
    private static ValueAnimator snapAnimator;

    private static final float[] pssHist = new float[HISTORY];
    private static final float[] javaHist = new float[HISTORY];
    private static int histHead; // 最旧样本下标(环形)
    private static int histLen;
    private static float javaPercent;
    private static String pssText = "PSS --";
    private static String javaText = "Java --";
    private static String nativeText = "Native --";
    private static String percentText = "0%";

    private MemoryOverlay() {
    }

    public static void install(@NonNull Application app) {
        if (installed) {
            return;
        }
        installed = true;
        var thread = new HandlerThread("memory-overlay-sampler");
        thread.start();
        samplerHandler = new Handler(thread.getLooper());
        app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override
            public void onActivityCreated(@NonNull Activity activity, @Nullable Bundle savedInstanceState) {
            }

            @Override
            public void onActivityStarted(@NonNull Activity activity) {
            }

            @Override
            public void onActivityResumed(@NonNull Activity activity) {
                attach(activity);
            }

            @Override
            public void onActivityPaused(@NonNull Activity activity) {
                if (owner == activity) {
                    detach();
                }
            }

            @Override
            public void onActivityStopped(@NonNull Activity activity) {
            }

            @Override
            public void onActivitySaveInstanceState(@NonNull Activity activity, @NonNull Bundle outState) {
            }

            @Override
            public void onActivityDestroyed(@NonNull Activity activity) {
                if (owner == activity) {
                    detach();
                }
            }
        });
    }

    private static void attach(Activity activity) {
        if (owner == activity) {
            startSampling();
            return;
        }
        detach();
        owner = activity;
        if (view == null || (expanded != (view instanceof PanelView))) {
            view = buildView(activity.getApplicationContext());
        }
        addCurrent(activity);
        startSampling();
    }

    private static void detach() {
        cancelSnap();
        stopSampling();
        if (view != null) {
            var parent = (ViewGroup) view.getParent();
            if (parent != null) {
                parent.removeView(view);
            }
        }
        owner = null;
    }

    private static OverlayView buildView(Context context) {
        return expanded ? new PanelView(context) : new BallView(context);
    }

    private static void addCurrent(Activity activity) {
        if (view == null) {
            return;
        }
        var parent = (ViewGroup) view.getParent();
        if (parent != null) {
            parent.removeView(view);
        }
        var context = owner.getApplicationContext();
        lp = new FrameLayout.LayoutParams(
            dp(context, view instanceof BallView ? BALL_DP : PANEL_W_DP),
            dp(context, view instanceof BallView ? BALL_DP : PANEL_H_DP));
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.leftMargin = x;
        lp.topMargin = y;
        view.setTranslationX(0f);
        view.setTranslationY(0f);
        activity.addContentView(view, lp);
        view.post(MemoryOverlay::place);
    }

    private static void expand() {
        setExpanded(true);
    }

    private static void collapse() {
        setExpanded(false);
    }

    private static void setExpanded(boolean value) {
        if (expanded == value) {
            return;
        }
        expanded = value;
        if (owner == null) {
            view = null;
            return;
        }
        cancelSnap();
        var parent = view == null ? null : (ViewGroup) view.getParent();
        int parentW = parent == null ? 0 : parent.getWidth();
        int parentH = parent == null ? 0 : parent.getHeight();
        if (!value && view instanceof PanelView) {
            if (parentW > 0) {
                snapRight = (x + view.getWidth() / 2f) >= parentW / 2f;
            }
        }
        if (view != null && parent != null) {
            parent.removeView(view);
        }
        view = buildView(owner.getApplicationContext());
        if (parentW > 0 && parentH > 0) {
            var context = owner.getApplicationContext();
            int vw = dp(context, view instanceof BallView ? BALL_DP : PANEL_W_DP);
            int vh = dp(context, view instanceof BallView ? BALL_DP : PANEL_H_DP);
            x = snapRight ? Math.max(0, parentW - vw) : 0;
            y = clamp(y, 0, Math.max(0, parentH - vh));
            positioned = true;
        }
        addCurrent(owner);
    }

    private static void startSampling() {
        if (samplerHandler == null) {
            return;
        }
        if (sampleTask != null) {
            samplerHandler.removeCallbacks(sampleTask);
        }
        sampling = true;
        final int token = ++sampleToken;
        sampleTask = new Runnable() {
            @Override
            public void run() {
                if (!sampling || token != sampleToken) {
                    return;
                }
                var info = new Debug.MemoryInfo();
                Debug.getMemoryInfo(info);
                var rt = Runtime.getRuntime();
                float pss = info.getTotalPss() / 1024f;
                float javaUsed = (rt.totalMemory() - rt.freeMemory()) / 1048576f;
                float javaMax = rt.maxMemory() / 1048576f;
                float nativeUsed = Debug.getNativeHeapAllocatedSize() / 1048576f;
                mainHandler.post(() -> {
                    if (token == sampleToken) {
                        publish(pss, javaUsed, javaMax, nativeUsed);
                    }
                });
                if (sampling && token == sampleToken) {
                    samplerHandler.postDelayed(this, SAMPLE_MS);
                }
            }
        };
        samplerHandler.post(sampleTask);
    }

    private static void stopSampling() {
        sampling = false;
        sampleToken++;
        if (samplerHandler != null && sampleTask != null) {
            samplerHandler.removeCallbacks(sampleTask);
        }
        sampleTask = null;
    }

    private static void publish(float pss, float javaUsed, float javaMax, float nativeUsed) {
        javaPercent = javaMax > 0f
            ? Math.max(0f, Math.min(100f, javaUsed / javaMax * 100f)) : 0f;
        pssText = String.format(Locale.US, "PSS %.1f MB", pss);
        javaText = String.format(Locale.US, "Java %.1f/%.0f MB  %.0f%%", javaUsed, javaMax, javaPercent);
        nativeText = String.format(Locale.US, "Native %.1f MB", nativeUsed);
        percentText = String.format(Locale.US, "%.0f%%", javaPercent);
        int tail = (histHead + histLen) % HISTORY;
        pssHist[tail] = pss;
        javaHist[tail] = javaUsed;
        if (histLen < HISTORY) {
            histLen++;
        } else {
            histHead = (histHead + 1) % HISTORY;
        }
        if (view != null) {
            view.invalidate();
        }
    }

    private static void place() {
        if (view == null) {
            return;
        }
        var parent = (ViewGroup) view.getParent();
        if (parent == null) {
            return;
        }
        if (parent.getWidth() == 0 || parent.getHeight() == 0
            || view.getWidth() == 0 || view.getHeight() == 0) {
            view.post(MemoryOverlay::place);
            return;
        }
        int maxX = Math.max(0, parent.getWidth() - view.getWidth());
        int maxY = Math.max(0, parent.getHeight() - view.getHeight());
        if (!positioned) {
            x = view instanceof BallView
                ? Math.max(0, parent.getWidth() - view.getWidth())
                : Math.max(0, parent.getWidth() - view.getWidth() - dp(view.getContext(), 16));
            y = Math.max(0, (parent.getHeight() - view.getHeight()) / 2);
            positioned = true;
        }
        if (view instanceof BallView) {
            x = snapRight ? maxX : 0;
        }
        x = clamp(x, 0, maxX);
        y = clamp(y, 0, maxY);
        applyPosition();
    }

    private static void settle(View v) {
        if (v instanceof BallView) {
            snapBallToSide(v);
        } else {
            applyPosition();
        }
    }

    private static void snapBallToSide(View v) {
        var parent = (ViewGroup) v.getParent();
        if (parent == null) {
            return;
        }
        snapRight = (x + v.getWidth() / 2f) >= parent.getWidth() / 2f;
        int targetX = snapRight ? Math.max(0, parent.getWidth() - v.getWidth()) : 0;
        int targetY = clamp(y, 0, Math.max(0, parent.getHeight() - v.getHeight()));
        cancelSnap();
        if (x == targetX && y == targetY) {
            applyPosition();
            return;
        }
        if (!(v.getLayoutParams() instanceof FrameLayout.LayoutParams)) {
            x = targetX;
            y = targetY;
            applyPosition();
            return;
        }
        var flp = (FrameLayout.LayoutParams) v.getLayoutParams();
        int baseLeft = flp.leftMargin;
        int baseTop = flp.topMargin;
        int startX = x;
        int startY = y;
        var anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(SNAP_MS);
        anim.setInterpolator(new DecelerateInterpolator());
        anim.addUpdateListener(a -> {
            float f = (float) a.getAnimatedValue();
            x = Math.round(startX + (targetX - startX) * f);
            y = Math.round(startY + (targetY - startY) * f);
            v.setTranslationX(x - baseLeft);
            v.setTranslationY(y - baseTop);
        });
        anim.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (snapAnimator == anim) {
                    snapAnimator = null;
                    applyPosition();
                }
            }
        });
        snapAnimator = anim;
        anim.start();
    }

    private static void cancelSnap() {
        if (snapAnimator == null) {
            return;
        }
        var anim = snapAnimator;
        snapAnimator = null;
        anim.cancel();
        applyPosition();
    }

    private static void applyPosition() {
        if (lp == null || view == null) {
            return;
        }
        lp.leftMargin = x;
        lp.topMargin = y;
        view.setLayoutParams(lp);
        view.setTranslationX(0f);
        view.setTranslationY(0f);
    }

    private static void dragOverlay(View v, int nx, int ny) {
        var parent = (ViewGroup) v.getParent();
        if (parent == null) {
            return;
        }
        int maxX = Math.max(0, parent.getWidth() - v.getWidth());
        int maxY = Math.max(0, parent.getHeight() - v.getHeight());
        x = clamp(nx, 0, maxX);
        y = clamp(ny, 0, maxY);
        var params = v.getLayoutParams();
        if (params instanceof FrameLayout.LayoutParams) {
            var flp = (FrameLayout.LayoutParams) params;
            v.setTranslationX(x - flp.leftMargin);
            v.setTranslationY(y - flp.topMargin);
        }
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static int dp(Context context, float dp) {
        return (int) (TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp,
            context.getResources().getDisplayMetrics()) + 0.5f);
    }

    // 两种形态共用的拖动和点击判定
    private abstract static class OverlayView extends View {

        private final int slop;
        private float downRawX, downRawY;
        private int downX, downY;
        private boolean down;
        private boolean moved;

        OverlayView(Context context) {
            super(context);
            slop = ViewConfiguration.get(context).getScaledTouchSlop();
            setClickable(true);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    cancelSnap();
                    down = true;
                    moved = false;
                    downRawX = event.getRawX();
                    downRawY = event.getRawY();
                    downX = x;
                    downY = y;
                    var parent = getParent();
                    if (parent != null) {
                        parent.requestDisallowInterceptTouchEvent(true);
                    }
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (!down) {
                        return true;
                    }
                    float rawDx = event.getRawX() - downRawX;
                    float rawDy = event.getRawY() - downRawY;
                    if (!moved) {
                        if (Math.abs(rawDx) <= slop && Math.abs(rawDy) <= slop) {
                            return true;
                        }
                        moved = true;
                    }
                    dragOverlay(this, downX + Math.round(rawDx), downY + Math.round(rawDy));
                    return true;
                case MotionEvent.ACTION_UP:
                    if (!down) {
                        return true;
                    }
                    down = false;
                    var upParent = getParent();
                    if (upParent != null) {
                        upParent.requestDisallowInterceptTouchEvent(false);
                    }
                    if (moved) {
                        settle(this);
                    } else {
                        onTap(event.getX(), event.getY());
                    }
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    down = false;
                    var cancelParent = getParent();
                    if (cancelParent != null) {
                        cancelParent.requestDisallowInterceptTouchEvent(false);
                    }
                    if (moved) {
                        settle(this);
                    }
                    return true;
                default:
                    return false;
            }
        }

        protected abstract void onTap(float localX, float localY);
    }

    private static final class BallView extends OverlayView {

        private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        BallView(Context context) {
            super(context);
            bgPaint.setColor(0xE6111318);
            ringPaint.setStyle(Paint.Style.STROKE);
            ringPaint.setStrokeCap(Paint.Cap.ROUND);
            textPaint.setColor(0xFFFFFFFF);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTypeface(Typeface.DEFAULT_BOLD);
            textPaint.setTextSize(dp(context, 5.6f * 1.3f));
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int size = dp(getContext(), BALL_DP);
            setMeasuredDimension(resolveSize(size, widthMeasureSpec),
                resolveSize(size, heightMeasureSpec));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float size = Math.min(getWidth(), getHeight());
            float cx = getWidth() / 2f;
            float cy = getHeight() / 2f;
            float stroke = dp(getContext(), 2.4f * 1.3f);
            float outer = size / 2f - dp(getContext(), 0.8f * 1.3f);
            canvas.drawCircle(cx, cy, outer, bgPaint);
            float radius = outer - stroke / 2f;
            ringPaint.setStrokeWidth(stroke);
            ringPaint.setColor(0x33FFFFFF);
            canvas.drawCircle(cx, cy, radius, ringPaint);
            ringPaint.setColor(0xFFFFB74D);
            canvas.drawArc(cx - radius, cy - radius, cx + radius, cy + radius,
                -90f, 360f * javaPercent / 100f, false, ringPaint);
            var fm = textPaint.getFontMetrics();
            float baseline = cy - (fm.ascent + fm.descent) / 2f;
            canvas.drawText(percentText, cx, baseline, textPaint);
        }

        @Override
        protected void onTap(float localX, float localY) {
            expand();
        }
    }

    private static final class PanelView extends OverlayView {

        private final Paint titlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint valuePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint hintPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pssPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint javaPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint legendPssPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint legendJavaPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint legendSquarePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint axisPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint closeBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint crossPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        PanelView(Context context) {
            super(context);
            var bg = new GradientDrawable();
            bg.setColor(0xE6111318);
            bg.setCornerRadius(dp(context, 14));
            bg.setStroke(dp(context, 1), 0x33FFFFFF);
            setBackground(bg);
            setElevation(dp(context, 6));

            titlePaint.setColor(0xFFECEFF1);
            titlePaint.setTextSize(dp(context, 12));
            titlePaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));

            valuePaint.setColor(0xFFFFFFFF);
            valuePaint.setTextSize(dp(context, 12));
            valuePaint.setTypeface(Typeface.MONOSPACE);

            hintPaint.setColor(0xFF90A4AE);
            hintPaint.setTextSize(dp(context, 10));

            pssPaint.setStyle(Paint.Style.STROKE);
            pssPaint.setStrokeWidth(dp(context, 1.6f));
            pssPaint.setStrokeCap(Paint.Cap.ROUND);
            pssPaint.setStrokeJoin(Paint.Join.ROUND);
            pssPaint.setColor(0xFF4FC3F7);

            javaPaint.setStyle(Paint.Style.STROKE);
            javaPaint.setStrokeWidth(dp(context, 1.6f));
            javaPaint.setStrokeCap(Paint.Cap.ROUND);
            javaPaint.setStrokeJoin(Paint.Join.ROUND);
            javaPaint.setColor(0xFFFFB74D);

            legendPssPaint.setColor(0xFF4FC3F7);
            legendPssPaint.setTextSize(dp(context, 9));
            legendJavaPaint.setColor(0xFFFFB74D);
            legendJavaPaint.setTextSize(dp(context, 9));

            gridPaint.setColor(0x22FFFFFF);
            gridPaint.setStrokeWidth(dp(context, 0.8f));

            axisPaint.setColor(0xFF78909C);
            axisPaint.setTextSize(dp(context, 8));
            axisPaint.setTextAlign(Paint.Align.RIGHT);

            closeBgPaint.setColor(0x22FFFFFF);
            crossPaint.setColor(0xFFECEFF1);
            crossPaint.setStrokeWidth(dp(context, 1.6f));
            crossPaint.setStrokeCap(Paint.Cap.ROUND);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            setMeasuredDimension(resolveSize(dp(getContext(), PANEL_W_DP), widthMeasureSpec),
                resolveSize(dp(getContext(), PANEL_H_DP), heightMeasureSpec));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            float pad = dp(getContext(), 12);

            float titleBase = pad + titlePaint.getTextSize();
            canvas.drawText("内存监控", pad, titleBase, titlePaint);

            float closeR = dp(getContext(), 10);
            float closeCx = w - pad - closeR;
            float closeCy = pad + closeR;
            canvas.drawCircle(closeCx, closeCy, closeR, closeBgPaint);
            float cross = dp(getContext(), 3.5f);
            canvas.drawLine(closeCx - cross, closeCy - cross, closeCx + cross, closeCy + cross, crossPaint);
            canvas.drawLine(closeCx - cross, closeCy + cross, closeCx + cross, closeCy - cross, crossPaint);

            float lineH = dp(getContext(), 19);
            float valueBase = titleBase + dp(getContext(), 22);
            canvas.drawText(pssText, pad, valueBase, valuePaint);
            canvas.drawText(javaText, pad, valueBase + lineH, valuePaint);
            canvas.drawText(nativeText, pad, valueBase + lineH * 2, valuePaint);

            float chartLabelBase = valueBase + lineH * 2 + dp(getContext(), 18);
            canvas.drawText("最近 60 秒", pad, chartLabelBase, hintPaint);
            drawLegend(canvas, w - pad, chartLabelBase);

            float chartLeft = pad + dp(getContext(), 30);
            float chartRight = w - pad;
            float chartTop = chartLabelBase + dp(getContext(), 10);
            float chartBottom = h - pad;
            float max = 0f;
            for (int i = 0; i < histLen; i++) {
                int index = (histHead + i) % HISTORY;
                max = Math.max(max, Math.max(pssHist[index], javaHist[index]));
            }
            float top = niceTop(max * 1.1f);
            float axisText = axisPaint.getTextSize();
            for (int i = 0; i < 3; i++) {
                float gy = chartTop + (chartBottom - chartTop) * i / 2f;
                canvas.drawLine(chartLeft, gy, chartRight, gy, gridPaint);
                canvas.drawText(axisLabel(top * (2 - i) / 2f),
                    chartLeft - dp(getContext(), 4), gy + axisText * 0.35f, axisPaint);
            }
            if (histLen == 0) {
                return;
            }
            drawSeries(canvas, pssHist, chartLeft, chartTop, chartRight, chartBottom, top, pssPaint);
            drawSeries(canvas, javaHist, chartLeft, chartTop, chartRight, chartBottom, top, javaPaint);
        }

        private static float niceTop(float value) {
            if (value <= 0f) {
                return 1f;
            }
            float exp = (float) Math.floor(Math.log10(value));
            float base = (float) Math.pow(10, exp);
            float f = value / base;
            float nice;
            if (f <= 1f) {
                nice = 1f;
            } else if (f <= 1.2f) {
                nice = 1.2f;
            } else if (f <= 1.5f) {
                nice = 1.5f;
            } else if (f <= 2f) {
                nice = 2f;
            } else if (f <= 2.5f) {
                nice = 2.5f;
            } else if (f <= 3f) {
                nice = 3f;
            } else if (f <= 4f) {
                nice = 4f;
            } else if (f <= 5f) {
                nice = 5f;
            } else if (f <= 6f) {
                nice = 6f;
            } else if (f <= 8f) {
                nice = 8f;
            } else {
                nice = 10f;
            }
            return nice * base;
        }

        private static String axisLabel(float value) {
            if (Math.abs(value) < 0.05f) {
                return "0";
            }
            return value >= 10f
                ? String.format(Locale.US, "%.0f", value)
                : String.format(Locale.US, "%.1f", value);
        }

        private void drawLegend(Canvas canvas, float right, float baseline) {
            float gap = dp(getContext(), 3);
            float itemGap = dp(getContext(), 10);
            float pssW = legendPssPaint.measureText("PSS");
            float javaW = legendJavaPaint.measureText("Java");
            var fm = legendPssPaint.getFontMetrics();
            float square = fm.descent - fm.ascent;
            float total = square + gap + pssW + itemGap + square + gap + javaW;
            float x = right - total;
            x = drawLegendItem(canvas, x, baseline, square, fm, "PSS", legendPssPaint, 0xFF4FC3F7) + itemGap;
            drawLegendItem(canvas, x, baseline, square, fm, "Java", legendJavaPaint, 0xFFFFB74D);
        }

        private float drawLegendItem(Canvas canvas, float x, float baseline, float square,
                                     Paint.FontMetrics fm, String text, Paint textPaint, int color) {
            legendSquarePaint.setColor(color);
            canvas.drawRect(x, baseline + fm.ascent, x + square, baseline + fm.ascent + square, legendSquarePaint);
            float textX = x + square + dp(getContext(), 3);
            canvas.drawText(text, textX, baseline, textPaint);
            return textX + textPaint.measureText(text);
        }

        private void drawSeries(Canvas canvas, float[] data, float left, float top,
                                float right, float bottom, float max, Paint paint) {
            if (histLen == 1) {
                float y = bottom - Math.max(0f, Math.min(1f, data[histHead] / max)) * (bottom - top);
                canvas.drawCircle(left, y, dp(getContext(), 2), paint);
                return;
            }
            float step = (right - left) / (HISTORY - 1);
            float prevX = 0f;
            float prevY = 0f;
            for (int i = 0; i < histLen; i++) {
                float x = left + i * step;
                float y = bottom - Math.max(0f, Math.min(1f, data[(histHead + i) % HISTORY] / max)) * (bottom - top);
                if (i > 0) {
                    canvas.drawLine(prevX, prevY, x, y, paint);
                }
                prevX = x;
                prevY = y;
            }
        }

        @Override
        protected void onTap(float localX, float localY) {
            float pad = dp(getContext(), 12);
            float closeR = dp(getContext(), 10);
            float cx = getWidth() - pad - closeR;
            float cy = pad + closeR;
            float dx = localX - cx;
            float dy = localY - cy;
            float hit = dp(getContext(), 16);
            if (dx * dx + dy * dy <= hit * hit) {
                collapse();
            }
        }
    }

}
