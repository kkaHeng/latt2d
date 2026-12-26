package com.ahheng.latt2d.demo.grid.excel;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.Choreographer;
import android.view.MotionEvent;
import android.view.View;

import com.ahheng.latt2d.demo.mod.android.MResMod;
import com.ahheng.latt2d.demo.mod.android.UiMod;
import com.ahheng.latt2d.render.AndroidViewRenderer;
import com.ahheng.latt2d.render.layout.LattLayout;

// 表格单元格选择器
public class ExcelSelector extends View implements MResMod, UiMod, Choreographer.FrameCallback {

    public final static int MODE_TEXT = 0; // 普通选择框
    public final static int MODE_NAV = 1; // 导航栏选择框
    public final static int SELECTION_NORMAL = 0; // 普通单元格选区
    public final static int SELECTION_ROW = 1; // 整行选区
    public final static int SELECTION_COLUMN = 2; // 整列选区

    private final static long JUMP_DURATION = 160_000_000L; // 跳转动画时长

    private final static int DRAG_NONE = 0; // 无拖动
    private final static int DRAG_START = 1; // 拖动选区起点
    private final static int DRAG_END = 2; // 拖动选区终点
    private final static int DRAG_COL_WIDTH = 3; // 拖动列宽
    private final static int DRAG_ROW_HEIGHT = 4; // 拖动行高

    private AndroidViewRenderer renderer;
    private Callback callback;

    private final Paint paint; // 画笔

    private int mode; // 当前选中模式
    private int selectionKind; // 选区类型
    private int colStart; // 当前选中起始列
    private int rowStart; // 当前选中起始行
    private int colEnd; // 当前选中结尾列
    private int rowEnd; // 当前选中结尾行

    private int buttonSize; // 按钮大小

    private int mainColor; // 主色调
    private int iconColor; // 图标颜色

    private int dragMode = DRAG_NONE; // 当前拖动类型
    private int dragAnchorCol; // 选区拖动锚点列
    private int dragAnchorRow; // 选区拖动锚点行
    private float dragX; // 拖动起点 X
    private float dragY; // 拖动起点 Y
    private int dragStartWidth; // 拖动前的列宽
    private int dragStartHeight; // 拖动前的行高

    private final RectF displayRect = new RectF(); // 当前显示的选区矩形
    private final RectF targetRect = new RectF(); // 选区目标矩形
    private final RectF jumpFrom = new RectF(); // 跳转动画起点
    private boolean rectReady; // 选区矩形是否已经初始化
    private boolean animating; // 是否正在播放帧动画
    private boolean jumpAnimating; // 是否处于跳转动画
    private long jumpStartTime; // 跳转动画起始帧时间
    private long lastFrameTime; // 上一帧时间

    public ExcelSelector(Context context) {
        super(context);
        paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor((mainColor = color(X_COLOR_PRIMARY)));
        paint.setStrokeWidth(dpToPx(1.5f));
        paint.setStrokeCap(Paint.Cap.SQUARE);
        buttonSize = dp2px(14);
        iconColor = color(M_COLOR_ON_PRIMARY);
    }

    @Override
    protected void onDetachedFromWindow() {
        stopAnimation();
        super.onDetachedFromWindow();
    }

