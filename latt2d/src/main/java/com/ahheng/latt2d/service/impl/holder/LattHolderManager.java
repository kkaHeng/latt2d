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
        recycledHolders = new LongObjHash<>();
        prefetchQueue = new LongArrayQueue();
    }

    @Override
    public void enterCol(int col, int rowStart, int rowEnd) {
        int row = rowStart;
        while (row <= rowEnd) {
            enter(col, row, true, false);
            if (row == rowEnd) break;
            row++;
        }
    }

    @Override
    public void exitCol(int col, int rowStart, int rowEnd) {
        int row = rowStart;
        while (row <= rowEnd) {
            exit(col, row);
            if (row == rowEnd) break;
            row++;
        }
    }

    @Override
    public void enterRow(int row, int colStart, int colEnd) {
        int col = colStart;
        while (col <= colEnd) {
            enter(col, row, false, true);
            if (col == colEnd) break;
            col++;
        }
    }

    @Override
    public void exitRow(int row, int colStart, int colEnd) {
        int col = colStart;
        while (col <= colEnd) {
            exit(col, row);
            if (col == colEnd) break;
            col++;
        }
    }

    @Override
    public void enter(int col, int row) {
        enter(col, row, true, true);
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
    public void measureCol(int col, int rowStart, int rowEnd) {
        int row = rowStart;
        while (row <= rowEnd) {
            unspecified(activeHolders.get(LayoutEngine.toId(col, row)), true, false);
            if (row == rowEnd) break;
            row++;
        }
    }

    @Override
    public void measureRow(int row, int colStart, int colEnd) {
        int col = colStart;
        while (col <= colEnd) {
            unspecified(activeHolders.get(LayoutEngine.toId(col, row)), false, true);
            if (col == colEnd) break;
            col++;
        }
    }

    // 单元格入职
    private void enter(int col, int row, boolean widthEnabled, boolean heightEnabled) {
        BaseLattHolder holder = load(col, row, widthEnabled, heightEnabled); // 转正进活跃区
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
    public BaseLattHolder getActiveHolder(int col, int row) {
        return activeHolders.get(LayoutEngine.toId(col, row));
    }

    // 创建/复用并加载单元格
    private BaseLattHolder load(int col, int row, boolean widthEnabled, boolean heightEnabled) {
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
            if (!prefetchMeasureEnabled) {
                // 预取没探过，只能自己探
                SizeManager sm = getService(SizeManager.KEY);
                if (sm != null && (sm.canMeasureWidth(col) || sm.canMeasureHeight(row))) {
                    unspecified(holder, widthEnabled, heightEnabled);
                }
                // 美美贷款 exactly() 售后中
            }
            activeHolders.put(id, holder);
        }
        return holder;
    }

    // 探测性测量
    @Override
    public void unspecified(BaseLattHolder holder, boolean widthEnabled, boolean heightEnabled) {
        SizeManager sm = getService(SizeManager.KEY);
        if (sm == null || holder == null) return;
        int col = holder.col;
        int row = holder.row;
        // 用户表优先，用户定了的轴不探测
        boolean canWidth = widthEnabled && sm.canMeasureWidth(col);
        boolean canHeight = heightEnabled && sm.canMeasureHeight(row);
        // 细节两边同时探测性测量
        holder.measure(false, false, sm.getDefaultWidth(), sm.getDefaultHeight());
        if (canWidth) sm.updateMeasuredWidth(col, holder.getMeasuredWidth(), false);
        if (canHeight) sm.updateMeasuredHeight(row, holder.getMeasuredHeight(), false);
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

    @Override
    public void exactly(int oldColStart, int oldRowStart, int oldColEnd, int oldRowEnd,
                        int newColStart, int newRowStart, int newColEnd, int newRowEnd) {
        if (oldColStart > oldColEnd || oldRowStart > oldRowEnd) {
            // 旧视窗不合法，可能是冷启动，直接全量测量
            measure(newColStart, newRowStart, newColEnd, newRowEnd);
            return;
        }
        if (newColStart > oldColEnd || newRowStart > oldRowEnd || newColEnd < oldColStart || newRowEnd < oldRowStart) {
            // 视窗不相交
            measure(newColStart, newRowStart, newColEnd, newRowEnd);
            return;
        }
        // 示意图
        // ╔═════════════╦═════════════╦═════════════╗
        // ║   LeftTop   ║     Top     ║  RightTop   ║
        // ╠═════════════╬═════════════╬═════════════╣
        // ║    Left     ║   Window    ║    Right    ║
        // ╠═════════════╬═════════════╬═════════════╣
        // ║ LeftBottom  ║   Bottom    ║ RightBottom ║
        // ╚═════════════╩═════════════╩═════════════╝
        // col + 1, row + 1
        // ╔═══════╦═══════╦═══════╗
        // ║ exit  ║ exit  ║  air  ║
        // ╠═══════╬═══════╬═══════╣
        // ║ exit  ║ skip  ║ enter ║
        // ╠═══════╬═══════╬═══════╣
        // ║  air  ║ enter ║ enter ║
        // ╚═══════╩═══════╩═══════╝

        // 先算交集
        int interColStart = Math.max(oldColStart, newColStart);
        int interRowStart = Math.max(oldRowStart, newRowStart);
        int interColEnd = Math.min(oldColEnd, newColEnd);
        int interRowEnd = Math.min(oldRowEnd, newRowEnd);

        // 再算包围盒
        int boundColStart = Math.min(oldColStart, newColStart);
        int boundRowStart = Math.min(oldRowStart, newRowStart);
        int boundColEnd = Math.max(oldColEnd, newColEnd);
        int boundRowEnd = Math.max(oldRowEnd, newRowEnd);

        // 视窗扩展方向
        boolean inLeft = newColStart < oldColStart; // 左扩展
        boolean inRight = newColEnd > oldColEnd; // 右扩展
        boolean inTop = newRowStart < oldRowStart; // 上扩展
        boolean inBottom = newRowEnd > oldRowEnd; // 下扩展

        if (inLeft && inTop) {
            // 左上角测量
            measure(boundColStart, boundRowStart, interColStart - 1, interRowStart - 1);
        }
        if (inTop) {
            // 顶部测量
            measure(interColStart, boundRowStart, interColEnd, interRowStart - 1);
        }
        if (inTop && inRight) {
            // 右上角测量
            measure(interColEnd + 1, boundRowStart, boundColEnd, interRowStart - 1);
        }
        if (inRight) {
            // 右侧测量
            measure(interColEnd + 1, interRowStart, boundColEnd, interRowEnd);
        }
        if (inRight && inBottom) {
            // 右下角测量
            measure(interColEnd + 1, interRowEnd + 1, boundColEnd, boundRowEnd);
        }
        if (inBottom) {
            // 底部测量
            measure(interColStart, interRowEnd + 1, interColEnd, boundRowEnd);
        }
        if (inBottom && inLeft) {
            // 左下角测量
            measure(boundColStart, interRowEnd + 1, interColStart - 1, boundRowEnd);
        }
        if (inLeft) {
            // 左侧测量
            measure(boundColStart, interRowStart, interColStart - 1, interRowEnd);
        }
    }

    // 确定性测量
    private void measure(int colStart, int rowStart, int colEnd, int rowEnd) {
        SizeManager sm = getService(SizeManager.KEY);
        if (sm == null) return;
    	int col = colStart;
        while (col <= colEnd) {
            int width = sm.getColWidth(col);
            int row = rowStart;
            while (row <= rowEnd) {
                BaseLattHolder holder = activeHolders.get(LayoutEngine.toId(col, row));
                if (holder != null) {
                    holder.measure(true, true, width, sm.getRowHeight(row));
                }
                if (row == rowEnd) break;
                row++;
            }
            if (col == colEnd) break;
            col++;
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
        // 预取时两轴都探测并都写表，走和设置用户尺寸相同的重绑渠道
        // 两轴的测量都关掉时，预取测量开着也不干活
        SizeManager sm = prefetchMeasureEnabled ? getService(SizeManager.KEY) : null;
        if (sm != null && (sm.canMeasureWidth(col) || sm.canMeasureHeight(row))) {
            holder.measure(false, false, sm.getDefaultWidth(), sm.getDefaultHeight());
            sm.updateMeasuredWidth(col, holder.getMeasuredWidth(), true);
            sm.updateMeasuredHeight(row, holder.getMeasuredHeight(), true);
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

    // 尺寸记录失效后重新探测覆盖范围
    private void invalidateMeasures(int colStart, int rowStart, int colEnd, int rowEnd) {
        withService(SizeManager.KEY, sm -> {
            int col = colStart;
            while (col <= colEnd) {
                if (sm.canMeasureWidth(col)) sm.invalidateColMeasure(col);
                if (col == colEnd) break;
                col++;
            }
            int row = rowStart;
            while (row <= rowEnd) {
                if (sm.canMeasureHeight(row)) sm.invalidateRowMeasure(row);
                if (row == rowEnd) break;
                row++;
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
        // 清理预取区
        clearPrefetch();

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
