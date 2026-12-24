package com.ahheng.latt2d.demo.grid;

import android.graphics.Canvas;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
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

// 数据动态更新 Demo
public class UpdateGridDemo extends UiPage implements HDSL, UiMod, MResMod {

    private static final int INTERVAL = 1000; // 定时器间隔(毫秒)
    private static final int SINGLE_COL = 1; // 单元格更新目标
    private static final int SINGLE_ROW = 1;
    private static final int COLUMN = 3; // 列更新目标
    private static final int ROW = 6; // 行更新目标
    private static final int RANGE_LEFT_COL = 5; // 范围更新目标(3×3，与列/行更新各隔一格)
    private static final int RANGE_TOP_ROW = 8;
    private static final int RANGE_RIGHT_COL = 7;
    private static final int RANGE_BOTTOM_ROW = 10;

    // 背景色档位(硬编码高对比色，更新时按索引轮换)
    private static final int[] BACKGROUNDS = {
            0xFFE53935, // 红
            0xFFFB8C00, // 橙
            0xFFFDD835, // 黄
            0xFF43A047, // 绿
            0xFF00ACC1, // 青
            0xFF1E88E5, // 蓝
            0xFF8E24AA, // 紫
            0xFFE91E63, // 粉
    };

    // 对应前景色(深底白字，黄底黑字)
    private static final int[] FOREGROUNDS = {
            0xFFFFFFFF, // 红底白字
            0xFFFFFFFF, // 橙底白字
            0xFF212121, // 黄底黑字
            0xFFFFFFFF, // 绿底白字
            0xFFFFFFFF, // 青底白字
            0xFFFFFFFF, // 蓝底白字
            0xFFFFFFFF, // 紫底白字
            0xFFFFFFFF, // 粉底白字
    };

    private LattView lattView; // 单元格画布
    private LattLayout lattLayout; // 单元格布局
    private ViewPager viewPager; // 分页布局
    private BottomNavigationView navigation; // 导航栏

    private final ToggleMenuTemplate debugMenuItem = new ToggleMenuTemplate("调试面板"); // 调试面板菜单
    private final Int32MenuTemplate int32MenuItem = new Int32MenuTemplate(-30, -50, 30, 50); // int32 扩展菜单
    private final RandomSizeAnimator widthMenu = new RandomSizeAnimator(true); // 随机宽度动画
    private final RandomSizeAnimator heightMenu = new RandomSizeAnimator(false); // 随机高度动画
    private final MeasureModeAction measureModeMenu = new MeasureModeAction(); // 测量模式动作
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
            return UpdateGridDemo.this.dp2px(dp);
        }
        @Override
        public void postText(String text) {
            UpdateGridDemo.this.postText(text);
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
    protected void onResume() {
        super.onResume();
        timer.removeCallbacks(updateTick);
        timer.postDelayed(updateTick, INTERVAL);
    }

    @Override
    protected void onPause() {
        timer.removeCallbacks(updateTick); // 后台停刷,回来重新挂上
        super.onPause();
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

    // 当前背景色(硬编码色不走 ResUtils，避免被当资源 ID 解析)
    private int currentBackground() {
        return BACKGROUNDS[colorIndex % BACKGROUNDS.length];
    }

    // 当前前景色
    private int currentForeground() {
        return FOREGROUNDS[colorIndex % FOREGROUNDS.length];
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
                        ((CanvasHolder) holder).bind(col, row); // 绑定实时取当前颜色，屏幕外进来的格子直接是新色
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
                        ((LayoutHolder) holder).bind(col, row); // 绑定实时取当前颜色，屏幕外进来的格子直接是新色
                    }
                });
                lattLayout.setMeasureMode(AndroidViewRenderer.MEASURE_MODE_WIDTH);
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
            tv.setTextSize(dpToPx(14));
            tv.setPadding(dpToPx(8), dpToPx(6));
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
        public void onDraw(Canvas canvas) {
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
