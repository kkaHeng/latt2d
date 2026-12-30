/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d.service.impl;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.Choreographer;
import android.view.MotionEvent;
import android.view.ViewConfiguration;

import com.ahheng.latt2d.LayoutModel;
import com.ahheng.latt2d.service.DebugPanel;
import com.ahheng.latt2d.service.DyingHolderManager;
import com.ahheng.latt2d.service.HolderManager;
import com.ahheng.latt2d.service.LayoutEngine;
import com.ahheng.latt2d.service.PrefetchHolderManager;
import com.ahheng.latt2d.service.Scheduler;
import com.ahheng.latt2d.service.ServiceManager;
import com.ahheng.latt2d.service.impl.BaseService;

import java.util.Arrays;
import java.util.Locale;

// 调试面板
// 悬浮球/面板两种形态,位置和拖动自理,触摸由渲染端优先分发;帧率与折线每秒结算,数值文本 80ms 实时刷新
public class LattDebugPanel extends BaseService implements DebugPanel, Choreographer.FrameCallback {

    private static final int HISTORY = 30; // 最近 30 秒
    private static final long SAMPLE_NS = 1_000_000_000L; // 采样间隔
    private static final long TEXT_REFRESH_NS = 80_000_000L; // 数值文本刷新间隔(约12.5次/秒)
    private static final int MAX_SLOTS = 32; // 对齐槽位上限
    private static final float BALL_DP = 43.2f; // 悬浮球直径
    private static final float PANEL_MIN_W_DP = 260f; // 面板最小宽度(左右两张折线图)
    private static final float CHART_H_DP = 68f; // 折线图高度
    private static final long SNAP_NS = 160_000_000L; // 悬浮球贴边动画时长

    private final Choreographer choreographer; // 帧回调驱动器
    private final float density; // 屏幕密度
    private final float padding; // 面板内边距
    private final float radius; // 面板圆角
    private final float ballSize; // 悬浮球尺寸
    private final float chartHeight; // 折线图高度
    private final int touchSlop; // 拖动判定阈值
    private float theoryFps; // 理论帧率(按单帧成本折算)

    private final Paint bgPaint; // 背景
    private final Paint bgStrokePaint; // 背景描边
    private final Paint titlePaint; // 标题
    private final Paint textPaint; // 正文
    private final Paint hintPaint; // 提示/图例
    private final Paint framePaint; // 视窗窗框
    private final Paint chartActualPaint; // 实际帧率折线
    private final Paint chartTheoryPaint; // 理论帧率折线
    private final Paint chartGridPaint; // 图表网格
    private final Paint axisPaint; // 图表刻度
    private final Paint legendActualPaint; // 实际图表标签
    private final Paint legendTheoryPaint; // 理论图表标签
    private final Paint closeBgPaint; // 切换按钮底色
    private final Paint closePaint; // 切换按钮叉号
    private final Paint ballBgPaint; // 悬浮球背景
    private final Paint ballStrokePaint; // 悬浮球描边
    private final Paint ballTextPaint; // 悬浮球帧率数字
    private final Paint ballLabelPaint; // 悬浮球 FPS 标签

    private boolean started; // 是否启用
    private boolean scheduled; // 帧回调是否已挂载
    private boolean expanded; // 面板模式;默认悬浮球
    private boolean positioned; // 是否已有位置
    private boolean dirty = true; // 文本/尺寸缓存是否失效
    private Runnable redraw; // 重绘动作

    private long windowStart; // 统计窗口起点
    private long textRefreshTime; // 上次数值文本刷新时间
    private int frameCount; // 窗口内帧计数
    private int fps; // 帧率快照
    private final float[] fpsHistory = new float[HISTORY]; // 最近30秒实际帧率
    private final float[] theoryHistory = new float[HISTORY]; // 最近30秒理论帧率
    private int fpsHistoryHead; // 最旧样本下标(环形)
    private int fpsHistoryCount; // 历史样本数(两条同拍落位)

    private long prepStart; // 事务计时起点
    private long prepLast; // 最近一次准备耗时
    private long prepSum; // 窗口内准备耗时合计
    private long prepMax; // 窗口内准备耗时峰值
    private int prepCount; // 窗口内准备次数
    private long prepLastShown; // 最近一次准备耗时快照
    private long prepAvg; // 准备均值快照
    private long prepMaxShown; // 准备峰值快照

