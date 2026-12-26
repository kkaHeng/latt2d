package com.ahheng.latt2d.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.Bundle;
import android.view.View;
import android.view.animation.LinearInterpolator;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;

import com.ahheng.latt2d.demo.mod.android.MResMod;
import com.ahheng.latt2d.demo.mod.android.UiMod;

// 启动页:开屏动画结束后停在当前画面，点击屏幕进入主页
public class MainActivity extends AppCompatActivity implements MResMod, UiMod {

    private static final float TARGET_ARM = 0.3f; // 直角两条边的臂长(占短边比例)
    private static final long STAGE2_START_MS = 2400L; // 第二阶段起点(第一阶段 2160ms 成形后稍作停留)
    private static final int COLS = 9; // 底部落块固定列数
    private static final long STAGE3_START_MS = 5000L; // 第三阶段起点(方块落定后停留片刻)
    private static final long TYPE_START_MS = 7500L; // 网格成型后打字机开始
    private static final long STAGE4_FADE_MS = 10000L; // 第四阶段:文字与细网格开始渐隐
    private static final long STAGE5_START_MS = 14200L; // 第五阶段:中心出现 4:3 圆角矩形
    private static final long STAGE6_LINE_FADE_MS = 19800L; // 第六阶段:两条主线和全屏网格渐隐
    private static final long STAGE6_BOX_FADE_MS = 20600L; // 圆角矩形与眼睛接着渐隐
    private static final long STAGE6_GO_HOME_MS = 21350L; // 矩形与眼睛消失后淡入主页
    private static final long TOTAL_MS = 22000L; // 总时长兜底，正常会在跳主页时结束
    private static final int TECH_BLUE = 0xFF1A8CFF; // 科技蓝(硬编码)

    private static final String[] DATA_POOL = {
        "17", "42", "86", "3", "128", "64", "9", "205", "31", "77", "0", "55",
        "3F", "A7", "0C", "E9", "5B", "D2", "8A", "1E", "B4", "6D", "F0", "29",
        "92%", "38%", "64%", "7%", "81%", "50%", "16%", "99%", "43%", "25%",
        "0.8", "3.5", "7.2", "1.9", "5.0", "2.4", "9.1", "4.6", "8.3", "6.7",
        "+12", "-05", "+08", "-21", "+34", "-09", "+16", "-02", "+45", "-11",
        "101", "42", "73", "18", "90", "36", "61", "27", "84", "12", "58", "47"
    };

    private ValueAnimator animator;
    private float timeMs; // 当前时间轴位置(毫秒)
    private boolean left; // 已跳转到主页
    private DropBlock[] dropBlocks; // 第二阶段要落下的方块，顺序和位置写死
    private String[][] cellTexts; // 每格预写的 3 条短数据

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        var animView = new AnimView(this);
        setContentView(animView);
        animView.setOnClickListener(v -> goHome());
        initDropBlocks();
        initCellTexts();

