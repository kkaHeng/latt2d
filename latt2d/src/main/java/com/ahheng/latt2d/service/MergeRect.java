/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d.service;

// 合并矩形(逻辑轨道闭区间，左上角为主格坐标)
public class MergeRect {

    public final int colStart;
    public final int rowStart;
    public final int colEnd;
    public final int rowEnd;

    public int queryStamp; // 查询去重戳(内部复用对象遍历时不重复处理)

    public MergeRect(int colStart, int rowStart, int colEnd, int rowEnd) {
        if (colStart > colEnd || rowStart > rowEnd) {
            throw new IllegalArgumentException("合并范围非法: [" + colStart + "," + rowStart + "] ~ [" + colEnd + "," + rowEnd + "]");
        }
        this.colStart = colStart;
        this.rowStart = rowStart;
        this.colEnd = colEnd;
        this.rowEnd = rowEnd;
    }

    // 主格横坐标
    public int getMasterCol() {
        return colStart;
    }

    // 主格纵坐标
    public int getMasterRow() {
        return rowStart;
    }

    // 主格唯一键
    public long getMasterId() {
        return ((long) colStart << 32) | (rowStart & 0xFFFFFFFFL);
    }

    // 列跨度
    public int getSpanCols() {
        return span(colStart, colEnd);
    }

    // 行跨度
    public int getSpanRows() {
        return span(rowStart, rowEnd);
    }

    // 闭区间跨度(超过 Int32 上限时截断)
    private static int span(int start, int end) {
        int span = 1;
        int value = start;
        while (value < end) {
            int spanRoom = Integer.MAX_VALUE - span;
            if (spanRoom == 0) return Integer.MAX_VALUE;
            int target;
            if (value > 0) {
                int coordRoom = Integer.MAX_VALUE - value;
                if (coordRoom == 0) return Integer.MAX_VALUE;
                int step = Math.min(spanRoom, coordRoom);
                target = value + step;
            } else {
                target = value + spanRoom;
            }
            if (target >= end) {
                return span + (end - value);
            }
            span += target - value;
            value = target;
        }
        return span;
    }

    // 是否为跨多格合并(单格不算合并)
    public boolean isMulti() {
        return colStart != colEnd || rowStart != rowEnd;
    }

    // 是否包含轨道坐标
    public boolean contains(int col, int row) {
        return col >= colStart && col <= colEnd && row >= rowStart && row <= rowEnd;
    }

    // 是否与给定轨道矩形相交(闭区间)
    public boolean intersects(int left, int top, int right, int bottom) {
        return colStart <= right && colEnd >= left && rowStart <= bottom && rowEnd >= top;
    }

    @Override
    public String toString() {
        return "[" + colStart + "," + rowStart + "]~[" + colEnd + "," + rowEnd + "]";
    }

}
