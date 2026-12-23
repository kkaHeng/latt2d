/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d.service.impl.holder;

import com.ahheng.latt2d.LayoutModel;
import com.ahheng.latt2d.map.longmap.LongObjHash;
import com.ahheng.latt2d.map.longmap.LongObjectMap;
import com.ahheng.latt2d.service.DyingHolderManager;
import com.ahheng.latt2d.service.EventListenerManager;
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
import com.ahheng.latt2d.service.impl.event.LattHolderEventListener;

import java.util.ArrayDeque;

// 单元格管理器
public class LattHolderManager extends BaseService implements HolderManager {

    private LongObjectMap<BaseLattHolder> activeHolders; // 活跃单元格(按主格键存储，合并块内多个虚格共享同一实例)
    private LongObjectMap<ArrayDeque<BaseLattHolder>> recycledHolders; // 单元格回收池(已经鼠掉的)

    // 目标视窗轨道范围(引擎 diff 前由调度器写入，用于判断合并块是否真正离开视窗)
    private int targetLeft;
    private int targetTop;
    private int targetRight = -1;
    private int targetBottom = -1;
    private boolean hasTargetWindow;

    // 调试变量
    private int recycledCount; // 回收池单元格数量

    public LattHolderManager() {
        activeHolders = new LongObjHash<>();
        recycledHolders = new LongObjHash<>();
    }

    // 记录本次 diff 的目标视窗范围
    public void setTargetWindow(int colStart, int rowStart, int colEnd, int rowEnd) {
        targetLeft = colStart;
        targetTop = rowStart;
        targetRight = colEnd;
        targetBottom = rowEnd;
        hasTargetWindow = colStart <= colEnd && rowStart <= rowEnd;
    }

    @Override
    public void enter(int col, int row) {
        MergeManager mm = getService(MergeManager.KEY);
        int mc = mm != null ? mm.getMasterCol(col, row) : col;
        int mr = mm != null ? mm.getMasterRow(col, row) : row;
        long masterId = LayoutEngine.toId(mc, mr);
        if (activeHolders.has(masterId)) {
            return; // 合并块已在视窗内，虚格共享不重复入职
        }
        BaseLattHolder holder = load(mc, mr, masterId);
        if (holder != null) {
            SizeManager sm = getService(SizeManager.KEY);
            if (sm != null) {
                MergeRect rect = mm != null ? mm.getMergeByMaster(masterId) : null;
                int w = rect != null && mm != null ? mm.sumWidth(rect.colStart, rect.colEnd) : sm.getColWidth(mc);
                int h = rect != null && mm != null ? mm.sumHeight(rect.rowStart, rect.rowEnd) : sm.getRowHeight(mr);
                holder.measure(true, true, w, h);
            }
            Viewport vp = getService(Viewport.KEY);
            if (vp != null) {
                vp.enterHolder(holder);
            }
            holder.onEnter();
            EventListenerManager em = getService(EventListenerManager.KEY);
            if (em != null) em.fire(LattHolderEventListener.KEY, l -> l.onEnter(holder));
        }
    }

    @Override
    public void exit(int col, int row) {
        MergeManager mm = getService(MergeManager.KEY);
        int mc = mm != null ? mm.getMasterCol(col, row) : col;
        int mr = mm != null ? mm.getMasterRow(col, row) : row;
        long masterId = LayoutEngine.toId(mc, mr);
        if (!activeHolders.has(masterId)) {
            return; // 该虚格所在合并块此前已整块离职
        }
        if (mm != null && mm.intersectsMerge(masterId, targetLeft, targetTop, targetRight, targetBottom)) {
            return; // 只是合并块的部分虚格滑出，块本身还在目标视窗内
        }
        BaseLattHolder holder = activeHolders.remove(masterId);
        if (holder != null) {
            Viewport vp = getService(Viewport.KEY);
            if (vp != null) {
                vp.exitHolder(holder);
            }
            DyingHolderManager dhm = getService(DyingHolderManager.KEY);
            if (dhm != null && dhm.isEnabled()) {
                // 先进濒死区
                dhm.push(holder);
            } else {
                // 直接送走
                recycle(holder);
            }
            holder.onExit();
            EventListenerManager em = getService(EventListenerManager.KEY);
            if (em != null) em.fire(LattHolderEventListener.KEY, l -> l.onExit(holder));
        }
    }

    @Override
    public BaseLattHolder getActiveHolder(int col, int row) {
        MergeManager mm = getService(MergeManager.KEY);
        long id = mm != null ? mm.getMasterId(col, row) : LayoutEngine.toId(col, row);
        return activeHolders.get(id);
    }

