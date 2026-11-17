package com.ahheng.latt2d.demo.grid;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.ahheng.hdsl.HDSL;
import com.ahheng.hdsl.md.Element;
import com.ahheng.latt2d.demo.UiPage;
import com.ahheng.latt2d.demo.mod.android.MResMod;
import com.ahheng.latt2d.demo.mod.android.UiMod;
import com.ahheng.latt2d.demo.menu.impl.DebugMenuItem;
import com.ahheng.latt2d.demo.text.FakeTextView;
import com.ahheng.latt2d.render.canvas.LattView;
import com.ahheng.latt2d.render.layout.LattLayout;

// 基础渲染
public class BaseGridDemo extends UiPage implements HDSL, UiMod, MResMod {

    private final String[][] contents = {
        { "#", "标题一", "标题二" },
        { "条目", "值一", "值二" }
    };
    private LattView lattView; // 画布端引用
    private LattLayout lattLayout; // 布局端引用
    private final DebugMenuItem debugMenuItem = new DebugMenuItem(); // 调试面板菜单

    // 表头标题(独立方法，子类可覆写)
    protected String[] headerTitles() {
        return new String[]{ "标题一", "标题二" };
    }

    // 区块标题(两个半区共用样式，文字颜色与单元格一致，带定位前缀)
    private Element<TextView> sectionTitle(String text) {
        return text(tv -> {
            tv.text("# " + text)
            .textSizeDp(22)
            .textColor(color(M_COLOR_ON_SURFACE))
            .marginBottomDp(4);
        });
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("基础渲染");
        // 页面开头注册菜单(缓存于 UiPage)
        addMenuItem(debugMenuItem);
        // 调试面板动作注入(菜单状态翻转时应用到双端)
        debugMenuItem.setAction(() -> {
            LattView canvas = lattView;
            if (canvas != null) canvas.setDebugPanelEnabled(debugMenuItem.isChecked());
            LattLayout layout = lattLayout;
            if (layout != null) layout.setDebugPanelEnabled(debugMenuItem.isChecked());
        });
        setContentView(build(linear(pageLayout -> {
            pageLayout.size(-1, -1)
            .vertical();
            pageLayout.layout(linear(canvas -> {
                canvas.paddingDp(8)
                .vertical();
                canvas.view(sectionTitle("LattView"));
                canvas.view(LattView.class, latt -> {
                    lattView = latt.ref();
                    LattView view = lattView;
                    view.setMeasureMode(LattView.MEASURE_MODE_WIDTH);
                    view.setAdapter(new LattView.Adapter() {
                        @Override
                        public LattView.LattHolder onCreateLattHolder(int type) {
                        	return new CanvasHolder();
                        }
                        @Override
                        public void onBindLattHolder(LattView.LattHolder holder, int col, int row) {
                        	((CanvasHolder) holder).bind(contents[row][col], row == 0);
                        }
                        @Override
                        public int getLeftBound() {
                        	return 0;
                        }
                        @Override
                        public int getTopBound() {
                        	return 0;
                        }
                        @Override
                        public int getRightBound() {
                        	return 2;
                        }
                        @Override
                        public int getBottomBound() {
                        	return 1;
                        }
                    });
                });
            }), new LinearLayout.LayoutParams(-1, 0, 1));
            pageLayout.layout(linear(layout -> {
                layout.paddingDp(8)
                .vertical();
                layout.view(sectionTitle("LattLayout"));
                layout.view(LattLayout.class, latt -> {
                    lattLayout = latt.ref();
                    LattLayout view = lattLayout;
                    view.setMeasureMode(LattView.MEASURE_MODE_WIDTH);
                    view.setAdapter(new LattLayout.Adapter() {
                        @Override
                        public LattLayout.LattHolder onCreateLattHolder(int type) {
                        	return new LattLayout.LattHolder(build(text(tv -> {
                                GradientDrawable gd = new GradientDrawable();
                                gd.setStroke(dp2px(0.5f), color(M_COLOR_OUTLINE_VARIANT));
                                tv.textSizeDp(18)
                                .paddingHorizontalDp(16)
                                .paddingVerticalDp(12)
                                .gravity(Gravity.CENTER)
                                .background(gd);
                            })));
                        }
                        @Override
                        public void onBindLattHolder(LattLayout.LattHolder holder, int col, int row) {
                            TextView tv = (TextView) holder.contentView;
                        	tv.setText(contents[row][col]);
                            GradientDrawable gd = (GradientDrawable) tv.getBackground();
                            gd.setColor(row == 0 ? color(M_COLOR_TERTIARY_CONTAINER) : Color.TRANSPARENT);
                        	tv.setTextColor(row == 0 ? color(M_COLOR_ON_TERTIARY_CONTAINER) : color(M_COLOR_ON_SURFACE));
                        }
                        @Override
                        public int getLeftBound() {
                        	return 0;
                        }
                        @Override
                        public int getTopBound() {
                        	return 0;
                        }
                        @Override
                        public int getRightBound() {
                        	return 2;
                        }
                        @Override
                        public int getBottomBound() {
                        	return 1;
                        }
                    });
                });
            }), new LinearLayout.LayoutParams(-1, 0, 1));
        })));
    }

    // 关闭时置 null 适配器清理资源
    @Override
    protected void onDestroy() {
        lattView.setAdapter(null);
        lattLayout.setAdapter(null);
        lattView = null;
        lattLayout = null;
        super.onDestroy();
    }

    // 画布单元格(模拟文本单元驱动:表头容器底色，正文透明)
    private class CanvasHolder extends LattView.LattHolder {

        private final FakeTextView tv = new FakeTextView(); // 模拟文本单元

        private final GradientDrawable headerBg = new GradientDrawable(); // 表头背景
        private final GradientDrawable bodyBg = new GradientDrawable(); // 正文背景

        CanvasHolder() {
            // 背景与布局端同款:通过 Drawable 代理绘制
            headerBg.setColor(color(M_COLOR_TERTIARY_CONTAINER));
            headerBg.setStroke(dp2px(0.5f), color(M_COLOR_OUTLINE_VARIANT));
            bodyBg.setStroke(dp2px(0.5f), color(M_COLOR_OUTLINE_VARIANT));
            tv.setTextSize(dp2px(18));
            tv.setPadding(dp2px(16), dp2px(12));
            tv.setCentered(true);
        }

        // 绑定文本与配色(表头容器底色，正文前景色)
        void bind(String text, boolean header) {
            tv.setText(text);
            tv.setBackground(header ? headerBg : bodyBg);
            tv.setTextColor(header ? color(M_COLOR_ON_TERTIARY_CONTAINER) : color(M_COLOR_ON_SURFACE));
        }

        @Override
        public void onMeasure(boolean hasFixedWidth, boolean hasFixedHeight, int width, int height) {
            tv.measure(hasFixedWidth, hasFixedHeight, width, height);
            setMeasuredDimension(tv.getMeasuredWidth(), tv.getMeasuredHeight());
        }

        @Override
        public void draw(Canvas canvas, int width, int height) {
            tv.draw(canvas, width, height);
        }

    }

}
