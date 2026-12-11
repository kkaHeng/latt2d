package com.ahheng.latt2d.service.impl;

import com.ahheng.latt2d.LayoutModel;
import com.ahheng.latt2d.service.DyingHolderManager;
import com.ahheng.latt2d.service.EventListenerManager;
import com.ahheng.latt2d.service.HolderManager;
import com.ahheng.latt2d.service.LayoutEngine;
import com.ahheng.latt2d.service.LayoutScope;
import com.ahheng.latt2d.service.PrefetchHolderManager;
import com.ahheng.latt2d.service.Scheduler;
import com.ahheng.latt2d.service.ServiceManager;
import com.ahheng.latt2d.service.SizeManager;
import com.ahheng.latt2d.service.impl.event.LattEventListenerManager;
import com.ahheng.latt2d.service.impl.holder.BaseLattAdapter;
import com.ahheng.latt2d.service.impl.holder.LattHolderManager;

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
                        HolderManager hm = getService(HolderManager.KEY);
                        if (hm != null) hm.peekCol(col, rowStart, rowEnd);
                    }

                    @Override
                    public void loadRow(int row, int colStart, int colEnd) {
                        HolderManager hm = getService(HolderManager.KEY);
                        if (hm != null) hm.peekRow(row, colStart, colEnd);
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
                    public void onPreDiff(int oldColStart, int oldRowStart, int oldColEnd, int oldRowEnd) {
                        // 裁剪濒死区与预取区，及时回收单元格，避免 diff 创建多余的
                        LayoutModel model = layoutEngine.getLayoutModel();
                        DyingHolderManager dhm = getService(DyingHolderManager.KEY);
                        if (dhm != null) dhm.clip(model.colStart, model.rowStart, model.colEnd, model.rowEnd);
                        PrefetchHolderManager phm = getService(PrefetchHolderManager.KEY);
                        if (phm != null) phm.clip(model.colStart, model.rowStart, model.colEnd, model.rowEnd);
                    }

                    @Override
                    public void onPostDiff(LayoutModel model) {
                        // 清理未转正的暂存实例
                        HolderManager hm = getService(HolderManager.KEY);
                        if (hm != null) hm.flushStaging();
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
        return LayoutEngine.min(model.colStart, LayoutEngine.min(
            dhm != null ? dhm.getDyingLeft() : model.colStart,
            phm != null ? phm.getPrefetchLeft() : model.colStart
        ));
    }

    @Override
    public int getRefreshTop() {
        LayoutModel model = layoutEngine.getLayoutModel();
        DyingHolderManager dhm = getService(DyingHolderManager.KEY);
        PrefetchHolderManager phm = getService(PrefetchHolderManager.KEY);
        return LayoutEngine.min(model.rowStart, LayoutEngine.min(
            dhm != null ? dhm.getDyingTop() : model.rowStart,
            phm != null ? phm.getPrefetchTop() : model.rowStart
        ));
    }

    @Override
    public int getRefreshRight() {
        LayoutModel model = layoutEngine.getLayoutModel();
        DyingHolderManager dhm = getService(DyingHolderManager.KEY);
        PrefetchHolderManager phm = getService(PrefetchHolderManager.KEY);
        return LayoutEngine.max(model.colEnd, LayoutEngine.max(
            dhm != null ? dhm.getDyingRight() : model.colEnd,
            phm != null ? phm.getPrefetchRight() : model.colEnd
        ));
    }

    @Override
    public int getRefreshBottom() {
        LayoutModel model = layoutEngine.getLayoutModel();
        DyingHolderManager dhm = getService(DyingHolderManager.KEY);
        PrefetchHolderManager phm = getService(PrefetchHolderManager.KEY);
        return LayoutEngine.max(model.rowEnd, LayoutEngine.max(
            dhm != null ? dhm.getDyingBottom() : model.rowEnd,
            phm != null ? phm.getPrefetchBottom() : model.rowEnd
        ));
    }

    // 重建单元格，视窗内的重新进入，濒死区/预取区里的直接回收
    private void rebuild(int col, int row) {
        HolderManager hm = getService(HolderManager.KEY);
        if (hm != null) hm.rebuild(col, row);
    }

    // 按现状重探覆盖范围的尺寸
    private void rescanRange(int colStart, int rowStart, int colEnd, int rowEnd) {
        SizeManager sm = getService(SizeManager.KEY);
        if (sm == null) return;
        int col = colStart;
        while (col <= colEnd) {
            if (sm.getColMeasureMode(col) != LayoutEngine.MEASURE_MODE_NONE) sm.rescanCol(col);
            if (col == colEnd) break;
            col++;
        }
        int row = rowStart;
        while (row <= rowEnd) {
            if (sm.getRowMeasureMode(row) != LayoutEngine.MEASURE_MODE_NONE) sm.rescanRow(row);
            if (row == rowEnd) break;
            row++;
        }
    }

    @Override
    public void update(int col, int row) {
        if (col < getRefreshLeft() || col > getRefreshRight()
                || row < getRefreshTop() || row > getRefreshBottom()) {
            return;
        }
        LayoutScope scope = getService(LayoutScope.KEY);
        if (scope != null) scope.enter(TAG_UPDATE);
        try {
            rebuild(col, row);
            rescanRange(col, row, col, row);
        } finally {
            if (scope != null) scope.exit();
        }
    }

    @Override
    public void updateRange(int colStart, int rowStart, int colEnd, int rowEnd) {
        if (colStart > colEnd || rowStart > rowEnd) return;
        int left = LayoutEngine.max(colStart, getRefreshLeft());
        int right = LayoutEngine.min(colEnd, getRefreshRight());
        int top = LayoutEngine.max(rowStart, getRefreshTop());
        int bottom = LayoutEngine.min(rowEnd, getRefreshBottom());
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
            int col = left;
            while (col <= right) {
                int row = top;
                while (row <= bottom) {
                    rebuild(col, row);
                    if (row == bottom) break;
                    row++;
                }
                if (col == right) break;
                col++;
            }
            rescanRange(left, top, right, bottom);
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
            int top = getRefreshTop();
            int bottom = getRefreshBottom();
            int row = top;
            while (row <= bottom) {
                rebuild(col, row);
                if (row == bottom) break;
                row++;
            }
            rescanRange(col, top, col, bottom);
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
            int left = getRefreshLeft();
            int right = getRefreshRight();
            int col = left;
            while (col <= right) {
                rebuild(col, row);
                if (col == right) break;
                col++;
            }
            rescanRange(left, row, right, row);
            BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
            if (adp != null && !adp.containsRow(row)) {
                snap();
            }
        } finally {
            if (scope != null) scope.exit();
        }
    }

    @Override
    public void updateAll() {
        HolderManager hm = getService(HolderManager.KEY);
        if (hm != null) hm.recycleData();
        // 数据换了，测量结果一并作废，重建时按用户表/默认值重新测
        SizeManager sm = getService(SizeManager.KEY);
        if (sm != null) sm.clearMeasuredDimens();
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
            throw new IllegalArgumentException("服务管理器不能为空");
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
        manager.register(SizeManager.KEY, new LattSizeManager());
    }

    @Override
    public void setUserWidth(int col, int width, int gravity) {
        SizeManager sm = getService(SizeManager.KEY);
        if (sm != null) sm.setUserWidth(col, width, gravity);
    }

    @Override
    public void setUserHeight(int row, int height, int gravity) {
        SizeManager sm = getService(SizeManager.KEY);
        if (sm != null) sm.setUserHeight(row, height, gravity);
    }

    @Override
    public void setDefaultWidth(int width) {
        SizeManager sm = getService(SizeManager.KEY);
        if (sm != null) sm.setDefaultWidth(width);
    }

    @Override
    public void setDefaultHeight(int height) {
        SizeManager sm = getService(SizeManager.KEY);
        if (sm != null) sm.setDefaultHeight(height);
    }

    // 设置测量模式(引擎与尺寸管理器同步写入，调度器是唯一入口)
    @Override
    public void setMeasureMode(int mode) {
        layoutEngine.setMeasureMode(mode);
        SizeManager sm = getService(SizeManager.KEY);
        if (sm != null) sm.setMeasureMode(mode);
    }

    // 获取测量模式
    @Override
    public int getMeasureMode() {
        return layoutEngine.getMeasureMode();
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
    }
}