    // 按主格坐标创建/复用并加载单元格
    private BaseLattHolder load(int mc, int mr, long masterId) {
        BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
        if (adp == null) return null;

        BaseLattHolder holder = activeHolders.get(masterId);
        if (holder != null) {
            // 已加载
            return holder;
        }
        DyingHolderManager dhm = getService(DyingHolderManager.KEY);
        if (dhm != null) holder = dhm.pull(masterId); // 尝试复活
        if (holder == null) {
            // 立刻转移农场
            MeasureManager mm = getService(MeasureManager.KEY);
            if (mm != null) holder = mm.pull(masterId);
        }
        if (holder == null) {
            // 立即转移园区
            PrefetchHolderManager phm = getService(PrefetchHolderManager.KEY);
            if (phm != null) holder = phm.pull(masterId); // 尝试转生
        }
        if (holder == null) {
            int type = adp.getHolderType(mc, mr);
            holder = obtain(type);
            if (holder != null) {
                holder.col = mc;
                holder.row = mr;
                Viewport vp = getService(Viewport.KEY);
                if (vp != null) {
                    vp.bindHolder(holder, mc, mr);
                }
            }
        } else {
            // 从池里复活的实例坐标本来就是主格，兜底对齐一次
            holder.col = mc;
            holder.row = mr;
        }
        if (holder != null) {
            activeHolders.put(masterId, holder);
        }
        return holder;
    }

    @Override
    public BaseLattHolder obtain(int type) {
        ArrayDeque<BaseLattHolder> bucket = recycledHolders.get(type);
        if (bucket != null && !bucket.isEmpty()) {
            recycledCount--;
            return bucket.pop();
        }
        Viewport vp = getService(Viewport.KEY);
        BaseLattHolder holder = vp != null ? vp.createHolder(type) : null;
        if (holder != null) holder.type = type;
        return holder;
    }

    @Override
    public void recycle(BaseLattHolder holder) {
        if (holder == null) return;
        ArrayDeque<BaseLattHolder> array = recycledHolders.get(holder.type);
        if (array == null) {
            // 是新类型哦，比新类型还刺激
            array = new ArrayDeque<>();
            recycledHolders.put(holder.type, array);
        }
        array.push(holder);
        holder.onRecycled();
        recycledCount++;
        EventListenerManager em = getService(EventListenerManager.KEY);
        if (em != null) em.fire(LattHolderEventListener.KEY, l -> l.onRecycled(holder));
    }

    @Override
    public void updateColWidth(int col, int newWidth) {
        Scheduler sc = getService(Scheduler.KEY);
        SizeManager sm = getService(SizeManager.KEY);
        MergeManager mm = getService(MergeManager.KEY);
        if (sc == null || sm == null) return;
        int row = sc.getRefreshTop();
        int end = sc.getRefreshBottom();
        long lastId = 0L;
        boolean hasLast = false;
        while (row <= end) {
            int mc = mm != null ? mm.getMasterCol(col, row) : col;
            int mr = mm != null ? mm.getMasterRow(col, row) : row;
            long masterId = LayoutEngine.toId(mc, mr);
            if (!hasLast || masterId != lastId) {
                MergeRect rect = mm != null ? mm.getMergeByMaster(masterId) : null;
                int w = rect != null && mm != null ? mm.sumWidth(rect.colStart, rect.colEnd) : newWidth;
                int h = rect != null && mm != null ? mm.sumHeight(rect.rowStart, rect.rowEnd) : sm.getRowHeight(mr);
                resize(masterId, w, h);
                lastId = masterId;
                hasLast = true;
            }
            if (row == end) break;
            row++;
        }
    }

    @Override
    public void updateRowHeight(int row, int newHeight) {
        Scheduler sc = getService(Scheduler.KEY);
        SizeManager sm = getService(SizeManager.KEY);
        MergeManager mm = getService(MergeManager.KEY);
        if (sc == null || sm == null) return;
        int col = sc.getRefreshLeft();
        int end = sc.getRefreshRight();
        long lastId = 0L;
        boolean hasLast = false;
        while (col <= end) {
            int mc = mm != null ? mm.getMasterCol(col, row) : col;
            int mr = mm != null ? mm.getMasterRow(col, row) : row;
            long masterId = LayoutEngine.toId(mc, mr);
            if (!hasLast || masterId != lastId) {
                MergeRect rect = mm != null ? mm.getMergeByMaster(masterId) : null;
                int w = rect != null && mm != null ? mm.sumWidth(rect.colStart, rect.colEnd) : sm.getColWidth(mc);
                int h = rect != null && mm != null ? mm.sumHeight(rect.rowStart, rect.rowEnd) : newHeight;
                resize(masterId, w, h);
                lastId = masterId;
                hasLast = true;
            }
            if (col == end) break;
            col++;
        }
    }

