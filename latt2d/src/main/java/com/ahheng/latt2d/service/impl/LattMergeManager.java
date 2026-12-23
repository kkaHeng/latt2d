/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d.service.impl;

import com.ahheng.latt2d.map.longmap.LongObjHash;
import com.ahheng.latt2d.map.longmap.LongObjectMap;
import com.ahheng.latt2d.LayoutModel;
import com.ahheng.latt2d.service.HolderManager;
import com.ahheng.latt2d.service.LayoutEngine;
import com.ahheng.latt2d.service.LayoutScope;
import com.ahheng.latt2d.service.MergeManager;
import com.ahheng.latt2d.service.MergeRect;
import com.ahheng.latt2d.service.Scheduler;
import com.ahheng.latt2d.service.SizeManager;
import com.ahheng.latt2d.service.impl.holder.BaseLattAdapter;

import java.util.ArrayList;
import java.util.List;

// 合并单元格管理器实现
public class LattMergeManager extends BaseService implements MergeManager {

    private static final int BUCKET_SHIFT = 6; // 按 64 行一桶做行分桶索引
    private static final int MAX_BUCKET_SPAN = 64; // 跨桶数超过此上限的合并块只入主格表与超长列表，防分桶爆内存

    private final LongObjectMap<MergeRect> masters = new LongObjHash<>(); // 主格键 -> 合并矩形
    private final LongObjectMap<List<MergeRect>> rowBuckets = new LongObjHash<>(); // 行桶号 -> 覆盖该桶的普通跨度合并矩形
    private final List<MergeRect> hugeRects = new ArrayList<>(); // 跨超多行的合并块(超出分桶容量，数量通常极少)
    private int queryStamp; // 遍历去重戳递增器

    @Override
    public MergeRect merge(int col, int row, int spanCols, int spanRows) {
        if (spanCols < 1 || spanRows < 1) {
            throw new IllegalArgumentException("合并跨度必须 >= 1: " + spanCols + "x" + spanRows);
        }
        long cEndLong = (long) col + (long) spanCols - 1L;
        long rEndLong = (long) row + (long) spanRows - 1L;
        if (cEndLong > Integer.MAX_VALUE || rEndLong > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("合并范围超出 Int32 上限");
        }
        return mergeRect(col, row, (int) cEndLong, (int) rEndLong);
    }

    @Override
    public MergeRect mergeRect(int colStart, int rowStart, int colEnd, int rowEnd) {
        MergeRect rect = new MergeRect(colStart, rowStart, colEnd, rowEnd);
        if (!rect.isMulti()) {
            return null; // 1x1 不登记
        }
        checkIdle();
        BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
        if (adp != null && (colStart < adp.getLeftBound() || colEnd > adp.getRightBound()
                || rowStart < adp.getTopBound() || rowEnd > adp.getBottomBound())) {
            throw new IllegalArgumentException("合并范围超出适配器边界: " + rect);
        }
        long bucket = rowStart >> BUCKET_SHIFT;
        long endBucket = rowEnd >> BUCKET_SHIFT;
        boolean isHuge = endBucket - bucket > MAX_BUCKET_SPAN;
        // 先在不改表的前提下检查重叠:普通跨度查行桶+超长列表；巨型跨度扫全部主格表
        if (isHuge) {
            for (LongObjectMap.Iterator<MergeRect> it = masters.it(); it.next(); ) {
                MergeRect other = it.value();
                if (other.intersects(colStart, rowStart, colEnd, rowEnd)) {
                    throw new IllegalArgumentException("合并范围与已有合并重叠: " + rect + " 与 " + other);
                }
            }
        } else {
            checkBucketOverlap(colStart, rowStart, colEnd, rowEnd, bucket, endBucket);
            for (int i = 0; i < hugeRects.size(); i++) {
                MergeRect other = hugeRects.get(i);
                if (other.intersects(colStart, rowStart, colEnd, rowEnd)) {
                    throw new IllegalArgumentException("合并范围与已有合并重叠: " + rect + " 与 " + other);
                }
            }
        }
        // 登记主格表与索引
        masters.put(rect.getMasterId(), rect);
        if (isHuge) {
            hugeRects.add(rect);
        } else {
            while (true) {
                List<MergeRect> list = rowBuckets.get(bucket);
                if (list == null) {
                    list = new ArrayList<>();
                    rowBuckets.put(bucket, list);
                }
                list.add(rect);
                if (bucket == endBucket) break;
                bucket++;
            }
        }
        refreshAfterTopologyChange();
        return rect;
    }

