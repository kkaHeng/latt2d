/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d.service.impl.holder;

import com.ahheng.latt2d.map.intmap.IntIntHash;
import com.ahheng.latt2d.map.intmap.IntIntMap;
import com.ahheng.latt2d.LayoutModel;
import com.ahheng.latt2d.map.longmap.LongObjHash;
import com.ahheng.latt2d.map.longmap.LongObjectMap;
import com.ahheng.latt2d.service.DyingHolderManager;
import com.ahheng.latt2d.service.FreezePanes;
import com.ahheng.latt2d.service.HolderManager;
import com.ahheng.latt2d.service.LayoutEngine;
import com.ahheng.latt2d.service.MeasureManager;
import com.ahheng.latt2d.service.MergeManager;
import com.ahheng.latt2d.service.MergeRect;
import com.ahheng.latt2d.service.PrefetchHolderManager;
import com.ahheng.latt2d.service.Scheduler;
import com.ahheng.latt2d.service.SizeManager;
import com.ahheng.latt2d.service.Viewport;
import com.ahheng.latt2d.service.impl.BaseService;

// 测量管理器
public class LattMeasureManager extends BaseService implements MeasureManager {

    private LongObjectMap<BaseLattHolder> stagingHolders; // 暂存单元格(马上要面试的)
    private IntIntMap measuredWidths; // 测量列宽表
    private IntIntMap measuredHeights; // 测量行高表

    public LattMeasureManager() {
        stagingHolders = new LongObjHash<>();
        measuredWidths = new IntIntHash();
        measuredHeights = new IntIntHash();
    }

    @Override
    public void measureCol(int col, int rowStart, int rowEnd) {
        if (getColMeasureMode(col) != LayoutEngine.MEASURE_MODE_WIDTH) return;
        SizeManager sm = getService(SizeManager.KEY);
        MergeManager mm = getService(MergeManager.KEY);
        boolean hasMerge = mm != null && mm.hasMerges() && sm != null;
        int oldWidth = hasMerge ? sm.getColWidth(col) : 0;
        doMeasureCol(col, rowStart, rowEnd, mm);
        if (hasMerge) {
            int newWidth = sm.getColWidth(col);
            if (newWidth != oldWidth) {
                HolderManager hm = getService(HolderManager.KEY);
                if (hm != null) hm.remeasureMergedOnCol(col, oldWidth, newWidth);
            }
        }
    }

    private void doMeasureCol(int col, int rowStart, int rowEnd, MergeManager mm) {
        int row = rowStart;
        while (row <= rowEnd) {
            // 跨格合并块不参与单列宽测量，避免合并总宽污染单列尺寸
            MergeRect rect = mm != null ? mm.getMergeAt(col, row) : null;
            if (rect == null) {
                BaseLattHolder holder = stage(col, row);
                if (holder != null) {
                    unspecified(holder);
                }
            }
            if (row == rowEnd) break;
            row++;
        }
    }

    @Override
    public void measureRow(int row, int colStart, int colEnd) {
        if (getRowMeasureMode(row) != LayoutEngine.MEASURE_MODE_HEIGHT) return;
        SizeManager sm = getService(SizeManager.KEY);
        MergeManager mm = getService(MergeManager.KEY);
        boolean hasMerge = mm != null && mm.hasMerges() && sm != null;
        int oldHeight = hasMerge ? sm.getRowHeight(row) : 0;
        doMeasureRow(row, colStart, colEnd, mm);
        if (hasMerge) {
            int newHeight = sm.getRowHeight(row);
            if (newHeight != oldHeight) {
                HolderManager hm = getService(HolderManager.KEY);
                if (hm != null) hm.remeasureMergedOnRow(row, oldHeight, newHeight);
            }
        }
    }

    private void doMeasureRow(int row, int colStart, int colEnd, MergeManager mm) {
        int col = colStart;
        while (col <= colEnd) {
            // 跨格合并块不参与单行高测量
            MergeRect rect = mm != null ? mm.getMergeAt(col, row) : null;
            if (rect == null) {
                BaseLattHolder holder = stage(col, row);
                if (holder != null) {
                    unspecified(holder);
                }
            }
            if (col == colEnd) break;
            col++;
        }
    }

    @Override
    public int getColWidth(int col) {
        return measuredWidths.get(col);
    }

    @Override
    public int getRowHeight(int row) {
        return measuredHeights.get(row);
    }

    @Override
    public boolean hasColWidth(int col) {
        return measuredWidths.size() > 0 && measuredWidths.has(col);
    }

