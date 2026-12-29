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
import com.ahheng.latt2d.map.longmap.LongSet;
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
    }

    @Override
    public void enter(int col, int row) {
        enter(col, row, false);
    }

    @Override
    public void enterSecondary(int col, int row) {
        enter(col, row, true);
    }

    private void enter(int col, int row, boolean secondary) {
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
                holder.spanWidth = w;
                holder.spanHeight = h;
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
        exit(col, row, false);
    }

    @Override
    public void exitSecondary(int col, int row) {
        exit(col, row, true);
    }

    private void exit(int col, int row, boolean secondary) {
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
            if (!secondary && dhm != null && dhm.isEnabled()) {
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
            // 理论上不太可能有问题，兜底一下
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
        boolean hasMerge = mm != null && mm.hasMerges();
        int row = sc.getRefreshTop();
        int end = sc.getRefreshBottom();
        while (row <= end) {
            // 合并块不在此按普通列宽重测，其总宽增量补偿由 remeasureMergedOnCol 负责
            if (!hasMerge || mm.getMergeAt(col, row) == null) {
                resize(LayoutEngine.toId(col, row), newWidth, sm.getRowHeight(row));
            }
            if (row == end) break;
            row++;
        }
        FreezePanes fp = getService(FreezePanes.KEY);
        if (fp != null) {
            if (fp.hasVisibleFrozenRows()) {
                row = fp.getFrozenRowStart();
                int frozenEnd = fp.getVisibleFrozenRowEnd();
                while (row <= frozenEnd) {
                    if (!hasMerge || mm.getMergeAt(col, row) == null) {
                        resize(LayoutEngine.toId(col, row), newWidth, sm.getRowHeight(row));
                    }
                    if (row == frozenEnd) break;
                    row++;
                }
            }
            LayoutEngine le = getService(LayoutEngine.KEY);
            LayoutModel main = le != null ? le.getLayoutModel() : null;
            if (main == null || main.isEmpty()) {
                LayoutModel left = fp.getLeftLayoutModel();
                if (left != null && !left.isEmpty()) {
                    row = left.rowStart;
                    end = left.rowEnd;
                    while (row <= end) {
                        if (!hasMerge || mm.getMergeAt(col, row) == null) {
                            resize(LayoutEngine.toId(col, row), newWidth, sm.getRowHeight(row));
                        }
                        if (row == end) break;
                        row++;
                    }
                }
            }
        }
    }

    @Override
    public void updateRowHeight(int row, int newHeight) {
        Scheduler sc = getService(Scheduler.KEY);
        SizeManager sm = getService(SizeManager.KEY);
        MergeManager mm = getService(MergeManager.KEY);
        if (sc == null || sm == null) return;
        boolean hasMerge = mm != null && mm.hasMerges();
        int col = sc.getRefreshLeft();
        int end = sc.getRefreshRight();
        while (col <= end) {
            if (!hasMerge || mm.getMergeAt(col, row) == null) {
                resize(LayoutEngine.toId(col, row), sm.getColWidth(col), newHeight);
            }
            if (col == end) break;
            col++;
        }
        FreezePanes fp = getService(FreezePanes.KEY);
        if (fp != null) {
            if (fp.hasVisibleFrozenCols()) {
                col = fp.getFrozenColStart();
                int frozenEnd = fp.getVisibleFrozenColEnd();
                while (col <= frozenEnd) {
                    if (!hasMerge || mm.getMergeAt(col, row) == null) {
                        resize(LayoutEngine.toId(col, row), sm.getColWidth(col), newHeight);
                    }
                    if (col == frozenEnd) break;
                    col++;
                }
            }
            LayoutEngine le = getService(LayoutEngine.KEY);
            LayoutModel main = le != null ? le.getLayoutModel() : null;
            if (main == null || main.isEmpty()) {
                LayoutModel top = fp.getTopLayoutModel();
                if (top != null && !top.isEmpty()) {
                    col = top.colStart;
                    end = top.colEnd;
                    while (col <= end) {
                        if (!hasMerge || mm.getMergeAt(col, row) == null) {
                            resize(LayoutEngine.toId(col, row), sm.getColWidth(col), newHeight);
                        }
                        if (col == end) break;
                        col++;
                    }
                }
            }
        }
    }

    @Override
    public void remeasureMergedOnCol(int col, int oldWidth, int newWidth) {
        if (oldWidth == newWidth || activeHolders.size() == 0) return;
        MergeManager mm = getService(MergeManager.KEY);
        if (mm == null || !mm.hasMerges()) return;
        int delta = newWidth - oldWidth;
        for (LongObjectMap.Iterator<BaseLattHolder> it = activeHolders.it(); it.next(); ) {
            MergeRect rect = mm.getMergeByMaster(it.key());
            // 只收集跨过该列的合并块；用差值替换指定部分的尺寸，与引擎 contentWidth 增量同步一致
            if (rect != null && col >= rect.colStart && col <= rect.colEnd) {
                BaseLattHolder holder = it.value();
                int newSpanW = holder.spanWidth + delta;
                if (newSpanW != holder.spanWidth) {
                    holder.spanWidth = newSpanW;
                    holder.measure(true, true, holder.spanWidth, holder.spanHeight);
                }
            }
        }
    }

    @Override
    public void remeasureMergedOnRow(int row, int oldHeight, int newHeight) {
        if (oldHeight == newHeight || activeHolders.size() == 0) return;
        MergeManager mm = getService(MergeManager.KEY);
        if (mm == null || !mm.hasMerges()) return;
        int delta = newHeight - oldHeight;
        for (LongObjectMap.Iterator<BaseLattHolder> it = activeHolders.it(); it.next(); ) {
            MergeRect rect = mm.getMergeByMaster(it.key());
            if (rect != null && row >= rect.rowStart && row <= rect.rowEnd) {
                BaseLattHolder holder = it.value();
                int newSpanH = holder.spanHeight + delta;
                if (newSpanH != holder.spanHeight) {
                    holder.spanHeight = newSpanH;
                    holder.measure(true, true, holder.spanWidth, holder.spanHeight);
                }
            }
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

    private void markCovered(int col, int row, LongSet visited) {
        if (visited == null) return;
        MergeManager mm = getService(MergeManager.KEY);
        MergeRect rect = mm != null ? mm.getMergeAt(col, row) : null;
        if (rect != null) {
            int c = rect.colStart;
            while (true) {
                int r = rect.rowStart;
                while (true) {
                    visited.add(LayoutEngine.toId(c, r));
                    if (r == rect.rowEnd) break;
                    r++;
                }
                if (c == rect.colEnd) break;
                c++;
            }
        }
    }

    @Override
    public void updateHolder(int col, int row, LongSet visited) {
        long id = LayoutEngine.toId(col, row);
        if (visited != null && !visited.add(id)) return; // 先查重，重复直接跳过；未重入先加入集合
        BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
        MergeManager mm = getService(MergeManager.KEY);
        SizeManager sm = getService(SizeManager.KEY);
        if (adp == null || sm == null) return;

        MergeRect rect = mm != null ? mm.getMergeAt(col, row) : null;
        int mc = rect != null ? rect.colStart : col;
        int mr = rect != null ? rect.rowStart : row;
        long masterKey = LayoutEngine.toId(mc, mr);

        BaseLattHolder active = activeHolders.get(masterKey);
        if (active != null) {
            if (adp.getHolderType(mc, mr) != active.type) {
                rebuild(mc, mr); // 类型改变走销毁重建
            } else {
                rebindHolderNow(active, mc, mr, masterKey); // 原地重绑
            }
        } else if (inVisibleWindow(mc, mr)) {
            // 视窗内原本稀疏(未建实例)的坐标现在有了内容:走正常入职创建实例
            enter(mc, mr);
        } else {
            // 视窗外坐标不强行入职塞活跃池,只淘汰缓存池里的旧实例
            DyingHolderManager dhm = getService(DyingHolderManager.KEY);
            BaseLattHolder dying = dhm != null ? dhm.pull(masterKey) : null;
            if (dying != null) {
                recycle(dying); // 濒死区旧实例回收,滑进视窗时自然重新创建绑定
            }
            PrefetchHolderManager phm = getService(PrefetchHolderManager.KEY);
            if (phm != null && phm.peek(masterKey) != null) {
                rebuild(mc, mr); // 预取区实例拉出回收并重新入队,按新数据重新预取
            }
        }
        // 合并块覆盖到的虚格坐标也一并记入(避免同块后续坐标重复触发主格刷新)
        markCovered(col, row, visited);
    }

    // 坐标是否落在当前可见窗格(主视窗或冻结副窗格)的逻辑范围内
    private boolean inVisibleWindow(int col, int row) {
        LayoutEngine le = getService(LayoutEngine.KEY);
        if (le != null) {
            LayoutModel m = le.getLayoutModel();
            if (m != null && col >= m.colStart && col <= m.colEnd
                && row >= m.rowStart && row <= m.rowEnd) {
                return true;
            }
        }
        FreezePanes fp = getService(FreezePanes.KEY);
        if (fp != null && (fp.getFreezeCols() > 0 || fp.getFreezeRows() > 0)) {
            LayoutModel[] models = {fp.getFirstLayoutModel(), fp.getTopLayoutModel(), fp.getLeftLayoutModel()};
            for (LayoutModel m : models) {
                if (m != null && !m.isEmpty()
                    && col >= m.colStart && col <= m.colEnd
                    && row >= m.rowStart && row <= m.rowEnd) {
                    return true;
                }
            }
        }
        return false;
    }

    private void rebindHolderNow(BaseLattHolder active, int mc, int mr, long masterKey) {
        BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
        MergeManager mm = getService(MergeManager.KEY);
        SizeManager sm = getService(SizeManager.KEY);
        Viewport vp = getService(Viewport.KEY);
        if (adp == null || sm == null) return;
        MergeRect mrect = mm != null ? mm.getMergeByMaster(masterKey) : null;
        int w = mrect != null && mm != null ? mm.sumWidth(mrect.colStart, mrect.colEnd) : sm.getColWidth(mc);
        int h = mrect != null && mm != null ? mm.sumHeight(mrect.rowStart, mrect.rowEnd) : sm.getRowHeight(mr);
        if (vp != null) vp.bindHolder(active, mc, mr);
        active.spanWidth = w;
        active.spanHeight = h;
        active.measure(true, true, w, h);
        active.invalidate();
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

    // 替换活跃单元格容器(迁移活跃实例)
    @Override
    public void setActiveHolders(LongObjectMap<BaseLattHolder> map) {
        if (map == null) throw new IllegalArgumentException("活跃单元格表不能为空");
        if (map == activeHolders) throw new IllegalStateException("不能重复设置活跃单元格表");
        map.clear();
        for (LongObjectMap.Iterator<BaseLattHolder> it = activeHolders.it(); it.next(); ) {
            map.put(it.key(), it.value());
        }
        activeHolders.clear();
        activeHolders = map;
    }

    // 替换单元格回收池(迁移已回收实例)
    @Override
    public void setRecycledHolders(LongObjectMap<ArrayDeque<BaseLattHolder>> map) {
        if (map == null) throw new IllegalArgumentException("单元格回收池不能为空");
        if (map == recycledHolders) throw new IllegalStateException("不能重复设置单元格回收池");
        map.clear();
        for (LongObjectMap.Iterator<ArrayDeque<BaseLattHolder>> it = recycledHolders.it(); it.next(); ) {
            map.put(it.key(), it.value());
        }
        recycledHolders.clear();
        recycledHolders = map;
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