    private void checkBucketOverlap(int colStart, int rowStart, int colEnd, int rowEnd, long bucket, long endBucket) {
        int stamp = ++queryStamp;
        while (true) {
            List<MergeRect> list = rowBuckets.get(bucket);
            if (list != null) {
                for (int i = 0; i < list.size(); i++) {
                    MergeRect other = list.get(i);
                    if (other.queryStamp == stamp) continue;
                    other.queryStamp = stamp;
                    if (other.intersects(colStart, rowStart, colEnd, rowEnd)) {
                        throw new IllegalArgumentException("合并范围与已有合并重叠: [" + colStart + "," + rowStart + "]~[" + colEnd + "," + rowEnd + "] 与 " + other);
                    }
                }
            }
            if (bucket == endBucket) break;
            bucket++;
        }
    }

    @Override
    public boolean unmerge(int col, int row) {
        checkIdle();
        MergeRect rect = findAt(col, row);
        if (rect == null) return false;
        removeRect(rect);
        refreshAfterTopologyChange();
        return true;
    }

    @Override
    public boolean unmergeMaster(int masterCol, int masterRow) {
        checkIdle();
        MergeRect rect = masters.get(packId(masterCol, masterRow));
        if (rect == null) return false;
        removeRect(rect);
        refreshAfterTopologyChange();
        return true;
    }

    @Override
    public void clearMerges() {
        checkIdle();
        if (masters.size() == 0) return;
        clearSilent();
        refreshAfterTopologyChange();
    }

    // 清空合并表但不触发重刷(供调度器换适配器清理残留时调用)
    public void clearSilent() {
        masters.clear();
        rowBuckets.clear();
        hugeRects.clear();
    }

    // 移除单个合并矩形及其索引引用
    private void removeRect(MergeRect rect) {
        masters.remove(rect.getMasterId());
        long bucket = rect.rowStart >> BUCKET_SHIFT;
        long endBucket = rect.rowEnd >> BUCKET_SHIFT;
        if (endBucket - bucket > MAX_BUCKET_SPAN) {
            hugeRects.remove(rect);
            return;
        }
        while (true) {
            List<MergeRect> list = rowBuckets.get(bucket);
            if (list != null) {
                list.remove(rect);
                if (list.isEmpty()) {
                    rowBuckets.remove(bucket);
                }
            }
            if (bucket == endBucket) break;
            bucket++;
        }
    }

    // 合并拓扑变更在同一布局事务内完成原子全量重建：合并块活跃实例本就不多，一次作用域闭合统一排版，不绘制中间态
    private void refreshAfterTopologyChange() {
        LayoutEngine le = getService(LayoutEngine.KEY);
        HolderManager hm = getService(HolderManager.KEY);
        Scheduler sc = getService(Scheduler.KEY);
        LayoutScope scope = getService(LayoutScope.KEY);
        if (le == null || hm == null || sc == null) return;
        if (scope != null) scope.enter("merge.topology");
        try {
            LayoutModel model = le.getLayoutModel();
            boolean started = !model.isEmpty();
            int col = model.colStart, row = model.rowStart;
            float ox = model.offsetX, oy = model.offsetY;
            hm.recycleData();
            le.reset();
            if (started) {
                sc.seek(col, row, ox, oy);
            }
        } finally {
            if (scope != null) scope.exit();
        }
    }

    private void checkIdle() {
        LayoutScope scope = getService(LayoutScope.KEY);
        if (scope != null && !scope.isIdle()) {
            throw new IllegalStateException("不能在布局过程中修改合并关系");
        }
    }

    @Override
    public boolean hasMerges() {
        return masters.size() > 0;
    }

