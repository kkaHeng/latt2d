/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d.service.impl;

import com.ahheng.latt2d.LayoutModel;
import com.ahheng.latt2d.service.DyingHolderManager;
import com.ahheng.latt2d.service.EventListenerManager;
import com.ahheng.latt2d.service.HolderManager;
import com.ahheng.latt2d.service.LayoutEngine;
import com.ahheng.latt2d.service.LayoutScope;
import com.ahheng.latt2d.service.MeasureManager;
import com.ahheng.latt2d.service.MergeManager;
import com.ahheng.latt2d.service.MergeRect;
import com.ahheng.latt2d.service.PrefetchHolderManager;
import com.ahheng.latt2d.service.Scheduler;
import com.ahheng.latt2d.service.ServiceManager;
import com.ahheng.latt2d.service.SizeManager;
import com.ahheng.latt2d.service.impl.event.LattEventListenerManager;
import com.ahheng.latt2d.service.impl.holder.BaseLattAdapter;
import com.ahheng.latt2d.service.impl.holder.LattDyingHolderManager;
import com.ahheng.latt2d.service.impl.holder.LattHolderManager;
import com.ahheng.latt2d.service.impl.holder.LattMeasureManager;
import com.ahheng.latt2d.service.impl.holder.LattPrefetchHolderManager;

import java.util.ArrayList;
import java.util.List;

// 核心调度器
// 谷歌会把所有摸多线程的人打飞
// 我怎么会为了错误的行为去让所有正常人支付代价？
public class LattScheduler extends BaseService implements Scheduler {

    private static final String TAG_SYNC = "sync"; // 帧间滚动
    private static final String TAG_SEEK = "seek"; // 距离无关跳转
    private static final String TAG_UPDATE = "update"; // 刷新单个
    private static final String TAG_UPDATE_RANGE = "update.range"; // 刷新矩形
    private static final String TAG_UPDATE_COL = "update.col"; // 刷新整列
    private static final String TAG_UPDATE_ROW = "update.row"; // 刷新整行

    private LayoutEngine layoutEngine; // 布局引擎(软绑定)

    // 视窗范围(闭开区间，left/top 含，right/bottom 不含)
    private int windowLeft;
    private int windowTop;
    private int windowRight;
    private int windowBottom;
    private int viewWidth;
    private int viewHeight;

    public LattScheduler() {
        layoutEngine = new LattLayoutEngine(
                new LayoutEngine.BoundaryInterface() {
                    @Override
                    public int getLeftBound() {
                        BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
                        // 没有适配器时返回空区间(左边界大于右边界)
                        return adp != null ? adp.getLeftBound() : 0;
                    }

                    @Override
                    public int getTopBound() {
                        BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
                        return adp != null ? adp.getTopBound() : 0;
                    }

                    @Override
                    public int getRightBound() {
                        BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
                        return adp != null ? adp.getRightBound() : -1;
                    }

                    @Override
                    public int getBottomBound() {
                        BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
                        return adp != null ? adp.getBottomBound() : -1;
                    }
                },
                new LayoutEngine.PlatformInterface() {
                    @Override
                    public void loadCol(int col, int rowStart, int rowEnd) {
                        MeasureManager mm = getService(MeasureManager.KEY);
                        if (mm != null) mm.measureCol(col, rowStart, rowEnd);
                    }

                    @Override
                    public void loadRow(int row, int colStart, int colEnd) {
                        MeasureManager mm = getService(MeasureManager.KEY);
                        if (mm != null) mm.measureRow(row, colStart, colEnd);
                    }

                    @Override
                    public void enter(int col, int row) {
                        HolderManager hm = getService(HolderManager.KEY);
                        if (hm != null) hm.enter(col, row);
                    }

                    @Override
                    public void exit(int col, int row) {
                        HolderManager hm = getService(HolderManager.KEY);
                        if (hm != null) hm.exit(col, row);
                    }

                    @Override
                    public int getColWidth(int col) {
                        SizeManager sm = getService(SizeManager.KEY);
                        return sm != null ? sm.getColWidth(col) : 0;
                    }

                    @Override
                    public int getRowHeight(int row) {
                        SizeManager sm = getService(SizeManager.KEY);
                        return sm != null ? sm.getRowHeight(row) : 0;
                    }

                    @Override
                    public void onPreDiff(int colStart, int rowStart, int colEnd, int rowEnd) {
                        // 同步目标视窗给单元格管理器，供合并块判断整格是否离开
                        HolderManager hm = getService(HolderManager.KEY);
                        if (hm != null) hm.setTargetWindow(colStart, rowStart, colEnd, rowEnd);
                        // 这里如果不提前裁剪，回收池可能没有能用的单元格，diff 就会去新建，导致多出来一部分幽灵
                        DyingHolderManager dhm = getService(DyingHolderManager.KEY);
                        if (dhm != null) dhm.clip(colStart, rowStart, colEnd, rowEnd);
                    }

                    @Override
                    public void onPostDiff(LayoutModel model) {
                        // 做点简单的，顺序无关的善后操作，比如预言下一步、打扫一下幽灵
                        PrefetchHolderManager phm = getService(PrefetchHolderManager.KEY);
                        if (phm != null) phm.clip(model.colStart, model.rowStart, model.colEnd, model.rowEnd);
                        // 清理未转正的暂存实例
                        MeasureManager mm = getService(MeasureManager.KEY);
                        if (mm != null) mm.unstageAll();
                    }
                });
    }

