package com.ahheng.latt2d.demo.grid;

import android.content.Context;
import android.os.Bundle;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.SubMenu;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.viewpager.widget.ViewPager;

import com.ahheng.hdsl.HDSL;
import com.ahheng.latt2d.demo.UiPage;
import com.ahheng.latt2d.demo.grid.adp.LattLayoutAdapter;
import com.ahheng.latt2d.demo.grid.adp.LattViewAdapter;
import com.ahheng.latt2d.demo.grid.adp.UiPageAdapter;
import com.ahheng.latt2d.demo.grid.drawable.CellBackground;
import com.ahheng.latt2d.demo.grid.holder.CanvasTextHolder;
import com.ahheng.latt2d.demo.grid.holder.LayoutTextHolder;
import com.ahheng.latt2d.demo.grid.widget.NoSwipeViewPager;
import com.ahheng.latt2d.demo.util.Int32MenuTemplate;
import com.ahheng.latt2d.demo.util.MeasureModeAction;
import com.ahheng.latt2d.demo.util.RandomSizeAnimator;
import com.ahheng.latt2d.demo.util.ToggleMenuTemplate;
import com.ahheng.latt2d.demo.util.Traveller;
import com.ahheng.latt2d.demo.mod.android.MResMod;
import com.ahheng.latt2d.demo.mod.android.UiMod;
import com.ahheng.latt2d.demo.util.math.PerlinNoise2D;
import com.ahheng.latt2d.render.AndroidViewRenderer;
import com.ahheng.latt2d.render.canvas.LattView;
import com.ahheng.latt2d.render.layout.LattLayout;
import com.google.android.material.bottomnavigation.BottomNavigationView;

// 多类型单元格 Demo
public class MultiTypeGridDemo extends UiPage implements HDSL, UiMod, MResMod {

    private static final int TYPE_NULL = 0; // 空单元格

    // 背景色档位(类型 1..N 各用一种背景色)
    private static final int[] BACKGROUNDS = {
            M_COLOR_PRIMARY_CONTAINER,
            M_COLOR_SECONDARY_CONTAINER,
            M_COLOR_TERTIARY_CONTAINER,
            M_COLOR_SURFACE_CONTAINER_HIGH,
            M_COLOR_SURFACE_CONTAINER_HIGHEST
    };

    // 对应前景色
    private static final int[] FOREGROUNDS = {
            M_COLOR_ON_PRIMARY_CONTAINER,
            M_COLOR_ON_SECONDARY_CONTAINER,
            M_COLOR_ON_TERTIARY_CONTAINER,
            M_COLOR_ON_SURFACE,
            M_COLOR_ON_SURFACE
    };

    private static final PerlinNoise2D NOISE = new PerlinNoise2D(20261117); // 固定种子的柏林噪声(确定性)
    private static final double NOISE_FREQ = 0.11; // 噪声采样频率

    private LattView lattView; // 单元格画布
    private LattLayout lattLayout; // 单元格布局
    private ViewPager viewPager; // 分页布局
    private BottomNavigationView navigation; // 导航栏

    private final ToggleMenuTemplate debugMenuItem = new ToggleMenuTemplate("调试面板"); // 调试面板菜单
    private final Int32MenuTemplate int32MenuItem = new Int32MenuTemplate(-30, -50, 30, 50); // int32 扩展菜单
    private final RandomSizeAnimator widthMenu = new RandomSizeAnimator(true); // 随机宽度动画
    private final RandomSizeAnimator heightMenu = new RandomSizeAnimator(false); // 随机高度动画
    private final MeasureModeAction measureModeMenu = new MeasureModeAction(); // 测量模式动作

    // 快速旅行
    private final Traveller travellerMenuItem = new Traveller(new Traveller.Target() {
        @Override
        public int getLeftBound() {
            return int32MenuItem.getLeftBound();
        }
        @Override
        public int getTopBound() {
            return int32MenuItem.getTopBound();
        }
        @Override
        public int getRightBound() {
            return int32MenuItem.getRightBound();
        }
        @Override
        public int getBottomBound() {
            return int32MenuItem.getBottomBound();
        }
        @Override
        public AndroidViewRenderer getRenderer() {
            if (viewPager == null) {
                return null;
            }
            return viewPager.getCurrentItem() == 0 ? lattView : lattLayout;
        }
    });

