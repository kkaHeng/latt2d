/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d.service.impl;

import com.ahheng.latt2d.map.longmap.LongObjHash;
import com.ahheng.latt2d.map.longmap.LongObjectMap;
import com.ahheng.latt2d.service.FreezePanes;
import com.ahheng.latt2d.service.LayoutScope;
import com.ahheng.latt2d.service.MergeManager;
import com.ahheng.latt2d.service.MergeRect;
import com.ahheng.latt2d.service.SizeManager;
import com.ahheng.latt2d.service.impl.holder.BaseLattAdapter;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

// 合并单元格管理器
public class LattMergeManager extends BaseService implements MergeManager {

    private static final int BUCKET_SHIFT = 4; // 普通行桶跨度: 16 行一桶
    private static final int MAX_BUCKET_SPAN = 32; // 跨超 32 桶(512 行)进粗行桶，防横向跨行过多撑爆细桶
    private static final int COARSE_SHIFT = 12; // 粗行桶跨度: 4096 行一桶
    private static final int MAX_COARSE_SPAN = 64; // 跨超 64 个粗桶(约26万行)才进保底列表，防极端参数刷爆粗桶表

    // 有序行桶(按 colStart 升序存，maxEnd[i] 记录前 i 项的最大 colEnd 用于剪枝)
    private static class Bucket {
        MergeRect[] items = new MergeRect[8];
        int[] maxEnd = new int[8];
        int count;

        int insert(MergeRect rect) {
            if (count == items.length) {
                items = Arrays.copyOf(items, count << 1);
                maxEnd = Arrays.copyOf(maxEnd, count << 1);
            }
            int lo = 0, hi = count;
            while (lo < hi) {
                int m = (lo + hi) >>> 1;
                if (items[m].colStart <= rect.colStart) lo = m + 1; else hi = m;
            }
            int numMoved = count - lo;
            if (numMoved > 0) {
                System.arraycopy(items, lo, items, lo + 1, numMoved);
                System.arraycopy(maxEnd, lo, maxEnd, lo + 1, numMoved);
            }
            items[lo] = rect;
            count++;
            // 从插入位置往后更新前缀最大右边界，遇到不再改变的位置即提前停止
            int mx = lo > 0 ? maxEnd[lo - 1] : Integer.MIN_VALUE;
            for (int i = lo; i < count; i++) {
                int rEnd = items[i].colEnd;
                if (rEnd > mx) mx = rEnd;
                if (i != lo && maxEnd[i] == mx) break;
                maxEnd[i] = mx;
            }
            return lo;
        }

        void remove(MergeRect rect) {
            int idx = -1;
            for (int i = 0; i < count; i++) {
                if (items[i] == rect) { idx = i; break; }
            }
            if (idx < 0) return;
            int numMoved = count - idx - 1;
            if (numMoved > 0) System.arraycopy(items, idx + 1, items, idx, numMoved);
            items[--count] = null;
            // 被删位置及后续前缀最大右边界重算到末尾
            int mx = idx > 0 ? maxEnd[idx - 1] : Integer.MIN_VALUE;
            for (int i = idx; i < count; i++) {
                int rEnd = items[i].colEnd;
                if (rEnd > mx) mx = rEnd;
                maxEnd[i] = mx;
            }
        }

        MergeRect probe(int col, int row) {
            int lo = 0, hi = count - 1, idx = -1;
            while (lo <= hi) {
                int m = (lo + hi) >>> 1;
                if (items[m].colStart <= col) { idx = m; lo = m + 1; } else hi = m - 1;
            }
            for (int i = idx; i >= 0; i--) {
                MergeRect r = items[i];
                if (col <= r.colEnd && row >= r.rowStart && row <= r.rowEnd) return r;
                if (i == 0 || maxEnd[i - 1] < col) break; // 左侧所有矩形的右边界都够不到 col，直接停止回扫
            }
            return null;
        }
    }

    private final LongObjectMap<MergeRect> masters = new LongObjHash<>(); // 主格键 -> 合并矩形
    private final LongObjectMap<Bucket> rowBuckets = new LongObjHash<>(); // 细行桶(桶号 = row >> 4)
    private final LongObjectMap<Bucket> coarseBuckets = new LongObjHash<>(); // 粗行桶(桶号 = row >> 12)，收纳大跨度合并块
    private final List<MergeRect> hugeRects = new ArrayList<>(); // 跨超大行范围的极限合并块保底列表，防刷爆粗桶
    private int queryStamp; // 重叠检查跨桶去重戳

    @Override
    public MergeRect merge(int col, int row, int spanCols, int spanRows) {
        if (spanCols < 1 || spanRows < 1) {
            throw new IllegalArgumentException("合并跨度必须 >= 1: " + spanCols + "x" + spanRows);
        }
        return mergeRect(col, row, mergeEnd(col, spanCols), mergeEnd(row, spanRows));
    }