    @Override
    public void sync(float dx, float dy) {
        LayoutScope scope = getService(LayoutScope.KEY);
        if (scope != null) scope.enter(TAG_SYNC);
        try {
            layoutEngine.sync(dx, dy);
        } finally {
            if (scope != null) scope.exit();
        }
    }

    @Override
    public void seek(int col, int row, float dx, float dy) {
        LayoutScope scope = getService(LayoutScope.KEY);
        if (scope != null) scope.enter(TAG_SEEK);
        try {
            layoutEngine.seek(col, row, dx, dy);
        } finally {
            if (scope != null) scope.exit();
        }
    }

    // 将视窗吸附回数据边界内(越界时跳到最近合法锚点)
    @Override
    public void snap() {
        BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
        if (adp == null) return;
        int left = adp.getLeftBound();
        int top = adp.getTopBound();
        int right = adp.getRightBound();
        int bottom = adp.getBottomBound();
        if (left > right || top > bottom) return;
        LayoutModel model = layoutEngine.getLayoutModel();
        boolean inRange = model.colStart >= left
                && model.colEnd <= right
                && model.rowStart >= top
                && model.rowEnd <= bottom;
        if (inRange) return;
        // 越界的一侧作为新锚点
        int col;
        if (model.colEnd > right) {
            col = right;
        } else if (model.colStart < left) {
            col = left;
        } else {
            col = model.colStart;
        }
        int row;
        if (model.rowEnd > bottom) {
            row = bottom;
        } else if (model.rowStart < top) {
            row = top;
        } else {
            row = model.rowStart;
        }
        seek(col, row);
    }

    // 取刷新范围，视窗/濒死/预取的最大包围盒(濒死/预取未记录时由视窗兜底)

    @Override
    public int getRefreshLeft() {
        LayoutModel model = layoutEngine.getLayoutModel();
        DyingHolderManager dhm = getService(DyingHolderManager.KEY);
        PrefetchHolderManager phm = getService(PrefetchHolderManager.KEY);
        return Math.min(model.colStart, Math.min(
            dhm != null ? dhm.getDyingLeft() : model.colStart,
            phm != null ? phm.getPrefetchLeft() : model.colStart
        ));
    }

    @Override
    public int getRefreshTop() {
        LayoutModel model = layoutEngine.getLayoutModel();
        DyingHolderManager dhm = getService(DyingHolderManager.KEY);
        PrefetchHolderManager phm = getService(PrefetchHolderManager.KEY);
        return Math.min(model.rowStart, Math.min(
            dhm != null ? dhm.getDyingTop() : model.rowStart,
            phm != null ? phm.getPrefetchTop() : model.rowStart
        ));
    }

    @Override
    public int getRefreshRight() {
        LayoutModel model = layoutEngine.getLayoutModel();
        DyingHolderManager dhm = getService(DyingHolderManager.KEY);
        PrefetchHolderManager phm = getService(PrefetchHolderManager.KEY);
        return Math.max(model.colEnd, Math.max(
            dhm != null ? dhm.getDyingRight() : model.colEnd,
            phm != null ? phm.getPrefetchRight() : model.colEnd
        ));
    }

    @Override
    public int getRefreshBottom() {
        LayoutModel model = layoutEngine.getLayoutModel();
        DyingHolderManager dhm = getService(DyingHolderManager.KEY);
        PrefetchHolderManager phm = getService(PrefetchHolderManager.KEY);
        return Math.max(model.rowEnd, Math.max(
            dhm != null ? dhm.getDyingBottom() : model.rowEnd,
            phm != null ? phm.getPrefetchBottom() : model.rowEnd
        ));
    }

