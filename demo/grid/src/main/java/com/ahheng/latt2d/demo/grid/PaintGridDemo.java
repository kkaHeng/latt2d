package com.ahheng.latt2d.demo.grid;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.os.Bundle;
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
import com.ahheng.latt2d.demo.menu.impl.DebugMenuItem;
import com.ahheng.latt2d.demo.mod.android.MResMod;
import com.ahheng.latt2d.demo.mod.android.UiMod;
import com.ahheng.latt2d.demo.text.FakeTextView;
import com.ahheng.latt2d.render.AndroidViewRenderer;
import com.ahheng.latt2d.render.canvas.LattView;
import com.ahheng.latt2d.render.layout.LattLayout;
import com.ahheng.latt2d.service.impl.holder.BaseLattHolder;
import com.google.android.material.bottomnavigation.BottomNavigationView;

// 绘画白板 Demo
public class PaintGridDemo extends UiPage implements HDSL, UiMod, MResMod {

    private static final int TYPE_CELL = 0; // 普通坐标单元格
    private static final int TYPE_PAINT = 1; // 透明白板(仅原点)

    private LattView lattView; // 单元格画布
    private LattLayout lattLayout; // 单元格布局
    private ViewPager viewPager; // 分页布局
    private BottomNavigationView navigation; // 导航栏
    private final DebugMenuItem debugMenuItem = new DebugMenuItem(); // 调试面板菜单
    private final StrokeBoard whiteboard = new StrokeBoard(); // 唯一白板(两端共用数据，实例各自承载)

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("绘画白板");
        // 注册菜单
        addMenuItem(debugMenuItem);

        setContentView(build(linear(pageLayout -> {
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
        })));
        // 绑定调试面板菜单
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

    // 白板边长:屏幕最短边的 80%
    private int whiteboardSize() {
        return (int) (Math.min(getScreenWidth(), getScreenHeight()) * 0.8f);
    }

    // 白板共用绘制结果:任一端变化后立刻通知两端重绘
    private void invalidateWhiteboard() {
        LattView canvas = lattView;
        if (canvas != null) canvas.invalidate();
        LattLayout layout = lattLayout;
        if (layout != null) {
            layout.invalidate();
            // 布局端子视图有独立渲染缓存:取活跃持有者统一刷新(子类各自实现)
            BaseLattHolder holder = layout.getActiveHolder(0, 0);
            if (holder != null) {
                holder.invalidate();
            }
        }
    }

    // 把白板(原点)挪到视窗中间(布局完成后执行，未就绪则等下一轮)
    private void centerWhiteboard(View view) {
        AndroidViewRenderer renderer = (AndroidViewRenderer) view;
        int width = view.getWidth();
        int height = view.getHeight();
        if (width == 0 || height == 0) {
            view.post(() -> centerWhiteboard(view));
            return;
        }
        renderer.sync(width / 2f - renderer.getColWidth(0) / 2f,
                height / 2f - renderer.getRowHeight(0) / 2f);
    }

    // 单元格类型(仅原点为白板，其余普通单元格)
    private static int typeOf(int col, int row) {
        return col == 0 && row == 0 ? TYPE_PAINT : TYPE_CELL;
    }

    // 双位图笔迹板:history=历史(每次开笔整体减半)，current=当前笔
    private static class StrokeBoard {

        private Bitmap history; // 历史笔迹
        private Canvas historyCanvas;
        private Bitmap current; // 当前笔
        private Canvas currentCanvas;
        private int width; // 位图宽
        private int height; // 位图高
        private float lastX; // 上一笔横坐标
        private float lastY; // 上一笔纵坐标
        private Paint strokePaint; // 当前笔的画笔
        private final Paint fadePaint = new Paint(); // 整体减半(Alpha 通道 ×0.5，SRC 覆盖)

