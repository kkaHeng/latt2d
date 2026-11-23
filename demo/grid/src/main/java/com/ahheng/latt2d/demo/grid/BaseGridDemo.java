package com.ahheng.latt2d.demo.grid;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.ahheng.hdsl.HDSL;
import com.ahheng.hdsl.component.Component;
import com.ahheng.hdsl.component.text.RefText;
import com.ahheng.latt2d.demo.UiPage;
import com.ahheng.latt2d.demo.menu.impl.DebugMenuItem;
import com.ahheng.latt2d.demo.mod.android.MResMod;
import com.ahheng.latt2d.demo.mod.android.UiMod;
import com.ahheng.latt2d.demo.text.FakeTextView;
import com.ahheng.latt2d.render.canvas.LattView;
import com.ahheng.latt2d.render.layout.LattLayout;

// 基础渲染
public class BaseGridDemo extends UiPage implements HDSL, UiMod, MResMod {

    private final String[][] contents = {
        { "#", "标题一", "标题二" },
        { "条目", "值一", "值二" }
    };
    private LattView lattView; // 单元格画布
    private LattLayout lattLayout; // 单元格布局

    private final DebugMenuItem debugMenuItem = new DebugMenuItem(); // 调试面板菜单

    // 表头标题
    private String[] headerTitles() {
        return new String[]{ "标题一", "标题二" };
    }

    // 区块标题
    private Component<TextView, RefText<TextView, ?>> sectionTitle(String text) {
        return Text(tv -> {
            tv.text("# " + text)
            .textSizeDp(22)
            .textColor(color(M_COLOR_ON_SURFACE))
            .marginBottomDp(4)
            .typeface(Typeface.BOLD);
        });
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("基础渲染");
        // 注册菜单
        addMenuItem(debugMenuItem);

        setContentView(Linear(pageLayout -> {
            pageLayout.size(-1, -1)
            .vertical();
            pageLayout.add(Linear(canvas -> {
                // 上半单元格画布
                canvas.paddingDp(8)
                .vertical();
                canvas.add(sectionTitle("LattView"));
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
            pageLayout.add(Linear(layout -> {
                // 下班单元格布局
                layout.paddingDp(8)
                .vertical();
                layout.add(sectionTitle("LattLayout"));
                layout.view(LattLayout.class, latt -> {
                    lattLayout = latt.ref();
                    LattLayout view = lattLayout;
                    view.setMeasureMode(LattView.MEASURE_MODE_WIDTH);
                    view.setAdapter(new LattLayout.Adapter() {
                        @Override
                        public LattLayout.LattHolder onCreateLattHolder(int type) {
                        	return new LattLayout.LattHolder(Text(tv -> {
                                GradientDrawable gd = new GradientDrawable();
                                gd.setStroke(dp2px(0.5f), color(M_COLOR_OUTLINE_VARIANT));
                                tv.textSizeDp(18)
                                .paddingHorizontalDp(16)
                                .paddingVerticalDp(12)
                                .gravity(Gravity.CENTER)
                                .background(gd);
                            }).get());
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
        }).get());
        debugMenuItem.setAction(() -> {
            lattView.setDebugPanelEnabled(debugMenuItem.isChecked());
            lattLayout.setDebugPanelEnabled(debugMenuItem.isChecked());
        });
    }

    @Override
    protected void onDestroy() {
        lattView.setAdapter(null);
        lattLayout.setAdapter(null);
        lattView = null;
        lattLayout = null;
        super.onDestroy();
    }

    // 画布单元格
    private class CanvasHolder extends LattView.LattHolder {

        private final FakeTextView tv = new FakeTextView(); // 模拟文本单元

        private final GradientDrawable headerBg = new GradientDrawable(); // 表头背景
        private final GradientDrawable bodyBg = new GradientDrawable(); // 正文背景

        CanvasHolder() {
            headerBg.setColor(color(M_COLOR_TERTIARY_CONTAINER));
            headerBg.setStroke(dp2px(0.5f), color(M_COLOR_OUTLINE_VARIANT));
            bodyBg.setStroke(dp2px(0.5f), color(M_COLOR_OUTLINE_VARIANT));
            tv.setTextSize(dp2px(18));
            tv.setPadding(dp2px(16), dp2px(12));
            tv.setCentered(true);
        }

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
        public void draw(Canvas canvas) {
            tv.draw(canvas, getWidth(), getHeight());
        }

    }

}