    // 设置测量模式(全屏尺寸已不可信，直接冷启动重测)
    @Override
    public void setMeasureMode(int mode) {
        layoutEngine.setMeasureMode(mode);
        updateAll();
    }

    // 按现状重探覆盖范围的尺寸
    private void remeasureRange(int colStart, int rowStart, int colEnd, int rowEnd) {
        MeasureManager mm = getService(MeasureManager.KEY);
        if (mm == null) return;
        int col = colStart;
        while (col <= colEnd) {
            mm.remeasureCol(col);
            if (col == colEnd) break;
            col++;
        }
        int row = rowStart;
        while (row <= rowEnd) {
            mm.remeasureRow(row);
            if (row == rowEnd) break;
            row++;
        }
        mm.unstageAll(); // 更新收尾，不留暂存实例
    }

    @Override
    public void update(int col, int row) {
        MergeManager mm = getService(MergeManager.KEY);
        MergeRect rect = mm != null ? mm.getMergeAt(col, row) : null;
        int left = rect != null ? rect.colStart : col;
        int right = rect != null ? rect.colEnd : col;
        int top = rect != null ? rect.rowStart : row;
        int bottom = rect != null ? rect.rowEnd : row;
        if (right < getRefreshLeft() || left > getRefreshRight()
                || bottom < getRefreshTop() || top > getRefreshBottom()) {
            return;
        }
        BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
        if (rect != null && adp != null && !adp.contains(left, top, right, bottom)) {
            snap();
            return;
        }
        LayoutScope scope = getService(LayoutScope.KEY);
        if (scope != null) scope.enter(TAG_UPDATE);
        try {
            HolderManager hm = getService(HolderManager.KEY);
            if (hm != null) hm.rebuild(left, top);
            remeasureRange(left, top, right, bottom);
        } finally {
            if (scope != null) scope.exit();
        }
    }

    @Override
    public void updateRange(int colStart, int rowStart, int colEnd, int rowEnd) {
        if (colStart > colEnd || rowStart > rowEnd) return;
        int left = Math.max(colStart, getRefreshLeft());
        int right = Math.min(colEnd, getRefreshRight());
        int top = Math.max(rowStart, getRefreshTop());
        int bottom = Math.min(rowEnd, getRefreshBottom());
        if (left > right || top > bottom) return;
        BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
        if (adp == null) return;
        if (!adp.contains(left, top, right, bottom)) {
            // 一键重刷
            snap();
            return;
        }
        LayoutScope scope = getService(LayoutScope.KEY);
        if (scope != null) scope.enter(TAG_UPDATE_RANGE);
        try {
            HolderManager hm = getService(HolderManager.KEY);
            MergeManager mm = getService(MergeManager.KEY);
            boolean hasMerge = mm != null && mm.hasMerges();
            if (hasMerge) {
                // 先按合并块主格各刷一次，再刷非合并普通槽位，避免一个合并块被重复重建
                List<MergeRect> rects = new ArrayList<>();
                mm.collectMergesIn(left, top, right, bottom, rects);
                for (int i = 0; i < rects.size(); i++) {
                    MergeRect rect = rects.get(i);
                    if (hm != null) hm.rebuild(rect.colStart, rect.rowStart);
                }
            }
            int col = left;
            while (col <= right) {
                int row = top;
                while (row <= bottom) {
                    if (!hasMerge || mm.getMergeAt(col, row) == null) {
                        if (hm != null) hm.rebuild(col, row);
                    }
                    if (row == bottom) break;
                    row++;
                }
                if (col == right) break;
                col++;
            }
            remeasureRange(left, top, right, bottom);
        } finally {
            if (scope != null) scope.exit();
        }
    }

    @Override
    public void updateCol(int col) {
        if (col < getRefreshLeft() || col > getRefreshRight()) return;
        LayoutScope scope = getService(LayoutScope.KEY);
        if (scope != null) scope.enter(TAG_UPDATE_COL);
        try {
            rebuildLine(true, col);
            remeasureRange(col, getRefreshTop(), col, getRefreshBottom());
            BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
            if (adp != null && !adp.containsCol(col)) {
                snap();
            }
        } finally {
            if (scope != null) scope.exit();
        }
    }

    @Override
    public void updateRow(int row) {
        if (row < getRefreshTop() || row > getRefreshBottom()) return;
        LayoutScope scope = getService(LayoutScope.KEY);
        if (scope != null) scope.enter(TAG_UPDATE_ROW);
        try {
            rebuildLine(false, row);
            remeasureRange(getRefreshLeft(), row, getRefreshRight(), row);
            BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
            if (adp != null && !adp.containsRow(row)) {
                snap();
            }
        } finally {
            if (scope != null) scope.exit();
        }
    }

