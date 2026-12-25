/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d.render;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.util.TypedValue;

// 默认冻结窗格分割线样式:两条细线
public class LineFreezePaneDividerStyle implements FreezePaneDividerStyle {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG); // 画笔

    public LineFreezePaneDividerStyle(Context context) {
        this(resolveColor(context), dpToPx(context, 1f));
    }

    public LineFreezePaneDividerStyle(int color, float width) {
        this(color, width, 0, 0);
    }

    public LineFreezePaneDividerStyle(int color, float width, float dashOn, float dashOff) {
        paint.setColor(color);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(width);
        if (dashOn > 0 && dashOff > 0) {
            paint.setPathEffect(new DashPathEffect(new float[]{dashOn, dashOff}, 0));
        }
    }

    @Override
    public void draw(Canvas canvas, float left, float top, float right, float bottom,
                     float freezeWidth, float freezeHeight) {
        if (freezeWidth > 0) {
            canvas.drawLine(left + freezeWidth, top, left + freezeWidth, bottom, paint);
        }
        if (freezeHeight > 0) {
            canvas.drawLine(left, top + freezeHeight, right, top + freezeHeight, paint);
        }
    }

    private static int resolveColor(Context context) {
        TypedArray attrs = context.obtainStyledAttributes(new int[]{
            android.R.attr.textColorSecondary
        });
        try {
            ColorStateList colors = attrs.getColorStateList(0);
            if (colors != null) {
                return colors.getDefaultColor();
            }
            return attrs.getColor(0, 0x33000000);
        } finally {
            attrs.recycle();
        }
    }

    private static float dpToPx(Context context, float dp) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp,
            context.getResources().getDisplayMetrics());
    }

}
