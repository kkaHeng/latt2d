package com.ahheng.latt2d.service.impl;

import com.ahheng.latt2d.LayoutModel;
import com.ahheng.latt2d.service.FreezePanes;
import com.ahheng.latt2d.service.HolderManager;
import com.ahheng.latt2d.service.LayoutEngine;
import com.ahheng.latt2d.service.LayoutScope;
import com.ahheng.latt2d.service.MeasureManager;
import com.ahheng.latt2d.service.MergeManager;
import com.ahheng.latt2d.service.Scheduler;
import com.ahheng.latt2d.service.SizeManager;
import com.ahheng.latt2d.service.UpdateService;
import com.ahheng.latt2d.service.UserInputHandler;
import com.ahheng.latt2d.service.impl.holder.BaseLattAdapter;
import com.ahheng.latt2d.util.RangeUtils;

// 冻结窗格
public class LattFreezePanes extends BaseService implements FreezePanes {

    private LattLayoutEngine firstEngine; // 左上角固定视窗
    private LattLayoutEngine topEngine; // 顶部横向滚动视窗
    private LattLayoutEngine leftEngine; // 左边纵向滚动视窗

    private int freezeCols; // 冻结列数
    private int freezeRows; // 冻结行数

    private int windowWidth; // 内容区宽度
    private int windowHeight; // 内容区高度

    private boolean cornerDirty = true; // 左上角窗格是否需要重新定位
    private int cornerColStart; // 上次左上角列起点
    private int cornerColEnd; // 上次左上角列终点
    private int cornerRowStart; // 上次左上角行起点
    private int cornerRowEnd; // 上次左上角行终点
    private int cornerWidth; // 上次左上角宽度
    private int cornerHeight; // 上次左上角高度

    private LattLayoutEngine.PlatformInterface p = new LattLayoutEngine.PlatformInterface() {
        @Override
        public void loadCol(int col, int rowStart, int rowEnd) {
            MeasureManager mm = getService(MeasureManager.KEY);
            if (mm != null) mm.measureCol(col, rowStart, rowEnd);
        }

        @Override
        public void loadRow(int row, int colStart, int colEnd) {
            MeasureManager mm = getService(MeasureManager.KEY);
            if (mm != null) mm.measureRow(row, colStart, colEnd);
        }

        @Override
        public void enter(int col, int row) {
            HolderManager hm = getService(HolderManager.KEY);
            if (hm != null) hm.enterSecondary(col, row);
        }

        @Override
        public void exit(int col, int row) {
            HolderManager hm = getService(HolderManager.KEY);
            if (hm != null) hm.exitSecondary(col, row);
        }

        @Override
        public int getColWidth(int col) {
            SizeManager sm = getService(SizeManager.KEY);
            return sm != null ? sm.getColWidth(col) : 0;
        }

        @Override
        public int getRowHeight(int row) {
            SizeManager sm = getService(SizeManager.KEY);
            return sm != null ? sm.getRowHeight(row) : 0;
        }

        @Override
        public void onPreDiff(int colStart, int rowStart, int colEnd, int rowEnd) {
            HolderManager hm = getService(HolderManager.KEY);
            if (hm != null) hm.setTargetWindow(colStart, rowStart, colEnd, rowEnd);
        }

        @Override
        public void onPostDiff(LayoutModel model) {
            MeasureManager mm = getService(MeasureManager.KEY);
            if (mm != null) mm.unstageAll();
        }
    };

    public LattFreezePanes() {
        firstEngine = new LattLayoutEngine(new Boundary(true, true), p);
        topEngine = new LattLayoutEngine(new Boundary(false, true), p);
        leftEngine = new LattLayoutEngine(new Boundary(true, false), p);
    }

    @Override
    public void sync(float dx, float dy) {
        topEngine.sync(dx, 0);
        leftEngine.sync(0, dy);
        syncCorner();
    }

    @Override
    public void seek(int col, int row, float ofx, float ofy) {
        BaseLattAdapter adp = adapter();
        if (adp != null && hasData(adp)) {
            if (hasFrozenRows() && hasScrollCols()) {
                int targetCol = clamp(col, getFirstScrollCol(), adp.getRightBound());
                topEngine.seek(targetCol, adp.getTopBound(), ofx, 0);
            }
            if (hasFrozenCols() && hasScrollRows()) {
                int targetRow = clamp(row, getFirstScrollRow(), adp.getBottomBound());
                leftEngine.seek(adp.getLeftBound(), targetRow, 0, ofy);
            }
        }
        syncCorner();
    }

