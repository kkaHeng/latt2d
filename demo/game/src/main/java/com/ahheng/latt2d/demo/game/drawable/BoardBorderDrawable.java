package com.ahheng.latt2d.demo.game.drawable;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.ahheng.latt2d.demo.mod.android.MResMod;
import com.ahheng.latt2d.demo.mod.android.UiMod;

// 棋盘边框:沿视图边缘绘制一圈 1.5dp 描边(颜色取主题文字色)
public class BoardBorderDrawable extends Drawable implements UiMod, MResMod {

    private final Context context; // 上下文
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG); // 画笔
    private final int strokeWidth; // 描边宽度

    public BoardBorderDrawable(Context context) {
        this.context = context;
        strokeWidth = dp2px(1.5f);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(strokeWidth);
        paint.setColor(color(M_COLOR_ON_SURFACE));
    }

    @Override
    public Context getContext() {
        return context;
    }

    // 调整描边颜色
    public void setStrokeColor(int strokeColor) {
        paint.setColor(strokeColor);
        invalidateSelf();
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        var bounds = getBounds();
        var half = strokeWidth / 2f; // 描边居中,向内收半线宽避免被视图边缘裁掉
        canvas.drawRect(bounds.left + half, bounds.top + half,
                bounds.right - half, bounds.bottom - half, paint);
    }

    @Override
    public void setAlpha(int alpha) {
        paint.setAlpha(alpha);
    }

    @Override
    public void setColorFilter(@Nullable ColorFilter colorFilter) {
        paint.setColorFilter(colorFilter);
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }

}
