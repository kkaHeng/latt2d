/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d.service;

import com.ahheng.latt2d.Key;
import com.ahheng.latt2d.map.intmap.IntIntMap;
import com.ahheng.latt2d.service.impl.holder.BaseLattHolder;

// 测量管理器
public interface MeasureManager extends Service {

    Key<MeasureManager> KEY = Key.of("measure.manager", MeasureManager.class);

    // 测量列宽
    void measureCol(int col, int rowStart, int rowEnd);

    // 测量行高
    void measureRow(int row, int colStart, int colEnd);

    // 获取测量宽度
    int getColWidth(int col);

    // 获取测量高度
    int getRowHeight(int row);

    // 是否存在测量宽度
    boolean hasColWidth(int col);

    // 是否存在测量高度
    boolean hasRowHeight(int row);

    // 删除并重新测量宽度
    void remeasureCol(int col);

    // 删除并重新测量高度
    void remeasureRow(int row);

    // 拿走指定单元格
    BaseLattHolder pull(long id);

    // 取消暂存
    void unstageAll();

    // 马上去世
    void clear();

    // 替换测量列宽表
    boolean setMeasuredWidths(IntIntMap map);

    // 替换测量行高表
    boolean setMeasuredHeights(IntIntMap map);

}