    // 合并终点(按跨度推进，超出 Int32 上限时抛错)
    private static int mergeEnd(int start, int span) {
        int end = start;
        int remain = span - 1;
        while (remain > 0) {
            int step;
            if (end > 0) {
                int room = Integer.MAX_VALUE - end;
                if (room == 0) {
                    throw new IllegalArgumentException("合并范围超出 Int32 上限");
                }
                step = Math.min(remain, room);
            } else {
                step = remain;
            }
            end += step;
            remain -= step;
        }
        return end;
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
        FreezePanes fp = getService(FreezePanes.KEY);
        if (fp != null && fp.crosses(colStart, rowStart, colEnd, rowEnd, fp.getFreezeCols(), fp.getFreezeRows())) {
            throw new IllegalArgumentException("合并范围不能跨越冻结线: " + rect);
        }
        int spanBuckets = (rowEnd >> BUCKET_SHIFT) - (rowStart >> BUCKET_SHIFT);
        int tier = spanBuckets <= MAX_BUCKET_SPAN ? 0 : (coarseSpanBuckets(rowStart, rowEnd) <= MAX_COARSE_SPAN ? 1 : 2);

        checkOverlap(colStart, rowStart, colEnd, rowEnd, tier);

        masters.put(rect.getMasterId(), rect);
        if (tier == 0) {
            long b = rowStart >> BUCKET_SHIFT, eb = rowEnd >> BUCKET_SHIFT;
            while (true) {
                getBucket(rowBuckets, b).insert(rect);
                if (b == eb) break;
                b++;
            }
        } else if (tier == 1) {
            long b = rowStart >> COARSE_SHIFT, eb = rowEnd >> COARSE_SHIFT;
            while (true) {
                getBucket(coarseBuckets, b).insert(rect);
                if (b == eb) break;
                b++;
            }
        } else {
            hugeRects.add(rect);
        }
        return rect;
    }

    private static int coarseSpanBuckets(int rowStart, int rowEnd) {
        return (rowEnd >> COARSE_SHIFT) - (rowStart >> COARSE_SHIFT);
    }

    private static Bucket getBucket(LongObjectMap<Bucket> map, long key) {
        Bucket b = map.get(key);
        if (b == null) {
            b = new Bucket();
            map.put(key, b);
        }
        return b;
    }

    // 三层索引全部参与重叠检查(不同跨度层级分存不同桶表，必须跨层检查防漏)，跨桶重复矩形用 queryStamp 去重
    private void checkOverlap(int colStart, int rowStart, int colEnd, int rowEnd, int tier) {
        if (tier == 2) {
            // 保底巨型块范围极大，直接全表比对
            for (LongObjectMap.Iterator<MergeRect> it = masters.it(); it.next(); ) {
                MergeRect other = it.value();
                if (other.intersects(colStart, rowStart, colEnd, rowEnd)) throwOverlap(colStart, rowStart, colEnd, rowEnd, other);
            }
            return;
        }
        int stamp = ++queryStamp;
        long cb = rowStart >> COARSE_SHIFT, ceb = rowEnd >> COARSE_SHIFT;
        while (true) {
            Bucket bk = coarseBuckets.get(cb);
            if (bk != null) checkBucketOverlap(bk, colStart, rowStart, colEnd, rowEnd, stamp);
            if (cb == ceb) break;
            cb++;
        }
        long b = rowStart >> BUCKET_SHIFT, eb = rowEnd >> BUCKET_SHIFT;
        while (true) {
            Bucket bk = rowBuckets.get(b);
            if (bk != null) checkBucketOverlap(bk, colStart, rowStart, colEnd, rowEnd, stamp);
            if (b == eb) break;
            b++;
        }
        for (int i = 0, n = hugeRects.size(); i < n; i++) {
            MergeRect other = hugeRects.get(i);
            if (other.intersects(colStart, rowStart, colEnd, rowEnd)) throwOverlap(colStart, rowStart, colEnd, rowEnd, other);
        }
    }

    private void checkBucketOverlap(Bucket bk, int colStart, int rowStart, int colEnd, int rowEnd, int stamp) {
        for (int i = 0, n = bk.count; i < n; i++) {
            MergeRect other = bk.items[i];
            if (other.queryStamp == stamp) continue;
            other.queryStamp = stamp;
            if (other.intersects(colStart, rowStart, colEnd, rowEnd)) {
                throwOverlap(colStart, rowStart, colEnd, rowEnd, other);
            }
        }
    }

    private static void throwOverlap(int l, int t, int r, int b, MergeRect other) {
        throw new IllegalArgumentException("合并范围与已有合并重叠: [" + l + "," + t + "]~[" + r + "," + b + "] 与 " + other);
    }

    @Override
    public boolean hasCrossingFreeze(int freezeCols, int freezeRows) {
        if (masters.size() == 0) return false;
        FreezePanes fp = getService(FreezePanes.KEY);
        if (fp == null) return false;
        for (LongObjectMap.Iterator<MergeRect> it = masters.it(); it.next(); ) {
            MergeRect rect = it.value();
            if (fp.crosses(rect.colStart, rect.rowStart, rect.colEnd, rect.rowEnd, freezeCols, freezeRows)) return true;
        }
        return false;
    }

