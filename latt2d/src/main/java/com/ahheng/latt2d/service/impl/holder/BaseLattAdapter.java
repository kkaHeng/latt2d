/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d.service.impl.holder;

import com.ahheng.latt2d.Key;
import com.ahheng.latt2d.service.Service;

// 基础适配器
public abstract class BaseLattAdapter <T extends BaseLattHolder> implements Service {

    public static final Key<BaseLattAdapter> KEY = Key.of("adapter", BaseLattAdapter.class);

    // 创建单元格
    public abstract T onCreateLattHolder(int type);

    // 绑定单元格
    public abstract void onBindLattHolder(T holder, int col, int row);

    // 获取单元格类型
    public int getHolderType(int col, int row) {
    	return 0;
    }

    // 获取左边界(默认无限大)
    public int getLeftBound() {
    	return Integer.MIN_VALUE;
    }

    // 获取上边界(默认无限大)
    public int getTopBound() {
    	return Integer.MIN_VALUE;
    }

    // 获取右边界(默认无限大)
    public int getRightBound() {
    	return Integer.MAX_VALUE;
    }

    // 获取下边界(默认无限大)
    public int getBottomBound() {
    	return Integer.MAX_VALUE;
    }

    // 检查是否包含坐标
    public boolean contains(int col, int row) {
    	return containsCol(col) && containsRow(row);
    }

    // 检查是否包含列
    public boolean containsCol(int col) {
    	return col >= getLeftBound() && col <= getRightBound();
    }

    // 检查是否包含行
    public boolean containsRow(int row) {
    	return row >= getTopBound() && row <= getBottomBound();
    }

    // 检查是否包含范围
    public boolean contains(int left, int top, int right, int bottom) {
    	return left >= getLeftBound() && right <= getRightBound() &&
               top >= getTopBound() && bottom <= getBottomBound();
    }

}    