    private long drawStart; // 绘制计时起点
    private long drawLast; // 最近一次绘制耗时
    private long drawSum; // 窗口内绘制耗时合计
    private long drawMax; // 窗口内绘制耗时峰值
    private int drawCount; // 窗口内绘制次数
    private long drawLastShown; // 最近一次绘制耗时快照
    private long drawAvg; // 绘制均值快照
    private long drawMaxShown; // 绘制峰值快照

    private final String[] lines = new String[8]; // 文本行缓存
    private int lineCount; // 有效行数
    private int slot; // 当次刷新的对齐槽位游标
    private final int[] widths = new int[MAX_SLOTS]; // 位宽缓存

    private float panelWidth; // 面板宽
    private float panelHeight; // 面板高
    private int viewWidth; // View 宽
    private int viewHeight; // View 高
    private int x; // 当前位置
    private int y; // 当前位置

    private int activePointerId = -1; // 当前拖动指针
    private boolean moved; // 是否拖动过
    private boolean snapping; // 悬浮球贴边动画中
    private int snapFromX; // 贴边起点
    private int snapToX; // 贴边终点
    private long snapStartNs; // 贴边起点时间
    private int downX; // 按下时左上角 X
    private int downY; // 按下时左上角 Y
    private float downRawX; // 按下时原始 X
    private float downRawY; // 按下时原始 Y

    public LattDebugPanel(Context context) {
        density = context.getResources().getDisplayMetrics().density;
        choreographer = Choreographer.getInstance();
        padding = 12 * density;
        radius = 14 * density;
        ballSize = BALL_DP * density;
        chartHeight = CHART_H_DP * density;
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();

        bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        bgPaint.setColor(0xE6111318);
        bgStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        bgStrokePaint.setStyle(Paint.Style.STROKE);
        bgStrokePaint.setColor(0x33FFFFFF);
        bgStrokePaint.setStrokeWidth(Math.max(1f, density));
        titlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        titlePaint.setColor(0xFFECEFF1);
        titlePaint.setTextSize(12 * density);
        titlePaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        textPaint.setColor(0xFFFFFFFF);
        textPaint.setTextSize(10 * density);
        hintPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        hintPaint.setColor(0xFF90A4AE);
        hintPaint.setTextSize(9 * density);
        framePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        framePaint.setColor(0xFF4FC3F7);
        framePaint.setStyle(Paint.Style.STROKE);
        framePaint.setStrokeWidth(Math.max(1f, density));

        chartActualPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        chartActualPaint.setStyle(Paint.Style.STROKE);
        chartActualPaint.setStrokeWidth(1.6f * density);
        chartActualPaint.setStrokeCap(Paint.Cap.ROUND);
        chartActualPaint.setStrokeJoin(Paint.Join.ROUND);
        chartActualPaint.setColor(0xFF4FC3F7);
        chartTheoryPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        chartTheoryPaint.setStyle(Paint.Style.STROKE);
        chartTheoryPaint.setStrokeWidth(1.6f * density);
        chartTheoryPaint.setStrokeCap(Paint.Cap.ROUND);
        chartTheoryPaint.setStrokeJoin(Paint.Join.ROUND);
        chartTheoryPaint.setColor(0xFFFFB74D);
        chartGridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        chartGridPaint.setColor(0x22FFFFFF);
        chartGridPaint.setStrokeWidth(0.8f * density);
        axisPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        axisPaint.setColor(0xFF78909C);
        axisPaint.setTextSize(8 * density);
        axisPaint.setTextAlign(Paint.Align.RIGHT);
        legendActualPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        legendActualPaint.setColor(0xFF4FC3F7);
        legendActualPaint.setTextSize(9 * density);
        legendTheoryPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        legendTheoryPaint.setColor(0xFFFFB74D);
        legendTheoryPaint.setTextSize(9 * density);
        closeBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        closeBgPaint.setColor(0x22FFFFFF);
        closePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        closePaint.setColor(0xFFECEFF1);
        closePaint.setStrokeWidth(1.6f * density);
        closePaint.setStrokeCap(Paint.Cap.ROUND);

        ballBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        ballBgPaint.setColor(0xE6111318);
        ballStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        ballStrokePaint.setStyle(Paint.Style.STROKE);
        ballStrokePaint.setColor(0x33FFFFFF);
        ballStrokePaint.setStrokeWidth(Math.max(1f, density));
        ballTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        ballTextPaint.setColor(0xFFFFFFFF);
        ballTextPaint.setTextAlign(Paint.Align.CENTER);
        ballTextPaint.setTextSize(13 * density);
        ballLabelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        ballLabelPaint.setColor(0xFF90A4AE);
        ballLabelPaint.setTextAlign(Paint.Align.CENTER);
        ballLabelPaint.setTextSize(6.5f * density);

        resetPanelSize();
    }

