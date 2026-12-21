/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d.map.longqueue;

// 长整数 先进先出队列(环形数组)
public class LongArrayQueue implements LongQueue {

    private static final int MIN_CAPACITY = 16; // 最小容量

    private long[] data; // 数据环形数组
    private int head; // 队首索引
    private int tail; // 队尾索引(下一写入位)
    private int mask; // 容量掩码(容量-1)
    private int count; // 元素个数

    public LongArrayQueue() {
        this(MIN_CAPACITY);
    }

    // 指定初始容量(自动向上取 2 的幂)
    public LongArrayQueue(int capacity) {
        int size = MIN_CAPACITY;
        while (size < capacity) {
            size <<= 1;
        }
        data = new long[size];
        mask = size - 1;
        head = 0;
        tail = 0;
        count = 0;
    }

    // 入队
    @Override
    public void enqueue(long value) {
        if (count == data.length) {
            grow();
        }
        data[tail] = value;
        tail = (tail + 1) & mask;
        count++;
    }

    // 出队
    @Override
    public long dequeue() {
        if (count == 0) {
            throw new IllegalStateException("队列为空");
        }
        long value = data[head];
        head = (head + 1) & mask;
        count--;
        return value;
    }

    // 元素个数
    @Override
    public int size() {
        return count;
    }

    // 清空
    @Override
    public void clear() {
        head = 0;
        tail = 0;
        count = 0;
    }

    // 扩容为 2 倍并重排到物理顺序
    private void grow() {
        long[] newData = new long[data.length << 1];
        // 按逻辑顺序拷贝(可能跨环)
        if (head < tail) {
            System.arraycopy(data, head, newData, 0, count);
        } else {
            int firstPart = data.length - head;
            System.arraycopy(data, head, newData, 0, firstPart);
            System.arraycopy(data, 0, newData, firstPart, tail);
        }
        data = newData;
        mask = newData.length - 1;
        head = 0;
        tail = count;
    }

}