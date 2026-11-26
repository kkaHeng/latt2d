package com.ahheng.latt2d.demo.basic.bench;

import com.ahheng.latt2d.LayoutModel;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

// 基准测试报告生成器(JVM 专用,App 不引用)
// 运行方式:
//   javac -cp <latt2d classes> -d out bench/*.java
//   java -cp <latt2d classes>:out com.ahheng.latt2d.demo.basic.bench.BenchmarkReport <输出文件>
public final class BenchmarkReport {

    private static final int ITERATIONS = 1000; // 迭代次数
    private static final int VIEW_W = 1080; // 视窗宽
    private static final int VIEW_H = 2400; // 视窗高
    private static final int CELL = 135; // 单元格尺寸

    // 尾部阈值档位(纳秒):10µs / 50µs / 100µs / 500µs / 1ms / 5ms / 10ms
    private static final long[] TAIL_THRESHOLDS = {
        10_000L, 50_000L, 100_000L, 500_000L, 1_000_000L, 5_000_000L, 10_000_000L
    };

    public static void main(String[] args) throws IOException {
        var out = new File(args.length > 0 ? args[0] : "基准测试结果.txt");
        var sb = new StringBuilder();
        sb.append("# Latt2D 布局引擎基准测试报告\n\n");
        sb.append("生成时间: ")
            .append(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date()))
            .append("\n\n");

        // 第 1 步:预热(忽略输出)
        step(sb, 1, "预热",
            "先跑一轮完整流程,让 JIT 完成编译与热路径优化。本步输出全部丢弃,不参与统计。");
        var warm = new BenchmarkRunner(new BenchmarkEnv(VIEW_W, VIEW_H, CELL, -64, -64, 63, 63));
        warm.scroll("预热", ITERATIONS);
        warm.seekRandom("预热", ITERATIONS);
        warm.seek("预热", 0, 0);
        sb.append("  (预热完成,输出忽略)\n\n");

        // 第 2~5 步:64x
        sb.append("## 64x 模式\n\n");
        runMode(sb, "64x", -64, -64, 63, 63, 2);

        // 第 6 步:Int 32
        sb.append("## Int 32 模式\n\n");
        runMode(sb, "Int 32", Integer.MIN_VALUE, Integer.MIN_VALUE,
            Integer.MAX_VALUE, Integer.MAX_VALUE, 2);

        // 指标释义
        sb.append("## 指标释义\n\n");
        sb.append("- **操作**:本步调用的引擎接口,`sync` 为帧间位移同步,`seek` 为距离无关跳转。\n");
        sb.append("- **迭代**:本步重复执行的次数。\n");
        sb.append("- **撞墙**:每次迭代/单次操作结束后,视窗是否已经贴住数据的任意边界")
            .append("(左/右/上/下同时贴住只计一次)。\n");
        sb.append("  这是滚动到数据边缘的**正常状态**,不是错误、异常或崩溃;次数多只说明随机游走")
            .append("经常走到数据边缘。\n");
        sb.append("- **总耗时**:整步从开始到结束的墙钟时间。\n");
        sb.append("- **平均(去极值)**:单次迭代耗时去掉最低与最高各一个后取平均,避免瞬时抖动污染。\n");
        sb.append("- **最小/最大**:单次迭代耗时中的最小/最大值,反映最坏情况。\n");
        sb.append("- **P50/P90/P95/P99**:分位数,分别表示 50%/90%/95%/99% 的迭代不超过该耗时。\n");
        sb.append("- **超过阈值**:单次迭代超过 10µs/50µs/100µs/500µs/1ms/5ms/10ms 的次数,用于观察 P99 之外的尾部厚度。\n");
        sb.append("  偶发一两次通常来自 GC 或系统调度抖动,不代表引擎错误;持续增长才值得关注。\n");
        sb.append("- **enter/exit**:引擎通知平台加载/卸载单元格的次数,单次跳转时可用来核对视窗格数。\n");
        sb.append("- **布局模型**:\n");
        sb.append("  - `col`/`row`:视窗覆盖的列/行闭区间;\n");
        sb.append("  - `offset`:内容整体偏移,取值在 (-单元格尺寸, 0],负值表示内容向左/上偏移;\n");
        sb.append("  - `content`:视窗内容的总像素尺寸,通常略大于视窗本身。\n");