    // 重置面板尺寸与对齐槽位宽度(View 尺寸变化时重新按当前内容计算)
    private void resetPanelSize() {
        panelWidth = PANEL_MIN_W_DP * density;
        panelHeight = 220 * density;
        Arrays.fill(widths, 0);
        dirty = true;
    }

    // 记录一次准备耗时(由渲染端在最外层事务收尾时调用)
    public void notePrepTime(long nanos) {
        prepLast = nanos;
        prepSum += nanos;
        prepCount++;
        if (nanos > prepMax) prepMax = nanos;
    }

    // 设置重绘动作(渲染端提供,数据结算或动画需要时调用)
    @Override
    public void setRedrawAction(Runnable action) {
        redraw = action;
    }

    // 触发下一帧重绘;动画在绘制入口里推进
    @Override
    public void postFrame() {
        if (started) {
            requestRedraw();
        }
    }

    // 启用调试面板
    @Override
    public void start() {
        if (started) return;
        started = true;
        windowStart = 0;
        textRefreshTime = 0;
        frameCount = 0;
        dirty = true;
        scheduleFrame();
    }

    // 关闭调试面板
    @Override
    public void end() {
        started = false;
        choreographer.removeFrameCallback(this);
        scheduled = false;
        activePointerId = -1;
        moved = false;
        snapping = false;
    }

    // 被服务管理器注销时清理宿主引用
    @Override
    public void onUnregisted(ServiceManager manager) {
        if (started) {
            started = false;
            choreographer.removeFrameCallback(this);
            scheduled = false;
        }
        activePointerId = -1;
        moved = false;
        snapping = false;
        redraw = null;
        super.onUnregisted(manager);
    }

    // 开始绘制计时
    @Override
    public void onPreDraw() {
        if (started) {
            drawStart = System.nanoTime();
        }
    }

    // 结束绘制计时并绘制面板
    @Override
    public void onPostDraw(Canvas canvas) {
        if (!started) return;
        if (drawStart != 0) {
            long span = System.nanoTime() - drawStart;
            drawLast = span;
            drawSum += span;
            drawCount++;
            if (span > drawMax) drawMax = span;
            drawStart = 0;
        }
        tick(System.nanoTime());
        Scheduler scheduler = getService(Scheduler.KEY);
        if (scheduler != null) {
            viewWidth = scheduler.getViewWidth();
            viewHeight = scheduler.getViewHeight();
        }
        if (expanded && dirty) {
            refreshPanel();
        }
        if (snapping) {
            stepSnap();
        }
        ensurePosition(viewWidth, viewHeight);
        drawWindowFrame(canvas, scheduler);
        if (expanded) {
            drawPanel(canvas);
        } else {
            drawBall(canvas);
        }
    }

    // 帧回调:帧计数,窗口结算或文本刷新到点则请求重绘
    @Override
    public void doFrame(long frameTimeNanos) {
        scheduled = false;
        if (!started) return;
        frameCount++;
        boolean updated = tick(frameTimeNanos);
        if (expanded && frameTimeNanos - textRefreshTime >= TEXT_REFRESH_NS) {
            textRefreshTime = frameTimeNanos;
            dirty = true;
            updated = true;
        }
        scheduleFrame();
        if (updated) {
            requestRedraw();
        }
    }

    // 挂载帧回调(已在帧队列中则跳过)
    private void scheduleFrame() {
        if (!started || scheduled) return;
        scheduled = true;
        choreographer.postFrameCallback(this);
    }

