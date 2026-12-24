/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d.service;

import com.ahheng.latt2d.Key;

import java.util.List;

// 合并单元格管理器
// 只管理互不重叠的严格矩形合并关系，拓扑变更仅在布局空闲时允许
public interface MergeManager extends Service {

    Key<MergeManager> KEY = Key.of("merge.manager", MergeManager.class);

    // 合并矩形，左上角为主格(列跨度/行跨度均须 >= 1)
    // 1x1 等同于未合并，返回 null；越界或与已有合并重叠抛 IllegalArgumentException
    MergeRect merge(int col, int row, int spanCols, int spanRows);

    // 合并指定轨道闭区间
    MergeRect mergeRect(int colStart, int rowStart, int colEnd, int rowEnd);

    // 拆分包含指定轨道坐标的合并块；未命中返回 false
    boolean unmerge(int col, int row);

    // 按主格坐标拆分；未命中返回 false
    boolean unmergeMaster(int masterCol, int masterRow);

    // 清空全部合并关系
    void clear();

    // 是否存在任意跨多格的合并关系
    boolean hasMerges();

    // 合并块数量
    int getMergeCount();

    // 获取包含轨道坐标的主格坐标编码(toId)，未合并时返回该坐标自身的编码
    long getMasterId(int col, int row);

    // 获取包含轨道坐标的主格列号(未合并时返回原列号)
    int getMasterCol(int col, int row);

    // 获取包含轨道坐标的主格行号(未合并时返回原行号)
    int getMasterRow(int col, int row);

    // 获取包含轨道坐标的合并矩形
    MergeRect getMergeAt(int col, int row);

    // 获取指定主格的合并矩形，不是合并块主格时返回 null
    MergeRect getMergeByMaster(long masterId);

    // 检查是合并单元格是否与某矩形相交
    boolean intersectsMerge(long masterId, int left, int top, int right, int bottom);

    // 是否存在跨越指定冻结线的合并块
    boolean hasCrossingFreeze(int freezeCols, int freezeRows);

    // 清理超出当前适配器边界或跨越冻结线的合并块；返回是否有清理
    boolean trimInvalid();

    // 累加指定轨道闭区间的总列宽(合并格完整宽度)
    int sumWidth(int colStart, int colEnd);

    // 累加指定轨道闭区间的总行高(合并格完整高度)
    int sumHeight(int rowStart, int rowEnd);

}
