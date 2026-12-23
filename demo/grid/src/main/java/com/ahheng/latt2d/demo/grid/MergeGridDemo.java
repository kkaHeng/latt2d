package com.ahheng.latt2d.demo.grid;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Bundle;
import android.view.Choreographer;
import android.view.Gravity;
import android.view.MotionEvent;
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
import com.ahheng.latt2d.demo.grid.widget.NoSwipeViewPager;
import com.ahheng.latt2d.demo.menu.impl.BaseMenuItem;
import com.ahheng.latt2d.demo.menu.impl.DebugMenuItem;
import com.ahheng.latt2d.demo.menu.impl.Int32MenuItem;
import com.ahheng.latt2d.demo.menu.impl.MeasureModeMenu;
import com.ahheng.latt2d.demo.menu.impl.TravellerMenuItem;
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

    // 框选状态(两端各自独立维护，由当前活动的渲染端使用)
    private boolean canvasSelecting;
    private int cStartCol, cStartRow, cEndCol, cEndRow;

    private boolean layoutSelecting;
    private int lStartCol, lStartRow, lEndCol, lEndRow;

    private final DebugMenuItem debugMenuItem = new DebugMenuItem(); // 调试面板菜单
    private final Int32MenuItem int32MenuItem = new Int32MenuItem(-30, -50, 30, 50); // int32 扩展菜单
    private final MeasureModeMenu measureModeMenu = new MeasureModeMenu(); // 测量模式菜单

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

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("合并单元格");

        addMenuItem(debugMenuItem);
        addMenuItem(int32MenuItem);
        addMenuItem(new BaseMenuItem("随机合并", false, this::randomMerges));
        addMenuItem(new BaseMenuItem("预置示例合并", false, () -> {
            clearAllMerges();
            applyPresetMerges(lattView);
            applyPresetMerges(lattLayout);
        }));
        addMenuItem(new BaseMenuItem("清空合并", false, this::clearAllMerges));
        addMenuItem(measureModeMenu);
        measureModeMenu.addTarget(() -> lattView);
        measureModeMenu.addTarget(() -> lattLayout);
        addMenuItem(travellerMenuItem);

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
        debugMenuItem.setAction(() -> {
            lattView.setDebugPanelEnabled(debugMenuItem.isChecked());
            lattLayout.setDebugPanelEnabled(debugMenuItem.isChecked());
        });
        int32MenuItem.setAction(() -> {
            lattView.snap();
            lattLayout.snap();
        });
    }

    @Override
    protected void onDestroy() {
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
                    lattView.setMeasureMode(measureModeMenu.getValue());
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
                    lattLayout.setMeasureMode(measureModeMenu.getValue());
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

    private void randomMerges() {
        clearAllMerges();
        Random random = new Random();
        applyRandomMerges(lattView, random);
        clearAllMerges();
        applyPresetSameRandom();
    }

    private int[][] lastRandom;

    private void applyRandomMerges(AndroidViewRenderer renderer, Random random) {
        java.util.List<int[]> placed = new java.util.ArrayList<>();
        for (int i = 0; i < 40 && placed.size() < 14; i++) {
            int c = random.nextInt(30) - 12;
            int r = random.nextInt(30) - 12;
            int sc = random.nextInt(5) + 2;
            int sr = random.nextInt(4) + 2;
            int[] rect = {c, r, c + sc - 1, r + sr - 1};
            boolean overlap = false;
            for (int[] other : placed) {
                if (rect[0] <= other[2] && rect[2] >= other[0] && rect[1] <= other[3] && rect[3] >= other[1]) {
                    overlap = true;
                    break;
                }
            }
            if (!overlap) {
                placed.add(rect);
                renderer.merge(c, r, sc, sr);
            }
        }
        lastRandom = placed.toArray(new int[0][]);
    }

    private void applyPresetSameRandom() {
        if (lastRandom == null) return;
        for (int[] r : lastRandom) {
            lattLayout.mergeRect(r[0], r[1], r[2], r[3]);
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
            targetRect.right = renderer.getColX(r.colEnd + 1);
            targetRect.bottom = renderer.getRowY(r.rowEnd + 1);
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
                tv.setText(mergeRangeText(rect));
                bg.fill(color(M_COLOR_PRIMARY_CONTAINER)).stroke(dp2px(1), color(M_COLOR_ON_PRIMARY_CONTAINER));
            } else {
                tv.setText("(" + masterCol + ", " + masterRow + ")");
                bg.fill(0).stroke(dp2px(0.5f), color(M_COLOR_OUTLINE_VARIANT));
            }
            tv.setTextColor(color(M_COLOR_ON_SURFACE));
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
                tv.setText(mergeRangeText(rect));
                bg.fill(color(M_COLOR_PRIMARY_CONTAINER)).stroke(dp2px(1), color(M_COLOR_ON_PRIMARY_CONTAINER));
            } else {
                tv.setText("(" + masterCol + ", " + masterRow + ")");
                bg.fill(0).stroke(dp2px(0.5f), color(M_COLOR_OUTLINE_VARIANT));
            }
        }
    }

}
