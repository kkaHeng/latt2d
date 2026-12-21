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
import com.ahheng.latt2d.service.PrefetchHolderManager;
import com.ahheng.latt2d.service.Scheduler;
import com.ahheng.latt2d.service.SizeManager;
import com.ahheng.latt2d.service.Viewport;
import com.ahheng.latt2d.service.impl.BaseService;
import com.ahheng.latt2d.service.impl.event.LattHolderEventListener;

import java.util.ArrayDeque;

// 单元格管理器
public class LattHolderManager extends BaseService implements HolderManager {

    private LongObjectMap<BaseLattHolder> activeHolders; // 活跃单元格(所见即所得的)
    private LongObjectMap<ArrayDeque<BaseLattHolder>> recycledHolders; // 单元格回收池(已经鼠掉的)

    // 调试变量
    private int recycledCount; // 回收池单元格数量

    public LattHolderManager() {
        activeHolders = new LongObjHash<>();
        recycledHolders = new LongObjHash<>();
    }

    @Override
    public void enter(int col, int row) {
        BaseLattHolder holder = load(col, row);
        if (holder != null) {
            SizeManager sm = getService(SizeManager.KEY);
            if (sm != null) {
                holder.measure(true, true, sm.getColWidth(col), sm.getRowHeight(row));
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
        long id = LayoutEngine.toId(col, row);
        BaseLattHolder holder = activeHolders.get(id);
        activeHolders.remove(id);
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
        return activeHolders.get(LayoutEngine.toId(col, row));
    }

    // 创建/复用并加载单元格
    private BaseLattHolder load(int col, int row) {
        BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
        if (adp == null) return null;

    	long id = LayoutEngine.toId(col, row);
        BaseLattHolder holder = activeHolders.get(id);
        if (holder != null) {
            // 已加载
            return holder;
        }
        DyingHolderManager dhm = getService(DyingHolderManager.KEY);
        if (dhm != null) holder = dhm.pull(id); // 尝试复活
        if (holder == null) {
            // 立刻转移农场
            MeasureManager mm = getService(MeasureManager.KEY);
            if (mm != null) holder = mm.pull(id);
        }
        if (holder == null) {
            // 立即转移园区
            PrefetchHolderManager phm = getService(PrefetchHolderManager.KEY);
            if (phm != null) holder = phm.pull(id); // 尝试转生
        }
        if (holder == null) {
            int type = adp.getHolderType(col, row);
            holder = obtain(type);
            if (holder != null) {
                holder.col = col;
                holder.row = row;
                Viewport vp = getService(Viewport.KEY);
                if (vp != null) {
                    vp.bindHolder(holder, col, row);
                }
            }
        }
        if (holder != null) {
            activeHolders.put(id, holder);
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
        if (sc == null) return;
        int row = sc.getRefreshTop();
        int end = sc.getRefreshBottom();
        while (row <= end) {
            resize(col, row, newWidth, sm.getRowHeight(row));
            if (row == end) break;
            row++;
        }
    }

    @Override
    public void updateRowHeight(int row, int newHeight) {
        Scheduler sc = getService(Scheduler.KEY);
        SizeManager sm = getService(SizeManager.KEY);
        if (sc == null) return;
        int col = sc.getRefreshLeft();
        int end = sc.getRefreshRight();
        while (col <= end) {
            resize(col, row, sm.getColWidth(col), newHeight);
            if (col == end) break;
            col++;
        }
    }

    private void resize(int col, int row, int width, int height) {
        long id = LayoutEngine.toId(col, row);
        BaseLattHolder holder = activeHolders.get(id);
        if (holder == null) {
            DyingHolderManager dhm = getService(DyingHolderManager.KEY);
            if (dhm != null && dhm.isEnabled()) holder = dhm.peek(id);
        }
        if (holder != null) {
            holder.measure(true, true, width, height);
        }
        if (holder == null) {
            // 有可能在预取区里，直接丢弃
            // 大概率下一帧又会重新创建
            PrefetchHolderManager phm = getService(PrefetchHolderManager.KEY);
            if (phm != null && phm.isEnabled()) {
                recycle(phm.pull(id));
                phm.add(id);
            }
        }
    }

    @Override
    public void rebuild(int col, int row) {
        LayoutEngine le = getService(LayoutEngine.KEY);
        if (le == null) return;
        LayoutModel model = le.getLayoutModel();
        if (col >= model.colStart && col <= model.colEnd
                && row >= model.rowStart && row <= model.rowEnd) {
            // 视窗内，走完离开流程直接进回收池，重进时会重新绑定
            long id = LayoutEngine.toId(col, row);
            BaseLattHolder holder = activeHolders.remove(id);
            if (holder != null) {
                Viewport vp = getService(Viewport.KEY);
                if (vp != null) {
                    vp.exitHolder(holder);
                }
                holder.onExit();
                EventListenerManager em = getService(EventListenerManager.KEY);
                if (em != null) em.fire(LattHolderEventListener.KEY, l -> l.onExit(holder));
                recycle(holder);
            }
            enter(col, row);
            return;
        }
        long id = LayoutEngine.toId(col, row);
        DyingHolderManager dhm = getService(DyingHolderManager.KEY);
        BaseLattHolder holder = dhm != null ? dhm.pull(id) : null;
        if (holder == null) {
            // 不在濒死区就是在预取区(与 resize 同款:丢弃后重入队，预取意图还在)
            PrefetchHolderManager phm = getService(PrefetchHolderManager.KEY);
            holder = phm != null ? phm.pull(id) : null;
            if (holder == null) return;
            recycle(holder);
            if (phm.isEnabled()) phm.add(id);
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
