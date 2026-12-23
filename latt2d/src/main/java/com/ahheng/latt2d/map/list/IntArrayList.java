/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d.map.list;

// 整数数组列表(免装箱)
public class IntArrayList implements IntList {

    private static final int MIN_CAPACITY = 16; // 最小容量

    private int[] data; // 数据数组
    private int count; // 元素个数

    public IntArrayList() {
        this(MIN_CAPACITY);
    }

    // 指定初始容量
    public IntArrayList(int capacity) {
        data = new int[Math.max(MIN_CAPACITY, capacity)];
        count = 0;
    }

    // 取值
    @Override
    public int get(int index) {
        if (index < 0 || index >= count) {
            throw new IndexOutOfBoundsException("下标越界: " + index);
        }
        return data[index];
    }

    // 添加
    @Override
    public void add(int value) {
        if (count == data.length) {
            int[] next = new int[data.length << 1];
            System.arraycopy(data, 0, next, 0, count);
            data = next;
        }
        data[count++] = value;
    }

    // 移除指定下标并返回原值
    @Override
    public void remove(int index) {
        if (index < 0 || index >= count) {
            throw new IndexOutOfBoundsException("下标越界: " + index);
        }
        int numMoved = count - index - 1;
        if (numMoved > 0) {
            System.arraycopy(data, index + 1, data, index, numMoved);
        }
        count--;
    }

    // 个数
    @Override
    public int size() {
        return count;
    }

    // 清空(保留底层数组复用)
    @Override
    public void clear() {
        count = 0;
    }

}