        animator = ValueAnimator.ofFloat(0f, TOTAL_MS);
        animator.setDuration(TOTAL_MS);
        animator.setInterpolator(new LinearInterpolator()); // 总时钟保持线性，快慢由各段自己的插值决定
        animator.addUpdateListener(a -> {
            timeMs = (float) a.getAnimatedValue();
            animView.invalidate();
            if (timeMs >= STAGE6_GO_HOME_MS) {
                goHome(true);
            }
        });
        animator.start();
    }

    private void goHome() {
        goHome(false);
    }

    private void goHome(boolean firstStart) {
        if (left || isFinishing() || isDestroyed()) {
            return;
        }
        left = true;
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        var intent = new Intent(this, HomeActivity.class);
        if (firstStart) {
            intent.putExtra(HomeActivity.EXTRA_FIRST_START, true);
        }
        startActivity(intent);
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        finish();
    }

    @Override
    protected void onPause() {
        if (animator != null) {
            animator.pause();
        }
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (animator != null) {
            animator.resume();
        }
    }

    @Override
    protected void onDestroy() {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        super.onDestroy();
    }

    private void drawStage(Canvas canvas, float t, int w, int h) {
        var unit = (float) Math.min(w, h);
        var cx0 = w / 2f;
        var cy0 = h / 2f;
        var targetX = unit * 0.12f; // 终点直角顶点 x
        var targetY = cy0 - cy0 * (3f / 5f); // 从初始中心 y 减去它的 3/5，剩屏幕高度的 1/5

        // 第一阶段(0~2160ms，之后停留):
        // 屏幕中间的棋子变小并长出十字 → 移向左上角 → 收成以棋子为中心的直角
        var shrink = easeOut(phase(t, 0f, 960f));
        var radius = lerp(unit * 0.16f, unit * 0.045f, shrink);

        var grow = easeOut(phase(t, 240f, 1008f));
        var length = unit * TARGET_ARM * 2f * grow;

        var slide = easeInOut(phase(t, 960f, 2160f));
        var shift = easeInOut(phase(t, 1080f, 2160f)); // 交点在线段上的偏移比例: 0=中点, 1=左端/顶端
        var lineY = lerp(cy0, targetY, slide); // 横线高度
        var lineX = lerp(cx0, targetX, slide); // 竖线横坐标

        var half = length * 0.5f;
        var left = half * (1f - shift);
        var right = length - left;
        var up = half * (1f - shift);
        var down = length - up;

        // 第二阶段第一部分(2400~3200ms):棋子缩小消失，两线同时生长到两侧边距相等
        var vanish = easeIn(phase(t, STAGE2_START_MS, 3050f));
        radius *= 1f - vanish;
        var extend = easeInOut(phase(t, STAGE2_START_MS, 3200f));
        // 横线左端不动(距左边距 lineX - left)，右端伸到 w - 左边距
        var leftMargin = lineX - left;
        var rightTarget = (w - leftMargin) - lineX;
        right = lerp(right, rightTarget, extend);
        // 竖线顶端不动(距上边距 lineY - up)，下端伸到 h - 上边距
        var topMargin = lineY - up;
        var downTarget = (h - topMargin) - lineY;
        down = lerp(down, downTarget, extend);

        // 第三阶段第一部分:纵线长度缩小到与横线成 4:3(纵线是横线的 3/4)，同时整体保持垂直居中
        // 注意只在 shrinkV 从 0→1 的过程中移动，第一阶段和第二阶段 lineY 完全不受影响
        var restBottom = lineY + downTarget; // 第二阶段方块的落点高度，供第三阶段继续下落起步用
        var shrinkV = easeInOut(phase(t, 5200f, 7000f));
        var stageLineY = lineY; // 第一、二阶段原本的横线和竖线长度，t<=5200 时原样保留
        var stageDown = down;
        var finalDown = right * 3f / 4f;
        down = lerp(stageDown, finalDown, shrinkV);
        lineY = lerp(stageLineY, cy0 - finalDown * 0.5f, shrinkV);

        if (t < 10800f && (right + left > 0.5f || down + up > 0.5f)) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeWidth(lerp(dp2px(3f), dp2px(2f), shrink));
            paint.setColor(color(M_COLOR_OUTLINE));
            paint.setAlpha(255);
            canvas.drawLine(lineX - left, lineY, lineX + right, lineY, paint);
            canvas.drawLine(lineX, lineY - up, lineX, lineY + down, paint);
        }

        // 第二阶段第二部分:方块依次落下，底行刚好铺满横线与纵线终点之间
        // 第三阶段第一部分:方块继续下坠，在纵线终点处裁剪掉出画面
        drawDropBlocks(canvas, t, lineX, right, lineY, lineY + down, restBottom, unit);

        // 第四阶段第一部分:全部单元格文字与第三阶段细网格渐隐消失，只留下最初两条线
        var gridFade = 1f - easeInOut(phase(t, STAGE4_FADE_MS, STAGE4_FADE_MS + 700f));
        if (gridFade > 0f) {
            drawGridLines(canvas, t, lineX, lineY, right, down, gridFade);
            drawTypewriters(canvas, t, lineX, lineY, right, down, gridFade);
        }

        // 第四阶段第二部分:直角交点移回屏幕正中并四向生长到全屏
        var back = easeInOut(phase(t, 10800f, 12000f));
        var originX = lerp(lineX, cx0, back);
        var originY = lerp(lineY, cy0, back);
        var leftFinal = lerp(left, cx0, back);
        var rightFinal = lerp(right, w - cx0, back);
        var upFinal = lerp(up, cy0, back);
        var downFinal = lerp(down, h - cy0, back);
        // 第六阶段:两条主线随网格一起渐隐
        var mainLineAlpha = 1f - easeInOut(phase(t, STAGE6_LINE_FADE_MS, STAGE6_LINE_FADE_MS + 700f));
        if (t >= 10800f && mainLineAlpha > 0f) {
            if (rightFinal + leftFinal > 0.5f || downFinal + upFinal > 0.5f) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setStrokeWidth(lerp(dp2px(3f), dp2px(2f), shrink));
                paint.setColor(color(M_COLOR_OUTLINE));
                paint.setAlpha(Math.round(255f * mainLineAlpha));
                canvas.drawLine(originX - leftFinal, originY, originX + rightFinal, originY, paint);
                canvas.drawLine(originX, originY - upFinal, originX, originY + downFinal, paint);
            }
        }

        // 第四阶段第三部分:正方形细网格铺满全屏(第六阶段随两条主线一起渐隐)
        drawFullScreenGrid(canvas, t, originX, originY, w, h, mainLineAlpha);

        // 第五阶段:中心 4:3 圆角矩形生长并对齐网格 → 弹出两只椭圆眼睛(第六阶段随后渐隐)
        drawStage5(canvas, t, w, h, cx0, cy0);

        // 棋子画在线上面
        if (radius > 0.3f) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(color(M_COLOR_ON_SURFACE));
            canvas.drawCircle(lineX, lineY, radius, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setColor(color(M_COLOR_ON_SURFACE_VARIANT));
            paint.setStrokeWidth(Math.max(1f, radius * 0.12f));
            canvas.drawCircle(lineX, lineY, radius, paint);
        }
    }

    // 预置落下方块:固定 9 列，底行依次占 4+3+2=9 列刚好铺满；落点列互不重叠，顺序非按列排序
    private void initDropBlocks() {
        dropBlocks = new DropBlock[]{
            // T 形(宽3高2，底行3格)，先落在第 6 列
            new DropBlock(6, 3400f, 4250f, color(M_COLOR_TERTIARY), new float[]{
                0, 0, 3, 0, 3, 1, 2, 1, 2, 2, 1, 2, 1, 1, 0, 1
            }),
            // I 横条(宽4高1)，再落在第 0 列
            new DropBlock(0, 3620f, 4480f, color(X_COLOR_PRIMARY), new float[]{
                0, 0, 4, 0, 4, 1, 0, 1
            }),
            // O 方块(宽2高2)，最后落在第 4 列
            new DropBlock(4, 3840f, 4700f, color(M_COLOR_SECONDARY), new float[]{
                0, 0, 2, 0, 2, 2, 0, 2
            })
        };
    }

    private void drawDropBlocks(Canvas canvas, float t, float frameLeft, float frameWidth,
                                float lineY, float bottomY, float restBottom, float unit) {
        var cell = frameWidth / COLS;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(dp2px(3f));
        var save = canvas.save(); // 裁剪在横线与纵线当前终点之间，方块不会越过横线或纵线终点
        canvas.clipRect(0f, lineY, canvas.getWidth(), bottomY);
        for (var i = 0; i < dropBlocks.length; i++) {
            var block = dropBlocks[i];
            var bottomNow = 0f;
            if (t >= STAGE3_START_MS) {
                // 从静止位置继续加速下坠，掉出纵线终点裁剪区
                var fallStart = STAGE3_START_MS + i * 110f;
                var q = phase(t, fallStart, fallStart + 820f);
                bottomNow = restBottom + unit * 1.2f * q * q;
            } else {
                var p = phase(t, block.startMs, block.endMs);
                if (p <= 0f) {
                    continue;
                }
                // 底边从横线高度开始加速下落，上半截被裁剪住，像从横线下探出来
                bottomNow = lerp(lineY, restBottom, p * p);
            }
            var baseX = frameLeft + block.col * cell;
            blockPath.reset();
            for (var j = 0; j < block.points.length; j += 2) {
                var x = baseX + block.points[j] * cell;
                var y = bottomNow - block.points[j + 1] * cell;
                if (j == 0) {
                    blockPath.moveTo(x, y);
                } else {
                    blockPath.lineTo(x, y);
                }
            }
            blockPath.close();
            paint.setColor(block.color);
            canvas.drawPath(blockPath, paint);
        }
        canvas.restoreToCount(save);
    }

    // 固定网格尺寸:行高在原 9 列方格高度(right/9)基础上增加 20%，列宽始终为行高的 2 倍
    private float gridCellH(float right) {
        return (right / 9f) * 1.2f;
    }

    private float gridCellW(float right) {
        return gridCellH(right) * 2f;
    }

    // 固定行高列宽，从左上角横竖线起点向右/向下生长，只画落在 4:3 区间内的网格线
    private void drawGridLines(Canvas canvas, float t, float lineX, float lineY, float right, float down,
                               float alpha) {
        if (t < 5350f || alpha <= 0f) {
            return;
        }
        var cellW = gridCellW(right);
        var cellH = gridCellH(right);
        var finalDown = right * 3f / 4f;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.BUTT);
        paint.setStrokeWidth(dp2px(1.2f)); // 比主横竖线(2dp)细
        paint.setColor(color(M_COLOR_OUTLINE_VARIANT));
        paint.setAlpha(Math.round(255f * alpha));
        var save = canvas.save(); // 网格线不超出纵线当前终点
        canvas.clipRect(lineX, lineY, lineX + right, lineY + down);

        // 横向网格线:从左边竖线向右生长
        for (var row = 1; row * cellH < finalDown - 0.5f; row++) {
            var y = lineY + row * cellH;
            var p = easeOut(phase(t, 5350f + (row - 1) * 65f, 6750f + (row - 1) * 65f));
            canvas.drawLine(lineX, y, lineX + right * p, y, paint);
        }

        // 竖向网格线:从顶边横线向下生长，长度不超过当前纵线终点
        for (var col = 1; col * cellW < right - 0.5f; col++) {
            var x = lineX + col * cellW;
            var p = easeOut(phase(t, 5350f + (col - 1) * 45f, 6750f + (col - 1) * 45f));
            canvas.drawLine(x, lineY, x, lineY + finalDown * p, paint);
        }
        canvas.restoreToCount(save);
        paint.setStrokeCap(Paint.Cap.ROUND);
    }

    // 预写每格要显示的 3 条短数据，固定索引表挑取，每次运行结果完全一致
    private void initCellTexts() {
        cellTexts = new String[64][3];
        for (var i = 0; i < cellTexts.length; i++) {
            cellTexts[i][0] = DATA_POOL[(i * 37 + 11) % DATA_POOL.length];
            cellTexts[i][1] = DATA_POOL[(i * 53 + 29) % DATA_POOL.length];
            cellTexts[i][2] = DATA_POOL[(i * 71 + 7) % DATA_POOL.length];
        }
    }

    private void drawTypewriters(Canvas canvas, float t, float lineX, float lineY, float right, float down,
                                 float alpha) {
        if (t < TYPE_START_MS || alpha <= 0f) {
            return;
        }
        var cellW = gridCellW(right);
        var cellH = gridCellH(right);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color(M_COLOR_ON_SURFACE_VARIANT));
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(cellH * 0.44f);
        paint.setAlpha(Math.round(255f * alpha));
        var baselineOffset = -(paint.descent() + paint.ascent()) * 0.5f;

        for (var row = 0; (row + 0.5f) * cellH < down - cellH * 0.1f; row++) {
            for (var col = 0; (col + 0.5f) * cellW < right - cellW * 0.1f; col++) {
                var idx = (row * 8 + col) % cellTexts.length;
                var stagger = ((row * 37 + col * 19) % 31) * 19f;
                var local = t - (TYPE_START_MS + stagger);
                if (local < 0f) {
                    continue;
                }
                var shown = "";
                for (var k = 0; k < 3; k++) {
                    var text = cellTexts[idx][k];
                    var typeMs = text.length() * 58f;
                    if (local < typeMs) {
                        var chars = Math.min(text.length(), (int) (local / 58f) + 1);
                        shown = text.substring(0, chars);
                        local = -1f;
                        break;
                    }
                    local -= typeMs;
                    var holdMs = k < 2 ? 230f : Float.MAX_VALUE; // 最后一条打完常驻
                    if (local < holdMs) {
                        shown = text;
                        local = -1f;
                        break;
                    }
                    local -= holdMs;
                }
                if (shown.isEmpty()) {
                    continue;
                }
                var cx = lineX + (col + 0.5f) * cellW;
                var baseline = lineY + (row + 0.5f) * cellH + baselineOffset;
                canvas.drawText(shown, cx, baseline, paint);
            }
        }
    }

    private final Path blockPath = new Path();

    private static class DropBlock {
        final int col;
        final float startMs;
        final float endMs;
        final int color;
        final float[] points; // 外轮廓顶点，单位是格(以块底边为 y=0)

        DropBlock(int col, float startMs, float endMs, int color, float[] points) {
            this.col = col;
            this.startMs = startMs;
            this.endMs = endMs;
            this.color = color;
            this.points = points;
        }
    }

    // 正方形细网格从中心十字向上下左右生长，铺满全屏(不超出屏幕边界)
    private void drawFullScreenGrid(Canvas canvas, float t, float originX, float originY, int w, int h,
                                    float alpha) {
        if (t < 12000f || alpha <= 0f) {
            return;
        }
        var cell = w * 0.06f; // 固定方格边长(占屏幕宽比例，全程不变)
        var maxHalfX = Math.max(originX, w - originX);
        var maxHalfY = Math.max(originY, h - originY);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.BUTT);
        paint.setStrokeWidth(dp2px(1.2f));
        paint.setColor(color(M_COLOR_OUTLINE_VARIANT));
        paint.setAlpha(Math.round(255f * alpha));
        var save = canvas.save();
        canvas.clipRect(0f, 0f, w, h);

        // 竖向细线:以中心 x 为基准按 k*cell 向左右排开，从中心上下方向同时伸长
        for (var k = 1; k * cell <= maxHalfX + cell; k++) {
            var p = easeOut(phase(t, 12000f + (k - 1) * 75f, 12750f + (k - 1) * 75f));
            if (p <= 0f) {
                continue;
            }
            var reachY = maxHalfY * p;
            for (var dir = -1; dir <= 1; dir += 2) {
                var x = originX + dir * k * cell;
                canvas.drawLine(x, originY - reachY, x, originY + reachY, paint);
            }
        }

        // 横向细线:以中心 y 为基准按 k*cell 向上下排开，从中心左右方向同时伸长
        for (var k = 1; k * cell <= maxHalfY + cell; k++) {
            var p = easeOut(phase(t, 12000f + (k - 1) * 65f, 12750f + (k - 1) * 65f));
            if (p <= 0f) {
                continue;
            }
            var reachX = maxHalfX * p;
            for (var dir = -1; dir <= 1; dir += 2) {
                var y = originY + dir * k * cell;
                canvas.drawLine(originX - reachX, y, originX + reachX, y, paint);
            }
        }
        canvas.restoreToCount(save);
        paint.setStrokeCap(Paint.Cap.ROUND);
    }

    // 第五阶段:矩形先按严格 4:3 从非网格位置放大到接近短边宽，再把四条边吸附到最近的网格线，最后弹出眼睛
    private void drawStage5(Canvas canvas, float t, int w, int h, float cx0, float cy0) {
        if (t < STAGE5_START_MS) {
            return;
        }
        var stage6Alpha = 1f - easeInOut(phase(t, STAGE6_BOX_FADE_MS, STAGE6_BOX_FADE_MS + 700f));
        if (stage6Alpha <= 0f) {
            return;
        }
        var unit = (float) Math.min(w, h);
        var cell = w * 0.06f; // 与第四阶段全屏网格格宽完全一致

        // 提前算出对齐后的目标网格位置:宽度≈屏幕最小尺寸 80%，左右各跨 k 格、上下各跨 m 格对齐网格线
        var halfCols = Math.max(1, Math.round(unit * 0.8f / (2f * cell)));
        var halfRows = Math.max(1, Math.round(halfCols * 3f / 4f));
        var snapLeft = cx0 - halfCols * cell;
        var snapRight = cx0 + halfCols * cell;
        var snapTop = cy0 - halfRows * cell;
        var snapBottom = cy0 + halfRows * cell;

        // 生长(中心固定在屏幕正中，比例严格 4:3，初始终点略错开网格后再吸附)
        var grow = easeOut(phase(t, STAGE5_START_MS, STAGE5_START_MS + 1650f));
        var freeW = unit * 0.86f * grow; // 终点比目标网格宽度略大一圈，吸附时退回网格线上
        var freeH = freeW * 0.75f;
        var left = cx0 - freeW * 0.5f;
        var right = cx0 + freeW * 0.5f;
        var top = cy0 - freeH * 0.5f;
        var bottom = cy0 + freeH * 0.5f;

        // 吸附网格:把四条边平滑拉到网格线上
        var align = easeInOut(phase(t, STAGE5_START_MS + 1300f, STAGE5_START_MS + 2250f));
        left = lerp(left, snapLeft, align);
        right = lerp(right, snapRight, align);
        top = lerp(top, snapTop, align);
        bottom = lerp(bottom, snapBottom, align);

        var rw = right - left;
        var rh = bottom - top;
        var radius = rh * 0.18f;
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(TECH_BLUE);
        paint.setAlpha(Math.round(255f * stage6Alpha));
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(Math.max(dp2px(2f), rh * 0.022f * grow));
        paint.setStrokeJoin(Paint.Join.ROUND);
        if (rw > 0.5f && rh > 0.5f) {
            canvas.drawRoundRect(left, top, right, bottom, radius, radius, paint);
        }

        // 对齐完成后:两只椭圆眼睛弹出，随后向右看 → 向左看 → 回到中间
        var eyePop = easeOutBack(phase(t, STAGE5_START_MS + 2250f, STAGE5_START_MS + 2850f));
        if (eyePop > 0f) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(TECH_BLUE);
            paint.setAlpha(Math.round(255f * stage6Alpha));
            var eyeRx = rw * 0.068f;
            var eyeRy = rh * 0.145f;
            var spacing = rw * 0.17f;
            var eyeCy = top + rh * 0.5f;
            // 眼球在眼眶内水平移动:右看(+1) → 回看中间(0) → 左看(-1) → 回到中间(0)
            var rightLook = easeInOut(phase(t, STAGE5_START_MS + 2850f, STAGE5_START_MS + 3450f));
            var leftLook = easeInOut(phase(t, STAGE5_START_MS + 3650f, STAGE5_START_MS + 4250f));
            var backCenter = easeInOut(phase(t, STAGE5_START_MS + 4450f, STAGE5_START_MS + 5050f));
            var lookX = rightLook * (1f - leftLook) - leftLook + backCenter * leftLook;
            // 眼球朝侧边看时横向略微压扁一点，位置仍在眼眶内
            var flatten = 1f - 0.18f * Math.abs(lookX);
            var shiftX = lookX * rw * 0.042f;
            var lx = cx0 - spacing + shiftX;
            var rx = cx0 + spacing + shiftX;
            canvas.drawOval(lx - eyeRx * flatten * eyePop, eyeCy - eyeRy * eyePop,
                lx + eyeRx * flatten * eyePop, eyeCy + eyeRy * eyePop, paint);
            canvas.drawOval(rx - eyeRx * flatten * eyePop, eyeCy - eyeRy * eyePop,
                rx + eyeRx * flatten * eyePop, eyeCy + eyeRy * eyePop, paint);
        }
    }

    private static float easeOutBack(float t) {
        var c1 = 1.70158f;
        var c3 = c1 + 1f;
        var u = t - 1f;
        return 1f + c3 * u * u * u + c1 * u * u;
    }

    private static float phase(float value, float from, float to) {
        return Math.max(0f, Math.min(1f, (value - from) / (to - from)));
    }

    private static float lerp(float from, float to, float t) {
        return from + (to - from) * t;
    }

    private static float easeOut(float t) {
        var inv = 1f - t;
        return 1f - inv * inv * inv;
    }

    private static float easeInOut(float t) {
        return t < 0.5f ? 4f * t * t * t : 1f - (float) Math.pow(-2f * t + 2f, 3) / 2f;
    }

    private static float easeIn(float t) {
        return t * t * t;
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private class AnimView extends View {

        AnimView(Context ctx) {
            super(ctx);
            setBackgroundColor(color(M_COLOR_SURFACE));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            drawStage(canvas, timeMs, getWidth(), getHeight());
        }

    }

}
