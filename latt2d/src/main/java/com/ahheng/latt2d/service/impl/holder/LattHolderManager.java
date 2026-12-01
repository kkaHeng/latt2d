package com.ahheng.latt2d.service.impl.holder;

import com.ahheng.latt2d.LayoutModel;
import com.ahheng.latt2d.map.longmap.LongObjHash;
import com.ahheng.latt2d.map.longmap.LongObjectMap;
import com.ahheng.latt2d.map.longqueue.LongArrayQueue;
import com.ahheng.latt2d.map.longqueue.LongQueue;
import com.ahheng.latt2d.service.EventListenerManager;
import com.ahheng.latt2d.service.HolderManager;
import com.ahheng.latt2d.service.LayoutEngine;
import com.ahheng.latt2d.service.LayoutScope;
import com.ahheng.latt2d.service.Scheduler;
import com.ahheng.latt2d.service.SizeManager;
import com.ahheng.latt2d.service.Viewport;
import com.ahheng.latt2d.service.impl.BaseService;
import com.ahheng.latt2d.service.impl.event.LattHolderEventListener;

import java.util.ArrayDeque;

// 单元格管理器
public class LattHolderManager extends BaseService implements HolderManager {

    private static final String TAG_UPDATE = "update"; // 刷新单个
    private static final String TAG_UPDATE_RANGE = "update.range"; // 刷新矩形
    private static final String TAG_UPDATE_COL = "update.col"; // 刷新整列
    private static final String TAG_UPDATE_ROW = "update.row"; // 刷新整行

    private LongObjectMap<BaseLattHolder> activeHolders; // 活跃单元格(所见即所得的)
    private LongObjectMap<BaseLattHolder> dyingHolders; // 濒死单元格(马上要呃啊~的)
    private LongObjectMap<BaseLattHolder> prefetchHolders; // 预取单元格(马上要呜哇——的)
    private LongObjectMap<ArrayDeque<BaseLattHolder>> recycledHolders; // 单元格回收池(已经鼠掉的)
    private LongObjectMap<BaseLattHolder> stagingHolders; // 暂存单元格(马上要所见即所得的)

    // 濒死区
    private int dyingColStart;
    private int dyingColEnd = -1;
    private int dyingRowStart;
    private int dyingRowEnd = -1;
    private int dyingExpand = 1; // 濒死区域扩展范围
    private boolean dyingEnabled = true; // 是否启用濒死区

    // 预取区
    private LongQueue prefetchQueue; // 预取队列
    private int prefetchColStart;
    private int prefetchColEnd = -1;
    private int prefetchRowStart;
    private int prefetchRowEnd = -1;
    private int prefetchDirX; // 水平运动方向： -1 左， 0 无， 1 右
    private int prefetchDirY; // 垂直运动方向： -1 上， 0 无， 1 下
    private int prefetchExpand = 1; // 预取区域扩展范围
    private boolean prefetchEnabled = true; // 启用预取区
    private boolean prefetchMeasureEnabled = false; // 启用预取测量
    private int prefetchPerFrame = 8; // 每帧预取数量上限

    // 调试变量
    private int prefetchQueuePeak; // 预取队列历史峰值
    private int recycledCount; // 回收池单元格数量

