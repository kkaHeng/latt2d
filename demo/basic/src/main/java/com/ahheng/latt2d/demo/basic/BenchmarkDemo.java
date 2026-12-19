package com.ahheng.latt2d.demo.basic;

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
import com.ahheng.hdsl.component.layout.RefLinear;
import com.ahheng.hdsl.ref.RefLayout;
import com.ahheng.latt2d.LayoutModel;
import com.ahheng.latt2d.demo.UiPage;
import com.ahheng.latt2d.demo.basic.bench.BenchmarkEnv;
import com.ahheng.latt2d.demo.basic.bench.BenchmarkResult;
import com.ahheng.latt2d.demo.basic.bench.BenchmarkRunner;
import com.ahheng.latt2d.demo.basic.bench.BenchmarkText;
import com.ahheng.latt2d.demo.mod.android.MResMod;
import com.ahheng.latt2d.demo.mod.android.UiMod;
import com.ahheng.latt2d.demo.util.math.RandomUtils;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.textfield.TextInputLayout;

import java.util.Random;

// 基准测试 Demo(引擎逻辑在 bench 包,可单独跑 JVM)
public class BenchmarkDemo extends UiPage implements HDSL, UiMod, MResMod {

    // ===== 常量 =====

    private static final int ID_MODE_64 = 0x10001001; // 64x 坐标模式
    private static final int ID_MODE_INT32 = 0x10001002; // Int 32 坐标模式

    private static final int BOUND_64_MIN = -64; // 64x 模式下界
    private static final int BOUND_64_MAX = 63; // 64x 模式上界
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

    private TextView logView; // 日志输出
    private final SpannableStringBuilder logBuffer = new SpannableStringBuilder(); // 日志缓冲(带样式)
    private TextInputEditText countEditor; // 迭代次数
    private BottomSheetDialog runningDialog; // 运行中的测试面板(页面销毁时兜底关掉)
    private PopupMenu travelMenu; // 挂着的快速旅行菜单
    private volatile boolean destroyed; // 页面已销毁:后台线程收工后不再碰界面
    private Thread benchThread; // 当前基准线程(销毁时打断)
    private Thread initThread; // 当前初始化线程(销毁时打断)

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

    @Override
    protected void onDestroy() {
        destroyed = true; // 后台线程收工后不再回写界面
        if (runningDialog != null) {
            runningDialog.dismiss();
            runningDialog = null;
        }
        if (travelMenu != null) {
            travelMenu.dismiss();
            travelMenu = null;
        }
        if (benchThread != null) {
            benchThread.interrupt(); // 打断正在跑的枚举循环
        }
        if (initThread != null) {
            initThread.interrupt();
        }
        benchThread = null;
        initThread = null;
        logView = null;
        super.onDestroy();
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
        var menu = new PopupMenu(this, anchor, 0, X_POPUP_MENU_STYLE, 0);
        for (var i = 0; i < TRAVEL_LABELS.length; i++) {
            menu.getMenu().add(0, i, i, TRAVEL_LABELS[i]);
        }
        menu.setOnMenuItemClickListener(item -> {
            travel(item.getItemId());
            return true;
        });
        if (travelMenu != null) {
            travelMenu.dismiss();
        }
        travelMenu = menu;
        menu.setOnDismissListener(m -> {
            if (travelMenu == m) {
                travelMenu = null;
            }
        });
        menu.show();
    }