    @Override
    public boolean hasRowHeight(int row) {
        return measuredHeights.size() > 0 && measuredHeights.has(row);
    }

    @Override
    public void remeasureCol(int col) {
        if (getColMeasureMode(col) != LayoutEngine.MEASURE_MODE_WIDTH) return;
        SizeManager sm = getService(SizeManager.KEY);
        Scheduler sc = getService(Scheduler.KEY);
        if (sm == null || sc == null) return;
        int oldWidth = sm.getColWidth(col);
        MergeManager mm = getService(MergeManager.KEY);
        measuredWidths.remove(col);
        doMeasureCol(col, sc.getRefreshTop(), sc.getRefreshBottom(), mm); // remove 之后再测，oldWidth 取真实旧宽
        FreezePanes fp = getService(FreezePanes.KEY);
        if (fp != null) {
            if (fp.hasVisibleFrozenRows()) {
                doMeasureCol(col, fp.getFrozenRowStart(), fp.getVisibleFrozenRowEnd(), mm);
            }
            LayoutEngine leNow = getService(LayoutEngine.KEY);
            LayoutModel main = leNow != null ? leNow.getLayoutModel() : null;
            if (main == null || main.isEmpty()) {
                LayoutModel left = fp.getLeftLayoutModel();
                if (left != null && !left.isEmpty()) doMeasureCol(col, left.rowStart, left.rowEnd, mm);
            }
        }
        int width = sm.getColWidth(col);
        HolderManager hm = getService(HolderManager.KEY);
        if (hm != null) {
            hm.updateColWidth(col, width);
            if (mm != null && mm.hasMerges()) hm.remeasureMergedOnCol(col, oldWidth, width);
        }
        LayoutEngine le = getService(LayoutEngine.KEY);
        if (le != null) le.updateWidth(col, oldWidth, width, LayoutEngine.DIMEN_GRAVITY_START);
        if (fp != null) fp.updateWidth(col, oldWidth, width, LayoutEngine.DIMEN_GRAVITY_START);
    }

    @Override
    public void remeasureRow(int row) {
        if (getRowMeasureMode(row) != LayoutEngine.MEASURE_MODE_HEIGHT) return;
        SizeManager sm = getService(SizeManager.KEY);
        Scheduler sc = getService(Scheduler.KEY);
        if (sm == null || sc == null) return;
        int oldHeight = sm.getRowHeight(row);
        MergeManager mm = getService(MergeManager.KEY);
        measuredHeights.remove(row);
        doMeasureRow(row, sc.getRefreshLeft(), sc.getRefreshRight(), mm);
        FreezePanes fp = getService(FreezePanes.KEY);
        if (fp != null) {
            if (fp.hasVisibleFrozenCols()) {
                doMeasureRow(row, fp.getFrozenColStart(), fp.getVisibleFrozenColEnd(), mm);
            }
            LayoutEngine leNow = getService(LayoutEngine.KEY);
            LayoutModel main = leNow != null ? leNow.getLayoutModel() : null;
            if (main == null || main.isEmpty()) {
                LayoutModel top = fp.getTopLayoutModel();
                if (top != null && !top.isEmpty()) doMeasureRow(row, top.colStart, top.colEnd, mm);
            }
        }
        int height = sm.getRowHeight(row);
        HolderManager hm = getService(HolderManager.KEY);
        if (hm != null) {
            hm.updateRowHeight(row, height);
            if (mm != null && mm.hasMerges()) hm.remeasureMergedOnRow(row, oldHeight, height);
        }
        LayoutEngine le = getService(LayoutEngine.KEY);
        if (le != null) le.updateHeight(row, oldHeight, height, LayoutEngine.DIMEN_GRAVITY_START);
        if (fp != null) fp.updateHeight(row, oldHeight, height, LayoutEngine.DIMEN_GRAVITY_START);
    }

    @Override
    public BaseLattHolder pull(long id) {
        return stagingHolders.remove(id);
    }

