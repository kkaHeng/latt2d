package com.ahheng.latt2d.demo.grid;

import android.graphics.Canvas;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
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
import com.ahheng.latt2d.demo.menu.impl.BaseMenuItem;
import com.ahheng.latt2d.demo.menu.impl.DebugMenuItem;
import com.ahheng.latt2d.demo.menu.impl.Int32MenuItem;
import com.ahheng.latt2d.demo.menu.impl.RandomSizeMenu;
import com.ahheng.latt2d.demo.menu.impl.TravellerMenuItem;
import com.ahheng.latt2d.demo.mod.android.MResMod;
import com.ahheng.latt2d.demo.mod.android.UiMod;
import com.ahheng.latt2d.demo.text.FakeTextView;
import com.ahheng.latt2d.render.AndroidViewRenderer;
import com.ahheng.latt2d.render.canvas.LattView;
import com.ahheng.latt2d.render.layout.LattLayout;
import com.google.android.material.bottomnavigation.BottomNavigationView;

// 数据动态更新 Demo
public class UpdateGridDemo extends UiPage implements HDSL, UiMod, MResMod {

    private static final int INTERVAL = 1000; // 定时器间隔(毫秒)
    private static final int TYPE_CELL = 0; // 普通单元格(更新目标)
    private static final int TYPE_NULL = 1; // 空单元格(更新范围之外)
    private static final int SINGLE_COL = 1; // 单元格更新目标
    private static final int SINGLE_ROW = 1;
    private static final int COLUMN = 3; // 列更新目标
    private static final int ROW = 6; // 行更新目标
    private static final int RANGE_LEFT_COL = 4; // 范围更新目标
    private static final int RANGE_TOP_ROW = 8;
    private static final int RANGE_RIGHT_COL = 5;
    private static final int RANGE_BOTTOM_ROW = 9;

    // 背景色档位(更新时按索引轮换)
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

    private LattView lattView; // 单元格画布
    private LattLayout lattLayout; // 单元格布局
    private ViewPager viewPager; // 分页布局
    private BottomNavigationView navigation; // 导航栏

    private final DebugMenuItem debugMenuItem = new DebugMenuItem(); // 调试面板菜单
    private final Int32MenuItem int32MenuItem = new Int32MenuItem(-30, -50, 30, 50); // int32 扩展菜单
    private final RandomSizeMenu widthMenu = new RandomSizeMenu(true); // 随机宽度菜单
    private final RandomSizeMenu heightMenu = new RandomSizeMenu(false); // 随机高度菜单
    private final BaseMenuItem sizeMenuItem = new BaseMenuItem("随机调整尺寸", false, null); // 随机尺寸菜单
    private int colorIndex; // 当前颜色索引
    private final Handler timer = new Handler(Looper.getMainLooper()); // 更新定时器

    // 定时器任务:切换颜色索引并驱动局部更新
    private final Runnable updateTick = new Runnable() {
        @Override
        public void run() {
            colorIndex++;
            updateTargets(lattView);
            updateTargets(lattLayout);
            timer.postDelayed(this, INTERVAL);
        }
    };

