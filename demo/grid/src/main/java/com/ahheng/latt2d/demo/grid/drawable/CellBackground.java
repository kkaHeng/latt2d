package com.ahheng.latt2d.demo.grid.drawable;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.util.TypedValue;

// 单元格组合背景:底色 + 边框 + 系统水波纹
public class CellBackground extends LayerDrawable {

    private final GradientDrawable base; // 底色与边框层

    // 创建组合背景(水波纹由主题决定)
    public CellBackground(Context context, int fillColor, float strokeWidth, int strokeColor) {
        this(base(fillColor, strokeWidth, strokeColor), ripple(context));
    }

    private CellBackground(GradientDrawable base, Drawable ripple) {
        super(ripple != null ? new Drawable[]{base, ripple} : new Drawable[]{base});
        this.base = base;
    }

    // 调整底色
    public CellBackground fill(int fillColor) {
        base.setColor(fillColor);
        return this;
    }

    // 调整边框
    public CellBackground stroke(float strokeWidth, int strokeColor) {
        base.setStroke((int) strokeWidth, strokeColor);
        return this;
    }

    // 基础层(底色 + 边框)
    private static GradientDrawable base(int fillColor, float strokeWidth, int strokeColor) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fillColor);
        drawable.setStroke((int) strokeWidth, strokeColor);
        return drawable;
    }

    // 系统水波纹
    private static Drawable ripple(Context context) {
        TypedValue value = new TypedValue();
        if (!context.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, value, true)) {
            return null;
        }
        return context.getDrawable(value.resourceId);
    }

}