        StrokeBoard() {
            fadePaint.setColorFilter(new ColorMatrixColorFilter(new float[]{
                    1, 0, 0, 0, 0,
                    0, 1, 0, 0, 0,
                    0, 0, 1, 0, 0,
                    0, 0, 0, 0.5f, 0
            }));
            fadePaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC));
        }

        // 保证位图尺寸与单元格一致(尺寸变化时重建)
        void ensureSize(int width, int height) {
            if (width <= 0 || height <= 0) return;
            if (this.width == width && this.height == height) return;
            this.width = width;
            this.height = height;
            history = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            historyCanvas = new Canvas(history);
            current = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            currentCanvas = new Canvas(current);
        }

        // 开笔:当下合并进历史 → 整张历史减半 → 重置当下 → 落下起点
        void begin(float x, float y, Paint paint) {
            if (historyCanvas == null || currentCanvas == null) return;
            historyCanvas.drawBitmap(current, 0, 0, null); // 合并当下
            historyCanvas.drawBitmap(history, 0, 0, fadePaint); // 整张历史减半
            currentCanvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR); // 重置当下
            strokePaint = paint;
            currentCanvas.drawPoint(x, y, paint); // 起点
            lastX = x;
            lastY = y;
        }

        // 延伸当前笔
        void extend(float x, float y) {
            if (strokePaint == null) return;
            currentCanvas.drawLine(lastX, lastY, x, y, strokePaint);
            lastX = x;
            lastY = y;
        }

        // 结束当前笔
        void end() {
            strokePaint = null;
        }

        // 绘制:历史 + 当下
        void draw(Canvas canvas) {
            if (history != null) canvas.drawBitmap(history, 0, 0, null);
            if (current != null) canvas.drawBitmap(current, 0, 0, null);
        }

    }

    // 画布端页面
    private View canvasPage() {
        return build(linear(page -> {
            page.size(-1, -1)
            .vertical();
            page.view(LattView.class, new LinearLayout.LayoutParams(-1, 0, 1), latt -> {
                lattView = latt.ref();
                lattView.setMeasureMode(LattView.MEASURE_MODE_WIDTH);
                lattView.setAdapter(new LattViewAdapter(myContext(),
                    () -> -30,
                    () -> -50,
                    () -> 30,
                    () -> 50
                ) {
                    @Override
                    public int getHolderType(int col, int row) {
                        return typeOf(col, row);
                    }
                    @Override
                    public LattView.LattHolder onCreateLattHolder(int type) {
                        return type == TYPE_PAINT ? new PaintCanvasHolder() : new CellCanvasHolder();
                    }
                    @Override
                    public void onBindLattHolder(LattView.LattHolder holder, int col, int row) {
                        if (holder instanceof CellCanvasHolder) {
                            ((CellCanvasHolder) holder).bind(col, row); // 白板不需要绑定
                        }
                    }
                });
                lattView.setUserWidth(0, whiteboardSize(), LattView.DIMEN_GRAVITY_CENTER); // 白板:屏幕最短边 80%
                lattView.setUserHeight(0, whiteboardSize(), LattView.DIMEN_GRAVITY_CENTER);
                lattView.seek(0, 0);
                lattView.post(() -> centerWhiteboard(lattView));
            });
        }));
    }

    // 布局端页面
    private View layoutPage() {
        return build(linear(page -> {
            page.size(-1, -1)
            .vertical();
            page.layout(LattLayout.class, new LinearLayout.LayoutParams(-1, 0, 1), latt -> {
                lattLayout = latt.ref();
                lattLayout.setMeasureMode(LattLayout.MEASURE_MODE_WIDTH);
                lattLayout.setAdapter(new LattLayoutAdapter(myContext(),
                    () -> -30,
                    () -> -50,
                    () -> 30,
                    () -> 50
                ) {
                    @Override
                    public int getHolderType(int col, int row) {
                        return typeOf(col, row);
                    }
                    @Override
                    public LattLayout.LattHolder onCreateLattHolder(int type) {
                        return type == TYPE_PAINT ? new PaintLayoutHolder() : new CellLayoutHolder();
                    }
                    @Override
                    public void onBindLattHolder(LattLayout.LattHolder holder, int col, int row) {
                        if (holder instanceof CellLayoutHolder) {
                            ((CellLayoutHolder) holder).bind(col, row); // 白板不需要绑定
                        }
                    }
                });
                lattLayout.setUserWidth(0, whiteboardSize(), LattView.DIMEN_GRAVITY_CENTER); // 白板:屏幕最短边 80%
                lattLayout.setUserHeight(0, whiteboardSize(), LattView.DIMEN_GRAVITY_CENTER);
                lattLayout.seek(0, 0);
                lattLayout.post(() -> centerWhiteboard(lattLayout));
            });
        }));
    }

    // 画布端:普通坐标单元格(边框 + 水波纹)
    private class CellCanvasHolder extends LattView.LattHolder {

        private final FakeTextView tv = new FakeTextView(); // 模拟文本单元
        private int col; // 当前列
        private int row; // 当前行

        CellCanvasHolder() {
            tv.setTextSize(dp2px(18));
            tv.setPadding(dp2px(16), dp2px(12));
            tv.setCentered(true);
            tv.setInvalidator(() -> CellCanvasHolder.this.invalidate());
            tv.setBackground(new CellBackground(myContext(), 0, dp2px(0.5f), color(M_COLOR_OUTLINE_VARIANT)));
        }

        // 绑定逻辑坐标(内容即坐标本身)
        void bind(int col, int row) {
            this.col = col;
            this.row = row;
            tv.setAttached();
            tv.setText("(" + col + ", " + row + ")");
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

        @Override
        public void onClick() {
            postText("单击 (" + col + ", " + row + ")");
        }

        @Override
        public void onLongClick() {
            postText("长按 (" + col + ", " + row + ")");
        }

    }

    // 画布端:透明白板(承载共用笔迹，按下即请求不拦截并开始绘图)
    private class PaintCanvasHolder extends LattView.LattHolder {

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        PaintCanvasHolder() {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp2px(3));
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setColor(color(X_COLOR_PRIMARY));
        }

        @Override
        public void onTouchEvent(MotionEvent event) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    requestDisallowInterceptTouchEvent(true); // 按下即请求不拦截
                    whiteboard.begin(event.getX(), event.getY(), paint);
                    invalidateWhiteboard();
                    break;
                case MotionEvent.ACTION_MOVE:
                    whiteboard.extend(event.getX(), event.getY());
                    invalidateWhiteboard();
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    whiteboard.end();
                    break;
            }
        }

        @Override
        public void draw(Canvas canvas) {
            whiteboard.ensureSize(getWidth(), getHeight());
            whiteboard.draw(canvas);
        }

    }

    // 布局端:普通坐标单元格(水波纹背景 + 坐标文本)
    private class CellLayoutHolder extends LattLayout.LattHolder {

        private int col; // 当前列
        private int row; // 当前行

        CellLayoutHolder() {
            super(build(text(tv -> {
                tv.textSizeDp(18)
                .paddingHorizontalDp(16)
                .paddingVerticalDp(12)
                .gravity(Gravity.CENTER);
            })));
            TextView tv = (TextView) contentView;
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
            TextView tv = (TextView) contentView;
            tv.setText("(" + col + ", " + row + ")");
            tv.setTextColor(color(M_COLOR_ON_SURFACE));
            tv.setBackground(new CellBackground(myContext(), 0, dp2px(0.5f), color(M_COLOR_OUTLINE_VARIANT)));
        }

    }

    // 布局端:透明白板视图(承载共用笔迹，自己处理触摸并绘图)
    private class PaintView extends View {

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        PaintView(Context context) {
            super(context);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp2px(3));
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setColor(color(X_COLOR_PRIMARY));
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    if (getParent() != null) {
                        getParent().requestDisallowInterceptTouchEvent(true); // 按下即请求父布局不拦截
                    }
                    whiteboard.begin(event.getX(), event.getY(), paint);
                    invalidateWhiteboard();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    whiteboard.extend(event.getX(), event.getY());
                    invalidateWhiteboard();
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    whiteboard.end();
                    return true;
                default:
                    return super.onTouchEvent(event);
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            whiteboard.ensureSize(getWidth(), getHeight());
            whiteboard.draw(canvas);
        }

    }

    // 布局端:透明白板单元格
    private class PaintLayoutHolder extends LattLayout.LattHolder {

        PaintLayoutHolder() {
            super(new PaintView(myContext()));
        }

    }

}
