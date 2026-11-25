package com.ahheng.latt2d.demo.basic;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;

import com.ahheng.hdsl.HDSL;
import com.ahheng.hdsl.component.Component;
import com.ahheng.hdsl.ref.RefLayout;
import com.ahheng.hdsl.component.layout.RefLinear;
import com.ahheng.latt2d.LayoutModel;
import com.ahheng.latt2d.demo.UiPage;
import com.ahheng.latt2d.demo.mod.android.MResMod;
import com.ahheng.latt2d.demo.mod.android.UiMod;
import com.ahheng.latt2d.service.LayoutEngine;
import com.ahheng.latt2d.service.impl.LattLayoutEngine;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.Arrays;
import java.util.Locale;
import java.util.Random;

// 基准测试 Demo
public class BenchmarkDemo extends UiPage implements HDSL, UiMod, MResMod {

    // ===== 常量 =====

    private static final int ID_MODE_64 = 0x10001001; // 64x 坐标模式
    private static final int ID_MODE_INT32 = 0x10001002; // Int 32 坐标模式

    private static final int BOUND_64_MIN = -64; // 64x 模式下界
    private static final int BOUND_64_MAX = 63; // 64x 模式上界
    private static final int[] SCROLL_STEPS = {8, 16, 32, 64, 128, 256, 512}; // 随机滚动步进
    private static final int DEFAULT_ITERATIONS = 1000; // 默认迭代次数

    // 快速旅行菜单项(复刻 TravellerMenuItem)
    private static final String[] TRAVEL_LABELS = {
        "回到原点", "去左上角", "去最上面", "去右上角", "去最右边",
        "去右下角", "去最下面", "去左下角", "去最左边", "随机传送"
    };

    // ===== 字段 =====

    // 数据边界(默认 64x)
    private int leftBound = BOUND_64_MIN;
    private int topBound = BOUND_64_MIN;
    private int rightBound = BOUND_64_MAX;
    private int bottomBound = BOUND_64_MAX;

    private int viewportWidth; // 视窗宽(屏幕宽)
    private int viewportHeight; // 视窗高(屏幕高)
    private int cellSize; // 单元格尺寸(屏幕最小边的八分之一)

    private final Counters counters = new Counters(); // 引擎回调计数

    private TextView logView; // 日志输出
    private final SpannableStringBuilder logBuffer = new SpannableStringBuilder(); // 日志缓冲(带样式)
    private TextInputEditText countEditor; // 迭代次数

    // 日志配色
    private int colorTitle; // 标题
    private int colorText; // 正文
    private int colorVariant; // 次要

