/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d.service;

import com.ahheng.latt2d.Key;
import com.ahheng.latt2d.map.longmap.LongObjectMap;
import com.ahheng.latt2d.service.impl.holder.BaseLattHolder;

import java.util.ArrayDeque;

// 单元格管理器
public interface HolderManager extends Service {

    Key<HolderManager> KEY = Key.of("holder.manager", HolderManager.class);

    // 单元格入职(进入视窗，双轴确定性测量)
    void enter(int col, int row);

    // 单元格离职(离开视窗)
    void exit(int col, int row);

    // 回收指定单元格
    void recycle(BaseLattHolder holder);

    // 复用或创建单元格
    BaseLattHolder obtain(int type);

    // 刷新列宽
    void updateColWidth(int col, int newWidth);

    // 刷新行高
    void updateRowHeight(int row, int newHeight);

    // 记录本次 diff 的目标视窗轨道范围(闭区间；合并块部分虚格滑出但块仍相交时不离职)
    default void setTargetWindow(int colStart, int rowStart, int colEnd, int rowEnd) {}

    // 获取活跃单元格(若坐标属于合并块，返回该合并块的主格实例)
    BaseLattHolder getActiveHolder(int col, int row);

    // 重建单元格，只重建视窗内的，濒死区/预取区里的直接回收
    void rebuild(int col, int row);

    // 回收全部数据池实例
    void recycleData();

    // 替换活跃单元格容器
    boolean setActiveHolders(LongObjectMap<BaseLattHolder> map);

    // 替换单元格回收池
    boolean setRecycledHolders(LongObjectMap<ArrayDeque<BaseLattHolder>> map);

    // 获取活跃单元格数量
    int getActiveCount();

    // 获取回收池单元格数量
    int getRecycledCount();

    // 一键去世
    void clear();

}