    // 统计窗口结算(每秒一次,环形写入最近30秒)
    private boolean tick(long now) {
        if (windowStart == 0) {
            windowStart = now;
            return false;
        }
        long elapsed = now - windowStart;
        if (elapsed < SAMPLE_NS) return false;
        fps = (int) (frameCount * 1_000_000_000L / elapsed);
        if (prepCount > 0) {
            prepLastShown = prepLast;
            prepAvg = prepSum / prepCount;
            prepMaxShown = prepMax;
            prepSum = 0;
            prepCount = 0;
            prepMax = 0;
        }
        if (drawCount > 0) {
            drawLastShown = drawLast;
            drawAvg = drawSum / drawCount;
            drawMaxShown = drawMax;
            drawSum = 0;
            drawCount = 0;
            drawMax = 0;
            // 理论帧率 = 1秒 / 单帧成本(准备均值 + 绘制均值)
            long frameCost = prepAvg + drawAvg;
            if (frameCost > 0) {
                theoryFps = 1_000_000_000f / frameCost;
            }
        }
        // 两条历史同拍环形写入
        int tail = (fpsHistoryHead + fpsHistoryCount) % HISTORY;
        fpsHistory[tail] = fps;
        theoryHistory[tail] = theoryFps;
        if (fpsHistoryCount < HISTORY) {
            fpsHistoryCount++;
        } else {
            fpsHistoryHead = (fpsHistoryHead + 1) % HISTORY;
        }
        frameCount = 0;
        windowStart = now;
        dirty = true;
        return true;
    }

    // 每帧只数帧回调,不强制整张 View 重绘;数据窗口到期或动画需要时才请求重画
    private void requestRedraw() {
        if (redraw != null) {
            redraw.run();
        }
    }

    // 刷新文本和面板尺寸(只在数据窗口到期、展开时做)
    private void refreshPanel() {
        HolderManager hm = getService(HolderManager.KEY);
        DyingHolderManager dhm = getService(DyingHolderManager.KEY);
        PrefetchHolderManager phm = getService(PrefetchHolderManager.KEY);
        LayoutEngine le = getService(LayoutEngine.KEY);
        Scheduler scheduler = getService(Scheduler.KEY);
        if (hm == null || scheduler == null) {
            dirty = false;
            return;
        }
        LayoutModel model = le != null ? le.getLayoutModel() : null;

        slot = 0;
        lineCount = 0;
        lines[lineCount++] = "帧率 " + num(fps) + " 理论帧率 " + num(Math.round(theoryFps)) + " Hz";
        lines[lineCount++] = "准备 最近 " + alignText(ms(prepLast)) + " 均值 " + alignText(ms(prepAvg)) + " 峰值 " + alignText(ms(prepMaxShown));
        lines[lineCount++] = "绘制 最近 " + alignText(ms(drawLastShown)) + " 均值 " + alignText(ms(drawAvg)) + " 峰值 " + alignText(ms(drawMaxShown));
        lines[lineCount++] = "活跃 " + num(hm.getActiveCount()) + " 濒死 " + num(dhm != null ? dhm.getDyingCount() : 0)
                + " 预取 " + num(phm != null ? phm.getPrefetchCount() : 0) + " 回收 " + num(hm.getRecycledCount());
        lines[lineCount++] = "预取队列 " + num(phm != null ? phm.getPrefetchQueueSize() : 0)
                + " 峰值 " + num(phm != null ? phm.getPrefetchQueuePeak() : 0);
        if (model != null) {
            lines[lineCount++] = "视窗 [" + num(model.colStart) + ", " + num(model.rowStart) + "] ~ ["
                    + num(model.colEnd) + ", " + num(model.rowEnd) + "]";
            lines[lineCount++] = "偏移 [" + num((int) model.offsetX) + ", " + num((int) model.offsetY) + "]";
            lines[lineCount++] = "内容 " + num(model.contentWidth) + "px × " + num(model.contentHeight) + "px";
        }

        float textW = titlePaint.measureText("调试面板");
        for (int i = 0; i < lineCount; i++) {
            float tw = textPaint.measureText(lines[i]);
            if (tw > textW) textW = tw;
        }
        // max 语义只增不减,只有 View 尺寸变化时才重置
        panelWidth = Math.max(panelWidth, Math.max(PANEL_MIN_W_DP * density, textW + padding * 2));
        float titleH = titlePaint.getFontSpacing();
        float textH = textPaint.getFontSpacing();
        float hintH = hintPaint.getFontSpacing();
        float labelH = legendActualPaint.getFontMetrics().descent - legendActualPaint.getFontMetrics().ascent;
        float gap = density * 4;
        panelHeight = Math.max(panelHeight, padding * 2 + titleH + gap + lineCount * textH + gap + hintH + gap * 0.5f
                + labelH + density * 7 + chartHeight);
        dirty = false;
    }