    @Override
    public void setFreezeRows(int count) {
        applyFreeze(freezeCols, count);
    }

    @Override
    public void setFreezeCols(int count) {
        applyFreeze(count, freezeRows);
    }

    private void applyFreeze(int cols, int rows) {
        if (cols < 0 || rows < 0) {
            throw new IllegalArgumentException("冻结数量不能小于 0: " + cols + ", " + rows);
        }
        if (cols == freezeCols && rows == freezeRows) return;
        LayoutScope scope = getService(LayoutScope.KEY);
        if (scope != null && !scope.isIdle()) {
            throw new IllegalStateException("不能在布局过程中修改冻结窗格");
        }
        MergeManager mm = getService(MergeManager.KEY);
        if (mm != null && mm.hasCrossingFreeze(cols, rows)) {
            throw new IllegalStateException("存在跨越冻结线的合并块，无法修改冻结窗格");
        }
        freezeCols = cols;
        freezeRows = rows;
        cornerDirty = true;
        UserInputHandler uih = getService(UserInputHandler.KEY);
        if (uih != null) uih.cancel();
        UpdateService us = getService(UpdateService.KEY);
        if (us != null) us.updateAll();
    }

    @Override
    public int getFreezeRows() {
        return freezeRows;
    }

    @Override
    public int getFreezeCols() {
        return freezeCols;
    }

    @Override
    public int getFreezeWidth() {
        BaseLattAdapter adp = adapter();
        if (!hasData(adp) || !hasFrozenCols() || windowWidth <= 0) return 0;
        SizeManager sm = getService(SizeManager.KEY);
        if (sm == null) return 0;
        int col = adp.getLeftBound();
        int right = adp.getRightBound();
        int count = freezeCols;
        int width = 0;
        while (count > 0) {
            int w = sm.getColWidth(col);
            if (w >= windowWidth - width) {
                width = windowWidth;
                break;
            }
            width += w;
            count--;
            if (col == right) break;
            col++;
        }
        return width;
    }

    @Override
    public int getFreezeHeight() {
        BaseLattAdapter adp = adapter();
        if (!hasData(adp) || !hasFrozenRows() || windowHeight <= 0) return 0;
        SizeManager sm = getService(SizeManager.KEY);
        if (sm == null) return 0;
        int row = adp.getTopBound();
        int bottom = adp.getBottomBound();
        int count = freezeRows;
        int height = 0;
        while (count > 0) {
            int h = sm.getRowHeight(row);
            if (h >= windowHeight - height) {
                height = windowHeight;
                break;
            }
            height += h;
            count--;
            if (row == bottom) break;
            row++;
        }
        return height;
    }

    @Override
    public void setWindowSize(int width, int height) {
        windowWidth = Math.max(0, width);
        windowHeight = Math.max(0, height);
        BaseLattAdapter adp = adapter();
        boolean data = hasData(adp);
        boolean fcols = data && hasFrozenCols();
        boolean frows = data && hasFrozenRows();
        boolean scols = data && hasScrollCols();
        boolean srows = data && hasScrollRows();
        int fw = getFreezeWidth();
        int fh = getFreezeHeight();
        int fwv = fcols ? Math.min(fw, windowWidth) : 0;
        int fhv = frows ? Math.min(fh, windowHeight) : 0;
        int bodyW = scols ? Math.max(0, windowWidth - fw) : 0;
        int bodyH = srows ? Math.max(0, windowHeight - fh) : 0;

        firstEngine.setWindowWidth(fcols && frows ? fwv : 0);
        firstEngine.setWindowHeight(fcols && frows ? fhv : 0);
        topEngine.setWindowWidth(frows && scols ? bodyW : 0);
        topEngine.setWindowHeight(frows ? fhv : 0);
        leftEngine.setWindowWidth(fcols ? fwv : 0);
        leftEngine.setWindowHeight(fcols && srows ? bodyH : 0);

        int ccs = getFrozenColStart();
        int cce = getFrozenColEnd();
        int crs = getFrozenRowStart();
        int cre = getFrozenRowEnd();
        int cw = fcols && frows ? fwv : 0;
        int ch = fcols && frows ? fhv : 0;
        if (ccs != cornerColStart || cce != cornerColEnd
                || crs != cornerRowStart || cre != cornerRowEnd
                || cw != cornerWidth || ch != cornerHeight) {
            cornerDirty = true;
            cornerColStart = ccs;
            cornerColEnd = cce;
            cornerRowStart = crs;
            cornerRowEnd = cre;
            cornerWidth = cw;
            cornerHeight = ch;
        }
    }

