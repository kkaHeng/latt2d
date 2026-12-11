package com.ahheng.latt2d.service.impl.holder;

import com.ahheng.latt2d.LayoutModel;
import com.ahheng.latt2d.map.longmap.LongObjHash;
import com.ahheng.latt2d.map.longmap.LongObjectMap;
import com.ahheng.latt2d.service.DyingHolderManager;
import com.ahheng.latt2d.service.EventListenerManager;
import com.ahheng.latt2d.service.HolderManager;
import com.ahheng.latt2d.service.LayoutEngine;
import com.ahheng.latt2d.service.PrefetchHolderManager;
import com.ahheng.latt2d.service.ServiceManager;
import com.ahheng.latt2d.service.SizeManager;
import com.ahheng.latt2d.service.Viewport;
import com.ahheng.latt2d.service.impl.BaseService;
import com.ahheng.latt2d.service.impl.event.LattHolderEventListener;

import java.util.ArrayDeque;

// 单元格管理器
public class LattHolderManager extends BaseService implements HolderManager {

    private LongObjectMap<BaseLattHolder> activeHolders; // 活跃单元格(所见即所得的)
    private LongObjectMap<ArrayDeque<BaseLattHolder>> recycledHolders; // 单元格回收池(已经鼠掉的)
    private LongObjectMap<BaseLattHolder> stagingHolders; // 暂存单元格(马上要所见即所得的)

    // 调试变量
    private int recycledCount; // 回收池单元格数量

    public LattHolderManager() {
        activeHolders = new LongObjHash<>();
        stagingHolders = new LongObjHash<>();
        recycledHolders = new LongObjHash<>();
    }

    @Override
    public void peekCol(int col, int rowStart, int rowEnd) {
        SizeManager sm = getService(SizeManager.KEY);
        if (sm == null || sm.getColMeasureMode(col) != LayoutEngine.MEASURE_MODE_WIDTH) return;
        int row = rowStart;
        while (row <= rowEnd) {
            BaseLattHolder holder = stage(col, row);
            if (holder != null) {
                unspecified(holder);
            }
            if (row == rowEnd) break;
            row++;
        }
    }

    @Override
    public void peekRow(int row, int colStart, int colEnd) {
        SizeManager sm = getService(SizeManager.KEY);
        if (sm == null || sm.getRowMeasureMode(row) != LayoutEngine.MEASURE_MODE_HEIGHT) return;
        int col = colStart;
        while (col <= colEnd) {
            BaseLattHolder holder = stage(col, row);
            if (holder != null) {
                unspecified(holder);
            }
            if (col == colEnd) break;
            col++;
        }
    }

    @Override
    public void flushStaging() {
        for (LongObjectMap.Iterator<BaseLattHolder> it = stagingHolders.it(true); it.next();) {
            // 面试不通过，再见
            BaseLattHolder holder = it.value();
            it.remove();
            recycle(holder);
        }
    }

    @Override
    public void rescanCol(int col, int rowStart, int rowEnd) {
        int row = rowStart;
        while (row <= rowEnd) {
            unspecified(activeHolders.get(LayoutEngine.toId(col, row)));
            if (row == rowEnd) break;
            row++;
        }
    }

    @Override
    public void rescanRow(int row, int colStart, int colEnd) {
        int col = colStart;
        while (col <= colEnd) {
            unspecified(activeHolders.get(LayoutEngine.toId(col, row)));
            if (col == colEnd) break;
            col++;
        }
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
            holder = stagingHolders.remove(id);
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
    public void unspecified(BaseLattHolder holder) {
        SizeManager sm = getService(SizeManager.KEY);
        if (sm == null || holder == null) return;
        int col = holder.col;
        int row = holder.row;
        int wm = sm.getColMeasureMode(col);
        int hm = sm.getRowMeasureMode(row);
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
        if (wm == LayoutEngine.MEASURE_MODE_WIDTH) sm.updateMeasuredWidth(col, holder.getMeasuredWidth(), false);
        if (hm == LayoutEngine.MEASURE_MODE_HEIGHT) sm.updateMeasuredHeight(row, holder.getMeasuredHeight(), false);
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
    public void resize(int col, int row, int width, int height) {
        long id = LayoutEngine.toId(col, row);
        BaseLattHolder holder = activeHolders.get(id);
        if (holder == null) {
            DyingHolderManager dhm = getService(DyingHolderManager.KEY);
            if (dhm != null) holder = dhm.peek(id);
        }
        if (holder != null) {
            holder.measure(true, true, width, height);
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
            // 不在濒死区就是在预取区
            PrefetchHolderManager phm = getService(PrefetchHolderManager.KEY);
            holder = phm != null ? phm.pull(id) : null;
            if (holder == null) return;
        }
        recycle(holder);
    }

    // 暂存区
    private BaseLattHolder stage(int col, int row) {
        long id = LayoutEngine.toId(col, row);
        BaseLattHolder holder = activeHolders.get(id);
        if (holder != null) {
            return holder; // 视窗内的直接拿
        }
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
        if (holder == null) {
            int type = adp.getHolderType(col, row);
            holder = obtain(type);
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
        flushStaging(); // 暂漏鱼
        activeHolders.clear(); // 希望你们喜欢这属于你们的戏份
    }

    @Override
    public void setActiveHolders(LongObjectMap<BaseLattHolder> map) {
        if (map == null || map == activeHolders) return;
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
        if (map == null || map == recycledHolders) return;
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
        recycledHolders.clear(); // 彻底拜拜
        recycledCount = 0;
    }

    @Override
    public void onRegisted(ServiceManager manager) {
        super.onRegisted(manager);
        manager.register(DyingHolderManager.KEY, new LattDyingHolderManager());
        manager.register(PrefetchHolderManager.KEY, new LattPrefetchHolderManager());
    }

    @Override
    public void onUnregisted(ServiceManager manager) {
        manager.unregister(PrefetchHolderManager.KEY);
        manager.unregister(DyingHolderManager.KEY);
        super.onUnregisted(manager);
    }

}
