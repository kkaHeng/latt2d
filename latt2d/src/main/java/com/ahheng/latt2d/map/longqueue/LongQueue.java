/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d.map.longqueue;

// 长整数 先进先出队列
public interface LongQueue {

    // 入队
    void enqueue(long value);

    // 出队
    long dequeue();

    // 元素个数
    int size();

    // 清空
    void clear();

}