    // 按列或按行重建刷新范围内的槽位，合并块按主格去重
    private void rebuildLine(boolean isCol, int fixed) {
        HolderManager hm = getService(HolderManager.KEY);
        MergeManager mm = getService(MergeManager.KEY);
        boolean hasMerge = mm != null && mm.hasMerges();
        int start = isCol ? getRefreshTop() : getRefreshLeft();
        int end = isCol ? getRefreshBottom() : getRefreshRight();
        long lastMaster = 0L;
        boolean hasLast = false;
        int pos = start;
        while (true) {
            int col = isCol ? fixed : pos;
            int row = isCol ? pos : fixed;
            if (hasMerge) {
                long masterId = mm.getMasterId(col, row);
                if (!hasLast || masterId != lastMaster) {
                    if (hm != null) hm.rebuild(col, row);
                    lastMaster = masterId;
                    hasLast = true;
                }
            } else {
                if (hm != null) hm.rebuild(col, row);
            }
            if (pos == end) break;
            pos++;
        }
    }

    @Override
    public void updateAll() {
        HolderManager hm = getService(HolderManager.KEY);
        if (hm != null) hm.recycleData();
        // 数据换了，测量结果一并作废，重建时按用户表/默认值重新测
        MeasureManager mm = getService(MeasureManager.KEY);
        if (mm != null) mm.clear();
        LayoutModel model = layoutEngine.getLayoutModel();
        int col = model.colStart;
        int row = model.rowStart;
        float ox = model.offsetX;
        float oy = model.offsetY;
        layoutEngine.reset();
        seek(col, row, ox, oy);
    }

    @Override
    public void init(ServiceManager manager) {
        if (manager == null) {
            throw new IllegalArgumentException("服务管理器不能为空 [-9a2d-8c08976e4079]");
        }
        if (getServiceManager() != null) {
            // 清理残留
            getServiceManager().unregisterAll();
        }
        manager.register(KEY, this); // 注册自己
        manager.register(LayoutEngine.KEY, layoutEngine);
        manager.register(EventListenerManager.KEY, new LattEventListenerManager());
        manager.register(LayoutScope.KEY, new LattScope());
        manager.register(HolderManager.KEY, new LattHolderManager());
        manager.register(DyingHolderManager.KEY, new LattDyingHolderManager());
        manager.register(PrefetchHolderManager.KEY, new LattPrefetchHolderManager());
        manager.register(MeasureManager.KEY, new LattMeasureManager());
        manager.register(SizeManager.KEY, new LattSizeManager());
        manager.register(MergeManager.KEY, new LattMergeManager());
    }

    // 设置适配器
    @Override
    public void setAdapter(BaseLattAdapter adp) {
        clearAdapter();
        if (adp != null) {
            getServiceManager().register(BaseLattAdapter.KEY, adp);
        }
    }

    @Override
    public int getWindowLeft() {
        return windowLeft;
    }

    @Override
    public int getWindowTop() {
        return windowTop;
    }

    @Override
    public int getWindowWidth() {
        return windowRight - windowLeft;
    }

    @Override
    public int getWindowHeight() {
        return windowBottom - windowTop;
    }

    @Override
    public int getWindowRight() {
        return windowRight;
    }

    @Override
    public int getWindowBottom() {
        return windowBottom;
    }

    @Override
    public void setViewSize(int width, int height) {
        viewWidth = width;
        viewHeight = height;
    }

    @Override
    public int getViewWidth() {
        return viewWidth;
    }

    @Override
    public int getViewHeight() {
        return viewHeight;
    }

    @Override
    public void setWindowRect(int left, int top, int right, int bottom) {
        windowLeft = left;
        windowTop = top;
        windowRight = right;
        windowBottom = bottom;
        layoutEngine.setWindowWidth(right - left);
        layoutEngine.setWindowHeight(bottom - top);
        sync(0, 0);
    }

    @Override
    public boolean isEmpty() {
        BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
        if (adp == null) return true;
        return adp.getLeftBound() > adp.getRightBound() || adp.getTopBound() > adp.getBottomBound();
    }

    // 清除适配器
    private void clearAdapter() {
        getServiceManager().unregister(BaseLattAdapter.KEY);
        layoutEngine.reset();
        HolderManager hm = getService(HolderManager.KEY);
        if (hm != null) hm.clear();
        SizeManager sm = getService(SizeManager.KEY);
        if (sm != null) sm.clear();
        MergeManager mm = getService(MergeManager.KEY);
        if (mm != null) {
            ((LattMergeManager) mm).clearSilent();
        }
    }
}