    @Override
    public boolean trimInvalid() {
        if (masters.size() == 0) return false;
        checkIdle();
        BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
        boolean hasBounds = adp != null && adp.getLeftBound() <= adp.getRightBound()
                && adp.getTopBound() <= adp.getBottomBound();
        FreezePanes fp = getService(FreezePanes.KEY);
        ArrayList<MergeRect> invalid = null;
        for (LongObjectMap.Iterator<MergeRect> it = masters.it(); it.next(); ) {
            MergeRect rect = it.value();
            boolean drop = !hasBounds
                    || rect.colStart < adp.getLeftBound() || rect.colEnd > adp.getRightBound()
                    || rect.rowStart < adp.getTopBound() || rect.rowEnd > adp.getBottomBound();
            if (!drop && fp != null) {
                drop = fp.crosses(rect.colStart, rect.rowStart, rect.colEnd, rect.rowEnd,
                        fp.getFreezeCols(), fp.getFreezeRows());
            }
            if (drop) {
                if (invalid == null) invalid = new ArrayList<>();
                invalid.add(rect);
            }
        }
        if (invalid == null) return false;
        for (int i = 0; i < invalid.size(); i++) removeRect(invalid.get(i));
        return true;
    }

    @Override
    public boolean unmerge(int col, int row) {
        checkIdle();
        MergeRect rect = findAt(col, row);
        if (rect == null) return false;
        removeRect(rect);
        return true;
    }

    @Override
    public boolean unmergeMaster(int masterCol, int masterRow) {
        checkIdle();
        MergeRect rect = masters.get(packId(masterCol, masterRow));
        if (rect == null) return false;
        removeRect(rect);
        return true;
    }

    @Override
    public void clear() {
        checkIdle();
        masters.clear();
        rowBuckets.clear();
        coarseBuckets.clear();
        hugeRects.clear();
    }

    // 移除单个合并矩形及其索引引用
    private void removeRect(MergeRect rect) {
        masters.remove(rect.getMasterId());
        int spanBuckets = (rect.rowEnd >> BUCKET_SHIFT) - (rect.rowStart >> BUCKET_SHIFT);
        if (spanBuckets <= MAX_BUCKET_SPAN) {
            long b = rect.rowStart >> BUCKET_SHIFT, eb = rect.rowEnd >> BUCKET_SHIFT;
            while (true) {
                Bucket bk = rowBuckets.get(b);
                if (bk != null) {
                    bk.remove(rect);
                    if (bk.count == 0) rowBuckets.remove(b);
                }
                if (b == eb) break;
                b++;
            }
        } else if (coarseSpanBuckets(rect.rowStart, rect.rowEnd) <= MAX_COARSE_SPAN) {
            long b = rect.rowStart >> COARSE_SHIFT, eb = rect.rowEnd >> COARSE_SHIFT;
            while (true) {
                Bucket bk = coarseBuckets.get(b);
                if (bk != null) {
                    bk.remove(rect);
                    if (bk.count == 0) coarseBuckets.remove(b);
                }
                if (b == eb) break;
                b++;
            }
        } else {
            hugeRects.remove(rect);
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

    // 依次查细行桶、粗行桶与保底列表，互不重叠故命中即返回
    private MergeRect findAt(int col, int row) {
        if (masters.size() == 0) return null; // 零合并快速通道
        Bucket fine = rowBuckets.get((long) row >> BUCKET_SHIFT);
        if (fine != null) {
            MergeRect hit = fine.probe(col, row);
            if (hit != null) return hit;
        }
        Bucket coarse = coarseBuckets.get((long) row >> COARSE_SHIFT);
        if (coarse != null) {
            MergeRect hit = coarse.probe(col, row);
            if (hit != null) return hit;
        }
        for (int i = 0, n = hugeRects.size(); i < n; i++) {
            MergeRect rect = hugeRects.get(i);
            if (rect.contains(col, row)) return rect;
        }
        return null;
    }

    @Override
    public int sumWidth(int colStart, int colEnd) {
        SizeManager sm = getService(SizeManager.KEY);
        if (sm == null || colStart > colEnd) return 0;
        int total = 0;
        int c = colStart;
        while (true) {
            total += sm.getColWidth(c);
            if (c == colEnd) break;
            c++;
        }
        return total;
    }

    @Override
    public int sumHeight(int rowStart, int rowEnd) {
        SizeManager sm = getService(SizeManager.KEY);
        if (sm == null || rowStart > rowEnd) return 0;
        int total = 0;
        int r = rowStart;
        while (true) {
            total += sm.getRowHeight(r);
            if (r == rowEnd) break;
            r++;
        }
        return total;
    }

    private static long packId(int col, int row) {
        return ((long) col << 32) | (row & 0xFFFFFFFFL);
    }

}
