package com.ahheng.latt2d.demo.basic.bench;

import com.ahheng.latt2d.LayoutModel;

import java.util.Arrays;

// 一次基准测试的结果(纯 Java)
public final class BenchmarkResult {

    public final String title; // 测试标题
    public final String action; // 操作名
    public final int iterations; // 迭代次数
    public final int wall; // 撞墙次数(多边合并)
    public final long totalNanos; // 总耗时
    public final long[] samples; // 每次迭代耗时(升序)
    public final int enter; // 回调计数
    public final int exit;
    public final LayoutModel model; // 结束时的布局模型

    public BenchmarkResult(String title, String action, int iterations, int wall,
                           long totalNanos, long[] samples, int enter, int exit,
                           LayoutModel model) {
        this.title = title;
        this.action = action;
        this.iterations = iterations;
        this.wall = wall;
        this.totalNanos = totalNanos;
        this.samples = samples != null ? samples.clone() : new long[0];
        Arrays.sort(this.samples);
        this.enter = enter;
        this.exit = exit;
        this.model = model != null ? model.newInstance() : new LayoutModel();
    }

    // 是否单次操作
    public boolean single() {
        return iterations == 1;
    }

    public long min() {
        return samples.length == 0 ? 0 : samples[0];
    }

    public long max() {
        return samples.length == 0 ? 0 : samples[samples.length - 1];
    }

    // 平均每次耗时(去掉最低与最高各一个,避免极端值污染)
    public double avg() {
        if (samples.length == 0) return 0;
        if (samples.length <= 2) {
            var sum = 0L;
            for (var sample : samples) sum += sample;
            return sum / (double) samples.length;
        }
        var sum = 0L;
        for (var i = 1; i < samples.length - 1; i++) {
            sum += samples[i];
        }
        return sum / (double) (samples.length - 2);
    }

    // 超过阈值的迭代次数(用于观察 P99 之外的尾部)
    public int countAbove(long nanos) {
        var count = 0;
        for (var sample : samples) {
            if (sample > nanos) count++;
        }
        return count;
    }

    // 最近秩分位数
    public long percentile(int p) {
        if (samples.length == 0) return 0;
        var rank = (int) Math.ceil(samples.length * p / 100.0) - 1;
        return samples[Math.max(0, Math.min(samples.length - 1, rank))];
    }

}
