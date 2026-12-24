/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d.service.impl;

import com.ahheng.latt2d.LayoutModel;
import com.ahheng.latt2d.map.list.IntArrayList;
import com.ahheng.latt2d.map.list.IntList;
import com.ahheng.latt2d.map.longmap.LongHashSet;
import com.ahheng.latt2d.map.longmap.LongSet;
import com.ahheng.latt2d.service.FreezePanes;
import com.ahheng.latt2d.service.HolderManager;
import com.ahheng.latt2d.service.LayoutEngine;
import com.ahheng.latt2d.service.LayoutScope;
import com.ahheng.latt2d.service.MeasureManager;
import com.ahheng.latt2d.service.MergeManager;
import com.ahheng.latt2d.service.Scheduler;
import com.ahheng.latt2d.service.UpdateService;
import com.ahheng.latt2d.service.Viewport;
import com.ahheng.latt2d.service.impl.holder.BaseLattAdapter;

import java.util.ArrayDeque;

// 数据更新
public class LattUpdateService extends BaseService implements UpdateService {

    private static final int KIND_RECT = 0; // 矩形/单格
    private static final int KIND_COL = 1;  // 整列
    private static final int KIND_ROW = 2;  // 整行
    private static final int KIND_ALL = 3;  // 全量刷新

    // 数据更新请求(复用对象)
    private static class Req {
        int kind; // 类型
        int l, t, r, b;
    }

    private final ArrayDeque<Req> queue = new ArrayDeque<>(); // 待消费请求队列
    private final ArrayDeque<Req> reqPool = new ArrayDeque<>(); // 回收的请求对象池
    private final LongSet visitedIds = new LongHashSet(); // 已访问过的坐标，查重
    private final LongSet remColSet = new LongHashSet(); // 待重测列去重集合(复用)
    private final LongSet remRowSet = new LongHashSet(); // 待重测行去重集合(复用)
    private final IntList remCols = new IntArrayList(); // 待重测列列表(复用)
    private final IntList remRows = new IntArrayList(); // 待重测行列表(复用)
    private final int[] winL = new int[4]; // 本次刷新的窗格左边界(复用)
    private final int[] winT = new int[4]; // 本次刷新的窗格上边界(复用)
    private final int[] winR = new int[4]; // 本次刷新的窗格右边界(复用)
    private final int[] winB = new int[4]; // 本次刷新的窗格下边界(复用)
    private int winCount; // 窗格数量
    private boolean flushing; // 是否正在消费更新请求
    private BaseLattAdapter boundsAdapter; // 上次刷新时的适配器
    private int boundsLeft; // 上次刷新时的左边界
    private int boundsTop; // 上次刷新时的上边界
    private int boundsRight; // 上次刷新时的右边界
    private int boundsBottom; // 上次刷新时的下边界
    private boolean boundsKnown; // 是否已记录有效边界
    private boolean boundsInvalidated; // 有效边界是否经历过无效区间

    @Override
    public void update(int col, int row) {
        enqueue(KIND_RECT, col, row, col, row);
    }

    @Override
    public void updateRange(int colStart, int rowStart, int colEnd, int rowEnd) {
        if (colStart > colEnd || rowStart > rowEnd) return;
        enqueue(KIND_RECT, colStart, rowStart, colEnd, rowEnd);
    }

    @Override
    public void updateCol(int col) {
        enqueue(KIND_COL, col, 0, col, 0);
    }

    @Override
    public void updateRow(int row) {
        enqueue(KIND_ROW, 0, row, 0, row);
    }

    @Override
    public void updateAll() {
        enqueue(KIND_ALL, 0, 0, 0, 0);
    }

    // 入队
    private void enqueue(int kind, int l, int t, int r, int b) {
        if (kind == KIND_ALL) {
            // ？！全量！？
            clearQueue();
        } else if (!queue.isEmpty()) {
            if (queue.peekLast().kind == KIND_ALL) return; // 全量入队后独占尾部，后续局部拒绝
        }
        Req req = reqPool.pollFirst();
        if (req == null) req = new Req();
        req.kind = kind;
        req.l = l;
        req.t = t;
        req.r = r;
        req.b = b;
        queue.addLast(req);
        scheduleLayout();
    }