    private void unspecified(BaseLattHolder holder) {
        SizeManager sm = getService(SizeManager.KEY);
        if (sm == null || holder == null) return;
        int col = holder.col;
        int row = holder.row;
        int wm = getColMeasureMode(col);
        int hm = getRowMeasureMode(row);
        holder.measure(
            wm == LayoutEngine.MEASURE_MODE_WIDTH
            ? false : true,
            hm == LayoutEngine.MEASURE_MODE_HEIGHT
            ? false : true,
            wm == LayoutEngine.MEASURE_MODE_WIDTH
            ? sm.getDefaultWidth() : sm.getColWidth(col),
            hm == LayoutEngine.MEASURE_MODE_HEIGHT
            ? sm.getDefaultHeight() : sm.getRowHeight(row)
        );
        if (wm == LayoutEngine.MEASURE_MODE_WIDTH) {
            int width = holder.getMeasuredWidth();
            if (width > measuredWidths.get(col)) {
                measuredWidths.put(col, width);
            }
        }
        if (hm == LayoutEngine.MEASURE_MODE_HEIGHT) {
            int height = holder.getMeasuredHeight();
            if (height > measuredHeights.get(row)) {
                measuredHeights.put(row, height);
            }
        }
    }

    private BaseLattHolder stage(int col, int row) {
        HolderManager hm = getService(HolderManager.KEY);
        BaseLattHolder holder = null;
        if (hm != null) holder = hm.getActiveHolder(col, row);
        if (holder != null) {
            return holder; // 视窗内的直接拿
        }
        long id = LayoutEngine.toId(col, row);
        holder = stagingHolders.get(id);
        if (holder != null) {
            return holder; // 已经暂存过了
        }
        BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
        if (adp == null) return null;
        // 濒死和预取都可以转过来用，省一次创建
        DyingHolderManager dhm = getService(DyingHolderManager.KEY);
        if (dhm != null) holder = dhm.pull(id);
        if (holder == null) {
            PrefetchHolderManager phm = getService(PrefetchHolderManager.KEY);
            if (phm != null) holder = phm.pull(id);
        }
        if (holder == null && hm != null) {
            int type = adp.getHolderType(col, row);
            holder = hm.obtain(type);
            if (holder == null) return null;
            holder.col = col;
            holder.row = row;
            Viewport vp = getService(Viewport.KEY);
            if (vp != null) {
                vp.bindHolder(holder, col, row);
            }
        }
        stagingHolders.put(id, holder);
        return holder;
    }

    private int getColMeasureMode(int col) {
        // 用户定了宽度的列不测量
        LayoutEngine le = getService(LayoutEngine.KEY);
        if (le == null) return LayoutEngine.MEASURE_MODE_NONE;
        SizeManager sm = getService(SizeManager.KEY);
        if (le.getMeasureMode() == LayoutEngine.MEASURE_MODE_WIDTH && sm != null && sm.hasUserWidth(col)) {
            return LayoutEngine.MEASURE_MODE_NONE;
        }
        return le.getMeasureMode();
    }

    private int getRowMeasureMode(int row) {
        // 用户定了高度的行不测量
        LayoutEngine le = getService(LayoutEngine.KEY);
        if (le == null) return LayoutEngine.MEASURE_MODE_NONE;
        SizeManager sm = getService(SizeManager.KEY);
        if (le.getMeasureMode() == LayoutEngine.MEASURE_MODE_HEIGHT && sm != null && sm.hasUserHeight(row)) {
            return LayoutEngine.MEASURE_MODE_NONE;
        }
        return le.getMeasureMode();
    }

    @Override
    public void unstageAll() {
        HolderManager hm = getService(HolderManager.KEY);
        if (hm != null) {
            for (LongObjectMap.Iterator<BaseLattHolder> it = stagingHolders.it(true); it.next();) {
                // 面试不通过，再见
                hm.recycle(it.value());
            }
        }
        stagingHolders.clear();
    }

    @Override
    public void clear() {
        unstageAll();
        measuredWidths.clear();
        measuredHeights.clear();
    }

    @Override
    public void setMeasuredWidths(IntIntMap map) {
        if (map == null) throw new IllegalArgumentException("测量列宽表不能为空");
        if (map == measuredWidths) throw new IllegalStateException("不能重复设置测量列宽表");
        map.clear();
        for (IntIntMap.Iterator it = measuredWidths.it(); it.next(); ) {
            map.put(it.key(), it.value());
        }
        measuredWidths.clear();
        measuredWidths = map;
    }

    @Override
    public void setMeasuredHeights(IntIntMap map) {
        if (map == null) throw new IllegalArgumentException("测量行高表不能为空");
        if (map == measuredHeights) throw new IllegalStateException("不能重复设置测量行高表");
        map.clear();
        for (IntIntMap.Iterator it = measuredHeights.it(); it.next(); ) {
            map.put(it.key(), it.value());
        }
        measuredHeights.clear();
        measuredHeights = map;
    }

}