    // ===== 生命周期 =====

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("基准测试");
        viewportWidth = getScreenWidth();
        viewportHeight = getScreenHeight();
        cellSize = Math.min(viewportWidth, viewportHeight) / 8;
        colorTitle = color(X_COLOR_PRIMARY);
        colorText = color(M_COLOR_ON_SURFACE);
        colorVariant = color(M_COLOR_ON_SURFACE_VARIANT);
        setContentView(Linear(page -> {
            page.size(-1, -1);
            page.vertical();
            buildLogArea(page);
            buildControlArea(page);
        }).get());
        initEnvironment();
    }

    // ===== 界面 =====

    // 上半:日志区
    private void buildLogArea(RefLinear<LinearLayout, ?> page) {
        page.add(Scroll(scroll -> {
            page.weight(scroll, 1);
            scroll.width(-1)
            .height(0)
            .fill();
            scroll.add(Text(tv -> {
                tv.width(-1)
                .textSizeDp(12)
                .marginDp(8)
                .paddingDp(12)
                .selectable()
                .background(logBackground())
                .text("");
                logView = tv.ref();
            }));
        }));
    }

    // 日志框背景:低层级容器色 + 圆角描边
    private GradientDrawable logBackground() {
        var background = new GradientDrawable();
        background.setColor(color(M_COLOR_SURFACE_CONTAINER_LOW));
        background.setCornerRadius(dp2px(12));
        background.setStroke(dp2px(1), color(M_COLOR_OUTLINE_VARIANT));
        return background;
    }

    // 下半:操作区
    private void buildControlArea(RefLinear<LinearLayout, ?> page) {
        page.add(Scroll(bottom -> {
            page.weight(bottom, 1);
            bottom.width(-1)
            .height(0);
            bottom.add(Linear(content -> {
                content.vertical()
                .paddingDp(8, 0, 8, 16);
                buildQuickOps(content);
                buildPerfTests(content);
            }), -1, -2);
        }));
    }

    // 快捷操作
    private void buildQuickOps(RefLinear<LinearLayout, ?> content) {
        content.add(accent("# 快捷操作"));
        content.add(Linear(btnLayout -> {
            btnLayout.gravity(Gravity.CENTER_VERTICAL);
            // 数据范围:64x / Int 32(单选)
            btnLayout.layout(new MaterialButtonToggleGroup(this, null,
                    com.google.android.material.R.attr.materialButtonToggleGroupStyle),
                -2, -2, this::buildModeToggle);
            // 回到原点
            btnLayout.add(Text(MaterialButton.class, null,
                    com.google.android.material.R.attr.materialButtonOutlinedStyle, btn -> {
                btnLayout.weight(btn, 1);
                btn.text("回到原点");
                btn.marginHorizontalDp(8);
                btn.onClick(v -> travelTo("回到原点", 0, 0));
            }));
            // 快速旅行(弹出菜单)
            btnLayout.add(Text(MaterialButton.class, null,
                    com.google.android.material.R.attr.materialButtonOutlinedStyle, btn -> {
                btnLayout.weight(btn, 1);
                btn.text("快速旅行");
                btn.onClick(this::showTravelMenu);
            }));
        }), -1, -2);
    }

    // 性能测试
    private void buildPerfTests(RefLinear<LinearLayout, ?> content) {
        content.add(accent("# 性能测试"));
        buildCountInput(content);
        content.add(Text(MaterialButton.class, btn -> {
            btn.text("随机滚动测试")
            .marginTopDp(8)
            .onClick(v -> randomScroll());
        }), -1, -2);
        content.add(Text(MaterialButton.class, btn -> {
            btn.text("随机跳转测试")
            .marginTopDp(4)
            .onClick(v -> randomSeek());
        }), -1, -2);
        content.add(Text(MaterialButton.class, null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle, btn -> {
            btn.text("复制日志")
            .marginTopDp(8)
            .onClick(v -> copyLog());
        }), -1, -2);
    }

    // 复制日志到剪贴板
    private void copyLog() {
        if (logBuffer.length() == 0) {
            postText("没有可复制的日志");
            return;
        }
        var clipboard = (ClipboardManager) myContext().getSystemService(CLIPBOARD_SERVICE);
        if (clipboard == null) {
            postText("剪贴板不可用");
            return;
        }
        clipboard.setPrimaryClip(ClipData.newPlainText("latt-bench", logBuffer.toString()));
        postText("日志已复制");
    }

    // 迭代次数输入框
    private void buildCountInput(RefLinear<LinearLayout, ?> content) {
        content.layout(TextInputLayout.class, -1, -2, inputLayout -> {
            inputLayout.ref().setHint("迭代次数");
            var editor = Text(TextInputEditText.class, edit -> {
                edit.background(null); // 去掉自带背景,不然 TextInputLayout 的 M3 描边显示不出来
                edit.minHeightDp(54)
                .paddingDp(12)
                .text(String.valueOf(DEFAULT_ITERATIONS));
                var field = edit.ref();
                countEditor = field;
                field.setInputType(InputType.TYPE_CLASS_NUMBER);
                field.setFilters(new InputFilter[]{new PositiveIntFilter()});
                field.setTextColor(color(M_COLOR_ON_SURFACE));
                field.setTypeface(Typeface.create(field.getTypeface(), Typeface.NORMAL));
            }).get();
            inputLayout.view(editor, -1, -2);
        });
    }

    // 数据范围开关(64x / Int 32)
    private void buildModeToggle(RefLayout<MaterialButtonToggleGroup, ?> ref) {
        var group = ref.ref();
        group.setSingleSelection(true); // 单选
        group.setSelectionRequired(true); // 不能全不选
        ref.add(Text(MaterialButton.class, null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle, btn -> {
            btn.id(ID_MODE_64)
            .text("64x");
            btn.ref().setCheckable(true);
        }));
        ref.add(Text(MaterialButton.class, null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle, btn -> {
            btn.id(ID_MODE_INT32)
            .text("Int 32");
            btn.ref().setCheckable(true);
        }));
        group.addOnButtonCheckedListener((g, id, checked) -> {
            if (!checked) return;
            applyBounds(id == ID_MODE_INT32);
        });
        group.check(ID_MODE_64);
    }

    // 应用数据范围
    private void applyBounds(boolean int32) {
        leftBound = int32 ? Integer.MIN_VALUE : BOUND_64_MIN;
        topBound = int32 ? Integer.MIN_VALUE : BOUND_64_MIN;
        rightBound = int32 ? Integer.MAX_VALUE : BOUND_64_MAX;
        bottomBound = int32 ? Integer.MAX_VALUE : BOUND_64_MAX;
    }

    // 快速旅行弹出菜单(复刻 TravellerMenuItem:九个方位 + 随机传送)
    private void showTravelMenu(View anchor) {
        var menu = new PopupMenu(this, anchor, 0,
            com.google.android.material.R.attr.popupMenuStyle, 0);
        for (var i = 0; i < TRAVEL_LABELS.length; i++) {
            menu.getMenu().add(0, i, i, TRAVEL_LABELS[i]);
        }
        menu.setOnMenuItemClickListener(item -> {
            travel(item.getItemId());
            return true;
        });
        menu.show();
    }

    // 执行旅行
    private void travel(int index) {
        var rnd = new Random();
        switch (index) {
            case 0 -> travelTo(TRAVEL_LABELS[0], 0, 0);
            case 1 -> travelTo(TRAVEL_LABELS[1], leftBound, topBound);
            case 2 -> travelTo(TRAVEL_LABELS[2], 0, topBound);
            case 3 -> travelTo(TRAVEL_LABELS[3], rightBound, topBound);
            case 4 -> travelTo(TRAVEL_LABELS[4], rightBound, 0);
            case 5 -> travelTo(TRAVEL_LABELS[5], rightBound, bottomBound);
            case 6 -> travelTo(TRAVEL_LABELS[6], 0, bottomBound);
            case 7 -> travelTo(TRAVEL_LABELS[7], leftBound, bottomBound);
            case 8 -> travelTo(TRAVEL_LABELS[8], leftBound, 0);
            default -> travelTo(TRAVEL_LABELS[9],
                randomInBounds(rnd, leftBound, rightBound),
                randomInBounds(rnd, topBound, bottomBound));
        }
    }

    // 旅行到指定坐标(单次 seek,统计回调)
    private void travelTo(String label, int col, int row) {
        runTest(label, engine -> {
            var samples = new long[1];
            var t0 = System.nanoTime();
            counters.clear();
            engine.seek(col, row);
            samples[0] = System.nanoTime() - t0;
            return travelLog("seek(" + col + ", " + row + ")", samples,
                engine.getLayoutModel(), touchesBound(engine));
        });
    }

    // ===== 性能测试 =====

    // 随机滚动测试
    private void randomScroll() {
        var iterations = iterations();
        runTest("随机滚动测试", engine -> {
            counters.clear();
            var wall = 0;
            var rnd = new Random();
            var samples = new long[iterations];
            var start = System.nanoTime();
            for (var i = 0; i < iterations; i++) {
                var step = SCROLL_STEPS[rnd.nextInt(SCROLL_STEPS.length)];
                var sign = rnd.nextBoolean() ? 1 : -1;
                var t0 = System.nanoTime();
                engine.sync(sign * step, sign * step);
                samples[i] = System.nanoTime() - t0;
                if (touchesBound(engine)) wall++;
            }
            var total = System.nanoTime() - start;
            var out = new SpannableStringBuilder();
            out.append(metricsLog("sync", iterations, wall, samples, total));
            out.append(modelLog(engine.getLayoutModel()));
            return out;
        });
    }

    // 随机跳转测试
    private void randomSeek() {
        var iterations = iterations();
        runTest("随机跳转测试", engine -> {
            counters.clear();
            var wall = 0;
            var rnd = new Random();
            var samples = new long[iterations];
            var start = System.nanoTime();
            for (var i = 0; i < iterations; i++) {
                var col = randomInBounds(rnd, leftBound, rightBound);
                var row = randomInBounds(rnd, topBound, bottomBound);
                var t0 = System.nanoTime();
                engine.seek(col, row); // 合法范围内恒成功
                samples[i] = System.nanoTime() - t0;
                if (touchesBound(engine)) wall++;
            }
            var total = System.nanoTime() - start;
            var out = new SpannableStringBuilder();
            out.append(metricsLog("seek", iterations, wall, samples, total));
            out.append(modelLog(engine.getLayoutModel()));
            return out;
        });
    }

    // ===== 测试基础设施 =====

    // 测试主体
    private interface TestTask {
        CharSequence run(LattLayoutEngine engine);
    }

    // 统一入口:先清空日志,子线程跑引擎,前台转圈
    private void runTest(String title, TestTask task) {
        clearLog();
        var dialog = new AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage("测试运行中…")
            .setCancelable(false)
            .create();
        dialog.show();
        new Thread(() -> {
            var out = new SpannableStringBuilder();
            try {
                span(out, "===== " + title + " =====\n\n", colorTitle, true);
                var engine = createEngine();
                out.append(environmentLog());
                span(out, "\n# 测试信息\n", colorTitle, true);
                out.append(task.run(engine));
            } catch (Throwable e) {
                span(out, "测试异常: " + e + "\n", colorText, false);
            }
            var result = new SpannableStringBuilder(out);
            runOnUI(() -> {
                dialog.dismiss();
                appendLog(result);
            });
        }, "latt-bench").start();
    }

    // 初始状态:环境 + 一次 sync(0,0) + 布局模型
    private void initEnvironment() {
        new Thread(() -> {
            var out = new SpannableStringBuilder();
            try {
                var engine = createEngine();
                out.append(environmentLog());
                engine.sync(0, 0);
                out.append(modelLog(engine.getLayoutModel()));
            } catch (Throwable e) {
                span(out, "初始化异常: " + e + "\n", colorText, false);
            }
            var result = new SpannableStringBuilder(out);
            runOnUI(() -> appendLog(result));
        }, "latt-init").start();
    }

    // 创建被测引擎(平台交互只计数,不渲染)
    private LattLayoutEngine createEngine() {
        var engine = new LattLayoutEngine(new LayoutEngine.BoundaryInterface() {
            @Override
            public int getLeftBound() {
                return leftBound;
            }

            @Override
            public int getTopBound() {
                return topBound;
            }

            @Override
            public int getRightBound() {
                return rightBound;
            }

            @Override
            public int getBottomBound() {
                return bottomBound;
            }
        }, new LayoutEngine.PlatformInterface() {
            @Override
            public void preCol(int col, int rowStart, int rowEnd) {
                // 恒为 0,不统计
            }

            @Override
            public void preRow(int row, int colStart, int colEnd) {
                // 恒为 0,不统计
            }

            @Override
            public void enter(int col, int row) {
                counters.enter++;
            }

            @Override
            public void exit(int col, int row) {
                counters.exit++;
            }

            @Override
            public void onPreDiff(int colStart, int rowStart, int colEnd, int rowEnd) {
            }

            @Override
            public void onPostDiff(LayoutModel model) {
            }

            @Override
            public int getColWidth(int col) {
                return cellSize;
            }

            @Override
            public int getRowHeight(int row) {
                return cellSize;
            }
        });
        engine.setWindowWidth(viewportWidth);
        engine.setWindowHeight(viewportHeight);
        engine.setMeasureMode(LayoutEngine.MEASURE_MODE_NONE);
        engine.reset();
        engine.seek(0, 0);
        return engine;
    }

    // ===== 日志 =====

    // 测试环境
    private CharSequence environmentLog() {
        var out = new SpannableStringBuilder();
        span(out, "# 测试环境\n", colorTitle, true);
        line(out, "  视窗: ", viewportWidth + "x" + viewportHeight);
        line(out, "  单元格: ", cellSize + "x" + cellSize);
        line(out, "  数据边界: ", range(leftBound, rightBound) + ", " + range(topBound, bottomBound));
        return out;
    }

    // 布局模型状态
    private CharSequence modelLog(LayoutModel model) {
        var out = new SpannableStringBuilder();
        span(out, "\n# 布局模型\n", colorTitle, true);
        line(out, "  col: ", range(model.colStart, model.colEnd)
            + "  row: " + range(model.rowStart, model.rowEnd));
        line(out, "  offset: ", fmt(model.offsetX) + ", " + fmt(model.offsetY));
        line(out, "  content: ", model.contentWidth + "x" + model.contentHeight);
        return out;
    }

    // 单次操作:耗时 + 回调计数 + 撞墙
    private CharSequence travelLog(String action, long[] samples, LayoutModel model, boolean wall) {
        var out = new SpannableStringBuilder();
        line(out, "  操作: ", action);
        line(out, "  耗时: ", time(samples[0]));
        line(out, "  enter: ", String.valueOf(counters.enter));
        line(out, "  exit: ", String.valueOf(counters.exit));
        line(out, "  撞墙: ", wall ? "是" : "否");
        return out;
    }

    // 性能指标(含分位数)
    private CharSequence metricsLog(String unit, int iterations, int wall,
                                    long[] samples, long total) {
        var out = new SpannableStringBuilder();
        var sorted = samples.clone();
        Arrays.sort(sorted);
        line(out, "  操作: ", unit);
        line(out, "  迭代: ", String.valueOf(iterations));
        line(out, "  撞墙: ", wall + " 次");
        span(out, "  总耗时: ", colorVariant, false);
        span(out, time(total) + "\n", colorTitle, true);
        line(out, "  平均: ", time(total / (double) iterations) + "/次");
        line(out, "  最小: ", time(sorted[0]));
        line(out, "  最大: ", time(sorted[sorted.length - 1]));
        line(out, "  P50: ", time(percentile(sorted, 50)));
        line(out, "  P90: ", time(percentile(sorted, 90)));
        line(out, "  P95: ", time(percentile(sorted, 95)));
        line(out, "  P99: ", time(percentile(sorted, 99)));
        return out;
    }

    // 追加一行(次要标签 + 正文值)
    private void line(SpannableStringBuilder out, String label, String value) {
        span(out, label, colorVariant, false);
        span(out, value + "\n", colorText, false);
    }

    // 追加带颜色的片段
    private static void span(SpannableStringBuilder out, CharSequence text, int color, boolean bold) {
        var start = out.length();
        out.append(text);
        var end = out.length();
        out.setSpan(new ForegroundColorSpan(color), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (bold) {
            out.setSpan(new StyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
    }

    // 追加日志
    private void appendLog(CharSequence text) {
        if (logView == null) return;
        logBuffer.append(text);
        logView.setText(logBuffer);
    }

    // 清空日志
    private void clearLog() {
        logBuffer.clear();
        if (logView != null) logView.setText("");
    }

    // ===== 工具 =====

    // 时间格式化:小于 1ms 用 ns,否则用 ms
    private static String time(double nanos) {
        if (nanos < 1e6) {
            return String.format(Locale.US, "%.0f ns", nanos);
        }
        return String.format(Locale.US, "%.3f ms", nanos / 1e6);
    }

    private static String fmt(float value) {
        return String.format(Locale.US, "%.1f", value);
    }

    // 闭区间格式化 [x,y]
    private static String range(int low, int high) {
        return "[" + low + "," + high + "]";
    }

    // 最近秩分位数
    private static long percentile(long[] sorted, int p) {
        if (sorted.length == 0) return 0;
        var rank = (int) Math.ceil(sorted.length * p / 100.0) - 1;
        return sorted[Math.max(0, Math.min(sorted.length - 1, rank))];
    }

    // 是否触及任意数据边界(多边合并为一次)
    private static boolean touchesBound(LayoutEngine engine) {
        return engine.isAtLeftBound() || engine.isAtTopBound()
            || engine.isAtRightBound() || engine.isAtBottomBound();
    }

    // 范围内随机整数(闭区间,跨度最长 2^32,用 long 防溢出)
    private static int randomInBounds(Random rnd, int low, int high) {
        if (low >= high) return low;
        var span = (long) high - low + 1;
        return (int) (low + nextLong(rnd, span));
    }

    // [0, bound) 的均匀随机 long(拒绝采样,兼容低版本 API)
    private static long nextLong(Random rnd, long bound) {
        long bits;
        long value;
        do {
            bits = rnd.nextLong() >>> 1; // 非负
            value = bits % bound;
        } while (bits - value + (bound - 1) < 0L); // 消除取模偏差
        return value;
    }

    // 迭代次数
    private int iterations() {
        if (countEditor == null) return DEFAULT_ITERATIONS;
        try {
            var text = countEditor.getText();
            var value = text == null ? 0 : Integer.parseInt(text.toString().trim());
            return Math.max(1, value);
        } catch (NumberFormatException e) {
            return DEFAULT_ITERATIONS;
        }
    }

    // 创建强调色副标题
    private Component<TextView, ?> accent(CharSequence title) {
        return Text(tv -> {
            tv.textSizeDp(14)
            .textColor(colorTitle)
            .marginTopDp(8)
            .typeface(Typeface.BOLD)
            .text(title);
        });
    }

    // ===== 内部类 =====

    // 引擎回调计数
    private static final class Counters {

        long enter;
        long exit;

        void clear() {
            enter = exit = 0;
        }

    }

    // 只允许大于 0 的整数
    private static final class PositiveIntFilter implements InputFilter {

        @Override
        public CharSequence filter(CharSequence source, int start, int end, Spanned dest,
                                   int dstart, int dend) {
            var text = dest.toString().substring(0, dstart)
                + source.subSequence(start, end)
                + dest.toString().substring(dend);
            if (text.isEmpty()) return null; // 允许清空
            if (!text.matches("\\d+")) return "";
            try {
                if (Integer.parseInt(text) <= 0) return ""; // 拒绝 0 与前导零
            } catch (NumberFormatException e) {
                return ""; // 溢出
            }
            return null;
        }

    }

}
