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

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;

import com.ahheng.latt2d.demo.mod.android.MResMod;
import com.ahheng.latt2d.demo.mod.android.UiMod;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

// 启动页:整条动画由一条线性总时钟 timeMs(毫秒) 驱动，各阶段按时间点切出局部进度绘制。
// 几何尺寸统一以屏幕最小边 unit = min(w, h) 为基准按比例计算，不使用 dp 物理尺寸，保证不同屏幕上比例一致。
//
// ===================== 完整动画序列 =====================
// 第一阶段（0 ~ 2160ms，之后停留到 2400ms）—— 五子棋十字与直角：
//   0 ~ 960ms     : 屏幕正中心的五子棋半径从 0.16*unit 缩小到 0.045*unit。
//   240 ~ 1008ms  : 以棋子为中心的横竖十字线对称生长，最终臂长为 0.3*unit（总长 0.6*unit）。
//   960 ~ 2160ms  : 横线只做垂直平移、竖线只做水平平移，移向左上方目标点 (0.12*unit, 屏幕高度*0.2)。
//   1080 ~ 2160ms : 交点在线段上的位置从中点(0)逐渐移到左端/顶端(1)，交点始终与棋子中心重合；
//                   终点时左臂、上臂归零，形成以棋子中心为顶点、向右下开口的直角。
//
// 第二阶段第一部分（2400 ~ 3200ms）—— 棋子消失与框线伸长：
//   2400 ~ 3050ms : 棋子从当前半径缩小到 0 并消失。
//   2400 ~ 3200ms : 横线左端不动、向右生长至右边距等于左边距；竖线顶端不动、向下生长至下边距等于上边距。
//
// 第二阶段第二部分（3400 ~ 4700ms）—— 俄罗斯方块下落：
//   9 列固定列宽均分横线长度；三个不同颜色、只画边框的方块依次从横线下方探出（裁掉横线以上部分），
//   各自落在不同列区间（T 形 6~8 列、I 横条 0~3 列、O 方块 4~5 列），最后底边全部对齐纵线终点铺满最后一行。
//
// 第三阶段第一部分（5000 ~ 7000ms）—— 掉出画面与 4:3 网格：
//   5000ms 起     : 三块方块从落点加速下坠，在纵线当前终点处裁剪消失，像掉出屏幕。
//   5200 ~ 7000ms : 纵线缩短至横线的 3/4，区域达到横:纵 = 4:3；同时整体垂直中心始终保持在屏幕中心。
//   5350 ~ 7150ms : 细网格线（宽 1.2 比例、比主线细）从左上角横竖线起点向右、向下逐行逐列生长，
//                   行高为基准方格的 1.2 倍、列宽为行高的 2 倍，最终填满 4:3 区间且不超出。
//
// 第三阶段第二部分（7500ms 起，约 9200ms 全部完成）—— 打字机数据：
//   网格成型后，每个可见单元格按预写的固定索引表依次打出 3 条短数据（带错峰启动），
//   前两条各停留片刻后替换，第 3 条常驻显示，不画光标。
//
// 第四阶段（10000 ~ 13500ms）—— 全屏网格与中心十字：
//   10000 ~ 10700ms: 所有单元格文字和 4:3 细网格一起渐隐消失，只留下最初两条主线。
//   10800 ~ 12000ms: 两条主线交点移回屏幕正中，并四向延伸至屏幕四边（形成贯穿全屏的正中心十字）。
//   12000 ~ 13500ms: 以屏幕最小边 6% 为固定格宽的正方形细网格从中心十字向上下左右波浪式生长，铺满全屏。
//
// 第五阶段（14200 ~ 19250ms）—— 科技蓝圆角矩形与眼睛：
//   14200 ~ 15850ms: 科技蓝描边圆角矩形在屏幕正中心从无到有按 4:3 放大（中心不偏移）。
//   15500 ~ 16450ms: 四条边吸附到附近的网格线上，最终宽度约为屏幕最小尺寸的 80%（对齐网格整数格）。
//   16450 ~ 17050ms: 矩形内部弹出两只同色实心椭圆眼睛。
//   17050 ~ 19250ms: 两只眼睛向右看 → 向左看 → 回到中间。
//
// 第六阶段（19800 ~ 21350ms）—— 过场淡出并切换主页：
//   19800 ~ 20500ms: 两条主线和全屏细网格一起渐隐消失。
//   20600 ~ 21300ms: 圆角矩形和两只眼睛一起渐隐消失。
//   21350ms        : 携带 EXTRA_FIRST_START=true 消息跳转到 HomeActivity，并关闭启动页(finish)。
//
// 启动判断（私有目录 launch_state.json 中的 first_start 数据项）：
//   首次打开时 first_start 为 true，立即落盘改为 false 后完整播放开屏动画，结束后带首次标记进主页。
//   后续打开 first_start 已为 false，不加载动画视图，立即进入 HomeActivity（不带首次标记）并关闭启动页。
//   动画播放途中不支持点击跳过。
//
// 第七阶段（在 HomeActivity 中执行，共约 2150ms）—— 主页 Material 3 UI 入场编排：
//   首次启动收到消息时，先将标题区、各页卡片与底部导航栏置为透明并向下偏移起始状态。
//   0 ~ 460ms      : 展示“广度”页，顶部标题区用 M3 Emphasized 曲线先落位，卡片从 80ms 起按 35ms 级联浮起归位，
//                    底部导航栏在 380ms 同步上浮就位。
//   740ms          : 自动切换到“深度”页（底部导航高亮同步切换，广度退场与深度进场交叠）。
//   860 ~ 1920ms   : 深度页卡片按 40ms 级联依次浮起归位。
//   2150ms         : 恢复 ViewPager 预取设置，整套动画序列完全结束。
// ========================================================

