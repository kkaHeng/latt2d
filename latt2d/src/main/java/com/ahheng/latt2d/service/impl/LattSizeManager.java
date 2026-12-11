package com.ahheng.latt2d.service.impl;

import com.ahheng.latt2d.LayoutModel;
import com.ahheng.latt2d.map.intmap.IntIntHash;
import com.ahheng.latt2d.map.intmap.IntIntMap;
import com.ahheng.latt2d.service.HolderManager;
import com.ahheng.latt2d.service.LayoutEngine;
import com.ahheng.latt2d.service.LayoutScope;
import com.ahheng.latt2d.service.PrefetchHolderManager;
import com.ahheng.latt2d.service.Scheduler;
import com.ahheng.latt2d.service.SizeManager;
import com.ahheng.latt2d.service.impl.holder.BaseLattAdapter;

// 尺寸管理器
public class LattSizeManager extends BaseService implements SizeManager {

    private static final String TAG_WIDTH = "size.width"; // 列宽变更
    private static final String TAG_HEIGHT = "size.height"; // 行高变更

    // 用户表＞测量表＞默认值
    private IntIntMap userWidths; // 用户列宽表
    private IntIntMap userHeights; // 用户行高表
    private IntIntMap measuredWidths; // 测量列宽表
    private IntIntMap measuredHeights; // 测量行高表
    private int defaultWidth; // 默认列宽
    private int defaultHeight; // 默认行高
    private int measureMode = LayoutEngine.MEASURE_MODE_WIDTH; // 测量模式(调度器写入，本地快速判断)

    public LattSizeManager() {
        userWidths = new IntIntHash();
        userHeights = new IntIntHash();
        measuredWidths = new IntIntHash();
        measuredHeights = new IntIntHash();
        
    }

    @Override
    public int getColWidth(int col) {
        if (userWidths.size() > 0 && userWidths.has(col)) return userWidths.get(col);
        if (measuredWidths.size() > 0 && measuredWidths.has(col)) return measuredWidths.get(col);
        return defaultWidth;
    }