    public LattHolderManager() {
        activeHolders = new LongObjHash<>();
        dyingHolders = new LongObjHash<>();
        prefetchHolders = new LongObjHash<>();
        stagingHolders = new LongObjHash<>();
        recycledHolders = new LongObjHash<>();
        prefetchQueue = new LongArrayQueue();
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
            withService(EventListenerManager.KEY, em -> em.fire(LattHolderEventListener.KEY, l -> l.onEnter(holder)));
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
            if (dyingEnabled) {
                // 先进濒死区
                dyingHolders.put(id, holder);
            } else {
                recycle(holder);
            }
            holder.onExit();
            withService(EventListenerManager.KEY, em -> em.fire(LattHolderEventListener.KEY, l -> l.onExit(holder)));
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
        holder = dyingHolders.get(id); // 尝试复活
        dyingHolders.remove(id);
        if (holder == null) {
            // 立刻转移农场
            holder = stagingHolders.get(id);
            stagingHolders.remove(id);
        }
        if (holder == null) {
            // 立即转移园区
            holder = prefetchHolders.get(id);
            prefetchHolders.remove(id);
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

    // 复用或创建单元格
    private BaseLattHolder obtain(int type) {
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

    // 回收单元格
    private void recycle(BaseLattHolder holder) {
        if (holder == null) return;
        ArrayDeque<BaseLattHolder> array = recycledHolders.get(holder.type);
        if (array == null) {
            // 是新类型哦
            array = new ArrayDeque<>();
            recycledHolders.put(holder.type, array);
        }
        array.push(holder);
        holder.onRecycled();
        recycledCount++;
        withService(EventListenerManager.KEY, em -> em.fire(LattHolderEventListener.KEY, l -> l.onRecycled(holder)));
    }

    @Override
    public void resize(int col, int row, int width, int height) {
        long id = LayoutEngine.toId(col, row);
        BaseLattHolder holder = activeHolders.get(id);
        if (holder == null) {
            holder = dyingHolders.get(id);
        }
        if (holder == null) {
            holder = prefetchHolders.get(id);
            // 可能是漏网之鱼，做掉它
            prefetchHolders.remove(id);
        }
        if (holder != null) {
            holder.measure(true, true, width, height);
        }
    }

    // 濒死区

    @Override
    public void clipDying(int colStart, int rowStart, int colEnd, int rowEnd) {
        if (dyingColStart == colStart && dyingColEnd == colEnd
                && dyingRowStart == rowStart && dyingRowEnd == rowEnd) {
            return; // 说明视窗没变，冷暴力它
        }
        // 记录一下视窗(濒死区基准参考)
        dyingColStart = colStart;
        dyingColEnd = colEnd;
        dyingRowStart = rowStart;
        dyingRowEnd = rowEnd;

        // 这才是真正的濒死区
        int left = getDyingLeft();
        int top = getDyingTop();
        int right = getDyingRight();
        int bottom = getDyingBottom();
        for (LongObjectMap.Iterator<BaseLattHolder> it = dyingHolders.it(true); it.next(); ) {
            long id = it.key();
            int col = LayoutEngine.col(id);
            int row = LayoutEngine.row(id);
            if (col < left || col > right || row < top || row > bottom) {
                // 直接 呃啊~
                BaseLattHolder holder = it.value();
                it.remove();
                recycle(holder);
            }
        }
    }

    // 从基准值按步进值逐格行走最多 expand 步(不会溢出)
    private static int expandToBound(int value, int expand, int bound, int step) {
        while (expand > 0 && (step > 0 ? value < bound : value > bound)) {
            value += step;
            expand--;
        }
        return value;
    }

    @Override
    public int getDyingLeft() {
        return dyingEnabled ? expandToBound(dyingColStart, dyingExpand, getLeftBound(), -1) : dyingColStart;
    }

    @Override
    public int getDyingTop() {
        return dyingEnabled ? expandToBound(dyingRowStart, dyingExpand, getTopBound(), -1) : dyingRowStart;
    }

    @Override
    public int getDyingRight() {
        return dyingEnabled ? expandToBound(dyingColEnd, dyingExpand, getRightBound(), 1) : dyingColEnd;
    }

    @Override
    public int getDyingBottom() {
        return dyingEnabled ? expandToBound(dyingRowEnd, dyingExpand, getBottomBound(), 1) : dyingRowEnd;
    }

    // 预取区

    @Override
    public void clipPrefetch(int colStart, int rowStart, int colEnd, int rowEnd) {
        if (!prefetchEnabled) return;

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
        for (LongObjectMap.Iterator<BaseLattHolder> it = prefetchHolders.it(true); it.next(); ) {
            long id = it.key();
            int col = LayoutEngine.col(id);
            int row = LayoutEngine.row(id);
            if (col < pl || col > pr || row < pt || row > pb) {
                // 直接流产
                BaseLattHolder holder = it.value();
                it.remove();
                recycle(holder);
            }
        }

        // 只把运动方向前方条带(预取矩形 - 视窗矩形)内未持有的坐标入队
        prefetchQueue.clear();
        if (pt < rowStart) {
            enqueueRegion(pl, pr, pt, rowStart - 1);
        }
        if (rowEnd < pb) {
            enqueueRegion(pl, pr, rowEnd + 1, pb);
        }
        if (pl < colStart) {
            enqueueRegion(pl, colStart - 1, rowStart, rowEnd);
        }
        if (colEnd < pr) {
            enqueueRegion(colEnd + 1, pr, rowStart, rowEnd);
        }
        // 记录一下峰值
        prefetchQueuePeak = Math.max(prefetchQueuePeak, prefetchQueue.size());
    }

    @Override
    public int getPrefetchLeft() {
        return prefetchEnabled && prefetchDirX < 0
                ? expandToBound(prefetchColStart, prefetchExpand, getLeftBound(), -1)
                : prefetchColStart;
    }

    @Override
    public int getPrefetchTop() {
        return prefetchEnabled && prefetchDirY < 0
                ? expandToBound(prefetchRowStart, prefetchExpand, getTopBound(), -1)
                : prefetchRowStart;
    }

    @Override
    public int getPrefetchRight() {
        return prefetchEnabled && prefetchDirX > 0
                ? expandToBound(prefetchColEnd, prefetchExpand, getRightBound(), 1)
                : prefetchColEnd;
    }

    @Override
    public int getPrefetchBottom() {
        return prefetchEnabled && prefetchDirY > 0
                ? expandToBound(prefetchRowEnd, prefetchExpand, getBottomBound(), 1)
                : prefetchRowEnd;
    }

    @Override
    public void discardPrefetch(int col, int row) {
        // 流产了(悲)
        long id = LayoutEngine.toId(col, row);
        BaseLattHolder holder = prefetchHolders.get(id);
        if (holder == null) return;
        prefetchHolders.remove(id);
        recycle(holder);
    }

    @Override
    public void drainPrefetch() {
        if (!prefetchEnabled) return;
        int count = 0;
        while (prefetchQueue.size() > 0 && count < prefetchPerFrame) {
            // 准备怀上了
            long id = prefetchQueue.dequeue();
            prefetchOne(LayoutEngine.col(id), LayoutEngine.row(id));
            count++;
        }
    }

    @Override
    public boolean hasPrefetchPending() {
        return prefetchQueue.size() > 0;
    }

    // 预取指定单元格
    private void prefetchOne(int col, int row) {
        long id = LayoutEngine.toId(col, row);
        if (activeHolders.has(id) ||
            dyingHolders.has(id) ||
            prefetchHolders.has(id)) {
            return; // 早就出生了，跳过
        }
        BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
        if (adp == null) return;
        int type = adp.getHolderType(col, row);
        BaseLattHolder holder = obtain(type);
        if (holder == null) return; // 稀疏坐标，跳过
        holder.col = col;
        holder.row = row;
        Viewport vp = getService(Viewport.KEY);
        if (vp != null) {
            vp.bindHolder(holder, col, row);
        }
        // 预取时按当前测量模式探目标轴并写表，走和设置用户尺寸相同的重绑渠道
        SizeManager sm = prefetchMeasureEnabled ? getService(SizeManager.KEY) : null;
        LayoutEngine le = getService(LayoutEngine.KEY);
        if (sm != null && le != null) {
            int mode = le.getMeasureMode();
            if (mode == LayoutEngine.MEASURE_MODE_WIDTH) {
                holder.measure(false, true, sm.getDefaultWidth(), sm.getRowHeight(row));
                sm.updateMeasuredWidth(col, holder.getMeasuredWidth(), true);
            } else if (mode == LayoutEngine.MEASURE_MODE_HEIGHT) {
                holder.measure(true, false, sm.getColWidth(col), sm.getDefaultHeight());
                sm.updateMeasuredHeight(row, holder.getMeasuredHeight(), true);
            }
        }
        prefetchHolders.put(id, holder);
    }

    // 遍历闭区间矩形，把四池均未持有的坐标入队
    private void enqueueRegion(int cStart, int cEnd, int rStart, int rEnd) {
        int c = cStart;
        while (c <= cEnd) {
            int r = rStart;
            while (r <= rEnd) {
                long id = LayoutEngine.toId(c, r);
                if (!activeHolders.has(id) &&
                    !dyingHolders.has(id) &&
                    !prefetchHolders.has(id)) {
                    prefetchQueue.enqueue(id);
                }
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

    // 清空预取区(回收全部预取实例，队列与峰值归零)
    private void clearPrefetch() {
        for (LongObjectMap.Iterator<BaseLattHolder> it = prefetchHolders.it(true); it.next(); ) {
            BaseLattHolder holder = it.value();
            it.remove();
            recycle(holder);
        }
        prefetchQueue.clear();
        prefetchQueuePeak = 0;
        prefetchColStart = prefetchRowStart = 0;
        prefetchColEnd = prefetchRowEnd = -1;
        prefetchDirX = prefetchDirY = 0;
    }

    @Override
    public void setDyingEnabled(boolean enabled) {
        dyingEnabled = enabled;
        if (!enabled) {
            for (LongObjectMap.Iterator<BaseLattHolder> it = dyingHolders.it(true); it.next(); ) {
                BaseLattHolder holder = it.value();
                it.remove();
                recycle(holder);
            }
        }
    }

    @Override
    public void setPrefetchEnabled(boolean enabled) {
        prefetchEnabled = enabled;
        if (!enabled) {
            clearPrefetch();
        }
    }

    @Override
    public void setPrefetchMeasureEnabled(boolean enabled) {
        prefetchMeasureEnabled = enabled;
    }

    @Override
    public boolean isPrefetchMeasureEnabled() {
        return prefetchMeasureEnabled;
    }

    @Override
    public void setDyingExpand(int expand) {
        if (expand <= 0) return;
        dyingExpand = expand;
    }

    @Override
    public void setPrefetchExpand(int expand) {
        if (expand <= 0) return;
        prefetchExpand = expand;
    }

    @Override
    public void setPrefetchPerFrame(int count) {
        if (count <= 0) return;
        prefetchPerFrame = count;
    }

    // 数据边界
    private int getLeftBound() {
        BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
        return adp != null ? adp.getLeftBound() : 0;
    }

    private int getTopBound() {
        BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
        return adp != null ? adp.getTopBound() : 0;
    }

    private int getRightBound() {
        BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
        return adp != null ? adp.getRightBound() : -1;
    }

    private int getBottomBound() {
        BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
        return adp != null ? adp.getBottomBound() : -1;
    }

    // 取刷新范围，视窗/濒死/预取的最大包围盒(濒死/预取未记录时由视窗兜底)
    @Override
    public int getRefreshLeft() {
        int left = LayoutEngine.min(getDyingLeft(), getPrefetchLeft());
        LayoutEngine le = getService(LayoutEngine.KEY);
        LayoutModel model = le != null ? le.getLayoutModel() : null;
        if (model != null) {
            left = LayoutEngine.min(left, model.colStart);
        }
        return left;
    }

    @Override
    public int getRefreshTop() {
        int top = LayoutEngine.min(getDyingTop(), getPrefetchTop());
        LayoutEngine le = getService(LayoutEngine.KEY);
        LayoutModel model = le != null ? le.getLayoutModel() : null;
        if (model != null) {
            top = LayoutEngine.min(top, model.rowStart);
        }
        return top;
    }

    @Override
    public int getRefreshRight() {
        int right = LayoutEngine.max(getDyingRight(), getPrefetchRight());
        LayoutEngine le = getService(LayoutEngine.KEY);
        LayoutModel model = le != null ? le.getLayoutModel() : null;
        if (model != null) {
            right = LayoutEngine.max(right, model.colEnd);
        }
        return right;
    }

    @Override
    public int getRefreshBottom() {
        int bottom = LayoutEngine.max(getDyingBottom(), getPrefetchBottom());
        LayoutEngine le = getService(LayoutEngine.KEY);
        LayoutModel model = le != null ? le.getLayoutModel() : null;
        if (model != null) {
            bottom = LayoutEngine.max(bottom, model.rowEnd);
        }
        return bottom;
    }

    // 重建单元格，视窗内强制回收重进，濒死区原位重建，预取区直接丢弃
    private void rebuild(int col, int row) {
        long id = LayoutEngine.toId(col, row);
        BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
        if (adp == null) return;
        SizeManager sm = getService(SizeManager.KEY);
        LayoutEngine le = getService(LayoutEngine.KEY);
        LayoutModel model = le != null ? le.getLayoutModel() : null;
        if (model != null && col >= model.colStart && col <= model.colEnd
                && row >= model.rowStart && row <= model.rowEnd) {
            // 视窗内，复活会跳过重绑，必须强制回收再重进
            BaseLattHolder holder = activeHolders.get(id);
            if (holder != null) {
                activeHolders.remove(id);
                Viewport vp = getService(Viewport.KEY);
                if (vp != null) {
                    vp.exitHolder(holder);
                }
                holder.onExit();
                withService(EventListenerManager.KEY, em -> em.fire(LattHolderEventListener.KEY, l -> l.onExit(holder)));
                recycle(holder);
            }
            if (adp.contains(col, row)) {
                enter(col, row);
            }
        } else if (dyingHolders.has(id)) {
            // 濒死区，原位重建
            BaseLattHolder holder = dyingHolders.get(id);
            dyingHolders.remove(id);
            recycle(holder);
            if (holder != null && adp.contains(col, row)) {
                // 只重建仍然在数据范围里的并且原本在濒死区里不是 null 的
                int type = adp.getHolderType(col, row);
                BaseLattHolder reborn = obtain(type);
                if (reborn != null) {
                    reborn.col = col;
                    reborn.row = row;
                    Viewport vp = getService(Viewport.KEY);
                    if (vp != null) {
                        vp.bindHolder(reborn, col, row);
                    }
                    reborn.measure(true, true,
                        sm != null ? sm.getColWidth(col) : 0,
                        sm != null ? sm.getRowHeight(row) : 0);
                    dyingHolders.put(id, reborn);
                }
            }
        } else {
            // 预取区，直接丢弃，跨帧重建分摊成本
            discardPrefetch(col, row);
        }
    }

    // 按现状重探覆盖范围的尺寸
    private void rescanRange(int colStart, int rowStart, int colEnd, int rowEnd) {
        withService(SizeManager.KEY, sm -> {
            int col = colStart;
            while (col <= colEnd) {
                if (sm.getColMeasureMode(col) != LayoutEngine.MEASURE_MODE_NONE) sm.rescanCol(col);
                if (col == colEnd) break;
                col++;
            }
            int row = rowStart;
            while (row <= rowEnd) {
                if (sm.getRowMeasureMode(row) != LayoutEngine.MEASURE_MODE_NONE) sm.rescanRow(row);
                if (row == rowEnd) break;
                row++;
            }
        });
    }

    // 更新单元格
    // 预备区

    // 把单元格借到预备区(只为测量，绑好数据但不进视窗)
    private BaseLattHolder stage(int col, int row) {
        long id = LayoutEngine.toId(col, row);
        BaseLattHolder holder = activeHolders.get(id);
        if (holder != null) {
            return holder; // 视窗内的直接借，不动余额
        }
        holder = stagingHolders.get(id);
        if (holder != null) {
            return holder; // 已经预备过了
        }
        BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
        if (adp == null) return null;
        // 濒死和预取都可以转过来用，省一次创建
        holder = dyingHolders.get(id);
        dyingHolders.remove(id);
        if (holder == null) {
            holder = prefetchHolders.get(id);
            prefetchHolders.remove(id);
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

    @Override
    public void update(int col, int row) {
        if (col < getRefreshLeft() || col > getRefreshRight()
                || row < getRefreshTop() || row > getRefreshBottom()) {
            return;
        }
        withService(LayoutScope.KEY, s -> s.enter(TAG_UPDATE));
        try {
            rebuild(col, row);
            rescanRange(col, row, col, row);
        } finally {
            withService(LayoutScope.KEY, LayoutScope::exit);
        }
    }

    // 更新矩形范围
    @Override
    public void updateRange(int colStart, int rowStart, int colEnd, int rowEnd) {
        if (colStart > colEnd || rowStart > rowEnd) return;
        int left = LayoutEngine.max(colStart, getRefreshLeft());
        int right = LayoutEngine.min(colEnd, getRefreshRight());
        int top = LayoutEngine.max(rowStart, getRefreshTop());
        int bottom = LayoutEngine.min(rowEnd, getRefreshBottom());
        if (left > right || top > bottom) return;
        BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
        if (adp == null) return;
        if (!adp.contains(left, top, right, bottom)) {
            // 一键重刷
            withService(Scheduler.KEY, Scheduler::snap);
            return;
        }
        withService(LayoutScope.KEY, s -> s.enter(TAG_UPDATE_RANGE));
        try {
            int col = left;
            while (col <= right) {
                int row = top;
                while (row <= bottom) {
                    rebuild(col, row);
                    if (row == bottom) break;
                    row++;
                }
                if (col == right) break;
                col++;
            }
            rescanRange(left, top, right, bottom);
        } finally {
            withService(LayoutScope.KEY, LayoutScope::exit);
        }
    }

    // 更新整列
    @Override
    public void updateCol(int col) {
        if (col < getRefreshLeft() || col > getRefreshRight()) return;
        withService(LayoutScope.KEY, s -> s.enter(TAG_UPDATE_COL));
        try {
            int top = getRefreshTop();
            int bottom = getRefreshBottom();
            int row = top;
            while (row <= bottom) {
                rebuild(col, row);
                if (row == bottom) break;
                row++;
            }
            rescanRange(col, top, col, bottom);
            withService(BaseLattAdapter.KEY, adp -> {
                if (!adp.containsCol(col)) withService(Scheduler.KEY, Scheduler::snap);
            });
        } finally {
            withService(LayoutScope.KEY, LayoutScope::exit);
        }
    }

    // 更新整行
    @Override
    public void updateRow(int row) {
        if (row < getRefreshTop() || row > getRefreshBottom()) return;
        withService(LayoutScope.KEY, s -> s.enter(TAG_UPDATE_ROW));
        try {
            int left = getRefreshLeft();
            int right = getRefreshRight();
            int col = left;
            while (col <= right) {
                rebuild(col, row);
                if (col == right) break;
                col++;
            }
            rescanRange(left, row, right, row);
            withService(BaseLattAdapter.KEY, adp -> {
                if (!adp.containsRow(row)) withService(Scheduler.KEY, Scheduler::snap);
            });
        } finally {
            withService(LayoutScope.KEY, LayoutScope::exit);
        }
    }

    @Override
    public void updateAll() {
        recycleData();
        // 数据换了，测量结果一并作废，重建时按用户表/默认值重新测
        withService(SizeManager.KEY, SizeManager::clearMeasuredDimens);
        LayoutEngine le = getService(LayoutEngine.KEY);
        if (le == null) return;
        LayoutModel model = le.getLayoutModel();
        int col = model.colStart;
        int row = model.rowStart;
        float ox = model.offsetX;
        float oy = model.offsetY;
        le.reset();
        withService(Scheduler.KEY, sc -> sc.seek(col, row, ox, oy));
    }

    // 回收全部数据池实例(活跃/濒死/预取/预载，全部转入回收池保留利用价值)
    @Override
    public void recycleData() {
        // 送走视窗
        withService(Viewport.KEY, Viewport::clearHolders);

        // 通知邻居吃席
        EventListenerManager em = getService(EventListenerManager.KEY);
        for (LongObjectMap.Iterator<BaseLattHolder> it = activeHolders.it(); it.next();) {
            BaseLattHolder h = it.value();
            h.onExit();
            if (em != null) em.fire(LattHolderEventListener.KEY, l -> l.onExit(h));
            recycle(h);
        }
        for (LongObjectMap.Iterator<BaseLattHolder> it = dyingHolders.it(); it.next();) {
            recycle(it.value());
        }
        // 清理预取区与暂存区
        clearPrefetch();
        flushStaging();

        // 实例已全部转入回收池
        activeHolders.clear(); // 去死吧活跃区
        dyingHolders.clear(); // 安息吧濒死区
    }

    // 替换活跃单元格容器(数据迁移到新容器)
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

    // 替换濒死单元格容器(数据迁移到新容器)
    @Override
    public void setDyingHolders(LongObjectMap<BaseLattHolder> map) {
        if (map == null || map == dyingHolders) return;
        map.clear();
        for (LongObjectMap.Iterator<BaseLattHolder> it = dyingHolders.it(); it.next(); ) {
            map.put(it.key(), it.value());
        }
        dyingHolders.clear();
        dyingHolders = map;
    }

    // 替换预取单元格容器(数据迁移到新容器)
    @Override
    public void setPrefetchHolders(LongObjectMap<BaseLattHolder> map) {
        if (map == null || map == prefetchHolders) return;
        map.clear();
        for (LongObjectMap.Iterator<BaseLattHolder> it = prefetchHolders.it(); it.next(); ) {
            map.put(it.key(), it.value());
        }
        prefetchHolders.clear();
        prefetchHolders = map;
    }

    // 替换预取队列(迁移未消费坐标)
    @Override
    public void setPrefetchQueue(LongQueue queue) {
        if (queue == null || queue == prefetchQueue) return;
        queue.clear();
        while (prefetchQueue.size() > 0) {
            queue.enqueue(prefetchQueue.dequeue());
        }
        prefetchQueue = queue;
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

    // 获取濒死单元格数量
    @Override
    public int getDyingCount() {
        return dyingHolders.size();
    }

    // 获取预取单元格数量
    @Override
    public int getPrefetchCount() {
        return prefetchHolders.size();
    }

    // 获取回收池单元格数量
    @Override
    public int getRecycledCount() {
        return recycledCount;
    }

    // 获取预取队列当前数量
    @Override
    public int getPrefetchQueueSize() {
        return prefetchQueue.size();
    }

    // 获取预取队列历史峰值
    @Override
    public int getPrefetchQueuePeak() {
        return prefetchQueuePeak;
    }

    @Override
    public void clear() {
        recycleData();

        // 消失吧回收池
        recycledHolders.clear(); // 消失吧回收池
        recycledCount = 0;

        // 清理数学变量
        dyingColStart =
        dyingRowStart = 0;
        dyingColEnd =
        dyingRowEnd = -1;

    }

}
