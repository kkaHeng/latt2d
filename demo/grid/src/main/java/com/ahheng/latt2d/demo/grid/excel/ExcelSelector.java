package com.ahheng.latt2d.demo.grid.excel;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.MotionEvent;
import android.view.View;

import com.ahheng.latt2d.demo.mod.android.MResMod;
import com.ahheng.latt2d.demo.mod.android.UiMod;
import com.ahheng.latt2d.render.AndroidViewRenderer;
import com.ahheng.latt2d.render.layout.LattLayout;

// 表格单元格选择器
public class ExcelSelector extends View implements MResMod, UiMod {

    public final static int MODE_TEXT = 0; // 普通选择框
    public final static int MODE_NAV = 1; // 导航栏选择框

    private final static int DRAG_NONE = 0; // 无拖动
    private final static int DRAG_START = 1; // 拖动选区起点
    private final static int DRAG_END = 2; // 拖动选区终点
    private final static int DRAG_COL_WIDTH = 3; // 拖动列宽
    private final static int DRAG_ROW_HEIGHT = 4; // 拖动行高

    private AndroidViewRenderer renderer;
    private Callback callback;

    private final Paint paint; // 画笔

    private int mode; // 当前选中模式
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

    public ExcelSelector(Context context) {
        super(context);
        paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor((mainColor = color(X_COLOR_PRIMARY)));
        paint.setStrokeWidth(dpToPx(1.5f));
        buttonSize = dp2px(14);
        iconColor = color(M_COLOR_ON_PRIMARY);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (renderer == null) {
            return;
        }
        canvas.save();
        canvas.clipRect(
            colStart != 0 ? renderer.getFreezeWidth() : 0,
            rowStart != 0 ? renderer.getFreezeHeight() : 0,
            getWidth(), getHeight()
        );
        var xStart = renderer.getColX(colStart);
        var yStart = renderer.getRowY(rowStart);
        var width = renderer.getColWidth(colEnd);
        var height = renderer.getRowHeight(rowEnd);
        var xEnd = renderer.getColX(colEnd) + width;
        var yEnd = renderer.getRowY(rowEnd) + height;
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(mainColor);
        canvas.drawRect(xStart, yStart, xEnd, yEnd, paint);

        paint.setStyle(Paint.Style.FILL);
        canvas.restore();
        if (mode == MODE_TEXT) {
            var r = buttonSize / 2f;
            canvas.drawRect(xStart - r, yStart - r, xStart + r, yStart + r, paint);
            canvas.drawRect(xEnd - r, yEnd - r, xEnd + r, yEnd + r, paint);
        } else {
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
                if (mode == MODE_TEXT && startTextDrag(x, y)) {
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
        postInvalidate();
    }

    // 拖动列宽或行高
    private void dragSize(float x, float y) {
        if (dragMode == DRAG_COL_WIDTH) {
            var width = Math.max(dp2px(30), dragStartWidth + (int) (x - dragX));
            renderer.setUserWidth(colStart, width, LattLayout.DIMEN_GRAVITY_START);
        } else if (dragMode == DRAG_ROW_HEIGHT) {
            var height = Math.max(dp2px(22), dragStartHeight + (int) (y - dragY));
            renderer.setUserHeight(rowStart, height, LattLayout.DIMEN_GRAVITY_START);
        }
        postInvalidate();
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
        this.colStart = colEnd = colStart;
        this.rowStart = rowEnd = rowStart;
        this.mode = (colStart == 0 && rowStart != 0) || (colStart != 0 && rowStart == 0)
        ? MODE_NAV : MODE_TEXT;
        postInvalidate();
    }

    public void setRenderer(AndroidViewRenderer r) {
    	this.renderer = r;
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

    }

}
