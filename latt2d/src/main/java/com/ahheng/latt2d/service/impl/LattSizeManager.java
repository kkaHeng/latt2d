package com.ahheng.latt2d.service.impl;

import com.ahheng.latt2d.LayoutModel;
import com.ahheng.latt2d.map.intmap.IntIntHash;
import com.ahheng.latt2d.map.intmap.IntIntMap;
import com.ahheng.latt2d.service.HolderManager;
import com.ahheng.latt2d.service.LayoutEngine;
import com.ahheng.latt2d.service.Recorder;
import com.ahheng.latt2d.service.SizeManager;
import com.ahheng.latt2d.service.impl.holder.BaseLattAdapter;

// 尺寸管理器
public class LattSizeManager extends BaseService implements SizeManager {

    // 用户表＞测量表＞默认值
    private IntIntMap userWidths; // 用户列宽表
    private IntIntMap userHeights; // 用户行高表
    private IntIntMap measuredWidths; // 测量列宽表
    private IntIntMap measuredHeights; // 测量行高表
    private int defaultWidth; // 默认列宽
    private int defaultHeight; // 默认行高

    private int measureMode = LayoutEngine.MEASURE_MODE_NONE; // 测量模式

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
    public void setMeasureMode(int mode) {
        measureMode = mode;
    }

    // 获取测量模式
    @Override
    public int getMeasureMode() {
        return measureMode;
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

        withService(Recorder.KEY, Recorder::startLayout);
        try {
            withService(HolderManager.KEY, hm -> {
                int prefetchLeft = hm.getPrefetchLeft();
                int prefetchRight = hm.getPrefetchRight();
                int prefetchTop = hm.getPrefetchTop();
                int prefetchBottom = hm.getPrefetchBottom();
                // 刷新范围内二次检查决定丢弃还是重测
                int left = hm.getRefreshLeft();
                int right = hm.getRefreshRight();
                int top = hm.getRefreshTop();
                int bottom = hm.getRefreshBottom();
                if (col < left || col > right) return;
                int row = top;
                while (row <= bottom) {
                    if (col >= prefetchLeft && col <= prefetchRight && row >= prefetchTop && row <= prefetchBottom) {
                        // 预取范围里的直接回收，跨帧重建分摊成本
                        hm.discardPrefetch(col, row);
                    }
                    hm.resize(col, row, width, getRowHeight(row));
                    if (row == bottom) break;
                    row++;
                }
            });
            le.updateWidth(col, oldWidth, width, gravity);
        } finally {
            withService(Recorder.KEY, Recorder::endLayout);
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

        withService(Recorder.KEY, Recorder::startLayout);
        try {
            withService(HolderManager.KEY, hm -> {
                int prefetchLeft = hm.getPrefetchLeft();
                int prefetchRight = hm.getPrefetchRight();
                int prefetchTop = hm.getPrefetchTop();
                int prefetchBottom = hm.getPrefetchBottom();
                // 刷新范围内二次检查决定丢弃还是重测
                int left = hm.getRefreshLeft();
                int right = hm.getRefreshRight();
                int top = hm.getRefreshTop();
                int bottom = hm.getRefreshBottom();
                if (row < top || row > bottom) return;
                int col = left;
                while (col <= right) {
                    if (col >= prefetchLeft && col <= prefetchRight && row >= prefetchTop && row <= prefetchBottom) {
                        // 预取范围里的直接丢弃，跨帧重建分摊成本
                        hm.discardPrefetch(col, row);
                    }
                    hm.resize(col, row, getColWidth(col), height);
                    if (col == right) break;
                    col++;
                }
            });
            le.updateHeight(row, oldHeight, height, gravity);
        } finally {
            withService(Recorder.KEY, Recorder::endLayout);
        }
    }

    // 删除用户宽度记录(回退测量/默认值)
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

    // 删除用户高度记录(回退测量/默认值)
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

    // 使指定列的测量记录失效并重新探测(需在布局事务内调用)
    // 自建重建不会触发引擎的探测通知，这里直接调用 preCol 复刻流程，宽度变化时补偿位移
    @Override
    public void invalidateColMeasure(int col) {
        if (measureMode != LayoutEngine.MEASURE_MODE_WIDTH) return;
        if (!measuredWidths.has(col)) return;
        int oldWidth = getColWidth(col);
        measuredWidths.remove(col);
        LayoutEngine le = getService(LayoutEngine.KEY);
        BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
        if (le == null || adp == null) return;
        LayoutModel model = le.getLayoutModel();
        if (adp.containsCol(col)) withService(HolderManager.KEY, hm -> hm.preCol(col, model.rowStart, model.rowEnd));
        int newWidth = getColWidth(col);
        if (newWidth != oldWidth) {
            // 宽度变化只影响右侧,偏移不动
            le.updateWidth(col, oldWidth, newWidth, LayoutEngine.DIMEN_GRAVITY_START);
        }
    }

    // 使指定行的测量记录失效并重新探测(需在布局事务内调用)
    // 自建重建不会触发引擎的探测通知，这里直接调用 preRow 复刻流程，高度变化时补偿位移
    @Override
    public void invalidateRowMeasure(int row) {
        if (measureMode != LayoutEngine.MEASURE_MODE_HEIGHT) return;
        if (!measuredHeights.has(row)) return;
        int oldHeight = getRowHeight(row);
        measuredHeights.remove(row);
        LayoutEngine le = getService(LayoutEngine.KEY);
        BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
        if (le == null || adp == null) return;
        LayoutModel model = le.getLayoutModel();
        if (adp.containsRow(row)) withService(HolderManager.KEY, hm -> hm.preRow(row, model.colStart, model.colEnd));
        int newHeight = getRowHeight(row);
        if (newHeight != oldHeight) {
            // 高度变化只影响下侧,偏移不动
            le.updateHeight(row, oldHeight, newHeight, LayoutEngine.DIMEN_GRAVITY_START);
        }
    }

    // 使全部测量记录失效
    @Override
    public void clearMeasured() {
        measuredWidths.clear();
        measuredHeights.clear();
    }

    // 清除指定列的列宽测量结果(不立即重新测量)
    @Override
    public void clearMeasuredWidth(int col) {
        measuredWidths.remove(col);
    }

    // 清除指定行的行高测量结果(不立即重新测量)
    @Override
    public void clearMeasuredHeight(int row) {
        measuredHeights.remove(row);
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
    public void updateMeasuredWidth(int col, int width) {
        int oldWidth = 0;
        if (measuredWidths.has(col)) {
            oldWidth = measuredWidths.get(col);
        }
        measuredWidths.put(col, Math.max(oldWidth, width));
    }

    @Override
    public void updateMeasuredHeight(int row, int height) {
        int oldHeight = 0;
        if (measuredHeights.has(row)) {
            oldHeight = measuredHeights.get(row);
        }
        measuredHeights.put(row, Math.max(oldHeight, height));
    }

    @Override
    public int getColMeasureMode(int col) {
        if (measureMode == LayoutEngine.MEASURE_MODE_WIDTH && userWidths.has(col)) {
            return LayoutEngine.MEASURE_MODE_NONE;
        }
        return measureMode;
    }

    @Override
    public int getRowMeasureMode(int row) {
        if (measureMode == LayoutEngine.MEASURE_MODE_HEIGHT && userHeights.has(row)) {
            return LayoutEngine.MEASURE_MODE_NONE;
        }
        return measureMode;
    }

    @Override
    public void clear() {
        // 所有表清掉清掉清掉清掉~还有这个！
        userWidths.clear();
        userHeights.clear();
        measuredWidths.clear();
        measuredHeights.clear();
    }

}