    @Override
    public int getPane(int col, int row) {
        BaseLattAdapter adp = adapter();
        if (!hasData(adp)) return PANE_MAIN;
        boolean frozenCol = freezeCols > 0 && col <= getFrozenColEnd();
        boolean frozenRow = freezeRows > 0 && row <= getFrozenRowEnd();
        if (frozenCol) return frozenRow ? PANE_FIRST : PANE_LEFT;
        return frozenRow ? PANE_TOP : PANE_MAIN;
    }

    @Override
    public LayoutModel getFirstLayoutModel() {
        return firstEngine.getLayoutModel();
    }

    @Override
    public LayoutModel getTopLayoutModel() {
        return topEngine.getLayoutModel();
    }

    @Override
    public LayoutModel getLeftLayoutModel() {
        return leftEngine.getLayoutModel();
    }

    @Override
    public int getFrozenColStart() {
        BaseLattAdapter adp = adapter();
        return hasData(adp) && hasFrozenCols() ? adp.getLeftBound() : 0;
    }

    @Override
    public int getFrozenColEnd() {
        BaseLattAdapter adp = adapter();
        if (!hasData(adp) || !hasFrozenCols()) return -1;
        return RangeUtils.expand(adp.getLeftBound(), freezeCols - 1, adp.getRightBound(), 1);
    }

    @Override
    public int getFrozenRowStart() {
        BaseLattAdapter adp = adapter();
        return hasData(adp) && hasFrozenRows() ? adp.getTopBound() : 0;
    }

    @Override
    public int getFrozenRowEnd() {
        BaseLattAdapter adp = adapter();
        if (!hasData(adp) || !hasFrozenRows()) return -1;
        return RangeUtils.expand(adp.getTopBound(), freezeRows - 1, adp.getBottomBound(), 1);
    }

    @Override
    public boolean hasVisibleFrozenCols() {
        BaseLattAdapter adp = adapter();
        return hasData(adp) && freezeCols > 0 && windowWidth > 0 && getService(SizeManager.KEY) != null;
    }

    @Override
    public boolean hasVisibleFrozenRows() {
        BaseLattAdapter adp = adapter();
        return hasData(adp) && freezeRows > 0 && windowHeight > 0 && getService(SizeManager.KEY) != null;
    }

    @Override
    public int getVisibleFrozenColEnd() {
        if (!hasVisibleFrozenCols()) return -1;
        BaseLattAdapter adp = adapter();
        SizeManager sm = getService(SizeManager.KEY);
        int col = adp.getLeftBound();
        int right = adp.getRightBound();
        int count = freezeCols;
        int width = 0;
        int last = col;
        while (count > 0 && width < windowWidth) {
            last = col;
            int w = sm.getColWidth(col);
            if (w >= windowWidth - width) {
                width = windowWidth;
            } else {
                width += w;
            }
            count--;
            if (col == right) break;
            col++;
        }
        return last;
    }

    @Override
    public int getVisibleFrozenRowEnd() {
        if (!hasVisibleFrozenRows()) return -1;
        BaseLattAdapter adp = adapter();
        SizeManager sm = getService(SizeManager.KEY);
        int row = adp.getTopBound();
        int bottom = adp.getBottomBound();
        int count = freezeRows;
        int height = 0;
        int last = row;
        while (count > 0 && height < windowHeight) {
            last = row;
            int h = sm.getRowHeight(row);
            if (h >= windowHeight - height) {
                height = windowHeight;
            } else {
                height += h;
            }
            count--;
            if (row == bottom) break;
            row++;
        }
        return last;
    }

    @Override
    public boolean hasScrollCols() {
        BaseLattAdapter adp = adapter();
        if (!hasData(adp)) return false;
        if (freezeCols <= 0) return true;
        return getFrozenColEnd() < adp.getRightBound();
    }

    @Override
    public boolean hasScrollRows() {
        BaseLattAdapter adp = adapter();
        if (!hasData(adp)) return false;
        if (freezeRows <= 0) return true;
        return getFrozenRowEnd() < adp.getBottomBound();
    }

