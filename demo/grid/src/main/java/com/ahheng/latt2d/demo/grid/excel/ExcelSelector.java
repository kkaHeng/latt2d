package com.ahheng.latt2d.demo.grid.excel;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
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
            // 画一个指向右边/底部的三角形在对应侧
        }

    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        return super.onTouchEvent(event);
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
        var lastMode = this.mode;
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
