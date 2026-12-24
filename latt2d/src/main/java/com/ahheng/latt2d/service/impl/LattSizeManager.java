/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d.service.impl;

import com.ahheng.latt2d.map.intmap.IntIntHash;
import com.ahheng.latt2d.map.intmap.IntIntMap;
import com.ahheng.latt2d.service.FreezePanes;
import com.ahheng.latt2d.service.HolderManager;
import com.ahheng.latt2d.service.LayoutEngine;
import com.ahheng.latt2d.service.LayoutScope;
import com.ahheng.latt2d.service.MeasureManager;
import com.ahheng.latt2d.service.SizeManager;
import com.ahheng.latt2d.service.UpdateService;
import com.ahheng.latt2d.service.impl.holder.BaseLattAdapter;

// 尺寸管理器
public class LattSizeManager extends BaseService implements SizeManager {

    private static final String TAG_WIDTH = "size.width"; // 列宽变更
    private static final String TAG_HEIGHT = "size.height"; // 行高变更

    // 用户表＞测量表＞默认值
    private IntIntMap userWidths; // 用户列宽表
    private IntIntMap userHeights; // 用户行高表
    private int defaultWidth; // 默认列宽
    private int defaultHeight; // 默认行高

    public LattSizeManager() {
        userWidths = new IntIntHash();
        userHeights = new IntIntHash();
        
    }

    @Override
    public int getColWidth(int col) {
        if (userWidths.size() > 0 && userWidths.has(col)) return userWidths.get(col);
        MeasureManager mm = getService(MeasureManager.KEY);
        if (mm != null && mm.hasColWidth(col)) return mm.getColWidth(col);
        return defaultWidth;
    }

    @Override
    public int getRowHeight(int row) {
        if (userHeights.size() > 0 && userHeights.has(row)) return userHeights.get(row);
        MeasureManager mm = getService(MeasureManager.KEY);
        if (mm != null && mm.hasRowHeight(row)) return mm.getRowHeight(row);
        return defaultHeight;
    }

    // 获取默认列宽
    @Override
    public int getDefaultWidth() {
        return defaultWidth;
    }

    // 获取默认行高
    @Override
    public int getDefaultHeight() {
        return defaultHeight;
    }

    @Override
    public void setUserWidth(int col, int width, int gravity) {
        BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
        if (adp == null) {
            throw new IllegalStateException("设置适配器后才能设置用户列宽");
        }
        if (col < adp.getLeftBound() || col > adp.getRightBound()) {
            throw new IllegalArgumentException("列号 " + col + " 不在 [" + adp.getLeftBound() + ", " + adp.getRightBound() + "] 范围内");
        }
        if (width < 0) {
            throw new IllegalArgumentException("列宽不能小于 0");
        }
        int oldWidth = getColWidth(col);
        if (userWidths.has(col) && oldWidth == width) {
            return;
        }
        userWidths.put(col, width); // 低成本写入
        applyWidthChange(col, oldWidth, width, gravity);
    }

    // 更新整列宽度
    private void applyWidthChange(int col, int oldWidth, int width, int gravity) {
        if (width == oldWidth) return;
        LayoutEngine le = getService(LayoutEngine.KEY);
        if (le == null) return;
        HolderManager hm = getService(HolderManager.KEY);
        if (hm == null) return;
        LayoutScope scope = getService(LayoutScope.KEY);
        if (scope != null) scope.enter(TAG_WIDTH);
        try {
            hm.updateColWidth(col, width);
            hm.remeasureMergedOnCol(col, oldWidth, width);
            le.updateWidth(col, oldWidth, width, gravity);
            FreezePanes fp = getService(FreezePanes.KEY);
            if (fp != null) fp.updateWidth(col, oldWidth, width, gravity);
        } finally {
            if (scope != null) scope.exit();
        }
    }

    @Override
    public void setUserHeight(int row, int height, int gravity) {
        BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
        if (adp == null) {
            throw new IllegalStateException("设置适配器后才能设置用户行高");
        }
        if (row < adp.getTopBound() || row > adp.getBottomBound()) {
            throw new IllegalArgumentException("行号 " + row + " 不在 [" + adp.getTopBound() + ", " + adp.getBottomBound() + "] 范围内");
        }
        if (height < 0) {
            throw new IllegalArgumentException("行高不能小于 0");
        }
        int oldHeight = getRowHeight(row);
        if (userHeights.has(row) && oldHeight == height) {
            return;
        }
        userHeights.put(row, height); // 低成本写入
        applyHeightChange(row, oldHeight, height, gravity);
    }