    @Override
    public int getMergeCount() {
        return masters.size();
    }

    @Override
    public long getMasterId(int col, int row) {
        MergeRect rect = findAt(col, row);
        return rect != null ? rect.getMasterId() : packId(col, row);
    }

    @Override
    public int getMasterCol(int col, int row) {
        MergeRect rect = findAt(col, row);
        return rect != null ? rect.colStart : col;
    }

    @Override
    public int getMasterRow(int col, int row) {
        MergeRect rect = findAt(col, row);
        return rect != null ? rect.rowStart : row;
    }

    @Override
    public MergeRect getMergeAt(int col, int row) {
        return findAt(col, row);
    }

    @Override
    public MergeRect getMergeByMaster(long masterId) {
        return masters.get(masterId);
    }

    @Override
    public boolean intersectsMerge(long masterId, int left, int top, int right, int bottom) {
        MergeRect rect = masters.get(masterId);
        if (rect != null) {
            return rect.intersects(left, top, right, bottom);
        }
        int col = (int) (masterId >> 32);
        int row = (int) (masterId & 0xFFFFFFFFL);
        return col >= left && col <= right && row >= top && row <= bottom;
    }

    // 点查所在行桶与超长列表
    private MergeRect findAt(int col, int row) {
        if (masters.size() == 0) return null; // 零合并快速通道
        List<MergeRect> list = rowBuckets.get((long) row >> BUCKET_SHIFT);
        if (list != null) {
            for (int i = 0; i < list.size(); i++) {
                MergeRect rect = list.get(i);
                if (rect.contains(col, row)) {
                    return rect;
                }
            }
        }
        for (int i = 0; i < hugeRects.size(); i++) {
            MergeRect rect = hugeRects.get(i);
            if (rect.contains(col, row)) {
                return rect;
            }
        }
        return null;
    }

    @Override
    public void collectMergesIn(int left, int top, int right, int bottom, List<MergeRect> out) {
        if (out == null || left > right || top > bottom || masters.size() == 0) return;
        long bucket = top >> BUCKET_SHIFT;
        long endBucket = bottom >> BUCKET_SHIFT;
        if (endBucket - bucket > MAX_BUCKET_SPAN * 4) {
            // 超大查询范围直接全表过滤
            for (LongObjectMap.Iterator<MergeRect> it = masters.it(); it.next(); ) {
                MergeRect rect = it.value();
                if (rect.intersects(left, top, right, bottom)) {
                    out.add(rect);
                }
            }
            return;
        }
        int stamp = ++queryStamp;
        while (true) {
            List<MergeRect> list = rowBuckets.get(bucket);
            if (list != null) {
                for (int i = 0; i < list.size(); i++) {
                    MergeRect rect = list.get(i);
                    if (rect.queryStamp == stamp) continue;
                    rect.queryStamp = stamp;
                    if (rect.intersects(left, top, right, bottom)) {
                        out.add(rect);
                    }
                }
            }
            if (bucket == endBucket) break;
            bucket++;
        }
        for (int i = 0; i < hugeRects.size(); i++) {
            MergeRect rect = hugeRects.get(i);
            if (rect.intersects(left, top, right, bottom)) {
                out.add(rect);
            }
        }
    }

    @Override
    public int sumWidth(int colStart, int colEnd) {
        SizeManager sm = getService(SizeManager.KEY);
        if (sm == null || colStart > colEnd) return 0;
        long total = 0;
        int c = colStart;
        while (true) {
            total += sm.getColWidth(c);
            if (c == colEnd) break;
            c++;
        }
        return (int) total;
    }

    @Override
    public int sumHeight(int rowStart, int rowEnd) {
        SizeManager sm = getService(SizeManager.KEY);
        if (sm == null || rowStart > rowEnd) return 0;
        long total = 0;
        int r = rowStart;
        while (true) {
            total += sm.getRowHeight(r);
            if (r == rowEnd) break;
            r++;
        }
        return (int) total;
    }

    private static long packId(int col, int row) {
        return ((long) col << 32) | (row & 0xFFFFFFFFL);
    }

}