    // 归还请求对象到池中
    private void recycleReq(Req req) {
        req.kind = KIND_RECT;
        req.l = req.t = req.r = req.b = 0;
        reqPool.addLast(req);
    }

    // 清空待消费队列并把对象收回池
    private void clearQueue() {
        while (!queue.isEmpty()) {
            recycleReq(queue.removeFirst());
        }
    }

    @Override
    public boolean hasPending() {
        return !queue.isEmpty();
    }

    // 请求刷新布局(如果没在消费过程中)
    private void scheduleLayout() {
        if (flushing) return;
        Viewport vp = getService(Viewport.KEY);
        if (vp != null) vp.refresh();
    }

    @Override
    public void flush() {
        if (flushing) return;
        // 边界变化会改变冻结厚度、窗格归属和合并有效性，这里统一收敛到全量刷新
        BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
        boolean validBounds = adp != null && adp.getLeftBound() <= adp.getRightBound()
                && adp.getTopBound() <= adp.getBottomBound();
        boolean boundsChanged = false;
        if (validBounds) {
            int left = adp.getLeftBound();
            int top = adp.getTopBound();
            int right = adp.getRightBound();
            int bottom = adp.getBottomBound();
            if (boundsAdapter != adp) {
                boundsAdapter = adp;
                boundsLeft = left;
                boundsTop = top;
                boundsRight = right;
                boundsBottom = bottom;
                boundsKnown = true;
                boundsInvalidated = false;
            } else if (!boundsKnown) {
                boundsChanged = boundsInvalidated;
                boundsInvalidated = false;
                boundsLeft = left;
                boundsTop = top;
                boundsRight = right;
                boundsBottom = bottom;
                boundsKnown = true;
            } else if (boundsLeft != left || boundsTop != top
                    || boundsRight != right || boundsBottom != bottom) {
                boundsLeft = left;
                boundsTop = top;
                boundsRight = right;
                boundsBottom = bottom;
                boundsChanged = true;
            }
        } else {
            if (boundsKnown) {
                boundsChanged = true;
                boundsInvalidated = true;
            }
            boundsAdapter = adp;
            boundsKnown = false;
        }
        if (queue.isEmpty() && !boundsChanged) return;
        if (boundsChanged) {
            MergeManager merge = getService(MergeManager.KEY);
            if (merge != null) merge.trimInvalid();
        }
        flushing = true;
        LayoutScope scope = getService(LayoutScope.KEY);
        if (scope != null) scope.enter("update.flush");
        try {
            HolderManager hm = getService(HolderManager.KEY);
            MeasureManager mm = getService(MeasureManager.KEY);
            Scheduler sc = getService(Scheduler.KEY);
            LayoutEngine le = getService(LayoutEngine.KEY);
            FreezePanes fp = getService(FreezePanes.KEY);
            if (hm == null || le == null || sc == null) {
                clearQueue();
                visitedIds.clear();
                return;
            }

            if (boundsChanged || (!queue.isEmpty() && queue.peekLast().kind == KIND_ALL)) {
                // 简单又暴力
                clearQueue();
                visitedIds.clear();
                LayoutModel model = le.getLayoutModel();
                boolean hasAnchor = !model.isEmpty();
                int col = model.colStart, row = model.rowStart;
                float ox = model.offsetX, oy = model.offsetY;
                hm.recycleData();
                if (mm != null) mm.clear();
                if (fp != null) fp.reset();
                le.reset();
                if (sc.getWindowWidth() > 0 && sc.getWindowHeight() > 0) {
                    sc.setWindowRect(sc.getWindowLeft(), sc.getWindowTop(), sc.getWindowRight(), sc.getWindowBottom());
                }
                if (adp != null && adp.getLeftBound() <= adp.getRightBound()
                        && adp.getTopBound() <= adp.getBottomBound()) {
                    if (!hasAnchor) {
                        col = adp.getLeftBound();
                        row = adp.getTopBound();
                        ox = 0;
                        oy = 0;
                    } else {
                        col = Math.max(adp.getLeftBound(), Math.min(col, adp.getRightBound()));
                        row = Math.max(adp.getTopBound(), Math.min(row, adp.getBottomBound()));
                        if (fp != null) {
                            if (fp.hasScrollCols() && col < fp.getFirstScrollCol()) {
                                col = fp.getFirstScrollCol();
                                ox = 0;
                            }
                            if (fp.hasScrollRows() && row < fp.getFirstScrollRow()) {
                                row = fp.getFirstScrollRow();
                                oy = 0;
                            }
                        }
                    }
                    sc.seek(col, row, ox, oy);
                }
                return;
            }

            // 启动！
            visitedIds.clear();
            remColSet.clear();
            remRowSet.clear();
            remCols.clear();
            remRows.clear();
            winCount = 0;
            addWindow(sc.getRefreshLeft(), sc.getRefreshTop(), sc.getRefreshRight(), sc.getRefreshBottom());
            if (fp != null) {
                LayoutModel m = fp.getFirstLayoutModel();
                if (!m.isEmpty()) addWindow(m.colStart, m.rowStart, m.colEnd, m.rowEnd);
                m = fp.getTopLayoutModel();
                if (!m.isEmpty()) addWindow(m.colStart, m.rowStart, m.colEnd, m.rowEnd);
                m = fp.getLeftLayoutModel();
                if (!m.isEmpty()) addWindow(m.colStart, m.rowStart, m.colEnd, m.rowEnd);
            }
            while (!queue.isEmpty()) {
                Req req = queue.removeFirst();
                for (int i = 0; i < winCount; i++) {
                    int l, t, r, b;
                    if (req.kind == KIND_COL) {
                        l = r = req.l;
                        t = winT[i];
                        b = winB[i];
                    } else if (req.kind == KIND_ROW) {
                        t = b = req.t;
                        l = winL[i];
                        r = winR[i];
                    } else {
                        l = req.l;
                        r = req.r;
                        t = req.t;
                        b = req.b;
                    }
                    l = Math.max(l, winL[i]);
                    r = Math.min(r, winR[i]);
                    t = Math.max(t, winT[i]);
                    b = Math.min(b, winB[i]);
                    if (l <= r && t <= b) {
                        int c = l;
                        while (true) {
                            int y = t;
                            while (true) {
                                hm.updateHolder(c, y, visitedIds);
                                if (remColSet.add(c)) remCols.add(c);
                                if (remRowSet.add(y)) remRows.add(y);
                                if (y == b) break;
                                y++;
                            }
                            if (c == r) break;
                            c++;
                        }
                    }
                }
                // 处理完毕后再归还池，防止处理途中回调入队复用到正在读取的 req
                recycleReq(req);
            }

            if (mm != null) {
                for (int i = 0, n = remCols.size(); i < n; i++) mm.remeasureCol(remCols.get(i));
                for (int i = 0, n = remRows.size(); i < n; i++) mm.remeasureRow(remRows.get(i));
                mm.unstageAll();
            }

            LayoutModel model = le.getLayoutModel();
            boolean hasFreeze = fp != null && (fp.getFreezeCols() > 0 || fp.getFreezeRows() > 0);
            if (hasFreeze) {
                sc.snap();
            } else if (adp != null && adp.getLeftBound() <= adp.getRightBound()
                && adp.getTopBound() <= adp.getBottomBound()
                && (model.colStart < adp.getLeftBound() || model.colEnd > adp.getRightBound()
                || model.rowStart < adp.getTopBound() || model.rowEnd > adp.getBottomBound())) {
                sc.snap(); // 布局模型状态不正常，直接吸附
            }
        } finally {
            visitedIds.clear();
            remColSet.clear();
            remRowSet.clear();
            remCols.clear();
            remRows.clear();
            winCount = 0;
            if (scope != null) scope.exit();
            flushing = false;
            if (!queue.isEmpty()) {
                // 理论上不太可能，保个底
                Viewport vp = getService(Viewport.KEY);
                if (vp != null) vp.refresh();
            }
        }
    }

    @Override
    public void clear() {
        clearQueue();
        visitedIds.clear();
        remColSet.clear();
        remRowSet.clear();
        remCols.clear();
        remRows.clear();
        winCount = 0;
        boundsAdapter = null;
        boundsKnown = false;
        boundsInvalidated = false;
    }

    private void addWindow(int left, int top, int right, int bottom) {
        if (left > right || top > bottom || winCount >= winL.length) return;
        winL[winCount] = left;
        winT[winCount] = top;
        winR[winCount] = right;
        winB[winCount] = bottom;
        winCount++;
    }

}
