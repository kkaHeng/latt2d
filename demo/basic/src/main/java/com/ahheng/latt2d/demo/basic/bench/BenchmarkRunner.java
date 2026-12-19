package com.ahheng.latt2d.demo.basic.bench;

import com.ahheng.latt2d.LayoutModel;
import com.ahheng.latt2d.demo.util.math.RandomUtils;
import com.ahheng.latt2d.service.LayoutEngine;
import com.ahheng.latt2d.service.impl.LattLayoutEngine;

import java.util.Random;

// 基准测试运行器(纯 Java,可在 JVM 单独运行)
public final class BenchmarkRunner {

    private static final int[] SCROLL_STEPS = {8, 16, 32, 64, 128, 256, 512}; // 随机滚动步进

    private final BenchmarkEnv env; // 测试环境
    private int enter; // 回调计数
    private int exit;
    private int peek; // 探测列/行回调计数
    private int diffCount; // 比对回调计数

    public BenchmarkRunner(BenchmarkEnv env) {
        this.env = env;
    }

    public BenchmarkEnv env() {
        return env;
    }

    public int enterCount() {
        return enter;
    }

    public int exitCount() {
        return exit;
    }

    public int peekCount() {
        return peek;
    }

    public int diffCount() {
        return diffCount;
    }

    // 创建被测引擎(平台回调只计数,不渲染)
    public LattLayoutEngine createEngine() {
        var engine = new LattLayoutEngine(new LayoutEngine.BoundaryInterface() {
            @Override
            public int getLeftBound() {
                return env.leftBound();
            }

            @Override
            public int getTopBound() {
                return env.topBound();
            }

            @Override
            public int getRightBound() {
                return env.rightBound();
            }

            @Override
            public int getBottomBound() {
                return env.bottomBound();
            }
        }, new LayoutEngine.PlatformInterface() {
            @Override
            public void loadCol(int col, int rowStart, int rowEnd) {
                peek += rowEnd - rowStart + 1;
            }

            @Override
            public void loadRow(int row, int colStart, int colEnd) {
                peek += colEnd - colStart + 1;
            }

            @Override
            public void enter(int col, int row) {
                enter++;
            }

            @Override
            public void exit(int col, int row) {
                exit++;
            }

            @Override
            public int getColWidth(int col) {
                return env.cellSize();
            }

            @Override
            public int getRowHeight(int row) {
                return env.cellSize();
            }

            @Override
            public void onPreDiff(int colStart, int rowStart, int colEnd, int rowEnd) {
                diffCount++;
            }

            @Override
            public void onPostDiff(LayoutModel model) {
            }
        });
        engine.setWindowWidth(env.viewWidth());
        engine.setWindowHeight(env.viewHeight());
        engine.reset();
        engine.seek(0, 0);
        return engine;
    }

    // 单次 seek
    public BenchmarkResult seek(String title, int col, int row) {
        var engine = createEngine();
        enter = 0;
        exit = 0;
        peek = 0;
        diffCount = 0;
        var samples = new long[1];
        var start = System.nanoTime();
        engine.seek(col, row);
        samples[0] = System.nanoTime() - start;
        return new BenchmarkResult(title, "seek(" + col + ", " + row + ")",
            1, touchesBound(engine) ? 1 : 0, samples[0], samples,
            enter, exit, engine.getLayoutModel());
    }

    // 随机滚动:每次随机步进 + 随机正负
    public BenchmarkResult scroll(String title, int iterations) {
        var engine = createEngine();
        enter = 0;
        exit = 0;
        peek = 0;
        diffCount = 0;
        var rnd = new Random();
        var samples = new long[iterations];
        var wall = 0;
        var start = System.nanoTime();
        for (var i = 0; i < iterations; i++) {
            if (Thread.currentThread().isInterrupted()) break; // 页面销毁时被打断,尽快收工
            var step = SCROLL_STEPS[rnd.nextInt(SCROLL_STEPS.length)];
            var sign = rnd.nextBoolean() ? 1 : -1;
            var t0 = System.nanoTime();
            engine.sync(sign * step, sign * step);
            samples[i] = System.nanoTime() - t0;
            if (touchesBound(engine)) wall++;
        }
        var total = System.nanoTime() - start;
        return new BenchmarkResult(title, "sync", iterations, wall, total, samples,
            enter, exit, engine.getLayoutModel());
    }

    // 随机跳转:在数据范围内随机 seek
    public BenchmarkResult seekRandom(String title, int iterations) {
        var engine = createEngine();
        enter = 0;
        exit = 0;
        peek = 0;
        diffCount = 0;
        var rnd = new Random();
        var samples = new long[iterations];
        var wall = 0;
        var start = System.nanoTime();
        for (var i = 0; i < iterations; i++) {
            if (Thread.currentThread().isInterrupted()) break; // 页面销毁时被打断,尽快收工
            var col = RandomUtils.nextInt(rnd, env.leftBound(), env.rightBound());
            var row = RandomUtils.nextInt(rnd, env.topBound(), env.bottomBound());
            var t0 = System.nanoTime();
            engine.seek(col, row);
            samples[i] = System.nanoTime() - t0;
            if (touchesBound(engine)) wall++;
        }
        var total = System.nanoTime() - start;
        return new BenchmarkResult(title, "seek", iterations, wall, total, samples,
            enter, exit, engine.getLayoutModel());
    }

    // 是否触及任意数据边界(多边合并为一次)
    private static boolean touchesBound(LayoutEngine engine) {
        return engine.isAtLeftBound() || engine.isAtTopBound()
            || engine.isAtRightBound() || engine.isAtBottomBound();
    }

}
