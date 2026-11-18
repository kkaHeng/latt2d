package com.ahheng.latt2d.demo.grid.holder;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.drawable.GradientDrawable;

import com.ahheng.latt2d.demo.mod.android.MResMod;
import com.ahheng.latt2d.demo.mod.android.UiMod;
import com.ahheng.latt2d.demo.text.FakeTextView;
import com.ahheng.latt2d.render.canvas.LattView;

// 画布文本单元格
public class CanvasTextHolder extends LattView.LattHolder implements UiMod, MResMod {

    public final FakeTextView tv;
    private final Context context;

    public CanvasTextHolder(Context context) {
        this.context = context;
        this.tv = new FakeTextView();

        GradientDrawable bg = new GradientDrawable();
        bg.setStroke(dp2px(0.5f), color(M_COLOR_OUTLINE_VARIANT));
        tv.setBackground(bg);
        tv.setTextSize(dp2px(18));
        tv.setPadding(dp2px(16), dp2px(12));
        tv.setCentered(true);
    }

    // 绑定(默认显示坐标)
    public void bind(int col, int row) {
        tv.setText("(" + col + ", " + row + ")");
        tv.setTextColor(color(M_COLOR_ON_SURFACE));
    }

    @Override
    public Context getContext() {
        return context;
    }

    @Override
    public void draw(Canvas canvas) {
        super.draw(canvas);
        tv.draw(canvas, getWidth(), getHeight());
    }

    @Override
    public void onMeasure(boolean hasFixedWidth, boolean hasFixedHeight, int width, int height) {
        super.onMeasure(hasFixedWidth, hasFixedHeight, width, height);
        tv.measure(hasFixedWidth, hasFixedHeight, width, height);
        setMeasuredDimension(tv.getMeasuredWidth(), tv.getMeasuredHeight());
    }

}
