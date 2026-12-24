/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d.service.impl.holder;

import com.ahheng.latt2d.map.longmap.LongObjHash;
import com.ahheng.latt2d.map.longmap.LongObjectMap;
import com.ahheng.latt2d.map.longqueue.LongArrayQueue;
import com.ahheng.latt2d.map.longqueue.LongQueue;
import com.ahheng.latt2d.service.DyingHolderManager;
import com.ahheng.latt2d.service.FreezePanes;
import com.ahheng.latt2d.service.HolderManager;
import com.ahheng.latt2d.service.LayoutEngine;
import com.ahheng.latt2d.service.MergeManager;
import com.ahheng.latt2d.service.MergeRect;
import com.ahheng.latt2d.service.PrefetchHolderManager;
import com.ahheng.latt2d.service.Viewport;
import com.ahheng.latt2d.service.impl.BaseService;
import com.ahheng.latt2d.util.RangeUtils;

// 预取区单元格管理器
public class LattPrefetchHolderManager extends BaseService implements PrefetchHolderManager {

    private boolean enabled = true;
    private LongObjectMap<BaseLattHolder> prefetchHolders; // 预取单元格(马上要呜哇——的)
    private LongQueue prefetchQueue; // 预取队列

    // 预取区范围
    private int prefetchColStart;
    private int prefetchColEnd = -1;
    private int prefetchRowStart;
    private int prefetchRowEnd = -1;
    private int prefetchDirX; // 水平运动方向： -1 左， 0 无， 1 右
    private int prefetchDirY; // 垂直运动方向： -1 上， 0 无， 1 下

    private int prefetchExpand = 1; // 预取区域扩展范围
    private int prefetchCount = 8; // 每帧预取数量上限
    private int prefetchQueuePeak; // 预取队列历史峰值

    public LattPrefetchHolderManager() {
        prefetchHolders = new LongObjHash<>();
        prefetchQueue = new LongArrayQueue();
    }

