package com.ahheng.latt2d.demo.grid;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Picture;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextPaint;
import android.view.Menu;

import com.ahheng.hdsl.HDSL;
import com.ahheng.latt2d.demo.DemoPage;
import com.ahheng.latt2d.demo.menu.MenuToggle;
import com.ahheng.latt2d.demo.mod.android.UiMod;
import com.ahheng.latt2d.render.view.LattView;

// 表格类 Demo(LattView 版)：单元格内容为自身坐标
// LattLayout 版实现已整体冻结，保留在本文件末尾作对照
public class GridDemo extends DemoPage implements HDSL, UiMod {

    // 适配器范围：-50..50（101×101）
    private static final int RANGE = 50;
    // 伪无限模式范围：完整 Int32
    private static final int MIN_INT = Integer.MIN_VALUE;
    private static final int MAX_INT = Integer.MAX_VALUE;

    private static final long START_DELAY = 1000; // 首个动画启动延迟
    private static final long DURATION = 2000; // 单向动画时长
    private static final long GAP = 1000; // 动画间隔
    private static final int TARGET_WIDTH = 200; // 目标列宽(dp)
    private static final int TARGET_HEIGHT = 140; // 目标行高(dp)

    private final Handler animHandler = new Handler(Looper.getMainLooper());
    private final ValueAnimator anim = ValueAnimator.ofFloat(0f, 1f);
    private boolean verticalPhase; // false=横向拉伸列宽 true=纵向拉伸行高
    private LattView lattView; // 画布引用(供动画使用)

    private final MenuToggle int32Toggle = new MenuToggle("展开/折叠 Int32", false, checked -> {
        maxMode = checked;
        LattView latt = lattView;
        if (latt != null) {
            latt.snap();
        }
    });
    private boolean maxMode; // 伪无限模式开关(适配器边界动态读取)

    private final MenuToggle debugToggle = new MenuToggle("调试面板", false, checked -> {
        LattView latt = lattView;
        if (latt != null) {
            latt.setDebugPanelEnabled(checked);
        }
    });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        setTitle("表格 Demo");
        setContentView(build(linear(pageLayout -> {
            pageLayout.vertical();
            pageLayout.view(LattView.class, latt -> {
                latt.size(-1, -1)
                .paddingDp(16);
                lattView = latt.ref();
                lattView.setMeasureMode(LattView.MEASURE_MODE_WIDTH);
                lattView.setAdapter(new Adapter());
                lattView.seek(0, 0);
                lattView.setUserWidth(50, dp2px(220), LattView.DIMEN_GRAVITY_END);
            });
        })));