        try (var stream = new FileOutputStream(out)) {
            stream.write(sb.toString().getBytes(StandardCharsets.UTF_8));
        }
        System.out.println("已写入 " + out.getAbsolutePath() + " (" + sb.length() + " 字符)");
    }

    // 跑一种模式下的第 2~5 步
    private static void runMode(StringBuilder sb, String name, int left, int top, int right, int bottom,
                                int startStep) {
        var env = new BenchmarkEnv(VIEW_W, VIEW_H, CELL, left, top, right, bottom);
        var runner = new BenchmarkRunner(env);
        sb.append("测试环境: 视窗 ").append(env.viewWidth()).append('x').append(env.viewHeight())
            .append(",单元格 ").append(env.cellSize()).append('x').append(env.cellSize())
            .append(",数据边界 ").append(env.boundsX()).append(' ').append(env.boundsY()).append("\n\n");

        var step = startStep;
        step(sb, step++, "随机滚动测试(" + ITERATIONS + " 次)",
            "每次迭代随机取步进 " + "8/16/32/64/128/256/512" + " 与正负方向,调用 sync 让内容按该位移滚动;"
                + "衡量帧间高频滚动的开销。");
        append(sb, runner.scroll("随机滚动测试", ITERATIONS));

        step(sb, step++, "随机跳转测试(" + ITERATIONS + " 次)",
            "每次迭代在数据边界内随机取坐标,调用 seek 做距离无关跳转;"
                + "衡量跳转到任意位置的开销,越界与否与耗时无关。");
        append(sb, runner.seekRandom("随机跳转测试", ITERATIONS));

        step(sb, step++, "回到原点",
            "单次 seek(0, 0),验证跳回原点后视窗与偏移是否规整。");
        append(sb, runner.seek("回到原点", 0, 0));

        step(sb, step, "快速旅行(右下角)",
            "单次 seek(" + right + ", " + bottom + "),验证跳到数据最右下角后的视窗与贴边状态。");
        append(sb, runner.seek("快速旅行(右下角)", right, bottom));
    }

    // 步骤标题与说明
    private static void step(StringBuilder sb, int index, String title, String intro) {
        sb.append("### 第 ").append(index).append(" 步:").append(title).append("\n\n");
        sb.append("说明:").append(intro).append("\n\n");
    }

    // 结果输出
    private static void append(StringBuilder sb, BenchmarkResult r) {
        sb.append("操作: ").append(r.action).append('\n');
        if (r.single()) {
            sb.append("耗时: ").append(BenchmarkText.time(r.totalNanos)).append('\n');
            sb.append("enter: ").append(r.enter).append('\n');
            sb.append("exit: ").append(r.exit).append('\n');
            sb.append("撞墙: ").append(r.wall > 0 ? "是" : "否").append('\n');
        } else {
            sb.append("迭代: ").append(r.iterations).append('\n');
            sb.append("撞墙: ").append(r.wall).append(" 次\n");
            sb.append("总耗时: ").append(BenchmarkText.time(r.totalNanos)).append('\n');
            sb.append("平均(去极值): ").append(BenchmarkText.time(r.avg())).append("/次\n");
            sb.append("最小: ").append(BenchmarkText.time(r.min())).append('\n');
            sb.append("最大: ").append(BenchmarkText.time(r.max())).append('\n');
            sb.append("P50: ").append(BenchmarkText.time(r.percentile(50))).append('\n');
            sb.append("P90: ").append(BenchmarkText.time(r.percentile(90))).append('\n');
            sb.append("P95: ").append(BenchmarkText.time(r.percentile(95))).append('\n');
            sb.append("P99: ").append(BenchmarkText.time(r.percentile(99))).append('\n');
            sb.append("超过阈值: ").append(tail(r)).append('\n');
        }
        sb.append(model(r.model)).append('\n');
    }

    // 尾部阈值统计
    private static String tail(BenchmarkResult r) {
        var sb = new StringBuilder();
        for (var threshold : TAIL_THRESHOLDS) {
            if (sb.length() > 0) sb.append(", ");
            sb.append('>').append(BenchmarkText.duration(threshold)).append(' ')
                .append(r.countAbove(threshold)).append(" 次");
        }
        return sb.toString();
    }

    // 布局模型输出
    private static String model(LayoutModel model) {
        return "布局模型: col " + BenchmarkText.range(model.colStart, model.colEnd)
            + ", row " + BenchmarkText.range(model.rowStart, model.rowEnd)
            + ", offset (" + BenchmarkText.fmt(model.offsetX) + ", " + BenchmarkText.fmt(model.offsetY) + ")"
            + ", content " + model.contentWidth + "x" + model.contentHeight + "\n";
    }

}
