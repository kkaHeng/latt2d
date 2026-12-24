package com.ahheng.latt2d.demo.grid;

import android.graphics.Canvas;
import android.os.Bundle;
import android.view.Gravity;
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
import com.ahheng.latt2d.demo.grid.widget.NoSwipeViewPager;
import com.ahheng.latt2d.demo.util.Int32MenuTemplate;
import com.ahheng.latt2d.demo.util.MeasureModeAction;
import com.ahheng.latt2d.demo.util.RandomSizeAnimator;
import com.ahheng.latt2d.demo.util.ToggleMenuTemplate;
import com.ahheng.latt2d.demo.util.Traveller;
import com.ahheng.latt2d.demo.mod.android.MResMod;
import com.ahheng.latt2d.demo.mod.android.UiMod;
import com.ahheng.latt2d.demo.text.FakeTextView;
import com.ahheng.latt2d.render.AndroidViewRenderer;
import com.ahheng.latt2d.render.canvas.LattView;
import com.ahheng.latt2d.render.layout.LattLayout;
import com.google.android.material.bottomnavigation.BottomNavigationView;

// 触摸事件 Demo
public class TouchGridDemo extends UiPage implements HDSL, UiMod, MResMod {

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
            return TouchGridDemo.this.dp2px(dp);
        }
        @Override
        public void postText(String text) {
            TouchGridDemo.this.postText(text);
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
            return TouchGridDemo.this.dp2px(dp);
        }
        @Override
        public void postText(String text) {
            TouchGridDemo.this.postText(text);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("触摸事件");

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
                    public LattView.LattHolder onCreateLattHolder(int type) {
                        return new CanvasHolder();
                    }
                    @Override
                    public void onBindLattHolder(LattView.LattHolder holder, int col, int row) {
                        ((CanvasHolder) holder).bind(col, row);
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
                    public LattLayout.LattHolder onCreateLattHolder(int type) {
                        return new LayoutHolder();
                    }
                    @Override
                    public void onBindLattHolder(LattLayout.LattHolder holder, int col, int row) {
                        ((LayoutHolder) holder).bind(col, row);
                    }
                });
                lattLayout.setMeasureMode(AndroidViewRenderer.MEASURE_MODE_WIDTH);
                lattLayout.seek(0, 0);
            });
        }).get();
    }

    // 画布单元格(背景委托 Drawable:边框 + 水波纹，点击/长按由宿主分发)
    private class CanvasHolder extends LattView.LattHolder {

        private final FakeTextView tv = new FakeTextView(); // 模拟文本单元
        private int col; // 当前列
        private int row; // 当前行

        CanvasHolder() {
            tv.setTextSize(dpToPx(18));
            tv.setPadding(dpToPx(16), dpToPx(12));
            tv.setCentered(true);
            tv.setInvalidator(() -> CanvasHolder.this.invalidate()); // 背景重绘请求接到宿主
            // 组合背景:底色 + 边框 + 系统水波纹
            tv.setBackground(new CellBackground(myContext(), 0, dp2px(0.5f), color(M_COLOR_OUTLINE_VARIANT)));
        }

        // 绑定逻辑坐标(内容即坐标本身，正常走测量)
        void bind(int col, int row) {
            this.col = col;
            this.row = row;
            tv.setAttached();
            tv.setText("(" + col + ", " + row + ")");
            tv.setTextColor(color(M_COLOR_ON_SURFACE));
        }

        // 回收时解绑:复位按下态并立即停止水波纹动画
        @Override
        public void onRecycled() {
            tv.setDetached();
            super.onRecycled();
        }

        @Override
        public void onMeasure(boolean hasFixedWidth, boolean hasFixedHeight, int width, int height) {
            tv.measure(hasFixedWidth, hasFixedHeight, width, height);
            setMeasuredDimension(tv.getMeasuredWidth(), tv.getMeasuredHeight());
        }

        @Override
        public void onDraw(Canvas canvas) {
            tv.draw(canvas, getWidth(), getHeight());
        }

        // 触目时以按下点为热点展开水波纹，抬起释放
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

    // 布局单元格(水波纹背景，点击/长按用视图自身监听)
    private class LayoutHolder extends LattLayout.LattHolder {

        private int col; // 当前列
        private int row; // 当前行

        LayoutHolder() {
            super(Text(tv -> {
                tv.textSizeDp(18)
                .paddingHorizontalDp(16)
                .paddingVerticalDp(12)
                .gravity(Gravity.CENTER)
                .background(new CellBackground(myContext(), 0, dp2px(0.5f), color(M_COLOR_OUTLINE_VARIANT)));
            }).get());
            var tv = (TextView) contentView;
            tv.setOnClickListener(v -> postText("单击 (" + col + ", " + row + ")"));
            tv.setOnLongClickListener(v -> {
                postText("长按 (" + col + ", " + row + ")");
                return true;
            });
        }

        // 绑定逻辑坐标(内容即坐标本身)
        void bind(int col, int row) {
            this.col = col;
            this.row = row;
            var tv = (TextView) contentView;
            tv.setText("(" + col + ", " + row + ")");
            tv.setTextColor(color(M_COLOR_ON_SURFACE));
        }

    }

}
