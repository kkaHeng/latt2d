package com.ahheng.latt2d.demo.util.math;

import java.util.Random;

// 随机数工具:兼容低版本 API(只用 API 1 的 Random.nextInt/nextLong,不碰 API 24 的 nextLong(bound))
public final class RandomUtils {

    private RandomUtils() {
    }

    // 闭区间随机整数,long 承载范围避免相减溢出
    public static int nextInt(Random rnd, int low, int high) {
        if (low >= high) {
            return low;
        }
        var span = (long) high - low + 1;
        return (int) (low + randomBelow(rnd, span));
    }

    // [0, bound) 的均匀随机 long(拒绝采样,消除取模偏差)
    public static long randomBelow(Random rnd, long bound) {
        long bits;
        long value;
        do {
            bits = rnd.nextLong() >>> 1; // 非负
            value = bits % bound;
        } while (bits - value + (bound - 1) < 0L);
        return value;
    }

}
