package com.ahheng.latt2d.demo.basic.bench;

// 基准测试环境(纯 Java)
public record BenchmarkEnv(int viewWidth, int viewHeight, int cellSize,
                           int leftBound, int topBound, int rightBound, int bottomBound) {

    // 横向数据边界
    public String boundsX() {
        return "[" + leftBound + "," + rightBound + "]";
    }

    // 纵向数据边界
    public String boundsY() {
        return "[" + topBound + "," + bottomBound + "]";
    }

}
