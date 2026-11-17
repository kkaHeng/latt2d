package com.ahheng.latt2d.demo.util.math;

import java.util.Random;

// 二维柏林噪声(单位梯度 + 五次曲线插值，输出归一到 [-1, 1])
public final class PerlinNoise2D {

    private static final double DIAG = 0.7071067811865476; // 对角线单位梯度分量(1/√2)
    private static final double NORMALIZER = 1.4142135623730951; // 归一到 [-1, 1](√2)

    private final int[] perm = new int[512]; // 置换表(双倍展开，免取模)

    public PerlinNoise2D(long seed) {
        int[] table = new int[256];
        for (int i = 0; i < 256; i++) {
            table[i] = i;
        }
        Random random = new Random(seed);
        for (int i = 255; i > 0; i--) { // Fisher-Yates 洗牌(确定性)
            int j = random.nextInt(i + 1);
            int tmp = table[i];
            table[i] = table[j];
            table[j] = tmp;
        }
        for (int i = 0; i < 512; i++) {
            perm[i] = table[i & 255];
        }
    }

    // 二维噪声(输出 [-1, 1])
    public double noise(double x, double y) {
        int xi = fastFloor(x);
        int yi = fastFloor(y);
        double xf = x - xi;
        double yf = y - yi;
        int ix = xi & 255;
        int iy = yi & 255;
        int aa = perm[perm[ix] + iy];
        int ab = perm[perm[ix] + iy + 1];
        int ba = perm[perm[ix + 1] + iy];
        int bb = perm[perm[ix + 1] + iy + 1];
        double u = fade(xf);
        double v = fade(yf);
        double x1 = lerp(grad(aa, xf, yf), grad(ba, xf - 1, yf), u);
        double x2 = lerp(grad(ab, xf, yf - 1), grad(bb, xf - 1, yf - 1), u);
        return lerp(x1, x2, v) * NORMALIZER;
    }

    // 分形叠加(多倍频噪声，输出 [-1, 1])
    public double fbm(double x, double y, int octaves, double persistence, double lacunarity) {
        double total = 0;
        double sum = 0;
        double amplitude = 1;
        double frequency = 1;
        for (int i = 0; i < octaves; i++) {
            total += noise(x * frequency, y * frequency) * amplitude;
            sum += amplitude;
            amplitude *= persistence;
            frequency *= lacunarity;
        }
        return sum == 0 ? 0 : total / sum;
    }

    // 八方向单位梯度点积
    private static double grad(int hash, double x, double y) {
        switch (hash & 7) {
            case 0:
                return x;
            case 1:
                return -x;
            case 2:
                return y;
            case 3:
                return -y;
            case 4:
                return (x + y) * DIAG;
            case 5:
                return (x - y) * DIAG;
            case 6:
                return (-x + y) * DIAG;
            default:
                return (-x - y) * DIAG;
        }
    }

    // 五次曲线(6t⁵ - 15t⁴ + 10t³，一二阶导在端点为零)
    private static double fade(double t) {
        return t * t * t * (t * (t * 6 - 15) + 10);
    }

    private static double lerp(double a, double b, double t) {
        return a + t * (b - a);
    }

    private static int fastFloor(double value) {
        int i = (int) value;
        return value < i ? i - 1 : i;
    }

}