    // 绘制视窗窗框
    private void drawWindowFrame(Canvas canvas, Scheduler scheduler) {
        if (scheduler == null) return;
        float fl = scheduler.getWindowLeft();
        float ft = scheduler.getWindowTop();
        canvas.drawRect(fl, ft, fl + scheduler.getWindowWidth(), ft + scheduler.getWindowHeight(), framePaint);
    }

    // 绘制面板
    private void drawPanel(Canvas canvas) {
        if (lineCount == 0) return;
        float left = x;
        float top = y;
        float right = left + panelWidth;
        float bottom = top + panelHeight;
        canvas.drawRoundRect(left, top, right, bottom, radius, radius, bgPaint);
        canvas.drawRoundRect(left, top, right, bottom, radius, radius, bgStrokePaint);

        float titleBase = top + padding - titlePaint.ascent();
        canvas.drawText("调试面板", left + padding, titleBase, titlePaint);
        drawCloseButton(canvas, left, top, right);

        float textH = textPaint.getFontSpacing();
        float titleH = titlePaint.getFontSpacing();
        float hintH = hintPaint.getFontSpacing();
        float gap = density * 4;
        float lineTop = top + padding + titleH + gap;
        for (int i = 0; i < lineCount; i++) {
            canvas.drawText(lines[i], left + padding, lineTop - textPaint.ascent(), textPaint);
            lineTop += textH;
        }

        float hintTop = lineTop + gap;
        canvas.drawText("最近 30 秒", left + padding, hintTop - hintPaint.ascent(), hintPaint);

        float chartTop = hintTop + hintH + gap * 0.5f;
        float chartBottom = bottom - padding;
        float midGap = 10 * density;
        float halfW = (right - left - padding * 2 - midGap) / 2f;
        drawChart(canvas, left + padding, chartTop, left + padding + halfW, chartBottom,
                fpsHistory, chartActualPaint, "实际", legendActualPaint);
        drawChart(canvas, right - padding - halfW, chartTop, right - padding, chartBottom,
                theoryHistory, chartTheoryPaint, "理论", legendTheoryPaint);
    }

    // 面板右上角的收起图标(整个面板任意点按都可切换)
    private void drawCloseButton(Canvas canvas, float left, float top, float right) {
        float closeR = 10 * density;
        float cx = right - padding - closeR;
        float cy = top + padding + closeR;
        canvas.drawCircle(cx, cy, closeR, closeBgPaint);
        float cross = 3.5f * density;
        canvas.drawLine(cx - cross, cy - cross, cx + cross, cy + cross, closePaint);
        canvas.drawLine(cx - cross, cy + cross, cx + cross, cy - cross, closePaint);
    }

    // 绘制悬浮球
    private void drawBall(Canvas canvas) {
        float size = ballSize;
        float cx = x + size / 2f;
        float cy = y + size / 2f;
        canvas.drawCircle(cx, cy, size / 2f, ballBgPaint);
        canvas.drawCircle(cx, cy, size / 2f, ballStrokePaint);
        String value = String.valueOf(fps);
        float numberBase = cy - (ballTextPaint.getFontMetrics().ascent
                + ballTextPaint.getFontMetrics().descent) / 2f - size * 0.06f;
        canvas.drawText(value, cx, numberBase, ballTextPaint);
        canvas.drawText("FPS", cx, cy + size * 0.22f, ballLabelPaint);
    }

    // 折算图表纵轴上限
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

    // 绘制单张折线图(左上角标签,网格刻度,纵轴按数据自动升降档)
    private void drawChart(Canvas canvas, float left, float top, float right, float bottom,
                           float[] data, Paint linePaint, String label, Paint labelPaint) {
        canvas.drawText(label, left, top - labelPaint.ascent(), labelPaint);
        float labelH = labelPaint.getFontMetrics().descent - labelPaint.getFontMetrics().ascent;
        float plotTop = top + labelH + density * 7;

        float max = 0f;
        for (int i = 0; i < fpsHistoryCount; i++) {
            float v = data[(fpsHistoryHead + i) % HISTORY];
            if (v > max) {
                max = v;
            }
        }
        max = niceTop(max * 1.1f);

        // 轴刻度最宽的一项决定绘图区左缘
        float axisText = axisPaint.getTextSize();
        float gutter = 0f;
        for (int i = 0; i < 3; i++) {
            float tw = axisPaint.measureText(axisLabel(max * (2 - i) / 2f));
            if (tw > gutter) {
                gutter = tw;
            }
        }
        float plotLeft = left + gutter + 4 * density;
        for (int i = 0; i < 3; i++) {
            float gy = plotTop + (bottom - plotTop) * i / 2f;
            canvas.drawLine(plotLeft, gy, right, gy, chartGridPaint);
            canvas.drawText(axisLabel(max * (2 - i) / 2f), plotLeft - 4 * density,
                    gy + axisText * 0.35f, axisPaint);
        }
        if (fpsHistoryCount > 0) {
            drawSeries(canvas, data, fpsHistoryHead, fpsHistoryCount, plotLeft, plotTop, right, bottom, max, linePaint);
        }
    }

