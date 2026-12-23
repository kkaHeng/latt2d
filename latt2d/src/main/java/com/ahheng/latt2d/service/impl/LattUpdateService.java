/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d.service.impl;

import com.ahheng.latt2d.LayoutModel;
import com.ahheng.latt2d.map.longmap.LongHashSet;
import com.ahheng.latt2d.map.longmap.LongSet;
import com.ahheng.latt2d.service.HolderManager;
import com.ahheng.latt2d.service.LayoutEngine;
import com.ahheng.latt2d.service.LayoutScope;
import com.ahheng.latt2d.service.MeasureManager;
import com.ahheng.latt2d.service.MergeManager;
import com.ahheng.latt2d.service.MergeRect;
import com.ahheng.latt2d.service.Scheduler;
import com.ahheng.latt2d.service.UpdateService;
import com.ahheng.latt2d.service.impl.holder.BaseLattAdapter;

import java.util.ArrayDeque;
import java.util.ArrayList;

// 数据更新服务实现
// 入队端只保留全量独占，不做任何局部裁剪判断；消费端用 LongSet 记录已处理坐标(主格与虚格坐标全记)做去重
public class LattUpdateService extends BaseService implements UpdateService {

    private static final int KIND_RECT = 0; // 矩形/单格
    private static final int KIND_COL = 1;  // 整列
    private static final int KIND_ROW = 2;  // 整行
    private static final int KIND_ALL = 3;  // 全量刷新

    private static class Req {
        final int kind;
        final int l, t, r, b;

        Req(int kind, int l, int t, int r, int b) {
            this.kind = kind;
            this.l = l; this.t = t; this.r = r; this.b = b;
        }
    }

    private final ArrayDeque<Req> queue = new ArrayDeque<>(); // 待消费请求队列(只进不裁)
    private final LongSet visitedIds = new LongHashSet(); // 消费模型:本批已成功访问/处理过的坐标ID(含主格与虚格)，消费完清空复用
    private Runnable layoutRequester;
    private boolean flushing;

    @Override
    public void update(int col, int row) {
        enqueue(new Req(KIND_RECT, col, row, col, row));
    }

    @Override
    public void updateRange(int colStart, int rowStart, int colEnd, int rowEnd) {
        if (colStart > colEnd || rowStart > rowEnd) return;
        enqueue(new Req(KIND_RECT, colStart, rowStart, colEnd, rowEnd));
    }

    @Override
    public void updateCol(int col) {
        enqueue(new Req(KIND_COL, col, 0, col, 0));
    }

    @Override
    public void updateRow(int row) {
        enqueue(new Req(KIND_ROW, 0, row, 0, row));
    }

    @Override
    public void updateAll() {
        enqueue(new Req(KIND_ALL, 0, 0, 0, 0));
    }

    // 入队不做局部判断：全量清空旧队独占；队列有全量时后续局部拒绝；其余一律直接入队
    private void enqueue(Req req) {
        if (req.kind == KIND_ALL) {
            queue.clear();
            queue.addLast(req);
            scheduleLayout();
            return;
        }
        if (!queue.isEmpty()) {
            Req headOrOnly = queue.peekFirst();
            if (headOrOnly.kind == KIND_ALL || queue.peekLast().kind == KIND_ALL) return;
        }
        queue.addLast(req);
        scheduleLayout();
    }

    @Override
    public boolean hasPending() {
        return !queue.isEmpty();
    }

    @Override
    public void setLayoutRequester(Runnable requester) {
        layoutRequester = requester;
    }

    // 只有非消费状态(队列正常接收阶段)才请求布局；消费途中入队的请求等本轮消费结束后统一处理
    private void scheduleLayout() {
        if (!flushing && layoutRequester != null) layoutRequester.run();
    }