    @Override
    public int getFirstScrollCol() {
        BaseLattAdapter adp = adapter();
        if (!hasData(adp)) return 0;
        if (freezeCols <= 0) return adp.getLeftBound();
        int end = getFrozenColEnd();
        return end < adp.getRightBound() ? end + 1 : adp.getRightBound();
    }

    @Override
    public int getFirstScrollRow() {
        BaseLattAdapter adp = adapter();
        if (!hasData(adp)) return 0;
        if (freezeRows <= 0) return adp.getTopBound();
        int end = getFrozenRowEnd();
        return end < adp.getBottomBound() ? end + 1 : adp.getBottomBound();
    }

    @Override
    public void setMeasureMode(int mode) {
        firstEngine.setMeasureMode(mode);
        topEngine.setMeasureMode(mode);
        leftEngine.setMeasureMode(mode);
    }

    @Override
    public void measureFrozenTracks() {
        BaseLattAdapter adp = adapter();
        if (!hasData(adp)) return;
        MeasureManager mm = getService(MeasureManager.KEY);
        SizeManager sm = getService(SizeManager.KEY);
        if (mm == null || sm == null) return;
        LayoutEngine le = getService(LayoutEngine.KEY);
        LayoutModel main = le != null ? le.getLayoutModel() : null;
        boolean hasMain = main != null && !main.isEmpty() && le.getWindowWidth() > 0 && le.getWindowHeight() > 0;
        int mode = le != null ? le.getMeasureMode() : LayoutEngine.MEASURE_MODE_NONE;
        int fcs = getFrozenColStart();
        int fce = getFrozenColEnd();
        int frs = getFrozenRowStart();
        int fre = getFrozenRowEnd();
        boolean visibleCols = hasVisibleFrozenCols();
        boolean visibleRows = hasVisibleFrozenRows();
        int visibleColEnd = visibleCols ? getVisibleFrozenColEnd() : -1;
        int visibleRowEnd = visibleRows ? getVisibleFrozenRowEnd() : -1;
        if (mode == LayoutEngine.MEASURE_MODE_WIDTH && fcs <= fce) {
            int visible = 0;
            for (int col = fcs; ; col++) {
                if (hasMain) mm.measureCol(col, main.rowStart, main.rowEnd);
                if (visibleRows) mm.measureCol(col, frs, visibleRowEnd);
                int w = sm.getColWidth(col);
                if (w >= windowWidth - visible) {
                    visible = windowWidth;
                } else {
                    visible += w;
                }
                if (col == fce || visible >= windowWidth) break;
            }
        }
        if (mode == LayoutEngine.MEASURE_MODE_HEIGHT && frs <= fre) {
            int visible = 0;
            for (int row = frs; ; row++) {
                if (hasMain) mm.measureRow(row, main.colStart, main.colEnd);
                if (visibleCols) mm.measureRow(row, fcs, visibleColEnd);
                int h = sm.getRowHeight(row);
                if (h >= windowHeight - visible) {
                    visible = windowHeight;
                } else {
                    visible += h;
                }
                if (row == fre || visible >= windowHeight) break;
            }
        }
    }

    @Override
    public void updateWidth(int col, int oldWidth, int newWidth, int gravity) {
        if (oldWidth == newWidth) return;
        BaseLattAdapter adp = adapter();
        if (!hasData(adp)) return;
        if (isFrozenCol(col)) {
            firstEngine.updateWidth(col, oldWidth, newWidth, gravity);
            leftEngine.updateWidth(col, oldWidth, newWidth, gravity);
            syncWindow();
        } else {
            topEngine.updateWidth(col, oldWidth, newWidth, gravity);
        }
    }

    @Override
    public void updateHeight(int row, int oldHeight, int newHeight, int gravity) {
        if (oldHeight == newHeight) return;
        BaseLattAdapter adp = adapter();
        if (!hasData(adp)) return;
        if (isFrozenRow(row)) {
            firstEngine.updateHeight(row, oldHeight, newHeight, gravity);
            topEngine.updateHeight(row, oldHeight, newHeight, gravity);
            syncWindow();
        } else {
            leftEngine.updateHeight(row, oldHeight, newHeight, gravity);
        }
    }

