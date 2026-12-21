/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d.util;

// 范围计算工具
public class RangeUtils {

    // 范围探索
    // value 原始值
    // count 步数
    // bound 最大(小)值
    // step 步进(步退)
    public static int expand(int value, int count, int bound, int step) {
        while (count > 0 && (step > 0 ? value < bound : value > bound)) {
            value += step;
            count--;
        }
        return value;
    }

}