    @Override
    public int getRowHeight(int row) {
        if (userHeights.size() > 0 && userHeights.has(row)) return userHeights.get(row);
        if (measuredHeights.size() > 0 && measuredHeights.has(row)) return measuredHeights.get(row);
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
            PrefetchHolderManager phm = getService(PrefetchHolderManager.KEY);
            int prefetchLeft = phm != null ? phm.getPrefetchLeft() : 1;
            int prefetchRight = phm != null ? phm.getPrefetchRight() : 0;
            int prefetchTop = phm != null ? phm.getPrefetchTop() : 1;
            int prefetchBottom = phm != null ? phm.getPrefetchBottom() : 0;
            // 刷新范围内二次检查决定丢弃还是重测
            Scheduler s = getService(Scheduler.KEY);
            int left = s != null ? s.getRefreshLeft() : 0;
            int right = s != null ? s.getRefreshRight() : -1;
            int top = s != null ? s.getRefreshTop() : 0;
            int bottom = s != null ? s.getRefreshBottom() : -1;
            if (col >= left && col <= right) {
                int row = top;
                while (row <= bottom) {
                    long id = LayoutEngine.toId(col, row);
                    if (col >= prefetchLeft && col <= prefetchRight && row >= prefetchTop && row <= prefetchBottom) {
                        // 预取范围里的直接回收，跨帧重建分摊成本
                        hm.recycle(phm.pull(id));
                    }
                    hm.resize(col, row, width, getRowHeight(row));
                    if (row == bottom) break;
                    row++;
                }
            }
            le.updateWidth(col, oldWidth, width, gravity);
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
            PrefetchHolderManager phm = getService(PrefetchHolderManager.KEY);
            int prefetchLeft = phm != null ? phm.getPrefetchLeft() : 1;
            int prefetchRight = phm != null ? phm.getPrefetchRight() : 0;
            int prefetchTop = phm != null ? phm.getPrefetchTop() : 1;
            int prefetchBottom = phm != null ? phm.getPrefetchBottom() : 0;
            // 刷新范围内二次检查决定丢弃还是重测
            Scheduler s = getService(Scheduler.KEY);
            int left = s != null ? s.getRefreshLeft() : 0;
            int right = s != null ? s.getRefreshRight() : -1;
            int top = s != null ? s.getRefreshTop() : 0;
            int bottom = s != null ? s.getRefreshBottom() : -1;
            if (row >= top && row <= bottom) {
                int col = left;
                while (col <= right) {
                    long id = LayoutEngine.toId(col, row);
                    if (col >= prefetchLeft && col <= prefetchRight && row >= prefetchTop && row <= prefetchBottom) {
                        // 预取范围里的直接丢弃，跨帧重建分摊成本
                        hm.recycle(phm.pull(id));
                    }
                    hm.resize(col, row, getColWidth(col), height);
                    if (col == right) break;
                    col++;
                }
            }
            le.updateHeight(row, oldHeight, height, gravity);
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
    public void rescanCol(int col) {
        if (!measuredWidths.has(col)) return;
        int oldWidth = getColWidth(col);
        measuredWidths.remove(col);
        LayoutEngine le = getService(LayoutEngine.KEY);
        BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
        if (le == null || adp == null) return;
        LayoutModel model = le.getLayoutModel();
        if (getColMeasureMode(col) == LayoutEngine.MEASURE_MODE_WIDTH && adp.containsCol(col)) {
            HolderManager hm = getService(HolderManager.KEY);
            if (hm != null) hm.rescanCol(col, model.rowStart, model.rowEnd);
        }
        int newWidth = getColWidth(col);
        if (newWidth != oldWidth) {
            // 宽度变化只影响右侧，偏移不动
            le.updateWidth(col, oldWidth, newWidth, LayoutEngine.DIMEN_GRAVITY_START);
        }
    }

    @Override
    public void rescanRow(int row) {
        if (!measuredHeights.has(row)) return;
        int oldHeight = getRowHeight(row);
        measuredHeights.remove(row);
        LayoutEngine le = getService(LayoutEngine.KEY);
        BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
        if (le == null || adp == null) return;
        LayoutModel model = le.getLayoutModel();
        if (getRowMeasureMode(row) == LayoutEngine.MEASURE_MODE_HEIGHT && adp.containsRow(row)) {
            HolderManager hm = getService(HolderManager.KEY);
            if (hm != null) hm.rescanRow(row, model.colStart, model.colEnd);
        }
        int newHeight = getRowHeight(row);
        if (newHeight != oldHeight) {
            // 高度变化只影响下侧，偏移不动
            le.updateHeight(row, oldHeight, newHeight, LayoutEngine.DIMEN_GRAVITY_START);
        }
    }

    @Override
    public void clearMeasuredDimens() {
        measuredWidths.clear();
        measuredHeights.clear();
    }

    @Override
    public void deleteColMeasure(int col) {
        if (!measuredWidths.has(col)) return;
        int oldWidth = getColWidth(col);
        measuredWidths.remove(col);
        // 尺寸变了要重绑单元格，走和设置用户尺寸同一条补偿路径
        applyWidthChange(col, oldWidth, getColWidth(col), LayoutEngine.DIMEN_GRAVITY_START);
    }

    @Override
    public void deleteRowMeasure(int row) {
        if (!measuredHeights.has(row)) return;
        int oldHeight = getRowHeight(row);
        measuredHeights.remove(row);
        applyHeightChange(row, oldHeight, getRowHeight(row), LayoutEngine.DIMEN_GRAVITY_START);
    }

    // 替换用户列宽表(数据迁移到新容器)
    @Override
    public void setUserWidths(IntIntMap map) {
        if (map == null || map == userWidths) return;
        map.clear();
        for (IntIntMap.Iterator it = userWidths.it(); it.next(); ) {
            map.put(it.key(), it.value());
        }
        userWidths.clear();
        userWidths = map;
    }

    // 替换用户行高表(数据迁移到新容器)
    @Override
    public void setUserHeights(IntIntMap map) {
        if (map == null || map == userHeights) return;
        map.clear();
        for (IntIntMap.Iterator it = userHeights.it(); it.next(); ) {
            map.put(it.key(), it.value());
        }
        userHeights.clear();
        userHeights = map;
    }

    // 替换测量列宽表(数据迁移到新容器)
    @Override
    public void setMeasuredWidths(IntIntMap map) {
        if (map == null || map == measuredWidths) return;
        map.clear();
        for (IntIntMap.Iterator it = measuredWidths.it(); it.next(); ) {
            map.put(it.key(), it.value());
        }
        measuredWidths.clear();
        measuredWidths = map;
    }

    // 替换测量行高表(数据迁移到新容器)
    @Override
    public void setMeasuredHeights(IntIntMap map) {
        if (map == null || map == measuredHeights) return;
        map.clear();
        for (IntIntMap.Iterator it = measuredHeights.it(); it.next(); ) {
            map.put(it.key(), it.value());
        }
        measuredHeights.clear();
        measuredHeights = map;
    }

    @Override
    public void setDefaultWidth(int width) {
        defaultWidth = width;
    }

    @Override
    public void setDefaultHeight(int height) {
        defaultHeight = height;
    }

    @Override
    public void updateMeasuredWidth(int col, int width, boolean reflow) {
        if (getColMeasureMode(col) != LayoutEngine.MEASURE_MODE_WIDTH) return;
        int oldWidth = getColWidth(col);
        int newWidth = Math.max(measuredWidths.get(col), width);
        if (newWidth == measuredWidths.get(col) && measuredWidths.has(col)) return;
        measuredWidths.put(col, newWidth);
        if (!reflow) return; // 只写表，视窗不动
        applyWidthChange(col, oldWidth, getColWidth(col), LayoutEngine.DIMEN_GRAVITY_START);
    }

    @Override
    public void updateMeasuredHeight(int row, int height, boolean reflow) {
        if (getRowMeasureMode(row) != LayoutEngine.MEASURE_MODE_HEIGHT) return;
        int oldHeight = getRowHeight(row);
        int newHeight = Math.max(measuredHeights.get(row), height);
        if (newHeight == measuredHeights.get(row) && measuredHeights.has(row)) return;
        measuredHeights.put(row, newHeight);
        if (!reflow) return; // 只写表，视窗不动
        applyHeightChange(row, oldHeight, getRowHeight(row), LayoutEngine.DIMEN_GRAVITY_START);
    }

    @Override
    public void setMeasureMode(int mode) {
        measureMode = mode;
    }

    @Override
    public int getMeasureMode() {
        return measureMode;
    }

    @Override
    public int getColMeasureMode(int col) {
        // 用户定了宽度的列不测量
        if (measureMode == LayoutEngine.MEASURE_MODE_WIDTH && userWidths.has(col)) {
            return LayoutEngine.MEASURE_MODE_NONE;
        }
        return measureMode;
    }

    @Override
    public int getRowMeasureMode(int row) {
        // 用户定了高度的行不测量
        if (measureMode == LayoutEngine.MEASURE_MODE_HEIGHT && userHeights.has(row)) {
            return LayoutEngine.MEASURE_MODE_NONE;
        }
        return measureMode;
    }

    @Override
    public boolean hasMeasuredWidth(int col) {
        return measuredWidths.size() > 0 && measuredWidths.has(col);
    }

    @Override
    public boolean hasMeasuredHeight(int row) {
        return measuredHeights.size() > 0 && measuredHeights.has(row);
    }

    @Override
    public void clear() {
        // 所有表全部清掉清掉清掉清掉~还有这个！
        userWidths.clear();
        userHeights.clear();
        measuredWidths.clear();
        measuredHeights.clear();
    }

}