    private void syncWindow() {
        if (windowWidth <= 0 || windowHeight <= 0) return;
        Scheduler sc = getService(Scheduler.KEY);
        if (sc != null) {
            sc.setWindowRect(sc.getWindowLeft(), sc.getWindowTop(), sc.getWindowRight(), sc.getWindowBottom());
        }
    }

    @Override
    public void reset() {
        firstEngine.reset();
        topEngine.reset();
        leftEngine.reset();
        cornerDirty = true;
    }

    @Override
    public boolean crosses(int colStart, int rowStart, int colEnd, int rowEnd, int freezeCols, int freezeRows) {
        BaseLattAdapter adp = adapter();
        if (!hasData(adp)) return false;
        if (freezeCols > 0) {
            int end = RangeUtils.expand(adp.getLeftBound(), freezeCols - 1, adp.getRightBound(), 1);
            if (colStart <= end && colEnd > end) return true;
        }
        if (freezeRows > 0) {
            int end = RangeUtils.expand(adp.getTopBound(), freezeRows - 1, adp.getBottomBound(), 1);
            if (rowStart <= end && rowEnd > end) return true;
        }
        return false;
    }

    @Override
    public void clear() {
        applyFreeze(0, 0);
    }

    private void syncCorner() {
        BaseLattAdapter adp = adapter();
        if (!hasData(adp) || !hasFrozenCols() || !hasFrozenRows()) return;
        if (firstEngine.getWindowWidth() <= 0 || firstEngine.getWindowHeight() <= 0) return;
        if (!cornerDirty && !firstEngine.getLayoutModel().isEmpty()) return;
        firstEngine.seek(adp.getLeftBound(), adp.getTopBound(), 0, 0);
        cornerDirty = false;
    }

    private boolean isFrozenCol(int col) {
        BaseLattAdapter adp = adapter();
        if (!hasData(adp) || !hasFrozenCols()) return false;
        return col >= adp.getLeftBound() && col <= getFrozenColEnd();
    }

    private boolean isFrozenRow(int row) {
        BaseLattAdapter adp = adapter();
        if (!hasData(adp) || !hasFrozenRows()) return false;
        return row >= adp.getTopBound() && row <= getFrozenRowEnd();
    }

    private BaseLattAdapter adapter() {
        return getService(BaseLattAdapter.KEY);
    }

    private static boolean hasData(BaseLattAdapter adp) {
        return adp != null && adp.getLeftBound() <= adp.getRightBound()
                && adp.getTopBound() <= adp.getBottomBound();
    }

    private boolean hasFrozenCols() {
        BaseLattAdapter adp = adapter();
        return hasData(adp) && freezeCols > 0;
    }

    private boolean hasFrozenRows() {
        BaseLattAdapter adp = adapter();
        return hasData(adp) && freezeRows > 0;
    }

    private static int clamp(int value, int min, int max) {
        if (value < min) return min;
        if (value > max) return max;
        return value;
    }

    private class Boundary implements LattLayoutEngine.BoundaryInterface {

        final boolean frozenCols; // 使用冻结列
        final boolean frozenRows; // 使用冻结行

        Boundary(boolean cols, boolean rows) {
            frozenCols = cols;
            frozenRows = rows;
        }

        @Override
        public int getLeftBound() {
            BaseLattAdapter adp = adapter();
            if (!hasData(adp)) return 0;
            if (frozenCols) {
                return hasFrozenCols() ? adp.getLeftBound() : 0;
            }
            return hasScrollCols() ? getFirstScrollCol() : 0;
        }

        @Override
        public int getTopBound() {
            BaseLattAdapter adp = adapter();
            if (!hasData(adp)) return 0;
            if (frozenRows) {
                return hasFrozenRows() ? adp.getTopBound() : 0;
            }
            return hasScrollRows() ? getFirstScrollRow() : 0;
        }

        @Override
        public int getRightBound() {
            BaseLattAdapter adp = adapter();
            if (!hasData(adp)) return -1;
            if (frozenCols) {
                return hasFrozenCols() ? getFrozenColEnd() : -1;
            }
            return hasScrollCols() ? adp.getRightBound() : -1;
        }

        @Override
        public int getBottomBound() {
            BaseLattAdapter adp = adapter();
            if (!hasData(adp)) return -1;
            if (frozenRows) {
                return hasFrozenRows() ? getFrozenRowEnd() : -1;
            }
            return hasScrollRows() ? adp.getBottomBound() : -1;
        }

    }

}