        // 尺寸动态测试：先横向拉伸列 1，间隔后再纵向拉伸行 1
        anim.setDuration(DURATION);
        anim.addUpdateListener(a -> {
            LattView latt = lattView;
            if (latt == null) return;
            float f = (float) a.getAnimatedValue();
            if (verticalPhase) {
                latt.setUserHeight(1, dp2px(45 + (TARGET_HEIGHT - 45) * f), LattView.DIMEN_GRAVITY_CENTER);
            } else {
                latt.setUserWidth(1, dp2px(80 + (TARGET_WIDTH - 80) * f), LattView.DIMEN_GRAVITY_CENTER);
            }
        });
        animHandler.postDelayed(() -> {
            verticalPhase = false;
            anim.start();
            // 横向动画结束后间隔一秒再启动纵向动画
            animHandler.postDelayed(() -> {
                if (lattView == null) return;
                verticalPhase = true;
                anim.start();
            }, DURATION + GAP);
        }, START_DELAY);
    }

    @Override
    protected boolean onCreateOptionsMenu(Menu menu) {
        int32Toggle.addTo(menu);
        debugToggle.addTo(menu);
        return true;
    }

    @Override
    protected void onDestroy() {
        animHandler.removeCallbacksAndMessages(null);
        anim.cancel();
        lattView = null;
        super.onDestroy();
    }

    // 坐标适配器：显示 (col, row)，范围随伪无限模式动态变化
    private class Adapter extends LattView.Adapter {

        @Override
        public int getLeftBound() {
            return maxMode ? MIN_INT : -RANGE;
        }

        @Override
        public int getTopBound() {
            return maxMode ? MIN_INT : -RANGE;
        }

        @Override
        public int getRightBound() {
            return maxMode ? MAX_INT : RANGE;
        }

        @Override
        public int getBottomBound() {
            return maxMode ? MAX_INT : RANGE;
        }

        @Override
        public LattView.LattHolder onCreateLattHolder(int type) {
            return new CellHolder();
        }

        @Override
        public void onBindLattHolder(LattView.LattHolder holder, int col, int row) {
            ((CellHolder) holder).onBind(col, row);
        }

    }

    // 坐标单元格(数据单元:携带文本，模拟 TextView 的测量行为，内容预录制为 Picture 回放)
    private class CellHolder extends LattView.LattHolder {

        private final TextPaint textPaint; // 文本画笔
        private final Paint borderPaint; // 边框画笔
        private final int paddingH = dp2px(16); // 水平内边距
        private final int paddingV = dp2px(12); // 垂直内边距
        private CharSequence text = ""; // 单元格文本
        private String[] textLines = new String[0]; // 按换行拆分的文本行(绑定缓存)
        private Picture picture; // 录制对象(复用，beginRecording 重置内容)
        private int pictureWidth; // 录制时的宽度
        private int pictureHeight; // 录制时的高度
        private boolean needReplay; // 是否需要重新录制(数据或尺寸变化)

        CellHolder() {
            textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            textPaint.setColor(0xff0084ff);
            textPaint.setTextSize(dp2px(18));
            borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            borderPaint.setStyle(Paint.Style.STROKE);
            borderPaint.setStrokeWidth(dp2px(0.5f));
            borderPaint.setColor(0xff808080);
        }

        // 绑定文本(列 50 为长文本，行 50 为特殊文本)
        void onBind(int col, int row) {
            if (col == 50) {
                text = "镀锌方钢做支架，\n横竖穿插更牢固。\n膨胀螺丝钉墙上，\n外包环保木实面。\n铺上床垫就是床，\n然后墙贴小软包。\n床尾再做大衣柜，\n四季衣服放得下。\n外做玻璃推拉门，\n美观大气上档次。";
            } else if (row == 50) {
                text = "重力夹死，顶级掷斗。挤岩逃兵，倾柱难输。";
            } else {
                text = "(" + col + ", " + row + ")";
            }
            textLines = text.toString().split("\n", -1); // 拆行缓存(绑定一次)
            needReplay = true; // 数据变化后重录
        }

        // 探测性宽度测量:模拟 TextView 的 UNSPECIFIED 行为(按 \n 分行取最大自然行宽，含内边距)
        private int measureNaturalWidth() {
            float max = 0;
            int start = 0;
            String s = text.toString();
            for (int i = 0; i <= s.length(); i++) {
                if (i == s.length() || s.charAt(i) == '\n') {
                    float w = textPaint.measureText(s, start, i);
                    if (w > max) max = w;
                    start = i + 1;
                }
            }
            return (int) Math.ceil(max) + paddingH * 2;
        }

        // 探测性高度测量:模拟 TextView 的 EXACTLY 宽度行为(按给定宽度换行取总高，含内边距)
        private int measureWrappedHeight(int width) {
            int contentWidth = Math.max(width - paddingH * 2, 0);
            float lineHeight = textPaint.getFontSpacing();
            int total = countWrappedLines(contentWidth);
            return (int) (total * lineHeight + paddingV * 2);
        }

        // 模拟 TextView 的测量行为:确定性采用给定值，探测性测量文本内容
        @Override
        public void onMeasure(boolean hasFixedWidth, boolean hasFixedHeight, int width, int height) {
            int measuredWidth = width;
            int measuredHeight = height;
            if (!hasFixedWidth) {
                measuredWidth = measureNaturalWidth();
            }
            if (!hasFixedHeight) {
                measuredHeight = measureWrappedHeight(measuredWidth);
            }
            setMeasuredDimension(measuredWidth, measuredHeight);
        }

        // 回放预录制的单元格内容(数据或尺寸变化后重录，录制对象复用)
        @Override
        public void draw(Canvas canvas, int width, int height) {
            if (width <= 0 || height <= 0) return;
            if (needReplay || pictureWidth != width || pictureHeight != height) {
                record(width, height);
            }
            if (picture != null) {
                picture.draw(canvas);
            }
        }

        // 预录制单元格内容(边框 + 居中文本，带内边距与裁剪；排版随录制重建，杜绝旧文本污染)
        // 预录制单元格内容(边框 + 居中文本，带内边距、换行与裁剪；两遍贪心换行，全程无 Java 分配)
        private void record(int width, int height) {
            if (picture == null) {
                picture = new Picture(); // 复用录制对象，beginRecording 会重置内容
            }
            Canvas pc = picture.beginRecording(width, height);
            pc.drawRect(0, 0, width, height, borderPaint);
            pc.clipRect(0, 0, width, height);
            int contentWidth = Math.max(width - paddingH * 2, 0);
            float lineHeight = textPaint.getFontSpacing();
            // 第一遍:贪心换行统计总行数(垂直居中需要)
            int total = countWrappedLines(contentWidth);
            // 第二遍:垂直居中并逐段绘制
            float base = paddingV + (height - paddingV * 2 - total * lineHeight) / 2f - textPaint.ascent();
            for (String line : textLines) {
                if (line.isEmpty()) {
                    base += lineHeight; // 空行占位
                    continue;
                }
                drawWrappedLine(pc, line, contentWidth, base, lineHeight);
                base += lineHeight;
            }
            picture.endRecording();
            pictureWidth = width;
            pictureHeight = height;
            needReplay = false;
        }

        // 贪心换行统计总行数
        private int countWrappedLines(int contentWidth) {
            int total = 0;
            for (String line : textLines) {
                if (line.isEmpty()) {
                    total++; // 空行占位
                    continue;
                }
                int start = 0;
                do {
                    int count = textPaint.breakText(line, start, line.length(), true, contentWidth, null);
                    if (count <= 0) break; // 宽度不足以放下任何字符
                    start += count;
                    total++;
                } while (start < line.length());
            }
            return total;
        }

        // 绘制一条源文本行(超宽按可容纳字符数贪心换行)
        private void drawWrappedLine(Canvas pc, String line, int contentWidth, float base, float lineHeight) {
            int start = 0;
            while (start < line.length()) {
                int count = textPaint.breakText(line, start, line.length(), true, contentWidth, null);
                if (count <= 0) break;
                float x = paddingH + (contentWidth - textPaint.measureText(line, start, start + count)) / 2f;
                pc.drawText(line, start, start + count, x, base, textPaint);
                base += lineHeight;
                start += count;
            }
        }

    }

}

