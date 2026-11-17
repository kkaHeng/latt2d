package com.ahheng.latt2d.demo.grid;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.viewpager.widget.PagerAdapter;
import androidx.viewpager.widget.ViewPager;

import com.google.android.material.bottomnavigation.BottomNavigationView;

import com.ahheng.hdsl.HDSL;
import com.ahheng.latt2d.demo.UiPage;
import com.ahheng.latt2d.demo.menu.impl.DebugMenuItem;
import com.ahheng.latt2d.demo.mod.android.MResMod;
import com.ahheng.latt2d.demo.mod.android.UiMod;
import com.ahheng.latt2d.demo.text.FakeTextView;
import com.ahheng.latt2d.render.AndroidViewRenderer;
import com.ahheng.latt2d.render.canvas.LattView;
import com.ahheng.latt2d.render.layout.LattLayout;
import com.ahheng.latt2d.service.impl.holder.BaseLattHolder;

import java.util.ArrayList;
import java.util.List;

// 绘画白板 Demo(测试事件拦截:白板按下即请求不拦截)
public class PaintGridDemo extends UiPage implements HDSL, UiMod, MResMod {

    private static final int TYPE_CELL = 0; // 普通坐标单元格
    private static final int TYPE_PAINT = 1; // 透明白板(仅原点)

