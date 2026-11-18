package com.ahheng.latt2d.demo.grid.holder;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.TextView;

import com.ahheng.hdsl.HDSL;
import com.ahheng.latt2d.demo.mod.android.MResMod;
import com.ahheng.latt2d.demo.mod.android.UiMod;
import com.ahheng.latt2d.render.layout.LattLayout;

// 布局文本单元格
public class LayoutTextHolder extends LattLayout.LattHolder implements UiMod, MResMod, HDSL {

    private final Context context;

    public LayoutTextHolder(Context context) {
        super(new TextView(context));
        this.context = context;
        build(text((TextView) contentView, tv -> {
            GradientDrawable gd = new GradientDrawable();
            gd.setStroke(dp2px(0.5f), color(M_COLOR_OUTLINE_VARIANT));
            tv.textSizeDp(18)
            .paddingHorizontalDp(16)
            .paddingVerticalDp(12)
            .gravity(Gravity.CENTER)
            .textColor(color(M_COLOR_ON_SURFACE))
            .background(gd);
        }));
    }

    public TextView tv() {
        return (TextView) contentView;
    }

    // 绑定(默认显示坐标)
    public void bind(int col, int row) {
        tv().setText("(" + col + ", " + row + ")");
    }

    @Override
    public Context getContext() {
        return context;
    }

    @Override
    public Context ctx() {
        return context;
    }

}