    private void resize(long masterId, int width, int height) {
        BaseLattHolder holder = activeHolders.get(masterId);
        if (holder == null) {
            DyingHolderManager dhm = getService(DyingHolderManager.KEY);
            if (dhm != null && dhm.isEnabled()) holder = dhm.peek(masterId);
        }
        if (holder != null) {
            holder.measure(true, true, width, height);
        }
        if (holder == null) {
            // 有可能在预取区里，直接丢弃
            // 大概率下一帧又会重新创建
            PrefetchHolderManager phm = getService(PrefetchHolderManager.KEY);
            if (phm != null && phm.isEnabled()) {
                BaseLattHolder pre = phm.pull(masterId);
                if (pre != null) {
                    recycle(pre);
                    phm.add(masterId);
                }
            }
        }
    }

    @Override
    public void rebuild(int col, int row) {
        LayoutEngine le = getService(LayoutEngine.KEY);
        if (le == null) return;
        MergeManager mm = getService(MergeManager.KEY);
        int mc = mm != null ? mm.getMasterCol(col, row) : col;
        int mr = mm != null ? mm.getMasterRow(col, row) : row;
        long masterId = LayoutEngine.toId(mc, mr);
        // 已在活跃池即视为在视窗内(合并块主格点可能在视窗外，但块的一部分仍在视窗内)
        BaseLattHolder active = activeHolders.get(masterId);
        if (active != null) {
            // 视窗内，走完离开流程直接进回收池，重进时会重新绑定
            activeHolders.remove(masterId);
            Viewport vp = getService(Viewport.KEY);
            if (vp != null) {
                vp.exitHolder(active);
            }
            active.onExit();
            EventListenerManager em = getService(EventListenerManager.KEY);
            if (em != null) em.fire(LattHolderEventListener.KEY, l -> l.onExit(active));
            recycle(active);
            enter(mc, mr);
            return;
        }
        DyingHolderManager dhm = getService(DyingHolderManager.KEY);
        BaseLattHolder holder = dhm != null ? dhm.pull(masterId) : null;
        if (holder == null) {
            // 不在濒死区就是在预取区(与 resize 同款:丢弃后重入队，预取意图还在)
            PrefetchHolderManager phm = getService(PrefetchHolderManager.KEY);
            holder = phm != null ? phm.pull(masterId) : null;
            if (holder == null) return;
            recycle(holder);
            if (phm.isEnabled()) phm.add(masterId);
            return;
        }
        recycle(holder);
    }

    // 回收全部数据池实例(活跃/濒死/预取/预载，全部转入回收池保留利用价值)

    @Override
    public void recycleData() {
        // 送走视窗
        Viewport vp = getService(Viewport.KEY);
        if (vp != null) vp.clearHolders();

        // 通知邻居吃席
        EventListenerManager em = getService(EventListenerManager.KEY);
        for (LongObjectMap.Iterator<BaseLattHolder> it = activeHolders.it(); it.next();) {
            BaseLattHolder h = it.value();
            h.onExit();
            if (em != null) em.fire(LattHolderEventListener.KEY, l -> l.onExit(h));
            recycle(h);
        }
        PrefetchHolderManager phm = getService(PrefetchHolderManager.KEY);
        if (phm != null) phm.clear(); // 转生失败
        DyingHolderManager dhm = getService(DyingHolderManager.KEY);
        if (dhm != null) dhm.clear(); // 复活失败
        MeasureManager mm = getService(MeasureManager.KEY);
        if (mm != null) mm.unstageAll(); // 面试失败
        activeHolders.clear(); // 希望你们喜欢这属于你们的戏份
        // 谢幕编号 -519a-4bdc
    }

    @Override
    public boolean setActiveHolders(LongObjectMap<BaseLattHolder> map) {
        if (map == null || map == activeHolders) return false;
        map.clear();
        for (LongObjectMap.Iterator<BaseLattHolder> it = activeHolders.it(); it.next(); ) {
            map.put(it.key(), it.value());
        }
        activeHolders.clear();
        activeHolders = map;
        return true;
    }

    // 替换单元格回收池(迁移已回收实例)
    @Override
    public boolean setRecycledHolders(LongObjectMap<ArrayDeque<BaseLattHolder>> map) {
        if (map == null || map == recycledHolders) return false;
        map.clear();
        for (LongObjectMap.Iterator<ArrayDeque<BaseLattHolder>> it = recycledHolders.it(); it.next(); ) {
            map.put(it.key(), it.value());
        }
        recycledHolders.clear();
        recycledHolders = map;
        return true;
    }

    // 获取活跃单元格数量
    @Override
    public int getActiveCount() {
        return activeHolders.size();
    }

    // 获取回收池单元格数量
    @Override
    public int getRecycledCount() {
        return recycledCount;
    }

    @Override
    public void clear() {
        recycleData();
        MeasureManager mm = getService(MeasureManager.KEY);
        if (mm != null) mm.clear(); // 清理测量结果
        recycledHolders.clear(); // 彻底拜拜
        recycledCount = 0;
    }

}