    // 更新整行高度
    private void applyHeightChange(int row, int oldHeight, int height, int gravity) {
        if (height == oldHeight) return;
        LayoutEngine le = getService(LayoutEngine.KEY);
        if (le == null) return;
        HolderManager hm = getService(HolderManager.KEY);
        if (hm == null) return;
        LayoutScope scope = getService(LayoutScope.KEY);
        if (scope != null) scope.enter(TAG_HEIGHT);
        try {
            hm.updateRowHeight(row, height);
            hm.remeasureMergedOnRow(row, oldHeight, height);
            le.updateHeight(row, oldHeight, height, gravity);
            FreezePanes fp = getService(FreezePanes.KEY);
            if (fp != null) fp.updateHeight(row, oldHeight, height, gravity);
        } finally {
            if (scope != null) scope.exit();
        }
    }

    @Override
    public void deleteUserWidth(int col, int gravity) {
        BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
        if (adp == null) {
            throw new IllegalStateException("设置适配器后才能删除用户列宽");
        }
        if (col < adp.getLeftBound() || col > adp.getRightBound()) {
            throw new IllegalArgumentException("列号 " + col + " 不在 [" + adp.getLeftBound() + ", " + adp.getRightBound() + "] 范围内");
        }
        if (!userWidths.has(col)) return;
        int oldWidth = getColWidth(col);
        userWidths.remove(col);
        applyWidthChange(col, oldWidth, getColWidth(col), gravity);
    }

    @Override
    public void deleteUserHeight(int row, int gravity) {
        BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
        if (adp == null) {
            throw new IllegalStateException("设置适配器后才能删除用户行高");
        }
        if (row < adp.getTopBound() || row > adp.getBottomBound()) {
            throw new IllegalArgumentException("行号 " + row + " 不在 [" + adp.getTopBound() + ", " + adp.getBottomBound() + "] 范围内");
        }
        if (!userHeights.has(row)) return;
        int oldHeight = getRowHeight(row);
        userHeights.remove(row);
        applyHeightChange(row, oldHeight, getRowHeight(row), gravity);
    }

    @Override
    public boolean hasUserWidth(int col) {
        return userWidths.size() > 0 && userWidths.has(col);
    }

    @Override
    public boolean hasUserHeight(int row) {
        return userHeights.size() > 0 && userHeights.has(row);
    }

    @Override
    public void setUserWidths(IntIntMap map) {
        if (map == null) throw new IllegalArgumentException("用户列宽表不能为空");
        if (map == userWidths) throw new IllegalStateException("不能重复设置用户列宽表");
        map.clear();
        for (IntIntMap.Iterator it = userWidths.it(); it.next(); ) {
            map.put(it.key(), it.value());
        }
        userWidths.clear();
        userWidths = map;
    }

    @Override
    public void setUserHeights(IntIntMap map) {
        if (map == null) throw new IllegalArgumentException("用户行高表不能为空");
        if (map == userHeights) throw new IllegalStateException("不能重复设置用户行高表");
        map.clear();
        for (IntIntMap.Iterator it = userHeights.it(); it.next(); ) {
            map.put(it.key(), it.value());
        }
        userHeights.clear();
        userHeights = map;
    }

    @Override
    public void setDefaultWidth(int width) {
        int oldWidth = defaultWidth;
        defaultWidth = width;
        if (oldWidth != width) scheduleFullRefreshOnDefaultChange();
    }

    @Override
    public void setDefaultHeight(int height) {
        int oldHeight = defaultHeight;
        defaultHeight = height;
        if (oldHeight != height) scheduleFullRefreshOnDefaultChange();
    }

    // 默认尺寸变更影响未指定用户宽/高的轨道，在已有适配器时合并入队一次全量刷新
    private void scheduleFullRefreshOnDefaultChange() {
        if (getService(BaseLattAdapter.KEY) == null) return;
        UpdateService us = getService(UpdateService.KEY);
        if (us != null) us.updateAll();
    }

    @Override
    public void clear() {
        // 所有表全部清掉清掉清掉清掉~还有这个！
        userWidths.clear();
        userHeights.clear();
    }

}
