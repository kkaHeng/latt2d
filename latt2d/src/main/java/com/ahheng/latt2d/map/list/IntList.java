/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d.map.list;

// 整数列表
public interface IntList {

    // 取值
    int get(int index);

    // 添加
    void add(int value);

    // 移除
    void remove(int index);

    // 个数
    int size();

    // 清空
    void clear();

}