    // 从最旧样本起按时间顺序连线
    private void drawSeries(Canvas canvas, float[] data, int head, int count, float left, float top,
                            float right, float bottom, float max, Paint paint) {
        if (count == 1) {
            float y = bottom - Math.max(0f, Math.min(1f, data[head] / max)) * (bottom - top);
            canvas.drawCircle(left, y, 2 * density, paint);
            return;
        }
        float step = (right - left) / (HISTORY - 1);
        float prevX = 0f;
        float prevY = 0f;
        for (int i = 0; i < count; i++) {
            int index = (head + i) % HISTORY;
            float px = left + i * step;
            float py = bottom - Math.max(0f, Math.min(1f, data[index] / max)) * (bottom - top);
            if (i > 0) {
                canvas.drawLine(prevX, prevY, px, py, paint);
            }
            prevX = px;
            prevY = py;
        }
    }

    // 触摸处理;抓住指针后本次手势的事件全部消费,网格当无事发生
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!started) return false;
        Scheduler scheduler = getService(Scheduler.KEY);
        if (scheduler == null) return false;
        viewWidth = scheduler.getViewWidth();
        viewHeight = scheduler.getViewHeight();
        ensurePosition(viewWidth, viewHeight);

        int action = event.getActionMasked();
        if (activePointerId < 0) {
            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
                int index = event.getActionIndex();
                if (hit(event.getX(index), event.getY(index))) {
                    activePointerId = event.getPointerId(index);
                    moved = false;
                    snapping = false;
                    downX = x;
                    downY = y;
                    downRawX = event.getRawX(index);
                    downRawY = event.getRawY(index);
                    return true;
                }
            }
            return false;
        }
        int index = findPointerIndex(event, activePointerId);
        if (index < 0) {
            if (action == MotionEvent.ACTION_CANCEL) {
                finishCancel();
            }
            return true;
        }
        if (action == MotionEvent.ACTION_MOVE) {
            float dx = event.getRawX(index) - downRawX;
            float dy = event.getRawY(index) - downRawY;
            if (!moved) {
                if (Math.abs(dx) <= touchSlop && Math.abs(dy) <= touchSlop) {
                    return true;
                }
                moved = true;
            }
            int w = currentWidth();
            int h = currentHeight();
            if (w < viewWidth) {
                x = clamp(downX + Math.round(dx), 0, viewWidth - w);
            }
            if (h < viewHeight) {
                y = clamp(downY + Math.round(dy), 0, viewHeight - h);
            }
            requestRedraw();
            return true;
        }
        if (action == MotionEvent.ACTION_POINTER_UP) {
            if (event.getPointerId(event.getActionIndex()) == activePointerId) {
                finishTouch();
            }
            return true;
        }
        if (action == MotionEvent.ACTION_UP) {
            finishTouch();
            return true;
        }
        if (action == MotionEvent.ACTION_CANCEL) {
            finishCancel();
        }
        return true;
    }

    private boolean hit(float ex, float ey) {
        int w = currentWidth();
        int h = currentHeight();
        return ex >= x && ex < x + w && ey >= y && ey < y + h;
    }

    private int findPointerIndex(MotionEvent event, int pointerId) {
        for (int i = 0; i < event.getPointerCount(); i++) {
            if (event.getPointerId(i) == pointerId) {
                return i;
            }
        }
        return -1;
    }

    private void finishTouch() {
        activePointerId = -1;
        if (moved) {
            snapToEdge();
        } else {
            toggleMode();
        }
        moved = false;
        requestRedraw();
    }

    private void finishCancel() {
        activePointerId = -1;
        if (moved) {
            snapToEdge();
        }
        moved = false;
        requestRedraw();
    }

    // 面板/悬浮球切换;面板保持位置,收起成球时靠向最近的水平边
    private void toggleMode() {
        int oldWidth = currentWidth();
        boolean toRight = viewWidth > 0 && x + oldWidth * 0.5f >= viewWidth * 0.5f;
        expanded = !expanded;
        if (expanded) {
            refreshPanel();
        }
        int w = currentWidth();
        int h = currentHeight();
        if (viewWidth > 0) {
            if (w >= viewWidth) {
                x = 0;
            } else if (expanded) {
                x = clamp(x, 0, viewWidth - w);
            } else {
                x = toRight ? viewWidth - w : 0;
            }
        }
        if (viewHeight > 0) {
            if (h >= viewHeight) {
                y = 0;
            } else {
                y = clamp(y, 0, viewHeight - h);
            }
        }
        positioned = true;
        requestRedraw();
    }

    // 悬浮球松手后横向贴边;面板只夹边界,某一维已铺满时固定不动
    private void snapToEdge() {
        int w = currentWidth();
        int h = currentHeight();
        if (expanded) {
            // 面板只做边界约束,不自动贴边
            if (viewWidth > 0) {
                x = w >= viewWidth ? 0 : clamp(x, 0, viewWidth - w);
            }
            if (viewHeight > 0) {
                y = h >= viewHeight ? 0 : clamp(y, 0, viewHeight - h);
            }
            return;
        }
        if (viewWidth > 0) {
            int targetX;
            if (w >= viewWidth) {
                targetX = 0;
            } else {
                targetX = x + w * 0.5f >= viewWidth * 0.5f ? viewWidth - w : 0;
            }
            if (targetX != x) {
                snapFromX = x;
                snapToX = targetX;
                snapStartNs = System.nanoTime();
                snapping = true;
                postFrame();
            }
        }
        if (viewHeight > 0) {
            y = h >= viewHeight ? 0 : clamp(y, 0, viewHeight - h);
        }
    }

    // 悬浮球贴边动画;在绘制入口推进
    private void stepSnap() {
        if (!snapping || !started) return;
        long elapsed = System.nanoTime() - snapStartNs;
        float t = Math.min(1f, elapsed / (float) SNAP_NS);
        float eased = 1f - (1f - t) * (1f - t);
        x = Math.round(snapFromX + (snapToX - snapFromX) * eased);
        if (t >= 1f) {
            x = snapToX;
            snapping = false;
        } else {
            postFrame();
        }
    }

    // 首次摆放到左上角;View 尺寸变化时重置面板尺寸,其余时候只做边界约束
    private void ensurePosition(int vw, int vh) {
        if (vw > 0 && vh > 0 && (vw != viewWidth || vh != viewHeight)) {
            viewWidth = vw;
            viewHeight = vh;
            resetPanelSize();
        } else if (vw > 0 && vh > 0) {
            viewWidth = vw;
            viewHeight = vh;
        }
        if (!positioned) {
            x = 0;
            y = 0;
            positioned = true;
        }
        if (viewWidth > 0) {
            int w = currentWidth();
            x = w >= viewWidth ? 0 : clamp(x, 0, viewWidth - w);
        }
        if (viewHeight > 0) {
            int h = currentHeight();
            y = h >= viewHeight ? 0 : clamp(y, 0, viewHeight - h);
        }
    }

    private int currentWidth() {
        return Math.max(1, Math.round(expanded ? panelWidth : ballSize));
    }

    private int currentHeight() {
        return Math.max(1, Math.round(expanded ? panelHeight : ballSize));
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    // 纳秒转毫秒文本(两位小数，带单位)
    private String ms(long nanos) {
        return String.format("%.2fms", nanos / 1_000_000.0);
    }

    // 右对齐数字(窗口内缓存最大位数，短数左补空格)
    private String num(int value) {
        return alignText(String.valueOf(value));
    }

    // 右对齐文本(同一套槽位；槽位耗尽时直接返回，不再对齐)
    private String alignText(String s) {
        int index = slot++;
        if (index >= widths.length) {
            return s;
        }
        int len = s.length();
        int w = widths[index];
        if (len > w) {
            widths[index] = len;
            return s;
        }
        if (len == w) {
            return s;
        }
        StringBuilder sb = new StringBuilder(w);
        for (int i = len; i < w; i++) {
            sb.append(' ');
        }
        return sb.append(s).toString();
    }

    // 是否启用调试面板
    public boolean isStarted() {
        return started;
    }

}