public class MainActivity extends AppCompatActivity implements MResMod, UiMod {

    private static final int TECH_BLUE = 0xFF1A8CFF; // 科技蓝(硬编码)

    // 线宽占屏幕最小边的比例(按原 dp 线宽在参考机上的视觉宽度标定)
    private static final float STROKE_MAIN_START = 0.0076f; // 主线初始粗细比例(原 3dp)
    private static final float STROKE_MAIN_END = 0.0051f; // 主线最终粗细比例(原 2dp)
    private static final float STROKE_BLOCK = 0.0076f; // 方块描边粗细比例(原 3dp)
    private static final float STROKE_GRID = 0.003f; // 细网格线粗细比例(原 1.2dp)

    private static final int DROP_COLS = 9; // 落下方块的固定列数
    private static final float TARGET_ARM = 0.3f; // 第一阶段十字臂长(占短边比例)

    // 第一阶段时间点
    private static final float S1_SHRINK_END = 960f;
    private static final float S1_GROW_START = 240f;
    private static final float S1_GROW_END = 1008f;
    private static final float S1_SLIDE_START = 960f;
    private static final float S1_SHIFT_START = 1080f;
    private static final float S1_SLIDE_END = 2160f;

    // 第二阶段时间点
    private static final float STAGE2_START_MS = 2400f; // 棋子消失与框线伸长起点
    private static final float S2_VANISH_END = 3050f;
    private static final float S2_EXTEND_END = 3200f;
    private static final float[] DROP_LAND_MS = {3400f, 3620f, 3840f}; // 三块依次落下的起点

    // 第三阶段时间点
    private static final float STAGE3_START_MS = 5000f; // 方块继续下坠起点
    private static final float S3_SHRINK_START = 5200f;
    private static final float S3_SHRINK_END = 7000f;
    private static final float S3_GRID_START = 5350f;

    // 第四~六阶段时间点
    private static final float TYPE_START_MS = 7500f; // 网格成型后打字机开始
    private static final float STAGE4_FADE_MS = 10000f; // 4:3 文字与细网格开始渐隐
    private static final float S4_CROSS_START = 10800f; // 主线回到中心并四向伸长起点
    private static final float S4_CROSS_END = 12000f;
    private static final float S4_FULL_GRID_START = 12000f; // 全屏细网格生长起点
    private static final float STAGE5_START_MS = 14200f; // 中心出现 4:3 圆角矩形
    private static final float STAGE6_LINE_FADE_MS = 19800f; // 两条主线和全屏网格渐隐
    private static final float STAGE6_BOX_FADE_MS = 20600f; // 圆角矩形与眼睛接着渐隐
    private static final float STAGE6_GO_HOME_MS = 21350f; // 矩形与眼睛消失后进入主页
    private static final long TOTAL_MS = 22000L; // 总时钟兜底，正常在跳主页时结束

