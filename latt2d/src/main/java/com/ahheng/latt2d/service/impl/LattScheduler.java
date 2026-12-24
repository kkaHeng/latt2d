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
import com.ahheng.latt2d.service.FreezePanes;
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
import com.ahheng.latt2d.service.UpdateService;
import com.ahheng.latt2d.service.impl.event.LattEventListenerManager;
import com.ahheng.latt2d.service.impl.holder.BaseLattAdapter;
import com.ahheng.latt2d.service.impl.holder.LattDyingHolderManager;
import com.ahheng.latt2d.service.impl.holder.LattHolderManager;
import com.ahheng.latt2d.service.impl.holder.LattMeasureManager;
import com.ahheng.latt2d.service.impl.holder.LattPrefetchHolderManager;

// 核心调度器
// 谷歌会把所有摸多线程的人打飞
// 我怎么会为了错误的行为去让所有正常人支付代价？
public class LattScheduler extends BaseService implements Scheduler {

    private static final String TAG_SYNC = "sync"; // 帧间滚动
    private static final String TAG_SEEK = "seek"; // 距离无关跳转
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
                        if (adp == null) return 0;
                        FreezePanes fp = getService(FreezePanes.KEY);
                        if (fp != null) return fp.hasScrollCols() ? fp.getFirstScrollCol() : 0;
                        return adp.getLeftBound();
                    }

                    @Override
                    public int getTopBound() {
                        BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
                        if (adp == null) return 0;
                        FreezePanes fp = getService(FreezePanes.KEY);
                        if (fp != null) return fp.hasScrollRows() ? fp.getFirstScrollRow() : 0;
                        return adp.getTopBound();
                    }

                    @Override
                    public int getRightBound() {
                        BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
                        if (adp == null) return -1;
                        FreezePanes fp = getService(FreezePanes.KEY);
                        if (fp != null && !fp.hasScrollCols()) return -1;
                        return adp.getRightBound();
                    }

                    @Override
                    public int getBottomBound() {
                        BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
                        if (adp == null) return -1;
                        FreezePanes fp = getService(FreezePanes.KEY);
                        if (fp != null && !fp.hasScrollRows()) return -1;
                        return adp.getBottomBound();
                    }
                },
                new LayoutEngine.PlatformInterface() {
                    @Override
                    public void loadCol(int col, int rowStart, int rowEnd) {
                        MeasureManager mm = getService(MeasureManager.KEY);
                        if (mm == null) return;
                        mm.measureCol(col, rowStart, rowEnd);
                        FreezePanes fp = getService(FreezePanes.KEY);
                        if (fp != null && fp.hasVisibleFrozenRows()) {
                            mm.measureCol(col, fp.getFrozenRowStart(), fp.getVisibleFrozenRowEnd());
                        }
                    }

                    @Override
                    public void loadRow(int row, int colStart, int colEnd) {
                        MeasureManager mm = getService(MeasureManager.KEY);
                        if (mm == null) return;
                        mm.measureRow(row, colStart, colEnd);
                        FreezePanes fp = getService(FreezePanes.KEY);
                        if (fp != null && fp.hasVisibleFrozenCols()) {
                            mm.measureRow(row, fp.getFrozenColStart(), fp.getVisibleFrozenColEnd());
                        }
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
            FreezePanes fp = getService(FreezePanes.KEY);
            if (fp != null) fp.sync(dx, dy);
        } finally {
            if (scope != null) scope.exit();
        }
    }

    @Override
    public void seek(int col, int row, float dx, float dy) {
        LayoutScope scope = getService(LayoutScope.KEY);
        if (scope != null) scope.enter(TAG_SEEK);
        try {
            FreezePanes fp = getService(FreezePanes.KEY);
            BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
            int targetCol = col;
            int targetRow = row;
            float odx = dx;
            float ody = dy;
            boolean valid = true;
            if (adp != null) {
                if (adp.getLeftBound() > adp.getRightBound() || adp.getTopBound() > adp.getBottomBound()) {
                    valid = false;
                } else if (col < adp.getLeftBound() || col > adp.getRightBound()
                        || row < adp.getTopBound() || row > adp.getBottomBound()) {
                    // 超出数据范围，保持原样
                    valid = false;
                } else if (fp != null) {
                    if (fp.hasScrollCols() && targetCol < fp.getFirstScrollCol()) {
                        targetCol = fp.getFirstScrollCol();
                        odx = 0;
                    }
                    if (fp.hasScrollRows() && targetRow < fp.getFirstScrollRow()) {
                        targetRow = fp.getFirstScrollRow();
                        ody = 0;
                    }
                }
            }
            boolean mainOk = valid && layoutEngine.seek(targetCol, targetRow, odx, ody);
            if (fp != null && valid) {
                fp.measureFrozenTracks();
                int oldWidth = layoutEngine.getWindowWidth();
                int oldHeight = layoutEngine.getWindowHeight();
                applyWindowGeometry();
                int seekCol = targetCol;
                int seekRow = targetRow;
                float seekDx = odx;
                float seekDy = ody;
                if (mainOk) {
                    if (oldWidth != layoutEngine.getWindowWidth()
                            || oldHeight != layoutEngine.getWindowHeight()) {
                        layoutEngine.sync(0, 0);
                    }
                    LayoutModel model = layoutEngine.getLayoutModel();
                    if (!model.isEmpty()) {
                        seekCol = model.colStart;
                        seekRow = model.rowStart;
                        seekDx = model.offsetX;
                        seekDy = model.offsetY;
                    }
                }
                int appliedFw = fp.getFreezeWidth();
                int appliedFh = fp.getFreezeHeight();
                fp.seek(seekCol, seekRow, seekDx, seekDy);
                for (int i = 0; i < 3; i++) {
                    int fw = fp.getFreezeWidth();
                    int fh = fp.getFreezeHeight();
                    if (fw == appliedFw && fh == appliedFh) break;
                    appliedFw = fw;
                    appliedFh = fh;
                    applyWindowGeometry();
                    if (mainOk) {
                        layoutEngine.sync(0, 0);
                        LayoutModel model = layoutEngine.getLayoutModel();
                        if (!model.isEmpty()) {
                            seekCol = model.colStart;
                            seekRow = model.rowStart;
                            seekDx = model.offsetX;
                            seekDy = model.offsetY;
                        }
                    }
                    fp.seek(seekCol, seekRow, seekDx, seekDy);
                }
            }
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
        FreezePanes fp = getService(FreezePanes.KEY);
        if (fp != null) {
            if (!fp.hasScrollCols() || !fp.hasScrollRows()) return; // 主体为空，无可吸附
            left = fp.getFirstScrollCol();
            top = fp.getFirstScrollRow();
        }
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

    // 设置测量模式(全屏尺寸已不可信，请求一次全量更新在下次 onLayout 冷启动重测)
    @Override
    public void setMeasureMode(int mode) {
        layoutEngine.setMeasureMode(mode);
        FreezePanes fp = getService(FreezePanes.KEY);
        if (fp != null) fp.setMeasureMode(mode);
        UpdateService us = getService(UpdateService.KEY);
        if (us != null) us.updateAll();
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
        manager.register(UpdateService.KEY, new LattUpdateService());
        manager.register(FreezePanes.KEY, new LattFreezePanes());
    }

    // 设置适配器
    @Override
    public void setAdapter(BaseLattAdapter adp) {
        clearAdapter();
        if (adp != null) {
            getServiceManager().register(BaseLattAdapter.KEY, adp);
        }
        if (getWindowWidth() > 0 && getWindowHeight() > 0) {
            applyWindowGeometry();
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
        int oldWidth = windowRight - windowLeft;
        int oldHeight = windowBottom - windowTop;
        windowLeft = left;
        windowTop = top;
        windowRight = right;
        windowBottom = bottom;
        int newWidth = windowRight - windowLeft;
        int newHeight = windowBottom - windowTop;
        FreezePanes fp = getService(FreezePanes.KEY);
        applyWindowGeometry();
        for (int i = 0; i < 3; i++) {
            int freezeWidth = fp != null ? fp.getFreezeWidth() : 0;
            int freezeHeight = fp != null ? fp.getFreezeHeight() : 0;
            sync(0, 0);
            if (fp == null || (fp.getFreezeWidth() == freezeWidth && fp.getFreezeHeight() == freezeHeight)) break;
            applyWindowGeometry();
        }
        BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
        if ((oldWidth != newWidth || oldHeight != newHeight) && newWidth > 0 && newHeight > 0
                && adp != null && adp.getLeftBound() <= adp.getRightBound()
                && adp.getTopBound() <= adp.getBottomBound()
                && layoutEngine.getLayoutModel().isEmpty()) {
            // 视窗从空尺寸恢复，主体此前没有机会冷启动
            int col = adp.getLeftBound();
            int row = adp.getTopBound();
            float dx = 0;
            float dy = 0;
            if (fp != null) {
                LayoutModel topModel = fp.getTopLayoutModel();
                if (topModel != null && !topModel.isEmpty()) {
                    col = topModel.colStart;
                    dx = topModel.offsetX;
                }
                LayoutModel leftModel = fp.getLeftLayoutModel();
                if (leftModel != null && !leftModel.isEmpty()) {
                    row = leftModel.rowStart;
                    dy = leftModel.offsetY;
                }
            }
            seek(col, row, dx, dy);
        }
    }

    // 按当前窗口和冻结尺寸更新各引擎视窗
    private void applyWindowGeometry() {
        int width = Math.max(0, windowRight - windowLeft);
        int height = Math.max(0, windowBottom - windowTop);
        FreezePanes fp = getService(FreezePanes.KEY);
        if (fp != null) fp.setWindowSize(width, height);
        int freezeWidth = fp != null ? fp.getFreezeWidth() : 0;
        int freezeHeight = fp != null ? fp.getFreezeHeight() : 0;
        int bodyWidth;
        int bodyHeight;
        if (fp != null) {
            bodyWidth = fp.hasScrollCols() ? Math.max(0, width - freezeWidth) : 0;
            bodyHeight = fp.hasScrollRows() ? Math.max(0, height - freezeHeight) : 0;
        } else {
            bodyWidth = width;
            bodyHeight = height;
        }
        layoutEngine.setWindowWidth(bodyWidth);
        layoutEngine.setWindowHeight(bodyHeight);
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
        FreezePanes fp = getService(FreezePanes.KEY);
        if (fp != null) fp.reset();
        HolderManager hm = getService(HolderManager.KEY);
        if (hm != null) hm.clear();
        SizeManager sm = getService(SizeManager.KEY);
        if (sm != null) sm.clear();
        MergeManager mm = getService(MergeManager.KEY);
        if (mm != null) mm.clear();
    }

}