    // 画布端尺寸目标
    private final RandomSizeAnimator.Target canvasSizeTarget = new RandomSizeAnimator.Target() {
        @Override
        public AndroidViewRenderer getRenderer() {
            return lattView;
        }
        @Override
        public boolean isVisible() {
            return viewPager != null && viewPager.getCurrentItem() == 0;
        }
        @Override
        public int getViewWidth() {
            return lattView != null ? lattView.getWidth() : 0;
        }
        @Override
        public int getViewHeight() {
            return lattView != null ? lattView.getHeight() : 0;
        }
        @Override
        public int getStartBound(boolean width) {
            return width ? int32MenuItem.getLeftBound() : int32MenuItem.getTopBound();
        }
        @Override
        public int getEndBound(boolean width) {
            return width ? int32MenuItem.getRightBound() : int32MenuItem.getBottomBound();
        }
        @Override
        public int dp2px(int dp) {
            return MultiTypeGridDemo.this.dp2px(dp);
        }
        @Override
        public void postText(String text) {
            MultiTypeGridDemo.this.postText(text);
        }
    };

    // 布局端尺寸目标
    private final RandomSizeAnimator.Target layoutSizeTarget = new RandomSizeAnimator.Target() {
        @Override
        public AndroidViewRenderer getRenderer() {
            return lattLayout;
        }
        @Override
        public boolean isVisible() {
            return viewPager != null && viewPager.getCurrentItem() == 1;
        }
        @Override
        public int getViewWidth() {
            return lattLayout != null ? lattLayout.getWidth() : 0;
        }
        @Override
        public int getViewHeight() {
            return lattLayout != null ? lattLayout.getHeight() : 0;
        }
        @Override
        public int getStartBound(boolean width) {
            return width ? int32MenuItem.getLeftBound() : int32MenuItem.getTopBound();
        }
        @Override
        public int getEndBound(boolean width) {
            return width ? int32MenuItem.getRightBound() : int32MenuItem.getBottomBound();
        }
        @Override
        public int dp2px(int dp) {
            return MultiTypeGridDemo.this.dp2px(dp);
        }
        @Override
        public void postText(String text) {
            MultiTypeGridDemo.this.postText(text);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("多类型单元格");

        measureModeMenu.addTarget(() -> lattView);
        measureModeMenu.addTarget(() -> lattLayout);
        widthMenu.addTarget(canvasSizeTarget);
        widthMenu.addTarget(layoutSizeTarget);
        heightMenu.addTarget(canvasSizeTarget);
        heightMenu.addTarget(layoutSizeTarget);

        setContentView(Linear(pageLayout -> {
            pageLayout.size(-1, -1)
            .vertical();
            pageLayout.layout(NoSwipeViewPager.class, new LinearLayout.LayoutParams(-1, 0, 1), vp -> {
                viewPager = vp.ref();
                viewPager.setAdapter(new UiPageAdapter(
                    canvasPage(), layoutPage()
                ));
                viewPager.addOnPageChangeListener(new ViewPager.SimpleOnPageChangeListener() {
                    @Override
                    public void onPageSelected(int position) {
                        navigation.setSelectedItemId(position);
                    }
                });
            });
            pageLayout.view(BottomNavigationView.class, -1, -2, bnm -> {
                navigation = bnm.ref();
                navigation.getMenu().add(0, 0, 0, "画布").setIcon(R.drawable.ic_canvas);
                navigation.getMenu().add(0, 1, 1, "布局").setIcon(R.drawable.ic_layout);
                navigation.setOnItemSelectedListener(item -> {
                    viewPager.setCurrentItem(item.getItemId());
                    return true;
                });
            });
        }).get());
        // 绑定调试面板菜单
        debugMenuItem.setOnChange(() -> {
            lattView.setDebugPanelEnabled(debugMenuItem.isChecked());
            lattLayout.setDebugPanelEnabled(debugMenuItem.isChecked());
        });
        // 绑定 int32 扩展菜单
        int32MenuItem.setOnChange(() -> {
            lattView.snap();
            lattLayout.snap();
        });
    }

    @Override
    protected void onCreateMenuItems() {
        addMenuItem(debugMenuItem);
        addMenuItem(int32MenuItem);
        SubMenu sizeMenu = addSubMenu("随机调整尺寸");
        addMenuItem(sizeMenu, "随机调整宽度").setOnMenuItemClickListener(item -> {
            widthMenu.animate();
            return true;
        });
        addMenuItem(sizeMenu, "随机调整高度").setOnMenuItemClickListener(item -> {
            heightMenu.animate();
            return true;
        });
        SubMenu measureMenu = addSubMenu("测量模式");
        int measureGroup = measureMenu.getItem().getItemId();
        MenuItem measureNone = addMenuItem(measureMenu, measureGroup, "不测量");
        MenuItem measureWidth = addMenuItem(measureMenu, measureGroup, "测量宽度");
        MenuItem measureHeight = addMenuItem(measureMenu, measureGroup, "测量高度");
        measureMenu.setGroupCheckable(measureGroup, true, true);
        int measureMode = measureModeMenu.getMode();
        (measureMode == AndroidViewRenderer.MEASURE_MODE_HEIGHT ? measureHeight
                : measureMode == AndroidViewRenderer.MEASURE_MODE_WIDTH ? measureWidth : measureNone).setChecked(true);
        measureNone.setOnMenuItemClickListener(item -> {
            if (!item.isChecked()) {
                item.setChecked(true);
                measureModeMenu.setMode(AndroidViewRenderer.MEASURE_MODE_NONE);
            }
            return true;
        });
        measureWidth.setOnMenuItemClickListener(item -> {
            if (!item.isChecked()) {
                item.setChecked(true);
                measureModeMenu.setMode(AndroidViewRenderer.MEASURE_MODE_WIDTH);
            }
            return true;
        });
        measureHeight.setOnMenuItemClickListener(item -> {
            if (!item.isChecked()) {
                item.setChecked(true);
                measureModeMenu.setMode(AndroidViewRenderer.MEASURE_MODE_HEIGHT);
            }
            return true;
        });
        SubMenu travelMenu = addSubMenu("快速旅行");
        for (int i = 0; i < Traveller.LABELS.length; i++) {
            final int index = i;
            addMenuItem(travelMenu, Traveller.LABELS[i]).setOnMenuItemClickListener(item -> {
                travellerMenuItem.travel(index);
                return true;
            });
        }
    }

    @Override
    protected void onDestroy() {
        widthMenu.cancelAnimator();
        heightMenu.cancelAnimator();
        lattView.setAdapter(null);
        lattLayout.setAdapter(null);
        lattView = null;
        lattLayout = null;
        viewPager.setAdapter(null);
        viewPager = null;
        super.onDestroy();
    }

    // 单元格类型(柏林噪声分布:低谷空单元格，其余按噪声分层落到不同背景色)
    private static int typeOf(int col, int row) {
        double n = NOISE.fbm(col * NOISE_FREQ, row * NOISE_FREQ, 3, 0.5, 2.0);
        if (n < -0.2) {
            return TYPE_NULL;
        }
        int index = (int) ((n + 0.2) / 0.8 * BACKGROUNDS.length);
        if (index < 0) {
            index = 0;
        } else if (index >= BACKGROUNDS.length) {
            index = BACKGROUNDS.length - 1;
        }
        return index + 1;
    }

    // 画布端页面
    private View canvasPage() {
        return Linear(page -> {
            page.size(-1, -1)
            .vertical();
            page.view(LattView.class, new LinearLayout.LayoutParams(-1, 0, 1), latt -> {
                lattView = latt.ref();
                lattView.setAdapter(new LattViewAdapter(myContext(),
                    () -> int32MenuItem.getLeftBound(),
                    () -> int32MenuItem.getTopBound(),
                    () -> int32MenuItem.getRightBound(),
                    () -> int32MenuItem.getBottomBound()
                ) {
                    @Override
                    public int getHolderType(int col, int row) {
                        return typeOf(col, row);
                    }
                    @Override
                    public LattView.LattHolder onCreateLattHolder(int type) {
                        return type == TYPE_NULL ? null : new CanvasColorHolder(myContext(), type);
                    }
                    @Override
                    public void onBindLattHolder(LattView.LattHolder holder, int col, int row) {
                        ((CanvasColorHolder) holder).bind(col, row);
                    }
                });
                lattView.setMeasureMode(AndroidViewRenderer.MEASURE_MODE_WIDTH);
                lattView.seek(0, 0);
            });
        }).get();
    }

    // 布局端页面
    private View layoutPage() {
        return Linear(page -> {
            page.size(-1, -1)
            .vertical();
            page.layout(LattLayout.class, new LinearLayout.LayoutParams(-1, 0, 1), latt -> {
                lattLayout = latt.ref();
                lattLayout.setAdapter(new LattLayoutAdapter(myContext(),
                    () -> int32MenuItem.getLeftBound(),
                    () -> int32MenuItem.getTopBound(),
                    () -> int32MenuItem.getRightBound(),
                    () -> int32MenuItem.getBottomBound()
                ) {
                    @Override
                    public int getHolderType(int col, int row) {
                        return typeOf(col, row);
                    }
                    @Override
                    public LattLayout.LattHolder onCreateLattHolder(int type) {
                        return type == TYPE_NULL ? null : new LayoutColorHolder(myContext(), type);
                    }
                    @Override
                    public void onBindLattHolder(LattLayout.LattHolder holder, int col, int row) {
                        ((LayoutColorHolder) holder).bind(col, row);
                    }
                });
                lattLayout.setMeasureMode(AndroidViewRenderer.MEASURE_MODE_WIDTH);
                lattLayout.seek(0, 0);
            });
        }).get();
    }

    // 画布端彩色单元格(继承文本单元格，重写背景、前景与交互)
    private class CanvasColorHolder extends CanvasTextHolder {

        private final int type; // 单元格类型

        CanvasColorHolder(Context context, int type) {
            super(context);
            this.type = type;
            tv.setTextColor(color(FOREGROUNDS[type - 1]));
            tv.setBackground(new CellBackground(myContext(), color(BACKGROUNDS[type - 1]),
                    dp2px(0.5f), color(M_COLOR_OUTLINE_VARIANT)));
            tv.setInvalidator(() -> CanvasColorHolder.this.invalidate());
        }

        // 绑定后按类型修正前景色
        @Override
        public void bind(int col, int row) {
            super.bind(col, row);
            tv.setTextColor(color(FOREGROUNDS[type - 1]));
        }

        // 回收时复位按下态
        @Override
        public void onRecycled() {
            tv.setDetached();
            super.onRecycled();
        }

        // 按下/抬起时驱动水波纹
        @Override
        public void onTouchEvent(MotionEvent event) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                tv.setPressed(true, event.getX(), event.getY());
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                tv.setPressed(false, 0, 0);
            }
        }

        @Override
        public void onClick() {
            postText("单击 (" + col + ", " + row + ")");
        }

        @Override
        public void onLongClick() {
            postText("长按 (" + col + ", " + row + ")");
        }

    }

    // 布局端彩色单元格(继承文本单元格，重写背景与前景)
    private class LayoutColorHolder extends LayoutTextHolder {

        private final int type; // 单元格类型

        LayoutColorHolder(Context context, int type) {
            super(context);
            this.type = type;
            var tv = tv();
            tv.setTextColor(color(FOREGROUNDS[type - 1]));
            tv.setBackground(new CellBackground(myContext(), color(BACKGROUNDS[type - 1]),
                    dp2px(0.5f), color(M_COLOR_OUTLINE_VARIANT)));
            tv.setOnClickListener(v -> postText("单击 (" + col + ", " + row + ")"));
            tv.setOnLongClickListener(v -> {
                postText("长按 (" + col + ", " + row + ")");
                return true;
            });
        }

        // 绑定后按类型修正前景色
        @Override
        public void bind(int col, int row) {
            super.bind(col, row);
            tv().setTextColor(color(FOREGROUNDS[type - 1]));
        }

    }

}
