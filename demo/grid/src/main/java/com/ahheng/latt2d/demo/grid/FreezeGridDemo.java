package com.ahheng.latt2d.demo.grid;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Bundle;
import android.view.Choreographer;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.SubMenu;
import android.view.View;
import android.widget.FrameLayout;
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
import com.ahheng.latt2d.render.AndroidViewRenderer;
import com.ahheng.latt2d.render.canvas.LattView;
import com.ahheng.latt2d.render.layout.LattLayout;
import com.ahheng.latt2d.service.MergeManager;
import com.ahheng.latt2d.service.MergeRect;
import com.google.android.material.bottomnavigation.BottomNavigationView;

import java.util.NoSuchElementException;

// 冻结窗格 Demo(预置表格，支持冻结、合并、随机尺寸、快速旅行与 Int32 扩展)
public class FreezeGridDemo extends UiPage implements HDSL, UiMod, MResMod {

    private static final int COLUMN_COUNT = 12; // 列数
    private static final int ROW_COUNT = 201; // 行数(含表头)
    private static final String[] HEADERS = {
        "编号", "名称", "数量", "单价", "金额", "备注",
        "类别", "库存", "状态", "负责", "日期", "说明"
    }; // 表头
    private static final String[] NAMES = {
        "苹果", "香蕉", "橙子", "葡萄", "西瓜", "芒果", "梨子", "蜜桃", "李子", "樱桃",
        "柚子", "柠檬", "草莓", "蓝莓", "荔枝", "龙眼", "石榴", "柿子", "杨桃", "菠萝"
    }; // 名称列
    private static final String[] CATEGORIES = {"水果", "蔬菜", "肉蛋", "乳品", "粮油", "干货"}; // 类别列
    private static final String[] PERSONS = {"张三", "李四", "王五", "赵六", "钱七", "孙八"}; // 负责列

    // 合并块固定颜色池，按主格坐标哈希取色(两端一致)
    private static final int[] MERGE_COLOR_POOL = {
        0xFFE53935, // 红
        0xFFFB8C00, // 橙
        0xFFFDD835, // 明黄
        0xFF43A047, // 绿
        0xFF00897B, // 青绿
        0xFF00ACC1, // 青
        0xFF1E88E5, // 亮蓝
        0xFF1565C0, // 深蓝
        0xFF6D4C41, // 棕
        0xFF9E9D24, // 橄榄绿
        0xFFFFB300, // 琥珀
        0xFFD81B60, // 玫红
        0xFF40C4FF, // 天蓝
        0xFF00838F, // 深青
        0xFF7CB342, // 草绿
        0xFFFF7043  // 珊瑚橙
    }; // 高区分度颜色池

    private LattView lattView; // 单元格画布
    private LattLayout lattLayout; // 单元格布局
    private ViewPager viewPager; // 分页布局
    private BottomNavigationView navigation; // 导航栏
    private SelectionOverlay canvasOverlay; // 画布端选区覆盖层
    private SelectionOverlay layoutOverlay; // 布局端选区覆盖层

    // 框选状态(两端各自独立)
    private boolean canvasSelecting;
    private int cStartCol, cStartRow, cEndCol, cEndRow;

    private boolean layoutSelecting;
    private int lStartCol, lStartRow, lEndCol, lEndRow;