/*
 * ===== 冻结的 LattLayout 版本(仅作对照，与 LattView 版行为一致) =====
 *
import android.animation.ValueAnimator;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.Menu;
import android.widget.TextView;

import com.ahheng.hdsl.HDSL;
import com.ahheng.latt2d.demo.DemoPage;
import com.ahheng.latt2d.demo.menu.MenuToggle;
import com.ahheng.latt2d.demo.mod.android.UiMod;
import com.ahheng.latt2d.render.layout.LattLayout;

// 表格类 Demo：单元格内容为自身坐标
public class GridDemo extends DemoPage implements HDSL, UiMod {

    // 适配器范围：-50..50（101×101）
    private static final int RANGE = 50;
    // 伪无限模式范围：完整 Int32
    private static final int MIN_INT = Integer.MIN_VALUE;
    private static final int MAX_INT = Integer.MAX_VALUE;

    private static final long START_DELAY = 1000; // 首个动画启动延迟
    private static final long DURATION = 2000; // 单向动画时长
    private static final long GAP = 1000; // 动画间隔
    private static final int TARGET_WIDTH = 200; // 目标列宽(dp)
    private static final int TARGET_HEIGHT = 140; // 目标行高(dp)

    private final Handler animHandler = new Handler(Looper.getMainLooper());
    private final ValueAnimator anim = ValueAnimator.ofFloat(0f, 1f);
    private boolean verticalPhase; // false=横向拉伸列宽 true=纵向拉伸行高
    private LattLayout lattLayout; // 布局引用(供动画使用)

    private final MenuToggle int32Toggle = new MenuToggle("展开/折叠 Int32", false, checked -> {
        maxMode = checked;
        LattLayout latt = lattLayout;
        if (latt != null) {
            latt.snap();
        }
    });
    private boolean maxMode; // 伪无限模式开关(适配器边界动态读取)

    private final MenuToggle debugToggle = new MenuToggle("调试面板", false, checked -> {
        LattLayout latt = lattLayout;
        if (latt != null) {
            latt.setDebugPanelEnabled(checked);
        }
    });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        setTitle("表格 Demo");
        setContentView(build(linear(pageLayout -> {
            pageLayout.vertical();
            pageLayout.view(LattLayout.class, latt -> {
                latt.size(-1, -1)
                .paddingDp(16);
                lattLayout = latt.ref();
                lattLayout.setMeasureMode(LattLayout.MEASURE_MODE_WIDTH);
                lattLayout.setAdapter(new Adapter());
                lattLayout.seek(0, 0);
                lattLayout.setUserWidth(50, dp2px(220), LattLayout.DIMEN_GRAVITY_END);
            });
        })));

        // 尺寸动态测试：先横向拉伸列 1，间隔后再纵向拉伸行 1
        anim.setDuration(DURATION);
        anim.addUpdateListener(a -> {
            LattLayout latt = lattLayout;
            if (latt == null) return;
            float f = (float) a.getAnimatedValue();
            if (verticalPhase) {
                latt.setUserHeight(1, dp2px(45 + (TARGET_HEIGHT - 45) * f), LattLayout.DIMEN_GRAVITY_CENTER);
            } else {
                latt.setUserWidth(1, dp2px(80 + (TARGET_WIDTH - 80) * f), LattLayout.DIMEN_GRAVITY_CENTER);
            }
        });
        animHandler.postDelayed(() -> {
            verticalPhase = false;
            anim.start();
            // 横向动画结束后间隔一秒再启动纵向动画
            animHandler.postDelayed(() -> {
                if (lattLayout == null) return;
                verticalPhase = true;
                anim.start();
            }, DURATION + GAP);
        }, START_DELAY);
    }

    @Override
    protected boolean onCreateOptionsMenu(Menu menu) {
        int32Toggle.addTo(menu);
        debugToggle.addTo(menu);
        return true;
    }

    @Override
    protected void onDestroy() {
        animHandler.removeCallbacksAndMessages(null);
        anim.cancel();
        lattLayout = null;
        super.onDestroy();
    }

    // 坐标适配器：显示 (col, row)，范围随伪无限模式动态变化
    private class Adapter extends LattLayout.Adapter {

        @Override
        public int getLeftBound() {
            return maxMode ? MIN_INT : -RANGE;
        }

        @Override
        public int getTopBound() {
            return maxMode ? MIN_INT : -RANGE;
        }

        @Override
        public int getRightBound() {
            return maxMode ? MAX_INT : RANGE;
        }

        @Override
        public int getBottomBound() {
            return maxMode ? MAX_INT : RANGE;
        }

        @Override
        public LattLayout.LattHolder onCreateLattHolder(int type) {
            TextView cell = build(text(t -> {
                t.textColor(0xff0084ff)
                .textSizeDp(18)
                .paddingHorizontalDp(16)
                .paddingVerticalDp(12)
                .gravity(Gravity.CENTER);
                GradientDrawable gd = new GradientDrawable();
                gd.setStroke(dp2px(0.5f), 0xff808080);
                t.background(gd);
            }));
            return new LattLayout.LattHolder(cell);
        }

        @Override
        public void onBindLattHolder(LattLayout.LattHolder holder, int col, int row) {
            TextView tv = (TextView) holder.contentView;
            tv.setText("(" + col + ", " + row + ")");
            if (col == 50) {
                tv.setText("镀锌方钢做支架，\n横竖穿插更牢固。\n膨胀螺丝钉墙上，\n外包环保木实面。\n铺上床垫就是床，\n然后墙贴小软包。\n床尾再做大衣柜，\n四季衣服放得下。\n外做玻璃推拉门，\n美观大气上档次。");
            }
            if (row == 50) {
                tv.setText("重力夹死，顶级掷斗。挤岩逃兵，倾柱难输。");
            }
        }

    }

}

===== 冻结结束 ===== */