    private LattView lattView; // 画布端引用
    private LattLayout lattLayout; // 布局端引用
    private ViewPager viewPager; // 分页器
    private BottomNavigationView navigation; // 底部导航
    private final DebugMenuItem debugMenuItem = new DebugMenuItem(); // 调试面板菜单
    private final StrokeBoard whiteboard = new StrokeBoard(); // 唯一白板(两端共用数据，实例各自承载)

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("绘画白板");
        addMenuItem(debugMenuItem);
        debugMenuItem.setAction(() -> {
            LattView canvas = lattView;
            if (canvas != null) canvas.setDebugPanelEnabled(debugMenuItem.isChecked());
            LattLayout layout = lattLayout;
            if (layout != null) layout.setDebugPanelEnabled(debugMenuItem.isChecked());
        });
        setContentView(build(linear(pageLayout -> {
            pageLayout.size(-1, -1)
            .vertical();
            pageLayout.layout(NoSwipeViewPager.class, new LinearLayout.LayoutParams(-1, 0, 1), vp -> {
                viewPager = vp.ref();
                viewPager.setAdapter(new PageAdapter());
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

    // 单元格类型(仅原点为白板，其余普通单元格)
    private static int typeOf(int col, int row) {
        return col == 0 && row == 0 ? TYPE_PAINT : TYPE_CELL;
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

    // 取系统提供的点击水波纹(主题决定风格，M3 主题下即 M3 水波纹)
    private Drawable selectableBackground() {
        return drawable(android.R.attr.selectableItemBackground);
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
            GradientDrawable border = new GradientDrawable();
            border.setStroke(dp2px(0.5f), color(M_COLOR_OUTLINE_VARIANT));
            Drawable ripple = selectableBackground();
            tv.setBackground(ripple != null
                    ? new LayerDrawable(new Drawable[]{border, ripple})
                    : border);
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
        public void draw(Canvas canvas, int width, int height) {
            tv.draw(canvas, width, height);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                tv.setPressed(true, event.getX(), event.getY());
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                tv.setPressed(false, 0, 0);
            }
            return true;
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
        public boolean onTouchEvent(MotionEvent event) {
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
            return true;
        }

        @Override
        public void draw(Canvas canvas, int width, int height) {
            whiteboard.ensureSize(width, height);
            whiteboard.draw(canvas);
        }

    }

    // 布局端:普通坐标单元格(水波纹背景 + 坐标文本)
    private class CellLayoutHolder extends LattLayout.LattHolder {

        private int col; // 当前列
        private int row; // 当前行

        CellLayoutHolder() {
            super(build(text(tv -> {
                GradientDrawable gd = new GradientDrawable();
                gd.setStroke(dp2px(0.5f), color(M_COLOR_OUTLINE_VARIANT));
                Drawable ripple = selectableBackground();
                tv.textSizeDp(18)
                .paddingHorizontalDp(16)
                .paddingVerticalDp(12)
                .gravity(Gravity.CENTER)
                .background(ripple != null ? new LayerDrawable(new Drawable[]{gd, ripple}) : gd);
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

    // 分页适配器(页面构建一次复用)
    private class PageAdapter extends PagerAdapter {

        private final View[] pages = new View[2];

        @Override
        public int getCount() {
            return pages.length;
        }

        @Override
        public boolean isViewFromObject(View view, Object object) {
            return view == object;
        }

        @Override
        public Object instantiateItem(ViewGroup container, int position) {
            if (pages[position] == null) {
                pages[position] = position == 0 ? canvasPage() : layoutPage();
            }
            container.addView(pages[position]);
            return pages[position];
        }

        @Override
        public void destroyItem(ViewGroup container, int position, Object object) {
            container.removeView((View) object); // 页面对象保留复用
        }

    }

    // 禁止滑动换页的分页器(换页只走底部导航栏)
    public static class NoSwipeViewPager extends ViewPager {

        public NoSwipeViewPager(Context context) {
            super(context);
        }

        // 触摸全部交给内容(网格自由滚动)
        @Override
        public boolean onInterceptTouchEvent(MotionEvent ev) {
            return false;
        }

        @Override
        public boolean onTouchEvent(MotionEvent ev) {
            return false;
        }

    }

    // 画布端页面
    private View canvasPage() {
        return build(linear(page -> {
            page.size(-1, -1)
            .vertical();
            page.view(LattView.class, new LinearLayout.LayoutParams(-1, 0, 1), latt -> {
                lattView = latt.ref();
                LattView view = lattView;
                view.setMeasureMode(LattView.MEASURE_MODE_WIDTH);
                view.setAdapter(new LattView.Adapter() {
                    @Override
                    public LattView.LattHolder onCreateLattHolder(int type) {
                        return type == TYPE_PAINT ? new PaintCanvasHolder() : new CellCanvasHolder();
                    }
                    @Override
                    public int getHolderType(int col, int row) {
                        return typeOf(col, row);
                    }
                    @Override
                    public int getLeftBound() {
                        return -30;
                    }
                    @Override
                    public int getTopBound() {
                        return -50;
                    }
                    @Override
                    public int getRightBound() {
                        return 30;
                    }
                    @Override
                    public int getBottomBound() {
                        return 50;
                    }
                    @Override
                    public void onBindLattHolder(LattView.LattHolder holder, int col, int row) {
                        if (holder instanceof CellCanvasHolder) {
                            ((CellCanvasHolder) holder).bind(col, row); // 白板不需要绑定
                        }
                    }
                });
                view.setUserWidth(0, whiteboardSize(), LattView.DIMEN_GRAVITY_CENTER); // 白板:屏幕最短边 80%
                view.setUserHeight(0, whiteboardSize(), LattView.DIMEN_GRAVITY_CENTER);
                view.seek(0, 0);
                view.post(() -> centerWhiteboard(view));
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
                LattLayout view = lattLayout;
                view.setMeasureMode(LattView.MEASURE_MODE_WIDTH);
                view.setAdapter(new LattLayout.Adapter() {
                    @Override
                    public LattLayout.LattHolder onCreateLattHolder(int type) {
                        return type == TYPE_PAINT ? new PaintLayoutHolder() : new CellLayoutHolder();
                    }
                    @Override
                    public int getHolderType(int col, int row) {
                        return typeOf(col, row);
                    }
                    @Override
                    public int getLeftBound() {
                        return -30;
                    }
                    @Override
                    public int getTopBound() {
                        return -50;
                    }
                    @Override
                    public int getRightBound() {
                        return 30;
                    }
                    @Override
                    public int getBottomBound() {
                        return 50;
                    }
                    @Override
                    public void onBindLattHolder(LattLayout.LattHolder holder, int col, int row) {
                        if (holder instanceof CellLayoutHolder) {
                            ((CellLayoutHolder) holder).bind(col, row); // 白板不需要绑定
                        }
                    }
                });
                view.setUserWidth(0, whiteboardSize(), LattView.DIMEN_GRAVITY_CENTER); // 白板:屏幕最短边 80%
                view.setUserHeight(0, whiteboardSize(), LattView.DIMEN_GRAVITY_CENTER);
                view.seek(0, 0);
                view.post(() -> centerWhiteboard(view));
            });
        }));
    }

}