    private final ToggleMenuTemplate debugMenuItem = new ToggleMenuTemplate("调试面板"); // 调试面板菜单
    private final Int32MenuTemplate int32MenuItem = new Int32MenuTemplate(0, 0, COLUMN_COUNT - 1, ROW_COUNT - 1); // int32 扩展菜单
    private final RandomSizeAnimator widthMenu = new RandomSizeAnimator(true); // 随机宽度动画
    private final RandomSizeAnimator heightMenu = new RandomSizeAnimator(false); // 随机高度动画
    private final MeasureModeAction measureModeMenu = new MeasureModeAction(); // 测量模式动作
    private boolean freezeApplied; // 是否已应用过冻结配置
    private int selectedFreezeRows = 1; // 当前选择冻结行数
    private int selectedFreezeCols = 1; // 当前选择冻结列数
    private int appliedFreezeRows = 1; // 已应用冻结行数
    private int appliedFreezeCols = 1; // 已应用冻结列数
    private MenuItem[] freezeRowItems; // 冻结行数菜单项
    private MenuItem[] freezeColItems; // 冻结列数菜单项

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
            return FreezeGridDemo.this.dp2px(dp);
        }
        @Override
        public void postText(String text) {
            FreezeGridDemo.this.postText(text);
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
            return FreezeGridDemo.this.dp2px(dp);
        }
        @Override
        public void postText(String text) {
            FreezeGridDemo.this.postText(text);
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
            if (viewPager == null) return null;
            return viewPager.getCurrentItem() == 0 ? lattView : lattLayout;
        }
    });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("冻结窗格");

        widthMenu.addTarget(canvasSizeTarget);
        widthMenu.addTarget(layoutSizeTarget);
        heightMenu.addTarget(canvasSizeTarget);
        heightMenu.addTarget(layoutSizeTarget);
        measureModeMenu.addTarget(() -> lattView);
        measureModeMenu.addTarget(() -> lattLayout);

        setContentView(Linear(pageLayout -> {
            pageLayout.size(-1, -1)
            .vertical();
            pageLayout.layout(NoSwipeViewPager.class, new LinearLayout.LayoutParams(-1, 0, 1), vp -> {
                viewPager = vp.ref();
                viewPager.setAdapter(new UiPageAdapter(canvasPage(), layoutPage()));
                viewPager.addOnPageChangeListener(new ViewPager.SimpleOnPageChangeListener() {
                    @Override
                    public void onPageSelected(int position) {
                        if (navigation != null) navigation.setSelectedItemId(position);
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

        debugMenuItem.setOnChange(() -> {
            if (lattView != null) lattView.setDebugPanelEnabled(debugMenuItem.isChecked());
            if (lattLayout != null) lattLayout.setDebugPanelEnabled(debugMenuItem.isChecked());
        });
        int32MenuItem.setOnChange(() -> {
            widthMenu.cancelAnimator();
            heightMenu.cancelAnimator();
            lattView.snap();
            lattLayout.snap();
        });
        applyFreeze();
    }

    @Override
    protected void onDestroy() {
        widthMenu.cancelAnimator();
        heightMenu.cancelAnimator();
        if (canvasOverlay != null) {
            canvasOverlay.stopSelection();
            canvasOverlay = null;
        }
        if (layoutOverlay != null) {
            layoutOverlay.stopSelection();
            layoutOverlay = null;
        }
        if (lattView != null) {
            lattView.setAdapter(null);
            lattView = null;
        }
        if (lattLayout != null) {
            lattLayout.setAdapter(null);
            lattLayout = null;
        }
        if (viewPager != null) {
            viewPager.setAdapter(null);
            viewPager = null;
        }
        super.onDestroy();
    }

    // 把菜单选择同步到两个渲染端
    private void applyFreeze() {
        int rows = selectedFreezeRows;
        int cols = selectedFreezeCols;
        if (freezeApplied && rows == appliedFreezeRows && cols == appliedFreezeCols) return;
        if (crosses(lattView, cols, rows) || crosses(lattLayout, cols, rows)) {
            selectedFreezeRows = appliedFreezeRows;
            selectedFreezeCols = appliedFreezeCols;
            selectFreezeMenu(freezeRowItems, appliedFreezeRows);
            selectFreezeMenu(freezeColItems, appliedFreezeCols);
            postText("冻结失败: 存在跨越冻结线的合并块");
            return;
        }
        try {
            applyFreeze(lattView, rows, cols);
            applyFreeze(lattLayout, rows, cols);
            appliedFreezeRows = rows;
            appliedFreezeCols = cols;
            freezeApplied = true;
        } catch (RuntimeException e) {
            selectedFreezeRows = appliedFreezeRows;
            selectedFreezeCols = appliedFreezeCols;
            selectFreezeMenu(freezeRowItems, appliedFreezeRows);
            selectFreezeMenu(freezeColItems, appliedFreezeCols);
            try {
                applyFreeze(lattView, appliedFreezeRows, appliedFreezeCols);
                applyFreeze(lattLayout, appliedFreezeRows, appliedFreezeCols);
            } catch (RuntimeException ignored) {
            }
            postText("冻结失败: " + e.getMessage());
        }
    }

    // 回滚冻结数量菜单的选中项
    private void selectFreezeMenu(MenuItem[] items, int value) {
        if (items == null || value < 0 || value >= items.length) return;
        items[value].setChecked(true);
    }

    // 构建冻结数量单选菜单
    private MenuItem[] addFreezeCountMenu(CharSequence title, int selected, boolean rows) {
        SubMenu menu = addSubMenu(title);
        int group = menu.getItem().getItemId();
        String[] labels = rows
                ? new String[]{"不冻结", "冻结 1 行", "冻结 2 行", "冻结 3 行"}
                : new String[]{"不冻结", "冻结 1 列", "冻结 2 列", "冻结 3 列"};
        MenuItem[] items = new MenuItem[labels.length];
        for (int i = 0; i < labels.length; i++) {
            items[i] = addMenuItem(menu, group, labels[i]);
        }
        menu.setGroupCheckable(group, true, true);
        if (selected >= 0 && selected < items.length) items[selected].setChecked(true);
        for (int i = 0; i < items.length; i++) {
            final int value = i;
            items[i].setOnMenuItemClickListener(item -> {
                if (!item.isChecked()) {
                    item.setChecked(true);
                    if (rows) selectedFreezeRows = value; else selectedFreezeCols = value;
                    applyFreeze();
                }
                return true;
            });
        }
        return items;
    }

    @Override
    protected void onCreateMenuItems() {
        addMenuItem(debugMenuItem);
        addMenuItem(int32MenuItem);
        freezeRowItems = addFreezeCountMenu("冻结行数", selectedFreezeRows, true);
        freezeColItems = addFreezeCountMenu("冻结列数", selectedFreezeCols, false);
        addMenuItem("清空合并").setOnMenuItemClickListener(item -> {
            clearAllMerges();
            return true;
        });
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

    private void applyFreeze(AndroidViewRenderer renderer, int rows, int cols) {
        if (renderer == null) return;
        renderer.setFreezeRows(rows);
        renderer.setFreezeCols(cols);
    }

    private boolean crosses(AndroidViewRenderer renderer, int cols, int rows) {
        if (renderer == null) return false;
        MergeManager mm = renderer.getMergeManager();
        return mm != null && mm.hasCrossingFreeze(cols, rows);
    }

    // 画布端页面
    private View canvasPage() {
        canvasOverlay = new SelectionOverlay(myContext(), true);
        canvasOverlay.setVisibility(View.GONE);
        canvasOverlay.setClickable(false);
        return Linear(page -> {
            page.size(-1, -1)
            .vertical();
            page.layout(FrameLayout.class, new LinearLayout.LayoutParams(-1, 0, 1), fl -> {
                fl.size(-1, -1);
                fl.view(LattView.class, new FrameLayout.LayoutParams(-1, -1), latt -> {
                    lattView = latt.ref();
                    lattView.setAdapter(new LattViewAdapter(myContext(),
                        () -> int32MenuItem.getLeftBound(),
                        () -> int32MenuItem.getTopBound(),
                        () -> int32MenuItem.getRightBound(),
                        () -> int32MenuItem.getBottomBound()
                    ) {
                        @Override
                        public LattView.LattHolder onCreateLattHolder(int type) {
                            return new MergeCanvasHolder();
                        }
                        @Override
                        public void onBindLattHolder(LattView.LattHolder holder, int col, int row) {
                            MergeRect rect = lattView.getMergeAt(col, row);
                            ((MergeCanvasHolder) holder).applyMergeStyle(rect != null ? rect
                                    : lattView.getMergeAt(holder.getCol(), holder.getRow()));
                        }
                    });
                    lattView.setMeasureMode(measureModeMenu.getMode());
                    lattView.seek(0, 0);
                });
                fl.view(canvasOverlay, v -> v.size(-1, -1));
            });
        }).get();
    }

    // 布局端页面
    private View layoutPage() {
        layoutOverlay = new SelectionOverlay(myContext(), false);
        layoutOverlay.setVisibility(View.GONE);
        layoutOverlay.setClickable(false);
        return Linear(page -> {
            page.size(-1, -1)
            .vertical();
            page.layout(FrameLayout.class, new LinearLayout.LayoutParams(-1, 0, 1), fl -> {
                fl.size(-1, -1);
                fl.layout(LattLayout.class, new FrameLayout.LayoutParams(-1, -1), latt -> {
                    lattLayout = latt.ref();
                    lattLayout.setAdapter(new LattLayoutAdapter(myContext(),
                        () -> int32MenuItem.getLeftBound(),
                        () -> int32MenuItem.getTopBound(),
                        () -> int32MenuItem.getRightBound(),
                        () -> int32MenuItem.getBottomBound()
                    ) {
                        @Override
                        public LattLayout.LattHolder onCreateLattHolder(int type) {
                            return new MergeLayoutHolder();
                        }
                        @Override
                        public void onBindLattHolder(LattLayout.LattHolder holder, int col, int row) {
                            MergeRect rect = lattLayout.getMergeAt(col, row);
                            ((MergeLayoutHolder) holder).applyMergeStyle(rect != null ? rect
                                    : lattLayout.getMergeAt(holder.getCol(), holder.getRow()));
                        }
                    });
                    lattLayout.setMeasureMode(measureModeMenu.getMode());
                    lattLayout.seek(0, 0);
                });
                fl.view(layoutOverlay, v -> v.size(-1, -1));
            });
        }).get();
    }

    // 预置表格内容
    private static String cellText(int col, int row) {
        if (col < 0 || col >= COLUMN_COUNT || row < 0 || row >= ROW_COUNT) {
            return "(" + col + ", " + row + ")";
        }
        if (row == 0) return HEADERS[col];
        int index = row - 1;
        switch (col) {
            case 0:
                return String.valueOf(row);
            case 1:
                return NAMES[index % NAMES.length];
            case 2:
                return String.valueOf((index % 9) + 1);
            case 3:
                return String.valueOf(10 + (index % 5) * 2);
            case 4:
                return String.valueOf(((index % 9) + 1) * (10 + (index % 5) * 2));
            case 5:
                return index % 3 == 0 ? "急" : index % 3 == 1 ? "正常" : "缓";
            case 6:
                return CATEGORIES[index % CATEGORIES.length];
            case 7:
                return String.valueOf((index * 7) % 120);
            case 8:
                return index % 4 == 0 ? "在售" : index % 4 == 1 ? "缺货" : index % 4 == 2 ? "下架" : "补货";
            case 9:
                return PERSONS[index % PERSONS.length];
            case 10:
                return (index % 9 + 1) + "/" + (index % 9 + 1);
            default:
                return index % 2 == 0 ? "常规" : "新品";
        }
    }

    private String mergeRangeText(MergeRect rect) {
        return "[" + rect.colStart + ", " + rect.rowStart + "] ~ [" + rect.colEnd + ", " + rect.rowEnd + "]";
    }

    // 框选矩形轨道闭区间(已排序)
    private MergeRect currentCanvasRect() {
        return new MergeRect(Math.min(cStartCol, cEndCol), Math.min(cStartRow, cEndRow),
                Math.max(cStartCol, cEndCol), Math.max(cStartRow, cEndRow));
    }

    private MergeRect currentLayoutRect() {
        return new MergeRect(Math.min(lStartCol, lEndCol), Math.min(lStartRow, lEndRow),
                Math.max(lStartCol, lEndCol), Math.max(lStartRow, lEndRow));
    }

    private void finishCanvasSelection() {
        if (!canvasSelecting) return;
        canvasSelecting = false;
        MergeRect rect = currentCanvasRect();
        if (rect.colStart != rect.colEnd || rect.rowStart != rect.rowEnd) {
            doMergeRange(rect);
        }
        if (lattView != null) lattView.requestDisallowInterceptTouchEvent(false);
        if (canvasOverlay != null) canvasOverlay.stopSelection();
    }

    private void finishLayoutSelection() {
        if (!layoutSelecting) return;
        layoutSelecting = false;
        MergeRect rect = currentLayoutRect();
        if (rect.colStart != rect.colEnd || rect.rowStart != rect.rowEnd) {
            doMergeRange(rect);
        }
        if (lattLayout != null) lattLayout.requestDisallowInterceptTouchEvent(false);
        if (layoutOverlay != null) layoutOverlay.stopSelection();
    }

    private void doMergeRange(MergeRect rect) {
        try {
            if (lattView != null) lattView.mergeRect(rect.colStart, rect.rowStart, rect.colEnd, rect.rowEnd);
            if (lattLayout != null) lattLayout.mergeRect(rect.colStart, rect.rowStart, rect.colEnd, rect.rowEnd);
            postText("合并 " + mergeRangeText(rect));
        } catch (IllegalArgumentException e) {
            postText("合并失败: " + e.getMessage());
        }
    }

    // 按主格坐标哈希从固定颜色池取色
    private int mergeFillColor(int col, int row) {
        int h = col * 0x9E3779B1 ^ Integer.rotateLeft(row * 0x85EBCA77, 13);
        h ^= h >>> 16;
        return MERGE_COLOR_POOL[(h & 0x7fffffff) % MERGE_COLOR_POOL.length];
    }

    // 按背景亮度选黑字或白字保证对比度
    private static int contrastTextColor(int bg) {
        double luma = (0.299 * ((bg >> 16) & 0xff) + 0.587 * ((bg >> 8) & 0xff) + 0.114 * (bg & 0xff)) / 255.0;
        return luma > 0.55 ? 0xFF212121 : 0xFFFFFFFF;
    }

    private void clearAllMerges() {
        if (lattView != null) lattView.clearMerges();
        if (lattLayout != null) lattLayout.clearMerges();
    }

    private void unmergeBoth(int masterCol, int masterRow) {
        if (lattView != null) lattView.unmergeMaster(masterCol, masterRow);
        if (lattLayout != null) lattLayout.unmergeMaster(masterCol, masterRow);
    }

    // 表格单元格公共样式
    private int tableFill(int col, int row) {
        if (col < 0 || col >= COLUMN_COUNT || row < 0 || row >= ROW_COUNT) return Color.TRANSPARENT;
        if (row == 0) return color(MResMod.M_COLOR_TERTIARY_CONTAINER);
        if (col == 0) return color(MResMod.M_COLOR_SURFACE_VARIANT);
        return Color.TRANSPARENT;
    }

    private int tableTextColor(int col, int row) {
        if (col < 0 || col >= COLUMN_COUNT || row < 0 || row >= ROW_COUNT) {
            return color(MResMod.M_COLOR_ON_SURFACE);
        }
        if (row == 0) return color(MResMod.M_COLOR_ON_TERTIARY_CONTAINER);
        if (col == 0) return color(MResMod.M_COLOR_ON_SURFACE_VARIANT);
        return color(MResMod.M_COLOR_ON_SURFACE);
    }

    // 选区动画覆盖层：只画不拦截，用帧回调平滑追随目标网格线并精确吸附
    private class SelectionOverlay extends View implements Choreographer.FrameCallback {

        private final boolean forCanvas; // true 跟随 LattView，false 跟随 LattLayout
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG); // 半透明白色填充
        private final Paint outerBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG); // 外圈深色衬边
        private final Paint innerBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG); // 1dp 白色圆角内框
        private final RectF rect = new RectF(); // 当前动画显示矩形
        private final RectF targetRect = new RectF(); // 目标网格矩形
        private final float cornerRadius; // 圆角半径
        private final float borderWidth; // 边框宽
        private long lastFrameTime; // 上一帧纳秒时间
        private boolean running; // 是否已挂载帧回调

        SelectionOverlay(android.content.Context context, boolean forCanvas) {
            super(context);
            this.forCanvas = forCanvas;
            fillPaint.setColor(0x4DFFFFFF);
            outerBorderPaint.setStyle(Paint.Style.STROKE);
            outerBorderPaint.setStrokeWidth(dp2px(3f));
            outerBorderPaint.setColor(0x8A000000);
            innerBorderPaint.setStyle(Paint.Style.STROKE);
            borderWidth = dp2px(1f);
            innerBorderPaint.setStrokeWidth(borderWidth);
            innerBorderPaint.setColor(Color.WHITE);
            cornerRadius = dp2px(8f);
        }

        // 选区开始时启动帧回调
        void startSelection(MergeRect initial) {
            computeTargetRect(initial);
            rect.set(targetRect);
            lastFrameTime = 0;
            running = true;
            setVisibility(View.VISIBLE);
            Choreographer.getInstance().postFrameCallback(this);
            invalidate();
        }

        // 目标坐标变化时更新目标网格矩形并重新唤醒帧回调
        void updateTarget(MergeRect next) {
            computeTargetRect(next);
            if (!running) {
                running = true;
                setVisibility(View.VISIBLE);
                lastFrameTime = 0;
            }
            Choreographer.getInstance().removeFrameCallback(this);
            Choreographer.getInstance().postFrameCallback(this);
        }

        void stopSelection() {
            running = false;
            Choreographer.getInstance().removeFrameCallback(this);
            setVisibility(View.GONE);
        }

        @Override
        protected void onDetachedFromWindow() {
            running = false;
            Choreographer.getInstance().removeFrameCallback(this);
            super.onDetachedFromWindow();
        }

        @Override
        public void doFrame(long frameTimeNanos) {
            if (!running) return;
            boolean active = forCanvas ? canvasSelecting : layoutSelecting;
            if (!active) {
                running = false;
                setVisibility(View.GONE);
                return;
            }
            MergeRect cur = forCanvas ? currentCanvasRect() : currentLayoutRect();
            computeTargetRect(cur);

            float dt = lastFrameTime == 0 ? 1f / 60f : Math.min((frameTimeNanos - lastFrameTime) / 1_000_000_000f, 0.05f);
            lastFrameTime = frameTimeNanos;
            float k = 1f - (float) Math.exp(-22.0 * dt);

            float dl = targetRect.left - rect.left;
            float dtTop = targetRect.top - rect.top;
            float dr = targetRect.right - rect.right;
            float db = targetRect.bottom - rect.bottom;

            if (Math.abs(dl) < 0.5f && Math.abs(dtTop) < 0.5f && Math.abs(dr) < 0.5f && Math.abs(db) < 0.5f) {
                rect.set(targetRect);
                invalidate();
                running = false;
                return;
            }

            rect.left += dl * k;
            rect.top += dtTop * k;
            rect.right += dr * k;
            rect.bottom += db * k;
            invalidate();
            Choreographer.getInstance().postFrameCallback(this);
        }

        private void computeTargetRect(MergeRect r) {
            AndroidViewRenderer renderer = forCanvas ? lattView : lattLayout;
            if (renderer == null) return;
            targetRect.left = renderer.getColX(r.colStart);
            targetRect.top = renderer.getRowY(r.rowStart);
            targetRect.right = renderer.getColX(r.colEnd) + renderer.getColWidth(r.colEnd);
            targetRect.bottom = renderer.getRowY(r.rowEnd) + renderer.getRowHeight(r.rowEnd);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (!running && rect.width() <= 0) return;
            float r = cornerRadius;
            canvas.drawRoundRect(rect, r, r, fillPaint);
            canvas.drawRoundRect(rect, r, r, outerBorderPaint);
            canvas.drawRoundRect(rect, r, r, innerBorderPaint);
        }
    }

    // 画布端合并单元格(合并块只显示区间；长按普通格进入框选)
    private class MergeCanvasHolder extends CanvasTextHolder {

        private final CellBackground bg = new CellBackground(FreezeGridDemo.this.myContext(), 0, dp2px(0.5f), color(M_COLOR_OUTLINE_VARIANT));
        private int masterCol;
        private int masterRow;
        private MergeRect boundRect;

        MergeCanvasHolder() {
            super(FreezeGridDemo.this.myContext());
            tv.setBackground(bg);
            tv.setInvalidator(() -> MergeCanvasHolder.this.invalidate());
        }

        void applyMergeStyle(MergeRect rect) {
            boundRect = rect;
            masterCol = getCol();
            masterRow = getRow();
            tv.setAttached();
            if (rect != null) {
                masterCol = rect.colStart;
                masterRow = rect.rowStart;
                int fill = mergeFillColor(rect.colStart, rect.rowStart);
                tv.setText(mergeRangeText(rect));
                bg.fill(fill).stroke(dp2px(1), color(M_COLOR_ON_PRIMARY_CONTAINER));
                tv.setTextColor(contrastTextColor(fill));
            } else {
                tv.setText(cellText(masterCol, masterRow));
                bg.fill(tableFill(masterCol, masterRow)).stroke(dp2px(0.5f), color(M_COLOR_OUTLINE_VARIANT));
                tv.setTextColor(tableTextColor(masterCol, masterRow));
            }
        }

        @Override
        public void onRecycled() {
            tv.setDetached();
            super.onRecycled();
        }

        @Override
        public void onTouchEvent(MotionEvent event) {
            int action = event.getActionMasked();
            if (canvasSelecting) {
                tv.setPressed(false, 0, 0);
                if (action == MotionEvent.ACTION_MOVE || action == MotionEvent.ACTION_DOWN) {
                    float viewX = event.getX() + getLeft();
                    float viewY = event.getY() + getTop();
                    try {
                        cEndCol = lattView.findColumn(viewX);
                        cEndRow = lattView.findRow(viewY);
                    } catch (NoSuchElementException | IllegalStateException ignored) {
                    }
                    if (canvasOverlay != null) canvasOverlay.updateTarget(currentCanvasRect());
                } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    if (action == MotionEvent.ACTION_UP) {
                        finishCanvasSelection();
                    } else {
                        canvasSelecting = false;
                        if (lattView != null) lattView.requestDisallowInterceptTouchEvent(false);
                        if (canvasOverlay != null) canvasOverlay.stopSelection();
                    }
                }
                return;
            }
            if (action == MotionEvent.ACTION_DOWN) {
                tv.setPressed(true, event.getX(), event.getY());
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                tv.setPressed(false, 0, 0);
            }
        }

        @Override
        public void onClick() {
            if (canvasSelecting) return;
            postText(boundRect != null
                ? "单击合并区间 " + mergeRangeText(boundRect)
                : "单击 (" + masterCol + ", " + masterRow + ")：" + cellText(masterCol, masterRow));
        }

        @Override
        public void onLongClick() {
            if (boundRect != null) {
                postText("拆分合并 " + mergeRangeText(boundRect));
                unmergeBoth(masterCol, masterRow);
            } else {
                lattView.cancelUserInput();
                requestDisallowInterceptTouchEvent(true);
                canvasSelecting = true;
                cStartCol = cEndCol = getCol();
                cStartRow = cEndRow = getRow();
                tv.setPressed(false, 0, 0);
                if (canvasOverlay != null) canvasOverlay.startSelection(currentCanvasRect());
                postText("选择起点 (" + cStartCol + ", " + cStartRow + ")，继续拖动，松手合并");
            }
        }
    }

    // 布局端合并单元格(合并块只显示区间；长按普通格进入框选)
    private class MergeLayoutHolder extends LayoutTextHolder {

        private final CellBackground bg = new CellBackground(FreezeGridDemo.this.myContext(), 0, dp2px(0.5f), color(M_COLOR_OUTLINE_VARIANT));
        private int masterCol;
        private int masterRow;
        private MergeRect boundRect;

        MergeLayoutHolder() {
            super(FreezeGridDemo.this.myContext());
            tv().setBackground(bg);
            tv().setOnClickListener(v -> {
                if (!layoutSelecting) {
                    postText(boundRect != null
                        ? "单击合并区间 " + mergeRangeText(boundRect)
                        : "单击 (" + masterCol + ", " + masterRow + ")：" + cellText(masterCol, masterRow));
                }
            });
            tv().setOnLongClickListener(v -> {
                if (boundRect != null) {
                    postText("拆分合并 " + mergeRangeText(boundRect));
                    unmergeBoth(masterCol, masterRow);
                } else {
                    lattLayout.cancelUserInput();
                    lattLayout.requestDisallowInterceptTouchEvent(true);
                    layoutSelecting = true;
                    lStartCol = lEndCol = getCol();
                    lStartRow = lEndRow = getRow();
                    tv().setPressed(false);
                    if (layoutOverlay != null) layoutOverlay.startSelection(currentLayoutRect());
                    postText("选择起点 (" + lStartCol + ", " + lStartRow + ")，继续拖动，松手合并");
                }
                return true;
            });
            tv().setOnTouchListener((v, event) -> {
                if (!layoutSelecting) return false;
                int action = event.getActionMasked();
                if (action == MotionEvent.ACTION_MOVE || action == MotionEvent.ACTION_DOWN) {
                    float viewX = event.getX() + contentView.getLeft();
                    float viewY = event.getY() + contentView.getTop();
                    try {
                        lEndCol = lattLayout.findColumn(viewX);
                        lEndRow = lattLayout.findRow(viewY);
                    } catch (NoSuchElementException | IllegalStateException ignored) {
                    }
                    if (layoutOverlay != null) layoutOverlay.updateTarget(currentLayoutRect());
                    return true;
                }
                if (action == MotionEvent.ACTION_UP) {
                    finishLayoutSelection();
                    return true;
                }
                if (action == MotionEvent.ACTION_CANCEL) {
                    layoutSelecting = false;
                    lattLayout.requestDisallowInterceptTouchEvent(false);
                    if (layoutOverlay != null) layoutOverlay.stopSelection();
                    return true;
                }
                return true;
            });
        }

        void applyMergeStyle(MergeRect rect) {
            boundRect = rect;
            masterCol = getCol();
            masterRow = getRow();
            if (rect != null) {
                masterCol = rect.colStart;
                masterRow = rect.rowStart;
                int fill = mergeFillColor(rect.colStart, rect.rowStart);
                tv().setText(mergeRangeText(rect));
                bg.fill(fill).stroke(dp2px(1), color(M_COLOR_ON_PRIMARY_CONTAINER));
                tv().setTextColor(contrastTextColor(fill));
            } else {
                tv().setText(cellText(masterCol, masterRow));
                bg.fill(tableFill(masterCol, masterRow)).stroke(dp2px(0.5f), color(M_COLOR_OUTLINE_VARIANT));
                tv().setTextColor(tableTextColor(masterCol, masterRow));
            }
        }
    }

}