    @Override
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
        if (!enabled) clear();
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }

    @Override
    public void setPrefetchExpand(int expand) {
        if (expand <= 0) return;
        prefetchExpand = expand;
    }

    @Override
    public void setPrefetchCount(int count) {
        if (count <= 0) return;
        prefetchCount = count;
    }

    @Override
    public void setPrefetchHolders(LongObjectMap<BaseLattHolder> map) {
        if (map == null) throw new IllegalArgumentException("预取单元格表不能为空");
        if (map == prefetchHolders) throw new IllegalStateException("不能重复设置预取单元格表");
        map.clear();
        for (LongObjectMap.Iterator<BaseLattHolder> it = prefetchHolders.it(); it.next(); ) {
            map.put(it.key(), it.value());
        }
        prefetchHolders.clear();
        prefetchHolders = map;
    }

    @Override
    public void setPrefetchQueue(LongQueue queue) {
        if (queue == null) throw new IllegalArgumentException("预取队列不能为空");
        if (queue == prefetchQueue) throw new IllegalStateException("不能重复设置预取队列");
        queue.clear();
        while (prefetchQueue.size() > 0) {
            queue.enqueue(prefetchQueue.dequeue());
        }
        prefetchQueue = queue;
    }

    @Override
    public int getPrefetchCount() {
        return prefetchHolders.size();
    }

    @Override
    public int getPrefetchQueueSize() {
        return prefetchQueue.size();
    }

    @Override
    public int getPrefetchQueuePeak() {
        return prefetchQueuePeak;
    }

    @Override
    public int getPrefetchLeft() {
        return enabled && prefetchDirX < 0
               ? RangeUtils.expand(prefetchColStart, prefetchExpand, getLeftBound(), -1)
               : prefetchColStart;
    }

    @Override
    public int getPrefetchTop() {
        return enabled && prefetchDirY < 0
               ? RangeUtils.expand(prefetchRowStart, prefetchExpand, getTopBound(), -1)
               : prefetchRowStart;
    }

    @Override
    public int getPrefetchRight() {
        return enabled && prefetchDirX > 0
               ? RangeUtils.expand(prefetchColEnd, prefetchExpand, getRightBound(), 1)
               : prefetchColEnd;
    }

    @Override
    public int getPrefetchBottom() {
        return enabled && prefetchDirY > 0
               ? RangeUtils.expand(prefetchRowEnd, prefetchExpand, getBottomBound(), 1)
               : prefetchRowEnd;
    }

    @Override
    public BaseLattHolder pull(long id) {
        return prefetchHolders.remove(id);
    }

    @Override
    public BaseLattHolder peek(long id) {
        return prefetchHolders.get(id);
    }

    @Override
    public boolean has(long id) {
        return enabled && prefetchHolders.size() > 0 && prefetchHolders.has(id);
    }

    @Override
    public void clip(int colStart, int rowStart, int colEnd, int rowEnd) {
        if (!enabled) return;

        // 相对上次视窗的位移方向(或者冷启动时什么都不知道)
        int dirX = 0;
        int dirY = 0;
        boolean sameWindow = false;
        if (prefetchColStart <= prefetchColEnd && prefetchRowStart <= prefetchRowEnd) {
            // 有上次记录
            dirX = compareInt(colStart, prefetchColStart);
            dirY = compareInt(rowStart, prefetchRowStart);
            sameWindow = prefetchColStart == colStart && prefetchColEnd == colEnd
                    && prefetchRowStart == rowStart && prefetchRowEnd == rowEnd;
        }

        // 记录一下视窗(预取区基准参考)
        prefetchColStart = colStart;
        prefetchColEnd = colEnd;
        prefetchRowStart = rowStart;
        prefetchRowEnd = rowEnd;
        prefetchDirX = dirX;
        prefetchDirY = dirY;

        // 视窗没动，保留已预取的前方单元格
        if (sameWindow) return;

        // 这才是真正的预取区
        int pl = getPrefetchLeft();
        int pt = getPrefetchTop();
        int pr = getPrefetchRight();
        int pb = getPrefetchBottom();
        HolderManager hm = getService(HolderManager.KEY);
        MergeManager mm = getService(MergeManager.KEY);
        for (LongObjectMap.Iterator<BaseLattHolder> it = prefetchHolders.it(true); it.next(); ) {
            long id = it.key();
            boolean outside;
            if (mm != null) {
                outside = !mm.intersectsMerge(id, pl, pt, pr, pb);
            } else {
                int col = LayoutEngine.col(id);
                int row = LayoutEngine.row(id);
                outside = col < pl || col > pr || row < pt || row > pb;
            }
            if (outside) {
                // 直接流产
                BaseLattHolder holder = it.value();
                it.remove();
                if (hm != null) hm.recycle(holder);
            }
        }

        // 只把运动方向前方条带(预取矩形 - 视窗矩形)内未持有的坐标入队(队列与其他池均以主格键去重)
        prefetchQueue.clear();
        if (pt < rowStart) {
            enqueueRegion(pl, pr, pt, rowStart - 1, mm);
        }
        if (rowEnd < pb) {
            enqueueRegion(pl, pr, rowEnd + 1, pb, mm);
        }
        if (pl < colStart) {
            enqueueRegion(pl, colStart - 1, rowStart, rowEnd, mm);
        }
        if (colEnd < pr) {
            enqueueRegion(colEnd + 1, pr, rowStart, rowEnd, mm);
        }
        // 记录一下峰值
        prefetchQueuePeak = Math.max(prefetchQueuePeak, prefetchQueue.size());
    }

    @Override
    public void drain() {
        if (!enabled) return;
        HolderManager hm = getService(HolderManager.KEY);
        int count = 0;
        while (prefetchQueue.size() > 0 && count < prefetchCount) {
            // 准备怀上了
            long masterId = prefetchQueue.dequeue();
            prefetchOne(hm, masterId);
            count++;
        }
    }

    @Override
    public boolean hasPending() {
        return prefetchQueue.size() > 0;
    }

    @Override
    public void add(long id) {
        if (!enabled) return;
        MergeManager mm = getService(MergeManager.KEY);
        int col = LayoutEngine.col(id);
        int row = LayoutEngine.row(id);
        long masterId = mm != null ? mm.getMasterId(col, row) : id;
        enqueueMaster(masterId, mm);
    }

    private void enqueueMaster(long masterId, MergeManager mm) {
        if (hasAnyPool(masterId, mm)) return;
        MergeRect rect = mm != null ? mm.getMergeByMaster(masterId) : null;
        if (rect != null) {
            // 只预取与当前预取保留范围有交集的主格
            if (!rect.intersects(getPrefetchLeft(), getPrefetchTop(), getPrefetchRight(), getPrefetchBottom())) return;
        }
        prefetchQueue.enqueue(masterId);
    }

    // 预取指定单元格(入参统一按主格解释)
    private void prefetchOne(HolderManager hm, long masterId) {
        MergeManager mm = getService(MergeManager.KEY);
        if (hasAnyPool(masterId, mm)) {
            return; // 早就出生了，跳过
        }
        int col = LayoutEngine.col(masterId);
        int row = LayoutEngine.row(masterId);
        BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
        if (adp == null) return;
        if (col < adp.getLeftBound() || col > adp.getRightBound()
                || row < adp.getTopBound() || row > adp.getBottomBound()) {
            return; // 数据边界外不预取
        }
        int type = adp.getHolderType(col, row);
        BaseLattHolder holder = hm != null ? hm.obtain(type) : null;
        if (holder == null) return; // 稀疏坐标，跳过
        holder.col = col;
        holder.row = row;
        Viewport vp = getService(Viewport.KEY);
        if (vp != null) {
            vp.bindHolder(holder, col, row);
        }
        prefetchHolders.put(masterId, holder);
    }

    private boolean hasAnyPool(long masterId, MergeManager mm) {
        HolderManager hm = getService(HolderManager.KEY);
        DyingHolderManager dhm = getService(DyingHolderManager.KEY);
        if (prefetchHolders.has(masterId)) return true;
        if (dhm != null && dhm.has(masterId)) return true;
        return hm != null && hm.getActiveHolder(LayoutEngine.col(masterId), LayoutEngine.row(masterId)) != null;
    }

    // 遍历闭区间矩形，把四池均未持有的坐标按主格去重后入队
    private void enqueueRegion(int cStart, int cEnd, int rStart, int rEnd, MergeManager mm) {
        int c = cStart;
        while (c <= cEnd) {
            int r = rStart;
            while (r <= rEnd) {
                long masterId = mm != null ? mm.getMasterId(c, r) : LayoutEngine.toId(c, r);
                enqueueMaster(masterId, mm);
                if (r == rEnd) break;
                r++;
            }
            if (c == cEnd) break;
            c++;
        }
    }

    // 三值比较
    private static int compareInt(int a, int b) {
        return a < b ? -1 : (a > b ? 1 : 0);
    }

    // 数据边界
    private int getLeftBound() {
        BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
        if (adp == null) return 0;
        FreezePanes fp = getService(FreezePanes.KEY);
        if (fp != null) return fp.hasScrollCols() ? fp.getFirstScrollCol() : 0;
        return adp.getLeftBound();
    }

    private int getTopBound() {
        BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
        if (adp == null) return 0;
        FreezePanes fp = getService(FreezePanes.KEY);
        if (fp != null) return fp.hasScrollRows() ? fp.getFirstScrollRow() : 0;
        return adp.getTopBound();
    }

    private int getRightBound() {
        BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
        if (adp == null) return -1;
        FreezePanes fp = getService(FreezePanes.KEY);
        if (fp != null && !fp.hasScrollCols()) return -1;
        return adp.getRightBound();
    }

    private int getBottomBound() {
        BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
        if (adp == null) return -1;
        FreezePanes fp = getService(FreezePanes.KEY);
        if (fp != null && !fp.hasScrollRows()) return -1;
        return adp.getBottomBound();
    }

    @Override
    public void clear() {
        HolderManager hm = getService(HolderManager.KEY);
        for (LongObjectMap.Iterator<BaseLattHolder> it = prefetchHolders.it(true); it.next(); ) {
            BaseLattHolder holder = it.value();
            it.remove();
            if (hm != null) hm.recycle(holder);
        }
        prefetchQueue.clear();
        prefetchQueuePeak = 0;
        prefetchColStart = prefetchRowStart = 0;
        prefetchColEnd = prefetchRowEnd = -1;
        prefetchDirX = prefetchDirY = 0;
    }

}
