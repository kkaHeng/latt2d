package com.ahheng.latt2d.demo.basic.bench;

import java.util.Locale;

// 基准测试的文本格式化(纯 Java)
public final class BenchmarkText {

    private BenchmarkText() {
    }

    // 时间:小于 1ms 用 ns,否则用 ms
    public static String time(double nanos) {
        if (nanos < 1e6) {
            return String.format(Locale.US, "%.0f ns", nanos);
        }
        return String.format(Locale.US, "%.3f ms", nanos / 1e6);
    }

    // 浮点(偏移量)
    public static String fmt(float value) {
        return String.format(Locale.US, "%.1f", value);
    }

    // 闭区间 [x,y]
    public static String range(int low, int high) {
        return "[" + low + "," + high + "]";
    }

}
