package com.ahheng.latt2d.service.impl.holder;

import com.ahheng.latt2d.LayoutModel;
import com.ahheng.latt2d.map.longmap.LongObjHash;
import com.ahheng.latt2d.map.longmap.LongObjectMap;
import com.ahheng.latt2d.map.longqueue.LongArrayQueue;
import com.ahheng.latt2d.map.longqueue.LongQueue;
import com.ahheng.latt2d.service.EventListenerManager;
import com.ahheng.latt2d.service.HolderManager;
import com.ahheng.latt2d.service.LayoutEngine;
import com.ahheng.latt2d.service.Recorder;
import com.ahheng.latt2d.service.Scheduler;
import com.ahheng.latt2d.service.SizeManager;
import com.ahheng.latt2d.service.Viewport;
import com.ahheng.latt2d.service.impl.BaseService;
import com.ahheng.latt2d.service.impl.event.LattHolderEventListener;

import java.util.ArrayDeque;

// 单元格管理器
public class LattHolderManager extends BaseService implements HolderManager {

    private LongObjectMap<BaseLattHolder> activeHolders; // 活跃单元格(所见即所得的)
    private LongObjectMap<BaseLattHolder> dyingHolders; // 濒死单元格(马上要呃啊~的)
    private LongObjectMap<BaseLattHolder> prefetchHolders; // 预取单元格(我猜马上要进来的)
    private LongObjectMap<BaseLattHolder> preloadHolders; // 预载单元格(我觉得马上要进来的)
    private LongObjectMap<ArrayDeque<BaseLattHolder>> recycledHolders; // 单元格回收池(已经鼠掉的)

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
    private boolean prefetchEnabled = true; // 是否启用预取区
    private int prefetchPerFrame = 8; // 每帧预取数量上限

    // 调试变量
    private int prefetchQueuePeak; // 预取队列历史峰值
    private int recycledCount; // 回收池单元格数量

    public LattHolderManager() {
        activeHolders = new LongObjHash<>();
        dyingHolders = new LongObjHash<>();
        prefetchHolders = new LongObjHash<>();
        recycledHolders = new LongObjHash<>();
        preloadHolders = new LongObjHash<>();
        prefetchQueue = new LongArrayQueue();
    }

    @Override
    public void preCol(int col, int rowStart, int rowEnd) {
        SizeManager sm = getService(SizeManager.KEY);
        int mode = sm != null ? sm.getColMeasureMode(col) : LayoutEngine.MEASURE_MODE_NONE;
        int row = rowStart;
        while (row <= rowEnd) {
            BaseLattHolder holder = load(col, row, true); // 预载进预载区(为测量而加载)
            if (holder != null) {
                // 探测性测量
                holder.measure(
                    mode == LayoutEngine.MEASURE_MODE_WIDTH
                    ? false : true, true,
                    mode == LayoutEngine.MEASURE_MODE_WIDTH
                    ? (sm != null ? sm.getDefaultWidth() : 0) : (sm != null ? sm.getColWidth(col) : 0),
                    sm != null ? sm.getRowHeight(row) : 0
                );
                if (sm != null) sm.updateMeasuredWidth(col, holder.getMeasuredWidth());
            }
            if (row == rowEnd) break;
            row++;
        }
        // 对整列补发确定性测量以同步宽度
        int width = sm != null ? sm.getColWidth(col) : 0;
        row = rowStart;
        while (row <= rowEnd) {
            resize(col, row, width, sm != null ? sm.getRowHeight(row) : 0);
            if (row == rowEnd) break;
            row++;
        }
    }

    @Override
    public void preRow(int row, int colStart, int colEnd) {
        SizeManager sm = getService(SizeManager.KEY);
        int mode = sm != null ? sm.getRowMeasureMode(row) : LayoutEngine.MEASURE_MODE_NONE;
        int col = colStart;
        while (col <= colEnd) {
            BaseLattHolder holder = load(col, row, true); // 预载进预载区(为测量而加载)
            if (holder != null) {
                // 探测性测量
                holder.measure(
                    true, mode == LayoutEngine.MEASURE_MODE_HEIGHT
                    ? false : true,
                    sm != null ? sm.getColWidth(col) : 0,
                    mode == LayoutEngine.MEASURE_MODE_HEIGHT
                    ? (sm != null ? sm.getDefaultHeight() : 0) :
                    (sm != null ? sm.getRowHeight(row) : 0)
                );
                if (sm != null) sm.updateMeasuredHeight(row, holder.getMeasuredHeight());
            }
            if (col == colEnd) break;
            col++;
        }
        // 对整行补发确定性测量以同步高度
        int height = sm != null ? sm.getRowHeight(row) : 0;
        col = colStart;
        while (col <= colEnd) {
            resize(col, row, sm != null ? sm.getColWidth(col) : 0, height);
            if (col == colEnd) break;
            col++;
        }
    }

    @Override
    public void enter(int col, int row) {
        BaseLattHolder holder = load(col, row, false); // 转正进活跃区
        if (holder != null) {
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
            holder.onExit();
            withService(EventListenerManager.KEY, em -> em.fire(LattHolderEventListener.KEY, l -> l.onExit(holder)));
            if (dyingEnabled) {
                // 先进濒死区
                dyingHolders.put(id, holder);
            } else {
                recycle(holder);
            }
        }
    }

    @Override
    public BaseLattHolder getActiveHolder(int col, int row) {
        return activeHolders.get(LayoutEngine.toId(col, row));
    }