    @Override
    public void doFrame(long frameTimeNanos) {
        if (!animating) {
            return;
        }
        if (!computeTargetRect(targetRect)) {
            animating = false;
            jumpAnimating = false;
            rectReady = false;
            return;
        }
        if (!isVisible(targetRect, colStart, rowStart)) {
            displayRect.set(targetRect);
            rectReady = true;
            animating = false;
            jumpAnimating = false;
            invalidate();
            return;
        }
        if (jumpAnimating) {
            if (jumpStartTime == 0) {
                jumpStartTime = frameTimeNanos;
            }
            var t = Math.min(1f, (frameTimeNanos - jumpStartTime) / (float) JUMP_DURATION);
            if (t >= 1f) {
                displayRect.set(targetRect);
                rectReady = true;
                animating = false;
                jumpAnimating = false;
                invalidate();
                return;
            }
            var e = 1f - (1f - t) * (1f - t);
            displayRect.set(
                jumpFrom.left + (targetRect.left - jumpFrom.left) * e,
                jumpFrom.top + (targetRect.top - jumpFrom.top) * e,
                jumpFrom.right + (targetRect.right - jumpFrom.right) * e,
                jumpFrom.bottom + (targetRect.bottom - jumpFrom.bottom) * e
            );
            rectReady = true;
            invalidate();
            Choreographer.getInstance().postFrameCallback(this);
            return;
        }
        var dt = lastFrameTime == 0 ? 1f / 60f : Math.min((frameTimeNanos - lastFrameTime) / 1_000_000_000f, 0.05f);
        lastFrameTime = frameTimeNanos;
        var k = 1f - (float) Math.exp(-22.0 * dt);
        var dl = targetRect.left - displayRect.left;
        var dtTop = targetRect.top - displayRect.top;
        var dr = targetRect.right - displayRect.right;
        var db = targetRect.bottom - displayRect.bottom;
        if (Math.abs(dl) < 0.5f && Math.abs(dtTop) < 0.5f && Math.abs(dr) < 0.5f && Math.abs(db) < 0.5f) {
            displayRect.set(targetRect);
            rectReady = true;
            animating = false;
            invalidate();
            return;
        }
        displayRect.left += dl * k;
        displayRect.top += dtTop * k;
        displayRect.right += dr * k;
        displayRect.bottom += db * k;
        rectReady = true;
        invalidate();
        Choreographer.getInstance().postFrameCallback(this);
    }

    private void ensureFrame() {
        Choreographer.getInstance().removeFrameCallback(this);
        Choreographer.getInstance().postFrameCallback(this);
    }

    private void stopAnimation() {
        animating = false;
        jumpAnimating = false;
        Choreographer.getInstance().removeFrameCallback(this);
    }

    private void startDamping() {
        if (!rectReady) {
            if (!computeTargetRect(targetRect)) {
                return;
            }
            displayRect.set(targetRect);
            rectReady = true;
        }
        if (!animating || jumpAnimating) {
            jumpAnimating = false;
            lastFrameTime = 0;
            animating = true;
            ensureFrame();
        }
    }