    @Override
    public void flush() {
        if (queue.isEmpty() || flushing) return;
        flushing = true;
        LayoutScope scope = getService(LayoutScope.KEY);
        if (scope != null) scope.enter("update.flush");
        try {
            HolderManager hm = getService(HolderManager.KEY);
            MeasureManager mm = getService(MeasureManager.KEY);
            Scheduler sc = getService(Scheduler.KEY);
            LayoutEngine le = getService(LayoutEngine.KEY);
            BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
            if (hm == null || le == null || sc == null) {
                queue.clear();
                visitedIds.clear();
                return;
            }

            // 全量代表最新数据，执行一次全量并清空其之前未消费的局部请求
            boolean hasAll = false;
            for (Req r : queue) {
                if (r.kind == KIND_ALL) { hasAll = true; break; }
            }
            if (hasAll) {
                queue.clear();
                visitedIds.clear();
                LayoutModel model = le.getLayoutModel();
                boolean hasAnchor = !model.isEmpty();
                int col = model.colStart, row = model.rowStart;
                float ox = model.offsetX, oy = model.offsetY;
                hm.recycleData();
                if (mm != null) mm.clear();
                le.reset();
                if (hasAnchor) {
                    if (adp != null && adp.getLeftBound() <= adp.getRightBound() && adp.getTopBound() <= adp.getBottomBound()) {
                        col = Math.max(adp.getLeftBound(), Math.min(col, adp.getRightBound()));
                        row = Math.max(adp.getTopBound(), Math.min(row, adp.getBottomBound()));
                    }
                    sc.seek(col, row, ox, oy);
                } else if (adp != null && adp.getLeftBound() <= adp.getRightBound()
                        && adp.getTopBound() <= adp.getBottomBound()) {
                    sc.seek(adp.getLeftBound(), adp.getTopBound(), 0, 0);
                }
                return;
            }

            // 本批快照出队消费：外层只按刷新范围裁剪并逐个坐标调用底层更新，查重全部在 rebuild/rebind 内部完成
            ArrayDeque<Req> batch = new ArrayDeque<>();
            while (!queue.isEmpty()) batch.addLast(queue.pollFirst());
            visitedIds.clear();
            int rLeft = sc.getRefreshLeft(), rRight = sc.getRefreshRight();
            int rTop = sc.getRefreshTop(), rBottom = sc.getRefreshBottom();
            LongSet remColSet = new LongHashSet();
            LongSet remRowSet = new LongHashSet();
            ArrayList<Integer> remCols = new ArrayList<>();
            ArrayList<Integer> remRows = new ArrayList<>();

            for (Req req : batch) {
                int l, t, rr, b;
                if (req.kind == KIND_COL) {
                    l = rr = req.l; t = rTop; b = rBottom;
                } else if (req.kind == KIND_ROW) {
                    t = b = req.t; l = rLeft; rr = rRight;
                } else {
                    l = req.l; rr = req.r; t = req.t; b = req.b;
                }
                l = Math.max(l, rLeft); rr = Math.min(rr, rRight);
                t = Math.max(t, rTop); b = Math.min(b, rBottom);
                if (l > rr || t > b) continue;

                int c = l;
                while (true) {
                    int y = t;
                    while (true) {
                        hm.updateCell(c, y, visitedIds); // 内部 rebuild/rebind 先查 visitedIds，重复直接跳过
                        if (remColSet.add(c)) remCols.add(c);
                        if (remRowSet.add(y)) remRows.add(y);
                        if (y == b) break;
                        y++;
                    }
                    if (c == rr) break;
                    c++;
                }
            }

            if (mm != null) {
                for (int i = 0; i < remCols.size(); i++) mm.remeasureCol(remCols.get(i));
                for (int i = 0; i < remRows.size(); i++) mm.remeasureRow(remRows.get(i));
                mm.unstageAll();
            }

            LayoutModel model = le.getLayoutModel();
            if (adp != null && adp.getLeftBound() <= adp.getRightBound()
                    && adp.getTopBound() <= adp.getBottomBound()
                    && (model.colStart < adp.getLeftBound() || model.colEnd > adp.getRightBound()
                        || model.rowStart < adp.getTopBound() || model.rowEnd > adp.getBottomBound())) {
                sc.snap();
            }
        } finally {
            visitedIds.clear();
            if (scope != null) scope.exit();
            flushing = false;
            // 消费期间新攒入队的请求统一在此请求一次下一次布局
            if (!queue.isEmpty() && layoutRequester != null) layoutRequester.run();
        }
    }

    @Override
    public void discardPending() {
        queue.clear();
        visitedIds.clear();
    }

}
