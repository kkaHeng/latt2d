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

import com.ahheng.latt2d.LayoutModel;
import com.ahheng.latt2d.service.DebugPanel;
import com.ahheng.latt2d.service.DyingHolderManager;
import com.ahheng.latt2d.service.HolderManager;
import com.ahheng.latt2d.service.LayoutEngine;
import com.ahheng.latt2d.service.PrefetchHolderManager;
import com.ahheng.latt2d.service.Scheduler;
import com.ahheng.latt2d.service.impl.BaseService;

import java.util.Arrays;

// 调试面板
// 统计窗口 1 秒:帧率按帧计数，准备/绘制耗时取 最近/均值/峰值
// 面板由渲染端在绘制收尾时传入画布直接叠加绘制，自身不是视图
public class LattDebugPanel extends BaseService implements DebugPanel, Choreographer.FrameCallback {

    private final Choreographer choreographer; // 帧回调驱动器
    private final float density; // 屏幕密度
    private final Paint bgPaint; // 背景画笔
    private final Paint titlePaint; // 标题画笔
    private final Paint textPaint; // 文本画笔
    private final Paint framePaint; // 视窗窗框画笔
    private final float padding; // 面板内边距
    private final float radius; // 背景圆角半径

    private boolean started; // 是否启用
    private boolean scheduled; // 帧回调是否已挂载
    private Runnable redraw; // 重绘动作(调试期间由帧回调驱动保持画面刷新)

    private long windowStart; // 统计窗口起点
    private int frameCount; // 窗口内帧计数
    private int fps; // 帧率快照

    private long prepStart; // 事务计时起点
    private long prepLast; // 最近一次准备耗时(窗口结算快照到 shown)
    private long prepSum; // 窗口内准备耗时合计
    private long prepMax; // 窗口内准备耗时峰值
    private int prepCount; // 窗口内准备次数
    private long prepLastShown; // 最近一次准备耗时快照
    private long prepAvg; // 准备均值快照
    private long prepMaxShown; // 准备峰值快照

    private long drawStart; // 绘制计时起点
    private long drawLast; // 最近一次绘制耗时(窗口结算快照到 shown)
    private long drawSum; // 窗口内绘制耗时合计
    private long drawMax; // 窗口内绘制耗时峰值
    private int drawCount; // 窗口内绘制次数
    private long drawLastShown; // 最近一次绘制耗时快照
    private long drawAvg; // 绘制均值快照
    private long drawMaxShown; // 绘制峰值快照

    private static final int MAX_SLOTS = 32; // 位宽槽位上限，当前用量 21，留余量避免加行时越界

    private final String[] lines = new String[7]; // 文本行缓存
    private int lineCount; // 有效行数
    private int slot; // 当次绘制的槽位游标
    private final int[] widths = new int[MAX_SLOTS]; // 位宽缓存(按槽位，窗口过期归零)

    public LattDebugPanel(Context context) {
        float density = context.getResources().getDisplayMetrics().density;
        this.density = density;
        choreographer = Choreographer.getInstance();
        padding = 8 * density;
        radius = 12 * density;
        bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        bgPaint.setColor(0xCC0F141C);
        titlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        titlePaint.setColor(0xFF4FC3F7);
        titlePaint.setTextSize(13 * density);
        titlePaint.setTypeface(Typeface.MONOSPACE);
        textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        textPaint.setColor(0xFFDDE3EA);
        textPaint.setTextSize(10 * density);
        textPaint.setTypeface(Typeface.MONOSPACE);
        framePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        framePaint.setColor(0xFF4FC3F7);
        framePaint.setStyle(Paint.Style.STROKE);
        framePaint.setStrokeWidth(Math.max(1f, density));
    }

    // 记录一次准备耗时(由渲染端在最外层事务收尾时调用)
    public void notePrepTime(long nanos) {
        prepLast = nanos;
        prepSum += nanos;
        prepCount++;
        if (nanos > prepMax) prepMax = nanos;
    }

    // 设置重绘动作(调试期间由帧回调驱动保持画面刷新)
    public void setRedrawAction(Runnable action) {
        redraw = action;
    }

    // 启用调试面板
    @Override
    public void start() {
        if (started) return;
        started = true;
        windowStart = 0;
        postFrame();
    }

    // 关闭调试面板
    @Override
    public void end() {
        started = false;
        choreographer.removeFrameCallback(this);
        scheduled = false;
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
        drawPanel(canvas);
    }

    // 帧回调:帧计数与窗口结算
    @Override
    public void doFrame(long frameTimeNanos) {
        scheduled = false;
        if (!started) return;
        frameCount++;
        tick(frameTimeNanos);
        postFrame();
        if (redraw != null) {
            redraw.run();
        }
    }

    // 挂载帧回调(已在帧队列中则跳过)
    private void postFrame() {
        if (!scheduled) {
            scheduled = true;
            choreographer.postFrameCallback(this);
        }
    }

    // 统计窗口结算(每秒一次，窗口内无样本则保留旧均值与峰值)
    private void tick(long now) {
        if (windowStart == 0) {
            windowStart = now;
            return;
        }
        long elapsed = now - windowStart;
        if (elapsed < 1_000_000_000L) return;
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
        }
        frameCount = 0;
        Arrays.fill(widths, 0); // 位宽缓存过期归零
        windowStart = now;
    }

    // 绘制面板
    private void drawPanel(Canvas canvas) {
        HolderManager hm = getService(HolderManager.KEY);
        DyingHolderManager dhm = getService(DyingHolderManager.KEY);
        PrefetchHolderManager phm = getService(PrefetchHolderManager.KEY);
        LayoutEngine le = getService(LayoutEngine.KEY);
        Scheduler scheduler = getService(Scheduler.KEY);
        if (hm == null || scheduler == null) return;
        LayoutModel model = le != null ? le.getLayoutModel() : null;

        // 视窗窗框线
        float fl = scheduler.getWindowLeft();
        float ft = scheduler.getWindowTop();
        canvas.drawRect(fl, ft, fl + scheduler.getWindowWidth(), ft + scheduler.getWindowHeight(), framePaint);

        slot = 0;
        lineCount = 0;
        String title = "帧率 " + num(fps) + " Hz";
        lines[lineCount++] = "准备 最近 " + alignText(ms(prepLastShown)) + " 均值 " + alignText(ms(prepAvg)) + " 峰值 " + alignText(ms(prepMaxShown));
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

        float textH = textPaint.getFontSpacing();
        float titleH = titlePaint.getFontSpacing();
        float gap = density * 4;
        float w = titlePaint.measureText(title);
        for (int i = 0; i < lineCount; i++) {
            float tw = textPaint.measureText(lines[i]);
            if (tw > w) w = tw;
        }
        float left = padding;
        float top = padding;
        float width = w + padding * 2;
        float height = padding * 2 + titleH + gap + lineCount * textH;
        canvas.drawRoundRect(left, top, left + width, top + height, radius, radius, bgPaint);
        canvas.drawText(title, left + padding, top + padding - titlePaint.ascent(), titlePaint);
        float sepY = top + padding + titleH + gap / 2;
        canvas.drawLine(left + padding, sepY, left + width - padding, sepY, framePaint);
        float base = sepY + gap / 2 - textPaint.ascent();
        for (int i = 0; i < lineCount; i++) {
            canvas.drawText(lines[i], left + padding, base, textPaint);
            base += textH;
        }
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
