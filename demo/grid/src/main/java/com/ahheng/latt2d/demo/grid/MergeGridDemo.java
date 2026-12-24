package com.ahheng.latt2d.demo.grid;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Bundle;
import android.view.Choreographer;
import android.view.Gravity;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.SubMenu;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.viewpager.widget.ViewPager;

import com.ahheng.hdsl.HDSL;
import com.ahheng.latt2d.LayoutModel;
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
import com.ahheng.latt2d.service.MergeRect;
import com.google.android.material.bottomnavigation.BottomNavigationView;

import java.util.NoSuchElementException;
import java.util.Random;

// 合并单元格 Demo(长按普通格进入矩形框选合并，长按合并块拆分)
public class MergeGridDemo extends UiPage implements HDSL, UiMod, MResMod {

    private LattView lattView; // 单元格画布
    private LattLayout lattLayout; // 单元格布局
    private ViewPager viewPager; // 分页布局
    private BottomNavigationView navigation; // 导航栏
    private SelectionOverlay canvasOverlay; // 画布端选区动画覆盖层(只画不拦截)
    private SelectionOverlay layoutOverlay; // 布局端选区动画覆盖层(只画不拦截)

    // 合并块固定颜色池，按主格坐标哈希取色(无需记录状态，两端一致)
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

    // 框选状态(两端各自独立维护，由当前活动的渲染端使用)
    private boolean canvasSelecting;
    private int cStartCol, cStartRow, cEndCol, cEndRow;

    private boolean layoutSelecting;
    private int lStartCol, lStartRow, lEndCol, lEndRow;

