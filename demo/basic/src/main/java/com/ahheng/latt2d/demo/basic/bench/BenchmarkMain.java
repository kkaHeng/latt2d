package com.ahheng.latt2d.demo.basic.bench;

import com.ahheng.latt2d.LayoutModel;

// 基准测试 JVM 入口:不依赖安卓,直接跑引擎
public final class BenchmarkMain {

    private static final int ITERATIONS = 1000; // 默认迭代次数

    public static void main(String[] args) {
        var env = new BenchmarkEnv(1080, 2400, 135, -64, -64, 63, 63);
        var runner = new BenchmarkRunner(env);

        printEnv(env);
        var engine = runner.createEngine();
        engine.sync(0, 0);
        printModel(engine.getLayoutModel());

        print(runner.scroll("随机滚动测试", ITERATIONS));
        print(runner.seekRandom("随机跳转测试", ITERATIONS));
        print(runner.seek("回到原点", 0, 0));
        print(runner.seek("去右下角", env.rightBound(), env.bottomBound()));
    }

    // 环境
    private static void printEnv(BenchmarkEnv env) {
        System.out.println("# 测试环境");
        System.out.println("  视窗: " + env.viewWidth() + "x" + env.viewHeight());
        System.out.println("  单元格: " + env.cellSize() + "x" + env.cellSize());
        System.out.println("  数据边界: " + env.boundsX() + ", " + env.boundsY());
        System.out.println();
    }

    // 模型
    private static void printModel(LayoutModel model) {
        System.out.println("# 布局模型");
        System.out.println("  col: " + BenchmarkText.range(model.colStart, model.colEnd)
            + "  row: " + BenchmarkText.range(model.rowStart, model.rowEnd));
        System.out.println("  offset: " + BenchmarkText.fmt(model.offsetX)
            + ", " + BenchmarkText.fmt(model.offsetY));
        System.out.println("  content: " + model.contentWidth + "x" + model.contentHeight);
        System.out.println();
    }

    // 结果
    private static void print(BenchmarkResult result) {
        System.out.println("===== " + result.title + " =====");
        System.out.println("  操作: " + result.action);
        if (result.single()) {
            System.out.println("  耗时: " + BenchmarkText.time(result.totalNanos));
            System.out.println("  enter: " + result.enter);
            System.out.println("  exit: " + result.exit);
            System.out.println("  撞墙: " + (result.wall > 0 ? "是" : "否"));
        } else {
            System.out.println("  迭代: " + result.iterations);
            System.out.println("  撞墙: " + result.wall + " 次");
            System.out.println("  总耗时: " + BenchmarkText.time(result.totalNanos));
            System.out.println("  平均: " + BenchmarkText.time(result.avg()) + "/次");
            System.out.println("  最小: " + BenchmarkText.time(result.min()));
            System.out.println("  最大: " + BenchmarkText.time(result.max()));
            System.out.println("  P50: " + BenchmarkText.time(result.percentile(50)));
            System.out.println("  P90: " + BenchmarkText.time(result.percentile(90)));
            System.out.println("  P95: " + BenchmarkText.time(result.percentile(95)));
            System.out.println("  P99: " + BenchmarkText.time(result.percentile(99)));
        }
        printModel(result.model);
    }

}
