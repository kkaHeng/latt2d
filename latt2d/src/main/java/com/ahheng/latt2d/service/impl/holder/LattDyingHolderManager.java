/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d.service.impl.holder;

import com.ahheng.latt2d.map.longmap.LongObjHash;
import com.ahheng.latt2d.map.longmap.LongObjectMap;
import com.ahheng.latt2d.service.DyingHolderManager;
import com.ahheng.latt2d.service.FreezePanes;
import com.ahheng.latt2d.service.HolderManager;
import com.ahheng.latt2d.service.LayoutEngine;
import com.ahheng.latt2d.service.MergeManager;
import com.ahheng.latt2d.service.impl.BaseService;
import com.ahheng.latt2d.util.RangeUtils;

// 濒死区单元格管理器
public class LattDyingHolderManager extends BaseService implements DyingHolderManager {

    private boolean enabled = true;
    private LongObjectMap<BaseLattHolder> dyingHolders; // 濒死单元格(马上要呃啊~的)

    // 濒死区范围
    private int dyingColStart;
    private int dyingColEnd = -1;
    private int dyingRowStart;
    private int dyingRowEnd = -1;

    private int dyingExpand = 1; // 濒死区域扩展范围

    public LattDyingHolderManager() {
        dyingHolders = new LongObjHash<>();
    }

    @Override
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
        if (!enabled) {
            HolderManager hm = getService(HolderManager.KEY);
            if (hm != null) {
                for (LongObjectMap.Iterator<BaseLattHolder> it = dyingHolders.it(true); it.next(); ) {
                    hm.recycle(it.value());
                }
            }
            dyingHolders.clear();
        }
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }

    @Override
    public void setDyingExpand(int expand) {
        if (expand <= 0) return;
        dyingExpand = expand;
    }

    @Override
    public int getDyingExpand() {
        return dyingExpand;
    }

    @Override
    public void setDyingHolders(LongObjectMap<BaseLattHolder> map) {
        if (map == null) throw new IllegalArgumentException("濒死单元格表不能为空");
        if (map == dyingHolders) throw new IllegalStateException("不能重复设置濒死单元格表");
        map.clear();
        for (LongObjectMap.Iterator<BaseLattHolder> it = dyingHolders.it(); it.next(); ) {
            map.put(it.key(), it.value());
        }
        dyingHolders.clear();
        dyingHolders = map;
    }

    @Override
    public int getDyingCount() {
        return dyingHolders.size();
    }

    @Override
    public int getDyingLeft() {
        if (!enabled) return dyingColStart;
        BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
        FreezePanes fp = getService(FreezePanes.KEY);
        if (fp != null) {
            if (!fp.hasScrollCols()) return dyingColStart;
            return RangeUtils.expand(dyingColStart, dyingExpand, fp.getFirstScrollCol(), -1);
        }
        return RangeUtils.expand(dyingColStart, dyingExpand, adp != null ? adp.getLeftBound() : 0, -1);
    }

    @Override
    public int getDyingTop() {
        if (!enabled) return dyingRowStart;
        BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
        FreezePanes fp = getService(FreezePanes.KEY);
        if (fp != null) {
            if (!fp.hasScrollRows()) return dyingRowStart;
            return RangeUtils.expand(dyingRowStart, dyingExpand, fp.getFirstScrollRow(), -1);
        }
        return RangeUtils.expand(dyingRowStart, dyingExpand, adp != null ? adp.getTopBound() : 0, -1);
    }

    @Override
    public int getDyingRight() {
        if (!enabled) return dyingColEnd;
        BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
        FreezePanes fp = getService(FreezePanes.KEY);
        if (fp != null && !fp.hasScrollCols()) return dyingColEnd;
        return RangeUtils.expand(dyingColEnd, dyingExpand, adp != null ? adp.getRightBound() : -1, 1);
    }

    @Override
    public int getDyingBottom() {
        if (!enabled) return dyingRowEnd;
        BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
        FreezePanes fp = getService(FreezePanes.KEY);
        if (fp != null && !fp.hasScrollRows()) return dyingRowEnd;
        return RangeUtils.expand(dyingRowEnd, dyingExpand, adp != null ? adp.getBottomBound() : -1, 1);
    }

    @Override
    public void clip(int colStart, int rowStart, int colEnd, int rowEnd) {
        if (dyingColStart == colStart && dyingColEnd == colEnd
                && dyingRowStart == rowStart && dyingRowEnd == rowEnd) {
            return; // 视窗没变，直接当看不见
        }
        // 记录一下视窗(濒死区基准参考)
        dyingColStart = colStart;
        dyingColEnd = colEnd;
        dyingRowStart = rowStart;
        dyingRowEnd = rowEnd;

        HolderManager hm = getService(HolderManager.KEY);
        if (hm == null) return;
        MergeManager mm = getService(MergeManager.KEY);

        // 这才是真正的濒死区
        int left = getDyingLeft();
        int top = getDyingTop();
        int right = getDyingRight();
        int bottom = getDyingBottom();
        for (LongObjectMap.Iterator<BaseLattHolder> it = dyingHolders.it(true); it.next(); ) {
            long id = it.key();
            boolean outside;
            if (mm != null) {
                // 合并块按完整矩形判断，避免主格点远在外围但块边缘仍贴近视窗时被误清
                outside = !mm.intersectsMerge(id, left, top, right, bottom);
            } else {
                int col = LayoutEngine.col(id);
                int row = LayoutEngine.row(id);
                outside = col < left || col > right || row < top || row > bottom;
            }
            if (outside) {
                // 直接 呃啊~
                BaseLattHolder holder = it.value();
                it.remove();
                hm.recycle(holder);
            }
        }
    }

    @Override
    public void push(BaseLattHolder holder) {
        dyingHolders.put(LayoutEngine.toId(holder.col, holder.row), holder);
    }

    @Override
    public BaseLattHolder pull(long id) {
        return dyingHolders.remove(id);
    }

    @Override
    public BaseLattHolder peek(long id) {
        return dyingHolders.get(id);
    }

    @Override
    public boolean has(long id) {
        return enabled && dyingHolders.size() > 0 && dyingHolders.has(id);
    }

    @Override
    public void clear() {
        HolderManager hm = getService(HolderManager.KEY);
        if (hm != null) {
            for (LongObjectMap.Iterator<BaseLattHolder> it = dyingHolders.it(); it.next();) {
                hm.recycle(it.value());
            }
        }
        dyingHolders.clear();
        dyingColStart =
        dyingRowStart = 0;
        dyingColEnd =
        dyingRowEnd = -1;
    }

}