    private final ToggleMenuTemplate debugMenuItem = new ToggleMenuTemplate("调试面板"); // 调试面板菜单
    private final Int32MenuTemplate int32MenuItem = new Int32MenuTemplate(-30, -50, 30, 50); // int32 扩展菜单
    private final RandomSizeAnimator widthMenu = new RandomSizeAnimator(true); // 随机宽度动画
    private final RandomSizeAnimator heightMenu = new RandomSizeAnimator(false); // 随机高度动画
    private final MeasureModeAction measureModeMenu = new MeasureModeAction(); // 测量模式动作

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
            return MergeGridDemo.this.dp2px(dp);
        }
        @Override
        public void postText(String text) {
            MergeGridDemo.this.postText(text);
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
            return MergeGridDemo.this.dp2px(dp);
        }
        @Override
        public void postText(String text) {
            MergeGridDemo.this.postText(text);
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

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("合并单元格");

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
        debugMenuItem.setOnChange(() -> {
            lattView.setDebugPanelEnabled(debugMenuItem.isChecked());
            lattLayout.setDebugPanelEnabled(debugMenuItem.isChecked());
        });
        int32MenuItem.setOnChange(() -> {
            widthMenu.cancelAnimator();
            heightMenu.cancelAnimator();
            lattView.snap();
            lattLayout.snap();
        });
    }

    @Override
    protected void onCreateMenuItems() {
        addMenuItem(debugMenuItem);
        addMenuItem(int32MenuItem);
        addMenuItem("合并全屏").setOnMenuItemClickListener(item -> {
            mergeFullScreen();
            return true;
        });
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

    private View canvasPage() {
        canvasOverlay = new SelectionOverlay(myContext(), true);
        canvasOverlay.setVisibility(View.GONE);
        canvasOverlay.setClickable(false); // 只画不拦截，事件仍由下方 LattView 的 TouchTarget 分发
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
                            ((MergeCanvasHolder) holder).applyMergeStyle(rect != null ? rect : lattView.getMergeAt(holder.getCol(), holder.getRow()));
                        }
                    });
                    lattView.setMeasureMode(measureModeMenu.getMode());
                    applyPresetMerges(lattView);
                    lattView.seek(0, 0);
                });
                fl.view(canvasOverlay, v -> v.size(-1, -1));
            });
        }).get();
    }

    private View layoutPage() {
        layoutOverlay = new SelectionOverlay(myContext(), false);
        layoutOverlay.setVisibility(View.GONE);
        layoutOverlay.setClickable(false); // 不接管触摸，事件仍交给下方的长按 TextView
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
                            ((MergeLayoutHolder) holder).applyMergeStyle(rect != null ? rect : lattLayout.getMergeAt(holder.getCol(), holder.getRow()));
                        }
                    });
                    lattLayout.setMeasureMode(measureModeMenu.getMode());
                    applyPresetMerges(lattLayout);
                    lattLayout.seek(0, 0);
                });
                fl.view(layoutOverlay, v -> v.size(-1, -1));
            });
        }).get();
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
            doMergeRange(lattView, rect);
        }
        if (lattView != null) lattView.requestDisallowInterceptTouchEvent(false);
        if (canvasOverlay != null) canvasOverlay.stopSelection();
    }

    private void finishLayoutSelection() {
        if (!layoutSelecting) return;
        layoutSelecting = false;
        MergeRect rect = currentLayoutRect();
        if (rect.colStart != rect.colEnd || rect.rowStart != rect.rowEnd) {
            doMergeRange(lattLayout, rect);
        }
        if (lattLayout != null) lattLayout.requestDisallowInterceptTouchEvent(false);
        if (layoutOverlay != null) layoutOverlay.stopSelection();
    }

    private void doMergeRange(AndroidViewRenderer renderer, MergeRect rect) {
        try {
            renderer.mergeRect(rect.colStart, rect.rowStart, rect.colEnd, rect.rowEnd);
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

    // 贪心铺满当前屏幕：逐格扫描空格，先上下左右微移、再逐级缩小跨度尝试放置，都失败(只剩一格)才放弃该格
    private void mergeFullScreen() {
        AndroidViewRenderer active = viewPager != null && viewPager.getCurrentItem() == 0 ? lattView : lattLayout;
        if (active == null) return;
        LayoutModel model = active.getOriginalLayoutModel();
        if (model == null || model.colStart > model.colEnd || model.rowStart > model.rowEnd) return;

        Random random = new Random();
        // 位移候选偏移(优先原位，然后上下，再左右)
        int[][] shifts = {{0, 0}, {0, -1}, {0, 1}, {0, -2}, {0, 2}, {-1, 0}, {1, 0}, {-2, 0}, {2, 0}};
        int placedCount = 0;
        int r = model.rowStart;
        while (r <= model.rowEnd) {
            int c = model.colStart;
            while (c <= model.colEnd) {
                if (active.getMergeAt(c, r) == null) {
                    int sc = 2 + random.nextInt(5); // 初始随机宽 2~6
                    int sr = 2 + random.nextInt(4); // 初始随机高 2~5
                    boolean ok = false;
                    // 先尝试随机跨度逐级缩小，再兜底尝试 1x2 竖条和 2x1 横条；连最小合并块都放不下才放弃
                    int[][] candidates = {
                        {sc, sr}, {sc, Math.max(2, sr - 1)}, {Math.max(2, sc - 1), Math.max(2, sr - 1)},
                        {2, 2}, {1, 2}, {2, 1}
                    };
                    for (int[] size : candidates) {
                        if (ok) break;
                        for (int[] sh : shifts) {
                            if (tryMergeTile(c + sh[0], r + sh[1], size[0], size[1])) {
                                ok = true;
                                placedCount++;
                                break;
                            }
                        }
                    }
                }
                if (c == model.colEnd) break;
                c++;
            }
            if (r == model.rowEnd) break;
            r++;
        }
        postText("已铺满当前屏幕，共合并 " + placedCount + " 块");
    }

    private boolean tryMergeTile(int col, int row, int spanCols, int spanRows) {
        try {
            MergeRect m = lattView != null ? lattView.merge(col, row, spanCols, spanRows) : null;
            if (lattLayout != null) lattLayout.merge(col, row, spanCols, spanRows);
            return m != null;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private void applyPresetMerges(AndroidViewRenderer renderer) {
        int[][] presets = {
            {0, 0, 3, 2}, {3, 0, 2, 4}, {0, 2, 3, 3},
            {-4, -3, 3, 2}, {-6, 0, 3, 4}, {5, 0, 3, 2},
            {6, 3, 3, 3}, {-3, 4, 3, 2}, {0, -4, 4, 2}
        };
        for (int[] p : presets) {
            try {
                renderer.merge(p[0], p[1], p[2], p[3]);
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    private void clearAllMerges() {
        if (lattView != null) lattView.clearMerges();
        if (lattLayout != null) lattLayout.clearMerges();
    }

    private void unmergeBoth(int masterCol, int masterRow) {
        if (lattView != null) lattView.unmergeMaster(masterCol, masterRow);
        if (lattLayout != null) lattLayout.unmergeMaster(masterCol, masterRow);
    }

    // 选区动画覆盖层：只画不拦截，用帧回调平滑追随目标网格线并精确吸附
    private class SelectionOverlay extends View implements Choreographer.FrameCallback {

        private final boolean forCanvas; // true 跟随 LattView，false 跟随 LattLayout
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG); // 半透明白色填充
        private final Paint outerBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG); // 外圈深色衬边(白底上仍清晰)
        private final Paint innerBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG); // 1dp 白色圆角内框
        private final RectF rect = new RectF(); // 当前动画显示矩形
        private final RectF targetRect = new RectF(); // 目标网格矩形
        private final float cornerRadius; // 圆角半径
        private final float borderWidth; // 1dp 边框宽
        private long lastFrameTime; // 上一帧纳秒时间
        private boolean running; // 是否已挂载帧回调

        SelectionOverlay(android.content.Context context, boolean forCanvas) {
            super(context);
            this.forCanvas = forCanvas;
            fillPaint.setColor(0x4DFFFFFF); // 半透明白色
            outerBorderPaint.setStyle(Paint.Style.STROKE);
            outerBorderPaint.setStrokeWidth(dp2px(3f));
            outerBorderPaint.setColor(0x8A000000); // 外圈半透明深色衬边，白底上衬托白框
            innerBorderPaint.setStyle(Paint.Style.STROKE);
            borderWidth = dp2px(1f); // 1dp 宽
            innerBorderPaint.setStrokeWidth(borderWidth);
            innerBorderPaint.setColor(Color.WHITE); // 白色圆角边框
            cornerRadius = dp2px(8f);
        }

        // 选区开始时启动帧回调
        void startSelection(MergeRect initial) {
            computeTargetRect(initial);
            rect.set(targetRect); // 起点直接就位不飞入
            lastFrameTime = 0;
            running = true;
            setVisibility(View.VISIBLE);
            Choreographer.getInstance().postFrameCallback(this);
            invalidate();
        }

        // 目标坐标变化时更新目标网格矩形并在动画静止时重新唤醒帧回调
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
            // 选区退出或外部取消时同步收尾
            boolean active = forCanvas ? canvasSelecting : layoutSelecting;
            if (!active) {
                running = false;
                setVisibility(View.GONE);
                return;
            }
            // 读取最新目标(若外部刚改)
            MergeRect cur = forCanvas ? currentCanvasRect() : currentLayoutRect();
            computeTargetRect(cur);

            float dt = lastFrameTime == 0 ? 1f / 60f : Math.min((frameTimeNanos - lastFrameTime) / 1_000_000_000f, 0.05f);
            lastFrameTime = frameTimeNanos;
            float k = 1f - (float) Math.exp(-22.0 * dt); // 帧率无关阻尼系数

            float dl = targetRect.left - rect.left;
            float dtTop = targetRect.top - rect.top;
            float dr = targetRect.right - rect.right;
            float db = targetRect.bottom - rect.bottom;

            // 吸附阈值 0.5px：误差足够小时精确贴到网格线上并停帧
            if (Math.abs(dl) < 0.5f && Math.abs(dtTop) < 0.5f && Math.abs(dr) < 0.5f && Math.abs(db) < 0.5f) {
                rect.set(targetRect);
                invalidate();
                running = false; // 静止后不再空转帧回调，下次目标变化再唤醒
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
            // 外圈深色细衬边让白色边框在白底上有反差，内框保持干净的 1dp 圆角白框
            canvas.drawRoundRect(rect, r, r, fillPaint);
            canvas.drawRoundRect(rect, r, r, outerBorderPaint);
            canvas.drawRoundRect(rect, r, r, innerBorderPaint);
        }
    }

    // 画布端合并单元格(合并块只显示区间；长按普通格进入框选)
    private class MergeCanvasHolder extends LattView.LattHolder {

        private final FakeTextView tv = new FakeTextView();
        private final CellBackground bg = new CellBackground(myContext(), 0, dp2px(0.5f), color(M_COLOR_OUTLINE_VARIANT));
        private int masterCol;
        private int masterRow;
        private MergeRect boundRect;

        MergeCanvasHolder() {
            tv.setTextSize(dpToPx(18));
            tv.setPadding(dpToPx(16), dpToPx(12));
            tv.setCentered(true);
            tv.setInvalidator(() -> MergeCanvasHolder.this.invalidate());
            tv.setBackground(bg);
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
                tv.setText("(" + masterCol + ", " + masterRow + ")");
                bg.fill(0).stroke(dp2px(0.5f), color(M_COLOR_OUTLINE_VARIANT));
                tv.setTextColor(color(M_COLOR_ON_SURFACE));
            }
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
                : "单击 (" + masterCol + ", " + masterRow + ")，长按可框选合并");
        }

        @Override
        public void onLongClick() {
            if (boundRect != null) {
                postText("拆分合并 " + mergeRangeText(boundRect));
                unmergeBoth(masterCol, masterRow);
            } else {
                // 长按不松手立即进入选择模式：先取消滚动状态(内部会清不拦截标记)，再申请不拦截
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
    private class MergeLayoutHolder extends LattLayout.LattHolder {

        private final TextView tv;
        private final CellBackground bg;
        private int masterCol;
        private int masterRow;
        private MergeRect boundRect;

        MergeLayoutHolder() {
            super(Text(v -> {
                v.textSizeDp(18)
                .paddingHorizontalDp(16)
                .paddingVerticalDp(12)
                .gravity(Gravity.CENTER)
                .textColor(color(M_COLOR_ON_SURFACE));
            }).get());
            tv = (TextView) contentView;
            bg = new CellBackground(myContext(), 0, dp2px(0.5f), color(M_COLOR_OUTLINE_VARIANT));
            tv.setBackground(bg);
            tv.setOnClickListener(v -> {
                if (!layoutSelecting) {
                    postText(boundRect != null
                        ? "单击合并区间 " + mergeRangeText(boundRect)
                        : "单击 (" + masterCol + ", " + masterRow + ")，长按可框选合并");
                }
            });
            tv.setOnLongClickListener(v -> {
                if (boundRect != null) {
                    postText("拆分合并 " + mergeRangeText(boundRect));
                    unmergeBoth(masterCol, masterRow);
                } else {
                    // 先取消网格滚动状态(内部会清不拦截标记)，再申请父容器不拦截
                    lattLayout.cancelUserInput();
                    lattLayout.requestDisallowInterceptTouchEvent(true);
                    layoutSelecting = true;
                    lStartCol = lEndCol = getCol();
                    lStartRow = lEndRow = getRow();
                    tv.setPressed(false);
                    if (layoutOverlay != null) layoutOverlay.startSelection(currentLayoutRect());
                    postText("选择起点 (" + lStartCol + ", " + lStartRow + ")，继续拖动，松手合并");
                }
                return true;
            });
            tv.setOnTouchListener((v, event) -> {
                if (!layoutSelecting) return false; // 非选择模式交给 View 原生触摸与水波纹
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
                tv.setText(mergeRangeText(rect));
                bg.fill(fill).stroke(dp2px(1), color(M_COLOR_ON_PRIMARY_CONTAINER));
                tv.setTextColor(contrastTextColor(fill));
            } else {
                tv.setText("(" + masterCol + ", " + masterRow + ")");
                bg.fill(0).stroke(dp2px(0.5f), color(M_COLOR_OUTLINE_VARIANT));
                tv.setTextColor(color(M_COLOR_ON_SURFACE));
            }
        }
    }

}