    // 创建/复用并加载单元格
    private BaseLattHolder load(int col, int row, boolean preload) {
        BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
        if (adp == null) return null;

    	long id = LayoutEngine.toId(col, row);
        BaseLattHolder holder = activeHolders.get(id);
        if (holder != null) {
            // 已加载
            return holder;
        }
        holder = dyingHolders.get(id); // 尝试复活(探测路径也能复用)
        dyingHolders.remove(id);
        if (holder == null && preload) {
            holder = preloadHolders.get(id); // 探测复用
        }
        if (holder == null && !preload) {
            // 正式上岸
            holder = preloadHolders.get(id);
            preloadHolders.remove(id);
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
                if (!preload) {
                    // 不是预载模式，直接发确定性测量
                    SizeManager sm = getService(SizeManager.KEY);
                    holder.measure(
                        true, true,
                        sm != null ? sm.getColWidth(col) : 0,
                        sm != null ? sm.getRowHeight(row) : 0
                    );
                }
            }
        }
        if (holder != null) {
            if (preload) {
                // 预载模式不确定是否真的要用，避免污染活跃区导致无法正常回收
                preloadHolders.put(id, holder);
            } else {
                activeHolders.put(id, holder);
            }
        }
        return holder;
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
        if (holder == null) {
            holder = preloadHolders.get(id);
        }
        if (holder != null) {
            holder.measure(true, true, width, height);
        }
    }

    @Override
    public void flushPreload() {
        if (preloadHolders.size() == 0) return;
        for (LongObjectMap.Iterator<BaseLattHolder> it = preloadHolders.it(); it.next(); ) {
            recycle(it.value());
        }
        preloadHolders.clear(); // 很抱歉面试不通过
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
            prefetchHolders.has(id) ||
            preloadHolders.has(id)) {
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
        SizeManager sm = getService(SizeManager.KEY);
        holder.measure(true, true,
                sm != null ? sm.getColWidth(col) : 0,
                sm != null ? sm.getRowHeight(row) : 0);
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
                    !prefetchHolders.has(id) &&
                    !preloadHolders.has(id)) {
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

    // 按测量模式失效重建覆盖的测量结果
    private void invalidateMeasures(int colStart, int rowStart, int colEnd, int rowEnd) {
        withService(SizeManager.KEY, sm -> {
            int mode = sm.getMeasureMode();
            if (mode == LayoutEngine.MEASURE_MODE_WIDTH) {
                int col = colStart;
                while (col <= colEnd) {
                    sm.invalidateColMeasure(col);
                    if (col == colEnd) break;
                    col++;
                }
            } else if (mode == LayoutEngine.MEASURE_MODE_HEIGHT) {
                int row = rowStart;
                while (row <= rowEnd) {
                    sm.invalidateRowMeasure(row);
                    if (row == rowEnd) break;
                    row++;
                }
            }
        });
    }

    // 更新单元格
    @Override
    public void update(int col, int row) {
        if (col < getRefreshLeft() || col > getRefreshRight()
                || row < getRefreshTop() || row > getRefreshBottom()) {
            return;
        }
        withService(Recorder.KEY, Recorder::startLayout);
        try {
            rebuild(col, row);
            invalidateMeasures(col, row, col, row);
        } finally {
            withService(Recorder.KEY, Recorder::endLayout);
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
        withService(Recorder.KEY, Recorder::startLayout);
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
            invalidateMeasures(left, top, right, bottom);
        } finally {
            withService(Recorder.KEY, Recorder::endLayout);
        }
    }

    // 更新整列
    @Override
    public void updateCol(int col) {
        if (col < getRefreshLeft() || col > getRefreshRight()) return;
        withService(Recorder.KEY, Recorder::startLayout);
        try {
            int top = getRefreshTop();
            int bottom = getRefreshBottom();
            int row = top;
            while (row <= bottom) {
                rebuild(col, row);
                if (row == bottom) break;
                row++;
            }
            invalidateMeasures(col, top, col, bottom);
            withService(BaseLattAdapter.KEY, adp -> {
                if (!adp.containsCol(col)) withService(Scheduler.KEY, Scheduler::snap);
            });
        } finally {
            withService(Recorder.KEY, Recorder::endLayout);
        }
    }

    // 更新整行
    @Override
    public void updateRow(int row) {
        if (row < getRefreshTop() || row > getRefreshBottom()) return;
        withService(Recorder.KEY, Recorder::startLayout);
        try {
            int left = getRefreshLeft();
            int right = getRefreshRight();
            int col = left;
            while (col <= right) {
                rebuild(col, row);
                if (col == right) break;
                col++;
            }
            invalidateMeasures(left, row, right, row);
            withService(BaseLattAdapter.KEY, adp -> {
                if (!adp.containsRow(row)) withService(Scheduler.KEY, Scheduler::snap);
            });
        } finally {
            withService(Recorder.KEY, Recorder::endLayout);
        }
    }

    @Override
    public void updateAll() {
        recycleData();
        withService(SizeManager.KEY, SizeManager::clearMeasured);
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
        for (LongObjectMap.Iterator<BaseLattHolder> it = preloadHolders.it(); it.next();) {
            recycle(it.value());
        }
        // 清理预取区
        clearPrefetch();

        // 实例已全部转入回收池
        activeHolders.clear(); // 去死吧活跃区
        dyingHolders.clear(); // 安息吧濒死区
        preloadHolders.clear(); // 溺水吧预载区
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