    private boolean computeTargetRect(RectF out) {
        if (renderer == null) {
            return false;
        }
        try {
            out.set(
                renderer.getColX(colStart),
                renderer.getRowY(rowStart),
                renderer.getColX(colEnd) + renderer.getColWidth(colEnd),
                renderer.getRowY(rowEnd) + renderer.getRowHeight(rowEnd)
            );
            return true;
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    private boolean isVisible(RectF rect, int col, int row) {
        if (renderer == null) {
            return false;
        }
        var clipLeft = col >= renderer.getFreezeCols() ? renderer.getFreezeWidth() : 0;
        var clipTop = row >= renderer.getFreezeRows() ? renderer.getFreezeHeight() : 0;
        return rect.right > clipLeft && rect.bottom > clipTop && rect.left < getWidth() && rect.top < getHeight();
    }

    private void drawClippedRect(Canvas canvas, float left, float top, float right, float bottom,
                                 float clipLeft, float clipTop, float clipRight, float clipBottom) {
        var l = Math.max(left, clipLeft);
        var t = Math.max(top, clipTop);
        var r = Math.min(right, clipRight);
        var b = Math.min(bottom, clipBottom);
        if (l >= r || t >= b) {
            return;
        }
        canvas.save();
        canvas.clipRect(clipLeft, clipTop, clipRight, clipBottom);
        canvas.drawRect(l, t, r, b, paint);
        canvas.restore();
    }

    private void drawHeaderTint(Canvas canvas) {
        if (colStart < 1 && rowStart < 1) {
            return;
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(isDarkMode() ? 0x14FFFFFF : 0x14000000);
        var freezeCols = renderer.getFreezeCols();
        var freezeRows = renderer.getFreezeRows();
        var freezeWidth = renderer.getFreezeWidth();
        var freezeHeight = renderer.getFreezeHeight();
        var width = getWidth();
        var height = getHeight();

        if (colStart >= 1 && selectionKind != SELECTION_ROW) {
            var y = renderer.getRowY(0);
            var bottom = y + renderer.getRowHeight(0);
            var frozenEnd = Math.min(colEnd, freezeCols - 1);
            if (colStart <= frozenEnd) {
                drawClippedRect(canvas,
                    renderer.getColX(colStart), y,
                    Math.min(renderer.getColX(frozenEnd) + renderer.getColWidth(frozenEnd), freezeWidth), bottom,
                    0, 0, freezeWidth, freezeHeight);
            }
            var scrollStart = Math.max(colStart, freezeCols);
            if (scrollStart <= colEnd) {
                drawClippedRect(canvas,
                    Math.max(renderer.getColX(scrollStart), freezeWidth), y,
                    renderer.getColX(colEnd) + renderer.getColWidth(colEnd), bottom,
                    freezeWidth, 0, width, freezeHeight);
            }
        }
        if (rowStart >= 1 && selectionKind != SELECTION_COLUMN) {
            var x = renderer.getColX(0);
            var right = x + renderer.getColWidth(0);
            var frozenEnd = Math.min(rowEnd, freezeRows - 1);
            if (rowStart <= frozenEnd) {
                drawClippedRect(canvas,
                    x, renderer.getRowY(rowStart),
                    right, Math.min(renderer.getRowY(frozenEnd) + renderer.getRowHeight(frozenEnd), freezeHeight),
                    0, 0, freezeWidth, freezeHeight);
            }
            var scrollStart = Math.max(rowStart, freezeRows);
            if (scrollStart <= rowEnd) {
                drawClippedRect(canvas,
                    x, Math.max(renderer.getRowY(scrollStart), freezeHeight),
                    right, renderer.getRowY(rowEnd) + renderer.getRowHeight(rowEnd),
                    0, freezeHeight, freezeWidth, height);
            }
        }
    }

    private void drawSelectionHorizontal(Canvas canvas, float left, float right, float y,
                                         boolean frozenCol, boolean frozenRow) {
        if (left >= right) {
            return;
        }
        var freezeWidth = renderer.getFreezeWidth();
        var freezeHeight = renderer.getFreezeHeight();
        canvas.save();
        canvas.clipRect(
            frozenCol ? 0 : freezeWidth,
            frozenRow ? 0 : freezeHeight,
            frozenCol ? freezeWidth : getWidth(),
            frozenRow ? freezeHeight : getHeight()
        );
        canvas.drawLine(left, y, right, y, paint);
        canvas.restore();
    }

    private void drawSelectionVertical(Canvas canvas, float x, float top, float bottom,
                                       boolean frozenCol, boolean frozenRow) {
        if (top >= bottom) {
            return;
        }
        var freezeWidth = renderer.getFreezeWidth();
        var freezeHeight = renderer.getFreezeHeight();
        canvas.save();
        canvas.clipRect(
            frozenCol ? 0 : freezeWidth,
            frozenRow ? 0 : freezeHeight,
            frozenCol ? freezeWidth : getWidth(),
            frozenRow ? freezeHeight : getHeight()
        );
        canvas.drawLine(x, top, x, bottom, paint);
        canvas.restore();
    }

    private void drawSelectionOutline(Canvas canvas, RectF rect) {
        var freezeCols = renderer.getFreezeCols();
        var freezeRows = renderer.getFreezeRows();
        var freezeWidth = renderer.getFreezeWidth();
        var freezeHeight = renderer.getFreezeHeight();
        var frozenX = colStart < freezeCols;
        var scrollX = colEnd >= freezeCols;
        var frozenY = rowStart < freezeRows;
        var scrollY = rowEnd >= freezeRows;

        var topFrozenRow = frozenY;
        var bottomFrozenRow = !scrollY;
        if (frozenX) {
            var x2 = scrollX ? freezeWidth : Math.min(rect.right, freezeWidth);
            drawSelectionHorizontal(canvas, rect.left, x2, rect.top, true, topFrozenRow);
            drawSelectionHorizontal(canvas, rect.left, x2, rect.bottom, true, bottomFrozenRow);
        }
        if (scrollX) {
            var x1 = frozenX ? freezeWidth : Math.max(rect.left, freezeWidth);
            drawSelectionHorizontal(canvas, x1, rect.right, rect.top, false, topFrozenRow);
            drawSelectionHorizontal(canvas, x1, rect.right, rect.bottom, false, bottomFrozenRow);
        }

        var leftFrozenCol = frozenX;
        var rightFrozenCol = !scrollX;
        if (frozenY) {
            var y2 = scrollY ? freezeHeight : Math.min(rect.bottom, freezeHeight);
            drawSelectionVertical(canvas, rect.left, rect.top, y2, leftFrozenCol, true);
            drawSelectionVertical(canvas, rect.right, rect.top, y2, rightFrozenCol, true);
        }
        if (scrollY) {
            var y1 = frozenY ? freezeHeight : Math.max(rect.top, freezeHeight);
            drawSelectionVertical(canvas, rect.left, y1, rect.bottom, leftFrozenCol, false);
            drawSelectionVertical(canvas, rect.right, y1, rect.bottom, rightFrozenCol, false);
        }
    }

    private void drawSelectionHandle(Canvas canvas, float x, float y) {
        var r = buttonSize / 2f;
        canvas.drawRect(x - r, y - r, x + r, y + r, paint);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (renderer == null || !computeTargetRect(targetRect)) {
            return;
        }
        if (!animating) {
            displayRect.set(targetRect);
            rectReady = true;
        } else if (!rectReady) {
            displayRect.set(targetRect);
            rectReady = true;
            stopAnimation();
        }
        var visible = isVisible(targetRect, colStart, rowStart);
        if (!visible && animating) {
            displayRect.set(targetRect);
            rectReady = true;
            stopAnimation();
        }
        // 选中行列对应的导航栏背景
        drawHeaderTint(canvas);
        if (!visible) {
            return;
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(mainColor);
        drawSelectionOutline(canvas, displayRect);
        paint.setStyle(Paint.Style.FILL);
        if (mode == MODE_TEXT) {
            if (selectionKind == SELECTION_NORMAL) {
                drawSelectionHandle(canvas, displayRect.left, displayRect.top);
                drawSelectionHandle(canvas, displayRect.right, displayRect.bottom);
            }
        } else {
            var xEnd = displayRect.right;
            var yEnd = displayRect.bottom;
            canvas.drawRect(
                colStart == 0 ? 0 : xEnd,
                rowStart == 0 ? 0 : yEnd,
                colStart == 0 ? xEnd : xEnd + buttonSize,
                rowStart == 0 ? yEnd : yEnd + buttonSize,
                paint
            );
            paint.setColor(iconColor);
            var path = new Path();
            var r = buttonSize * 0.3f;
            if (rowStart == 0) {
                var cx = xEnd + buttonSize / 2f;
                var cy = yEnd / 2f;
                path.moveTo(cx - r, cy - r);
                path.lineTo(cx - r, cy + r);
                path.lineTo(cx + r, cy);
            } else {
                var cx = xEnd / 2f;
                var cy = yEnd + buttonSize / 2f;
                path.moveTo(cx - r, cy - r);
                path.lineTo(cx + r, cy - r);
                path.lineTo(cx, cy + r);
            }
            canvas.drawPath(path, paint);
        }

    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (renderer == null) {
            return false;
        }
        var x = event.getX();
        var y = event.getY();
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                if (mode == MODE_TEXT && selectionKind == SELECTION_NORMAL && startTextDrag(x, y)) {
                    return true;
                }
                if (mode == MODE_NAV && startNavDrag(x, y)) {
                    return true;
                }
                return false;
            }
            case MotionEvent.ACTION_MOVE: {
                if (dragMode == DRAG_NONE) {
                    return false;
                }
                if (dragMode == DRAG_START || dragMode == DRAG_END) {
                    dragText(x, y);
                } else {
                    dragSize(x, y);
                }
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                if (dragMode == DRAG_NONE) {
                    return false;
                }
                if (dragMode == DRAG_START || dragMode == DRAG_END) {
                    if (callback != null) {
                        callback.onEndSelect();
                    }
                } else if (dragMode == DRAG_COL_WIDTH || dragMode == DRAG_ROW_HEIGHT) {
                    if (callback != null) {
                        callback.onResizeEnd();
                    }
                }
                dragMode = DRAG_NONE;
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(false);
                }
                return true;
            }
        }
        return false;
    }

    // 开始拖动选区
    private boolean startTextDrag(float x, float y) {
        var xStart = renderer.getColX(colStart);
        var yStart = renderer.getRowY(rowStart);
        var xEnd = renderer.getColX(colEnd) + renderer.getColWidth(colEnd);
        var yEnd = renderer.getRowY(rowEnd) + renderer.getRowHeight(rowEnd);
        var hitStart = Math.abs(x - xStart) <= buttonSize && Math.abs(y - yStart) <= buttonSize;
        var hitEnd = Math.abs(x - xEnd) <= buttonSize && Math.abs(y - yEnd) <= buttonSize;
        if (!hitStart && !hitEnd) {
            return false;
        }
        if (hitEnd) {
            dragMode = DRAG_END;
            dragAnchorCol = colStart;
            dragAnchorRow = rowStart;
        } else {
            dragMode = DRAG_START;
            dragAnchorCol = colEnd;
            dragAnchorRow = rowEnd;
        }
        if (getParent() != null) {
            getParent().requestDisallowInterceptTouchEvent(true);
        }
        if (callback != null) {
            callback.onStartSelect();
        }
        return true;
    }

    // 开始拖动导航栏按钮调整尺寸
    private boolean startNavDrag(float x, float y) {
        var xEnd = renderer.getColX(colEnd) + renderer.getColWidth(colEnd);
        var yEnd = renderer.getRowY(rowEnd) + renderer.getRowHeight(rowEnd);
        var columnHeader = rowStart == 0;
        var onButton = columnHeader
            ? x >= xEnd && x <= xEnd + buttonSize && y >= 0 && y <= yEnd
            : x >= 0 && x <= xEnd && y >= yEnd && y <= yEnd + buttonSize;
        if (!onButton) {
            return false;
        }
        dragMode = columnHeader ? DRAG_COL_WIDTH : DRAG_ROW_HEIGHT;
        dragX = x;
        dragY = y;
        dragStartWidth = renderer.getColWidth(colStart);
        dragStartHeight = renderer.getRowHeight(rowStart);
        if (callback != null) {
            callback.onResizeStart();
        }
        if (getParent() != null) {
            getParent().requestDisallowInterceptTouchEvent(true);
        }
        return true;
    }

    // 拖动选区起点/终点
    private void dragText(float x, float y) {
        var targetCol = colEnd;
        var targetRow = rowEnd;
        try {
            targetCol = renderer.findColumn(x);
            targetRow = renderer.findRow(y);
        } catch (RuntimeException ignored) {
        }
        targetCol = Math.max(1, targetCol);
        targetRow = Math.max(1, targetRow);
        var newColStart = Math.min(dragAnchorCol, targetCol);
        var newColEnd = Math.max(dragAnchorCol, targetCol);
        var newRowStart = Math.min(dragAnchorRow, targetRow);
        var newRowEnd = Math.max(dragAnchorRow, targetRow);
        if (newColStart == colStart && newRowStart == rowStart
            && newColEnd == colEnd && newRowEnd == rowEnd) {
            return;
        }
        colStart = newColStart;
        rowStart = newRowStart;
        colEnd = newColEnd;
        rowEnd = newRowEnd;
        if (callback != null) {
            callback.onSelect(colStart, rowStart, colEnd, rowEnd);
        }
        startDamping();
        postInvalidate();
    }

    // 拖动列宽或行高
    private void dragSize(float x, float y) {
        if (dragMode == DRAG_COL_WIDTH) {
            var width = Math.max(dp2px(30), dragStartWidth + (int) (x - dragX));
            renderer.setUserWidth(colStart, width, LattLayout.DIMEN_GRAVITY_START);
            if (callback != null) {
                callback.onColumnWidthChanged(colStart, width);
            }
        } else if (dragMode == DRAG_ROW_HEIGHT) {
            var height = Math.max(dp2px(22), dragStartHeight + (int) (y - dragY));
            renderer.setUserHeight(rowStart, height, LattLayout.DIMEN_GRAVITY_START);
            if (callback != null) {
                callback.onRowHeightChanged(rowStart, height);
            }
        }
        stopAnimation();
        postInvalidate();
    }

    public int getSelectionKind() {
        return selectionKind;
    }

    public int getColStart() {
    	return colStart;
    }

    public int getRowStart() {
    	return rowStart;
    }

    public int getColEnd() {
    	return colEnd;
    }

    public int getRowEnd() {
    	return rowEnd;
    }

    public void select(int colStart, int rowStart) {
        selectRange(colStart, rowStart, colStart, rowStart, true);
    }

    public void selectImmediate(int colStart, int rowStart) {
        selectRange(colStart, rowStart, colStart, rowStart, false);
    }

    public void selectRange(int colStart, int rowStart, int colEnd, int rowEnd) {
        selectRange(colStart, rowStart, colEnd, rowEnd, true);
    }

    public void selectWholeRows(int rowStart, int rowEnd) {
        selectRange(1, rowStart, ExcelSheet.MAX_COLUMNS, rowEnd, false);
        selectionKind = SELECTION_ROW;
        postInvalidate();
    }

    public void selectWholeColumns(int colStart, int colEnd) {
        selectRange(colStart, 1, colEnd, ExcelSheet.MAX_ROWS, false);
        selectionKind = SELECTION_COLUMN;
        postInvalidate();
    }

    public void selectRangeImmediate(int colStart, int rowStart, int colEnd, int rowEnd) {
        selectRange(colStart, rowStart, colEnd, rowEnd, false);
    }

    private void selectRange(int colStart, int rowStart, int colEnd, int rowEnd, boolean animate) {
        var oldColStart = this.colStart;
        var oldRowStart = this.rowStart;
        selectionKind = SELECTION_NORMAL;
        var oldVisible = rectReady && isVisible(displayRect, oldColStart, oldRowStart)
            && computeTargetRect(targetRect) && isVisible(targetRect, oldColStart, oldRowStart);
        this.colStart = colStart;
        this.rowStart = rowStart;
        this.colEnd = colEnd;
        this.rowEnd = rowEnd;
        this.mode = (colStart == 0 && rowStart != 0) || (colStart != 0 && rowStart == 0)
        ? MODE_NAV : MODE_TEXT;
        if (!computeTargetRect(targetRect)) {
            rectReady = false;
            stopAnimation();
            postInvalidate();
            return;
        }
        if (animate && rectReady && oldVisible && isVisible(targetRect, colStart, rowStart)) {
            jumpFrom.set(displayRect);
            jumpAnimating = true;
            jumpStartTime = 0;
            lastFrameTime = 0;
            animating = true;
            ensureFrame();
        } else {
            displayRect.set(targetRect);
            rectReady = true;
            stopAnimation();
        }
        postInvalidate();
    }

    public void setSelection(int colStart, int rowStart, int colEnd, int rowEnd) {
        selectionKind = SELECTION_NORMAL;
        this.colStart = colStart;
        this.rowStart = rowStart;
        this.colEnd = colEnd;
        this.rowEnd = rowEnd;
        this.mode = (colStart == 0 && rowStart != 0) || (colStart != 0 && rowStart == 0)
        ? MODE_NAV : MODE_TEXT;
        if (!computeTargetRect(targetRect)) {
            rectReady = false;
            stopAnimation();
            postInvalidate();
            return;
        }
        displayRect.set(targetRect);
        rectReady = true;
        stopAnimation();
        postInvalidate();
    }

    public void setRenderer(AndroidViewRenderer r) {
    	this.renderer = r;
        rectReady = false;
        stopAnimation();
        invalidate();
    }

    public void setCallback(Callback callback) {
    	this.callback = callback;
    }

    public interface Callback {

        // 按下按钮
        void onStartSelect();

        // 拖动按钮
        void onSelect(int colStart, int rowStart, int colEnd, int rowEnd);

        // 松开按钮
        void onEndSelect();

        // 列宽变化(坐标含导航栏)
        void onColumnWidthChanged(int col, int width);

        // 行高变化(坐标含导航栏)
        void onRowHeightChanged(int row, int height);

        // 开始拖动行列尺寸
        default void onResizeStart() {
        }

        // 结束拖动行列尺寸
        default void onResizeEnd() {
        }

    }

}