    private static final float FULL_GRID_CELL_RATIO = 0.06f; // 全屏正方形网格边长占屏幕最小边的比例

    private static final String[] DATA_POOL = {
        "17", "42", "86", "3", "128", "64", "9", "205", "31", "77", "0", "55",
        "3F", "A7", "0C", "E9", "5B", "D2", "8A", "1E", "B4", "6D", "F0", "29",
        "92%", "38%", "64%", "7%", "81%", "50%", "16%", "99%", "43%", "25%",
        "0.8", "3.5", "7.2", "1.9", "5.0", "2.4", "9.1", "4.6", "8.3", "6.7",
        "+12", "-05", "+08", "-21", "+34", "-09", "+16", "-02", "+45", "-11",
        "101", "42", "73", "18", "90", "36", "61", "27", "84", "12", "58", "47"
    };

    private static final int TYPE_WORD_POOL = 64; // 预写数据索引池大小
    private static final int TYPE_COL_STRIDE = 8; // 相邻列取词步长，错开相邻格的文本组合

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path blockPath = new Path();

    private static final String LAUNCH_STATE_FILE = "launch_state.json"; // 私有目录持久化文件
    private static final String KEY_FIRST_START = "first_start"; // 是否首次启动数据项

    private ValueAnimator animator;
    private float timeMs; // 当前时间轴位置(毫秒)
    private boolean left; // 已跳转到主页
    private DropBlock[] dropBlocks; // 第二阶段要落下的方块，顺序和位置写死
    private String[][] cellTexts; // 每格预写的 3 条短数据

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!consumeFirstStart()) {
            goHome(false); // 非首次启动:不播动画直接进主页，不带动画入场标记
            return;
        }
        // 启动页拦截一切返回键/返回手势，避免开屏动画中途被退出
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
            }
        });
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        var animView = new AnimView(this);
        setContentView(animView);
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

    // 读取私有目录的 first_start:首次返回 true 并立即写入 false，后续启动返回 false
    private boolean consumeFirstStart() {
        var file = new File(getFilesDir(), LAUNCH_STATE_FILE);
        var firstStart = true;
        try {
            if (file.exists()) {
                var bytes = new byte[(int) file.length()];
                try (var in = new FileInputStream(file)) {
                    var read = in.read(bytes);
                    if (read > 0) {
                        firstStart = new JSONObject(new String(bytes, 0, read, StandardCharsets.UTF_8))
                            .optBoolean(KEY_FIRST_START, true);
                    }
                }
            }
            if (firstStart) {
                var out = new JSONObject().put(KEY_FIRST_START, false);
                try (var fos = new FileOutputStream(file)) {
                    fos.write(out.toString().getBytes(StandardCharsets.UTF_8));
                    fos.getFD().sync(); // 立即刷盘，避免中途退出后下次又当首次
                }
            }
        } catch (Exception ignored) {
            // 读写异常时按首次播放兜底，不影响进入应用
        }
        return firstStart;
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
        var targetX = unit * 0.12f; // 直角顶点目标 x
        var targetY = cy0 - cy0 * (3f / 5f); // 直角顶点目标 y(屏幕高度 1/5 处)

        // 第一阶段:棋子变小并长出对称十字，随后平移收成直角
        var shrink = easeOut(phase(t, 0f, S1_SHRINK_END));
        var radius = lerp(unit * 0.16f, unit * 0.045f, shrink);
        var length = unit * TARGET_ARM * 2f * easeOut(phase(t, S1_GROW_START, S1_GROW_END));

        var slide = easeInOut(phase(t, S1_SLIDE_START, S1_SLIDE_END));
        var shift = easeInOut(phase(t, S1_SHIFT_START, S1_SLIDE_END)); // 交点偏移: 0=线中心, 1=线左端/顶端
        var lineY = lerp(cy0, targetY, slide);
        var lineX = lerp(cx0, targetX, slide);

        var half = length * 0.5f;
        var left = half * (1f - shift);
        var right = length - left;
        var up = half * (1f - shift);
        var down = length - up;

        // 第二阶段第一部分:棋子缩小消失，横竖线各自向远侧伸长至两侧边距相等
        radius *= 1f - easeIn(phase(t, STAGE2_START_MS, S2_VANISH_END));
        var extend = easeInOut(phase(t, STAGE2_START_MS, S2_EXTEND_END));
        var leftMargin = lineX - left;
        var rightTarget = (w - leftMargin) - lineX;
        right = lerp(right, rightTarget, extend);
        var topMargin = lineY - up;
        var downTarget = (h - topMargin) - lineY;
        down = lerp(down, downTarget, extend);

        // 第三阶段第一部分:纵线缩短至与横线成 4:3，同时整体保持垂直居中
        var restBottom = lineY + downTarget; // 第二阶段方块的静止落点高度
        var shrinkV = easeInOut(phase(t, S3_SHRINK_START, S3_SHRINK_END));
        var finalDown = right * 3f / 4f;
        down = lerp(down, finalDown, shrinkV);
        lineY = lerp(lineY, cy0 - finalDown * 0.5f, shrinkV);

        // 主线在第四阶段回到中心十字时，统一从这里取交点和四臂长度
        var back = easeInOut(phase(t, S4_CROSS_START, S4_CROSS_END));
        var crossX = lerp(lineX, cx0, back);
        var crossY = lerp(lineY, cy0, back);
        var leftArm = lerp(left, cx0, back);
        var rightArm = lerp(right, w - cx0, back);
        var upArm = lerp(up, cy0, back);
        var downArm = lerp(down, h - cy0, back);
        var mainLineAlpha = 1f - easeInOut(phase(t, STAGE6_LINE_FADE_MS, STAGE6_LINE_FADE_MS + 700f));

        if (mainLineAlpha > 0f && (leftArm + rightArm > 0.5f || upArm + downArm > 0.5f)) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeWidth(unit * lerp(STROKE_MAIN_START, STROKE_MAIN_END, shrink));
            paint.setColor(color(M_COLOR_OUTLINE));
            paint.setAlpha(Math.round(255f * mainLineAlpha));
            canvas.drawLine(crossX - leftArm, crossY, crossX + rightArm, crossY, paint);
            canvas.drawLine(crossX, crossY - upArm, crossX, crossY + downArm, paint);
        }

        // 第二阶段第二部分:方块从横线下方落向纵线终点；第三阶段第一部分继续下坠并在纵线终点裁剪消失
        drawDropBlocks(canvas, t, unit, crossX - leftArm, rightArm, lineY, lineY + down, restBottom);

        // 第三阶段的 4:3 细网格与打字机(第四阶段渐隐)
        var gridFade = 1f - easeInOut(phase(t, STAGE4_FADE_MS, STAGE4_FADE_MS + 700f));
        if (gridFade > 0f) {
            drawGridLines(canvas, t, unit, lineX, lineY, right, down, gridFade);
            drawTypewriters(canvas, t, lineX, lineY, right, down, gridFade);
        }

        // 第四阶段第三部分:铺满全屏的正方形细网格
        drawFullScreenGrid(canvas, t, unit, crossX, crossY, w, h, mainLineAlpha);

        // 第五、六阶段:圆角矩形、眼睛动作与过场渐隐
        drawRobotFace(canvas, t, unit, w, h, cx0, cy0);

        // 第一阶段棋子画在最上层
        if (radius > 0.3f) {
            paint.setAlpha(255);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(color(M_COLOR_ON_SURFACE));
            canvas.drawCircle(crossX, crossY, radius, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setColor(color(M_COLOR_ON_SURFACE_VARIANT));
            paint.setStrokeWidth(Math.max(unit * STROKE_GRID * 0.4f, radius * 0.12f));
            canvas.drawCircle(crossX, crossY, radius, paint);
        }
    }

    // 预置落下方块:固定 9 列，底行依次占 4+3+2=9 列刚好铺满；落点列互不重叠，顺序非按列排序
    private void initDropBlocks() {
        dropBlocks = new DropBlock[]{
            // T 形(宽3高2，底行3格)，先落在第 6 列
            new DropBlock(6, DROP_LAND_MS[0], 4250f, color(M_COLOR_TERTIARY), new float[]{
                0, 0, 3, 0, 3, 1, 2, 1, 2, 2, 1, 2, 1, 1, 0, 1
            }),
            // I 横条(宽4高1)，再落在第 0 列
            new DropBlock(0, DROP_LAND_MS[1], 4480f, color(X_COLOR_PRIMARY), new float[]{
                0, 0, 4, 0, 4, 1, 0, 1
            }),
            // O 方块(宽2高2)，最后落在第 4 列
            new DropBlock(4, DROP_LAND_MS[2], 4700f, color(M_COLOR_SECONDARY), new float[]{
                0, 0, 2, 0, 2, 2, 0, 2
            })
        };
    }

    private void drawDropBlocks(Canvas canvas, float t, float unit, float frameLeft, float frameWidth,
                                float lineY, float bottomY, float restBottom) {
        var cell = frameWidth / DROP_COLS;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(unit * STROKE_BLOCK);
        paint.setAlpha(255);
        var save = canvas.save(); // 临时裁剪在横线与纵线当前终点之间
        canvas.clipRect(0f, lineY, canvas.getWidth(), bottomY);
        for (var i = 0; i < dropBlocks.length; i++) {
            var block = dropBlocks[i];
            float bottomNow;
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

    // 行高在原 9 列方格高度基础上增加 20%，列宽为行高的 2 倍
    private float gridCellH(float right) {
        return (right / DROP_COLS) * 1.2f;
    }

    private float gridCellW(float right) {
        return gridCellH(right) * 2f;
    }

    // 固定行高列宽，从左上角横竖线起点向右/向下生长，不超出 4:3 区间
    private void drawGridLines(Canvas canvas, float t, float unit, float lineX, float lineY,
                               float right, float down, float alpha) {
        if (t < S3_GRID_START || alpha <= 0f) {
            return;
        }
        var cellW = gridCellW(right);
        var cellH = gridCellH(right);
        var finalDown = right * 3f / 4f;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.BUTT);
        paint.setStrokeWidth(unit * STROKE_GRID);
        paint.setColor(color(M_COLOR_OUTLINE_VARIANT));
        paint.setAlpha(Math.round(255f * alpha));
        var save = canvas.save();
        canvas.clipRect(lineX, lineY, lineX + right, lineY + down);

        for (var row = 1; row * cellH < finalDown - 0.5f; row++) {
            var y = lineY + row * cellH;
            var p = easeOut(phase(t, S3_GRID_START + (row - 1) * 65f, S3_GRID_START + 1400f + (row - 1) * 65f));
            canvas.drawLine(lineX, y, lineX + right * p, y, paint);
        }

        for (var col = 1; col * cellW < right - 0.5f; col++) {
            var x = lineX + col * cellW;
            var p = easeOut(phase(t, S3_GRID_START + (col - 1) * 45f, S3_GRID_START + 1400f + (col - 1) * 45f));
            canvas.drawLine(x, lineY, x, lineY + finalDown * p, paint);
        }
        canvas.restoreToCount(save);
        paint.setStrokeCap(Paint.Cap.ROUND);
    }

    // 预写每格要显示的 3 条短数据，固定索引表挑取，每次运行结果完全一致
    private void initCellTexts() {
        cellTexts = new String[TYPE_WORD_POOL][3];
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
                var idx = (row * TYPE_COL_STRIDE + col) % cellTexts.length;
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

    // 正方形细网格从中心十字向上下左右生长，铺满全屏
    private void drawFullScreenGrid(Canvas canvas, float t, float unit, float originX, float originY,
                                    int w, int h, float alpha) {
        if (t < S4_FULL_GRID_START || alpha <= 0f) {
            return;
        }
        var cell = unit * FULL_GRID_CELL_RATIO;
        var maxHalfX = Math.max(originX, w - originX);
        var maxHalfY = Math.max(originY, h - originY);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.BUTT);
        paint.setStrokeWidth(unit * STROKE_GRID);
        paint.setColor(color(M_COLOR_OUTLINE_VARIANT));
        paint.setAlpha(Math.round(255f * alpha));
        var save = canvas.save();
        canvas.clipRect(0f, 0f, w, h);

        for (var k = 1; k * cell <= maxHalfX + cell; k++) {
            var p = easeOut(phase(t, S4_FULL_GRID_START + (k - 1) * 75f,
                S4_FULL_GRID_START + 750f + (k - 1) * 75f));
            if (p <= 0f) {
                continue;
            }
            var reachY = maxHalfY * p;
            for (var dir = -1; dir <= 1; dir += 2) {
                var x = originX + dir * k * cell;
                canvas.drawLine(x, originY - reachY, x, originY + reachY, paint);
            }
        }

        for (var k = 1; k * cell <= maxHalfY + cell; k++) {
            var p = easeOut(phase(t, S4_FULL_GRID_START + (k - 1) * 65f,
                S4_FULL_GRID_START + 750f + (k - 1) * 65f));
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

    // 第五、六阶段:矩形从屏幕中心按 4:3 放大 → 四边吸附到网格线 → 弹出眼睛看右看左回中 → 一起渐隐
    private void drawRobotFace(Canvas canvas, float t, float unit, int w, int h, float cx0, float cy0) {
        if (t < STAGE5_START_MS) {
            return;
        }
        var alpha = 1f - easeInOut(phase(t, STAGE6_BOX_FADE_MS, STAGE6_BOX_FADE_MS + 700f));
        if (alpha <= 0f) {
            return;
        }
        var s5 = STAGE5_START_MS;
        var cell = unit * FULL_GRID_CELL_RATIO; // 与全屏网格格宽一致

        // 目标四条边对齐网格线:宽度约为屏幕最小尺寸 80%，上下跨格数接近 4:3
        var halfCols = Math.max(1, Math.round(unit * 0.8f / (2f * cell)));
        var halfRows = Math.max(1, Math.round(halfCols * 3f / 4f));
        var snapLeft = cx0 - halfCols * cell;
        var snapRight = cx0 + halfCols * cell;
        var snapTop = cy0 - halfRows * cell;
        var snapBottom = cy0 + halfRows * cell;

        var grow = easeOut(phase(t, s5, s5 + 1650f));
        var freeW = unit * 0.86f * grow; // 初始终点比目标网格略大一圈，再缩回到网格线上
        var freeH = freeW * 0.75f;
        var align = easeInOut(phase(t, s5 + 1300f, s5 + 2250f));
        var left = lerp(cx0 - freeW * 0.5f, snapLeft, align);
        var right = lerp(cx0 + freeW * 0.5f, snapRight, align);
        var top = lerp(cy0 - freeH * 0.5f, snapTop, align);
        var bottom = lerp(cy0 + freeH * 0.5f, snapBottom, align);

        var rw = right - left;
        var rh = bottom - top;
        var radius = rh * 0.18f;
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(TECH_BLUE);
        paint.setAlpha(Math.round(255f * alpha));
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(Math.max(unit * STROKE_MAIN_END, rh * 0.022f * grow));
        paint.setStrokeJoin(Paint.Join.ROUND);
        if (rw > 0.5f && rh > 0.5f) {
            canvas.drawRoundRect(left, top, right, bottom, radius, radius, paint);
        }

        var eyePop = easeOutBack(phase(t, s5 + 2250f, s5 + 2850f));
        if (eyePop > 0f) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(TECH_BLUE);
            paint.setAlpha(Math.round(255f * alpha));
            var eyeRx = rw * 0.068f;
            var eyeRy = rh * 0.145f;
            var spacing = rw * 0.17f;
            var eyeCy = top + rh * 0.5f;
            // 眼球在眼眶内水平移动: 右看(+1) → 回看中间(0) → 左看(-1) → 回到中间(0)
            var rightLook = easeInOut(phase(t, s5 + 2850f, s5 + 3450f));
            var leftLook = easeInOut(phase(t, s5 + 3650f, s5 + 4250f));
            var backCenter = easeInOut(phase(t, s5 + 4450f, s5 + 5050f));
            var lookX = rightLook * (1f - leftLook) - leftLook + backCenter * leftLook;
            var flatten = 1f - 0.18f * Math.abs(lookX); // 朝侧边看时略微横向压扁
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