    // 执行旅行
    private void travel(int index) {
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
            default -> {
                var env = env();
                var rnd = new Random();
                travelTo(TRAVEL_LABELS[9],
                    RandomUtils.nextInt(rnd, env.leftBound(), env.rightBound()),
                    RandomUtils.nextInt(rnd, env.topBound(), env.bottomBound()));
            }
        }
    }

    // 旅行到指定坐标(单次 seek)
    private void travelTo(String label, int col, int row) {
        runTest(label, runner -> runner.seek(label, col, row));
    }

    // ===== 性能测试 =====

    // 随机滚动测试
    private void randomScroll() {
        var iterations = iterations();
        runTest("随机滚动测试", runner -> runner.scroll("随机滚动测试", iterations));
    }

    // 随机跳转测试
    private void randomSeek() {
        var iterations = iterations();
        runTest("随机跳转测试", runner -> runner.seekRandom("随机跳转测试", iterations));
    }

    // ===== 测试运行 =====

    // 测试主体
    private interface TestTask {
        BenchmarkResult run(BenchmarkRunner runner);
    }

    // 统一入口:先清空日志,子线程跑引擎,前台转圈
    private void runTest(String title, TestTask task) {
        if (destroyed || runningDialog != null) {
            return; // 已销毁/已有测试在跑,不重复开线程
        }
        clearLog();
        var dialog = new BottomSheetDialog(this,
            com.ahheng.latt2d.demo.R.style.Theme_App_BottomSheetDialog);
        dialog.setContentView(Linear(sheet -> {
            sheet.vertical();
            sheet.paddingDp(24);
            sheet.add(Text(tv -> {
                tv.text(title);
                tv.textSizeDp(18);
                tv.textColor(color(M_COLOR_ON_SURFACE));
            }), -1, -2);
            sheet.add(Text(tv -> {
                tv.text("测试运行中…");
                tv.textSizeDp(14);
                tv.textColor(color(M_COLOR_ON_SURFACE_VARIANT));
                tv.marginTopDp(8);
            }), -1, -2);
        }).get());
        dialog.setCancelable(false);
        dialog.show();
        runningDialog = dialog;
        var env = env();
        var worker = new Thread(() -> {
            var out = new SpannableStringBuilder();
            try {
                span(out, "===== " + title + " =====\n\n", colorTitle, true);
                var runner = new BenchmarkRunner(env);
                out.append(environmentLog(env));
                span(out, "# 测试信息\n", colorTitle, true);
                out.append(resultLog(task.run(runner)));
            } catch (Throwable e) {
                span(out, "测试异常: " + e + "\n", colorText, false);
            }
            var result = new SpannableStringBuilder(out);
            if (destroyed) {
                return; // 页面已关,不往主线程投递了
            }
            runOnUI(() -> {
                if (destroyed) {
                    return; // 页面已关,结果作废(对话框已在 onDestroy 收掉)
                }
                dialog.dismiss();
                if (runningDialog == dialog) {
                    runningDialog = null;
                }
                appendLog(result);
            });
        }, "latt-bench");
        benchThread = worker;
        worker.start();
    }

    // 初始状态:环境 + 一次 sync(0,0) + 布局模型
    private void initEnvironment() {
        var env = env();
        var worker = new Thread(() -> {
            var out = new SpannableStringBuilder();
            try {
                var engine = new BenchmarkRunner(env).createEngine();
                out.append(environmentLog(env));
                engine.sync(0, 0);
                out.append(modelLog(engine.getLayoutModel()));
            } catch (Throwable e) {
                span(out, "初始化异常: " + e + "\n", colorText, false);
            }
            var result = new SpannableStringBuilder(out);
            if (destroyed) {
                return;
            }
            runOnUI(() -> {
                if (!destroyed) {
                    appendLog(result);
                }
            });
        }, "latt-init");
        initThread = worker;
        worker.start();
    }

    // 当前测试环境
    private BenchmarkEnv env() {
        return new BenchmarkEnv(viewportWidth, viewportHeight, cellSize,
            leftBound, topBound, rightBound, bottomBound);
    }

    // ===== 日志 =====

    // 测试环境
    private CharSequence environmentLog(BenchmarkEnv env) {
        var out = new SpannableStringBuilder();
        span(out, "# 测试环境\n", colorTitle, true);
        line(out, "  视窗: ", env.viewWidth() + "x" + env.viewHeight());
        line(out, "  单元格: ", env.cellSize() + "x" + env.cellSize());
        line(out, "  数据边界: ", env.boundsX() + ", " + env.boundsY());
        return out;
    }

    // 布局模型状态
    private CharSequence modelLog(LayoutModel model) {
        var out = new SpannableStringBuilder();
        span(out, "\n# 布局模型\n", colorTitle, true);
        line(out, "  col: ", BenchmarkText.range(model.colStart, model.colEnd)
            + "  row: " + BenchmarkText.range(model.rowStart, model.rowEnd));
        line(out, "  offset: ", BenchmarkText.fmt(model.offsetX)
            + ", " + BenchmarkText.fmt(model.offsetY));
        line(out, "  content: ", model.contentWidth + "x" + model.contentHeight);
        return out;
    }

    // 测试结果
    private CharSequence resultLog(BenchmarkResult result) {
        var out = new SpannableStringBuilder();
        line(out, "  操作: ", result.action);
        if (result.single()) {
            line(out, "  耗时: ", BenchmarkText.time(result.totalNanos));
            line(out, "  enter: ", String.valueOf(result.enter));
            line(out, "  exit: ", String.valueOf(result.exit));
            line(out, "  撞墙: ", result.wall > 0 ? "是" : "否");
        } else {
            line(out, "  迭代: ", String.valueOf(result.iterations));
            line(out, "  撞墙: ", result.wall + " 次");
            span(out, "  总耗时: ", colorVariant, false);
            span(out, BenchmarkText.time(result.totalNanos) + "\n", colorTitle, true);
            line(out, "  平均(去极值): ", BenchmarkText.time(result.avg()) + "/次");
            line(out, "  最小: ", BenchmarkText.time(result.min()));
            line(out, "  最大: ", BenchmarkText.time(result.max()));
            line(out, "  P50: ", BenchmarkText.time(result.percentile(50)));
            line(out, "  P90: ", BenchmarkText.time(result.percentile(90)));
            line(out, "  P95: ", BenchmarkText.time(result.percentile(95)));
            line(out, "  P99: ", BenchmarkText.time(result.percentile(99)));
            line(out, "  超过阈值: ", tail(result));
        }
        out.append(modelLog(result.model));
        return out;
    }

    // 尾部阈值统计
    private static String tail(BenchmarkResult result) {
        long[] thresholds = {10_000L, 50_000L, 100_000L, 500_000L, 1_000_000L, 5_000_000L, 10_000_000L};
        var sb = new StringBuilder();
        for (var threshold : thresholds) {
            if (sb.length() > 0) sb.append(", ");
            sb.append('>').append(BenchmarkText.duration(threshold)).append(' ')
                .append(result.countAbove(threshold)).append(" 次");
        }
        return sb.toString();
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

    // ===== 工具 =====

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