    // 快速旅行
    private final TravellerMenuItem travellerMenuItem = new TravellerMenuItem(new TravellerMenuItem.Target() {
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
    private final RandomSizeMenu.Target canvasSizeTarget = new RandomSizeMenu.Target() {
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
            return UpdateGridDemo.this.dp2px(dp);
        }
        @Override
        public void postText(String text) {
            UpdateGridDemo.this.postText(text);
        }
    };

    // 布局端尺寸目标
    private final RandomSizeMenu.Target layoutSizeTarget = new RandomSizeMenu.Target() {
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
            return UpdateGridDemo.this.dp2px(dp);
        }
        @Override
        public void postText(String text) {
            UpdateGridDemo.this.postText(text);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("数据更新");

        // 注册菜单
        addMenuItem(debugMenuItem);
        addMenuItem(int32MenuItem);
        sizeMenuItem.addItem(widthMenu);
        sizeMenuItem.addItem(heightMenu);
        addMenuItem(sizeMenuItem);
        addMenuItem(travellerMenuItem);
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
        debugMenuItem.setAction(() -> {
            lattView.setDebugPanelEnabled(debugMenuItem.isChecked());
            lattLayout.setDebugPanelEnabled(debugMenuItem.isChecked());
        });
        // 绑定 int32 扩展菜单
        int32MenuItem.setAction(() -> {
            lattView.snap();
            lattLayout.snap();
        });
        timer.postDelayed(updateTick, INTERVAL);
    }

    @Override
    protected void onDestroy() {
        timer.removeCallbacks(updateTick);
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

    // 单元格类型(只有更新目标存在，其余全部为 null)
    private static int typeOf(int col, int row) {
        if (col == SINGLE_COL && row == SINGLE_ROW) {
            return TYPE_CELL;
        }
        if (col == COLUMN) {
            return TYPE_CELL;
        }
        if (row == ROW) {
            return TYPE_CELL;
        }
        if (col >= RANGE_LEFT_COL && col <= RANGE_RIGHT_COL
                && row >= RANGE_TOP_ROW && row <= RANGE_BOTTOM_ROW) {
            return TYPE_CELL;
        }
        return TYPE_NULL;
    }

    // 驱动全部局部更新 API(不含全屏刷新)
    private void updateTargets(AndroidViewRenderer renderer) {
        if (renderer == null) {
            return;
        }
        renderer.update(SINGLE_COL, SINGLE_ROW); // 单元格
        renderer.updateCol(COLUMN); // 列
        renderer.updateRow(ROW); // 行
        renderer.updateRange(RANGE_LEFT_COL, RANGE_TOP_ROW, RANGE_RIGHT_COL, RANGE_BOTTOM_ROW); // 范围
    }

    // 当前背景色
    private int currentBackground() {
        return color(BACKGROUNDS[colorIndex % BACKGROUNDS.length]);
    }

    // 当前前景色
    private int currentForeground() {
        return color(FOREGROUNDS[colorIndex % FOREGROUNDS.length]);
    }

    // 画布端页面
    private View canvasPage() {
        return Linear(page -> {
            page.size(-1, -1)
            .vertical();
            page.view(LattView.class, new LinearLayout.LayoutParams(-1, 0, 1), latt -> {
                lattView = latt.ref();
                lattView.setMeasureMode(LattView.MEASURE_MODE_WIDTH);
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
                        return type == TYPE_CELL ? new CanvasHolder() : null; // 空单元格:框架跳过绑定与绘制
                    }
                    @Override
                    public void onBindLattHolder(LattView.LattHolder holder, int col, int row) {
                        ((CanvasHolder) holder).bind(col, row);
                    }
                });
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
                lattLayout.setMeasureMode(LattLayout.MEASURE_MODE_WIDTH);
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
                        return type == TYPE_CELL ? new LayoutHolder() : null; // 空单元格:框架跳过绑定与绘制
                    }
                    @Override
                    public void onBindLattHolder(LattLayout.LattHolder holder, int col, int row) {
                        ((LayoutHolder) holder).bind(col, row);
                    }
                });
                lattLayout.seek(0, 0);
            });
        }).get();
    }

    // 画布端单元格(坐标文本 + 水波纹 + 底色)
    private class CanvasHolder extends LattView.LattHolder {

        private final FakeTextView tv = new FakeTextView(); // 模拟文本单元
        private final CellBackground bg; // 组合背景(更新时微调底色)
        private int col; // 当前列
        private int row; // 当前行

        CanvasHolder() {
            tv.setTextSize(dp2px(14));
            tv.setPadding(dp2px(8), dp2px(6));
            tv.setCentered(true);
            tv.setInvalidator(() -> CanvasHolder.this.invalidate());
            bg = new CellBackground(myContext(), currentBackground(), dp2px(0.5f), color(M_COLOR_OUTLINE_VARIANT));
            tv.setBackground(bg);
        }

        // 绑定逻辑坐标并应用当前颜色(更新 API 触发重绑时换色)
        void bind(int col, int row) {
            this.col = col;
            this.row = row;
            tv.setAttached();
            tv.setText("(" + col + ", " + row + ")");
            tv.setTextColor(currentForeground());
            bg.fill(currentBackground());
        }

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
        public void draw(Canvas canvas) {
            tv.draw(canvas, getWidth(), getHeight());
        }

        @Override
        public void onTouchEvent(MotionEvent event) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                tv.setPressed(true, event.getX(), event.getY());
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                tv.setPressed(false, 0, 0);
            }
        }

    }

    // 布局端单元格(TextView 直挂 + 水波纹 + 底色)
    private class LayoutHolder extends LattLayout.LattHolder {

        private final CellBackground bg; // 组合背景(更新时微调底色)
        private int col; // 当前列
        private int row; // 当前行

        LayoutHolder() {
            super(Text(tv -> {
                tv.textSizeDp(14)
                .paddingHorizontalDp(8)
                .paddingVerticalDp(6)
                .gravity(Gravity.CENTER);
            }).get());
            bg = new CellBackground(myContext(), currentBackground(), dp2px(0.5f), color(M_COLOR_OUTLINE_VARIANT));
            contentView.setBackground(bg);
        }

        // 绑定逻辑坐标并应用当前颜色(更新 API 触发重绑时换色)
        void bind(int col, int row) {
            this.col = col;
            this.row = row;
            var tv = (TextView) contentView;
            tv.setText("(" + col + ", " + row + ")");
            tv.setTextColor(currentForeground());
            bg.fill(currentBackground());
        }

    }

}
