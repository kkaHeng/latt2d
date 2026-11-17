package com.ahheng.latt2d.demo.grid;

import android.content.Context;
import android.graphics.Canvas;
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
import com.ahheng.latt2d.demo.menu.impl.BaseMenuItem;
import com.ahheng.latt2d.demo.menu.impl.DebugMenuItem;
import com.ahheng.latt2d.demo.menu.impl.Int32MenuItem;
import com.ahheng.latt2d.demo.menu.impl.RandomSizeMenu;
import com.ahheng.latt2d.demo.menu.impl.TravellerMenuItem;
import com.ahheng.latt2d.demo.mod.android.MResMod;
import com.ahheng.latt2d.demo.mod.android.UiMod;
import com.ahheng.latt2d.demo.text.FakeTextView;
import com.ahheng.latt2d.demo.util.math.PerlinNoise2D;
import com.ahheng.latt2d.render.AndroidViewRenderer;
import com.ahheng.latt2d.render.canvas.LattView;
import com.ahheng.latt2d.render.layout.LattLayout;

// 多类型演示 Demo
public class MultiTypeGridDemo extends UiPage implements HDSL, UiMod, MResMod {

    private static final int TYPE_TEXT = 0; // 普通文本
    private static final int TYPE_HEADER = 1; // 表头
    private static final int TYPE_COLOR = 2; // 色块
    private static final int TYPE_BUTTON = 3; // 按钮
    private static final int TYPE_NULL = 4; // 空单元格(框架跳过绑定与绘制)

    private LattView lattView; // 画布端引用
    private LattLayout lattLayout; // 布局端引用
    private ViewPager viewPager; // 分页器
    private BottomNavigationView navigation; // 底部导航
    private final DebugMenuItem debugMenuItem = new DebugMenuItem(); // 调试面板菜单
    private final Int32MenuItem int32MenuItem = new Int32MenuItem(-30, -50, 30, 50);
    private final RandomSizeMenu widthMenu = new RandomSizeMenu(true); // 随机宽度菜单
    private final RandomSizeMenu heightMenu = new RandomSizeMenu(false); // 随机高度菜单
    private final BaseMenuItem sizeMenuItem = new BaseMenuItem("随机调整尺寸", false, null); // 尺寸菜单(宽度/高度子项)

    // 快速旅行(只驱动当前显示的渲染端)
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
            return MultiTypeGridDemo.this.dp2px(dp);
        }
        @Override
        public void postText(String text) {
            MultiTypeGridDemo.this.postText(text);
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
        debugMenuItem.setAction(() -> {
            LattView canvas = lattView;
            if (canvas != null) canvas.setDebugPanelEnabled(debugMenuItem.isChecked());
            LattLayout layout = lattLayout;
            if (layout != null) layout.setDebugPanelEnabled(debugMenuItem.isChecked());
        });
        int32MenuItem.setAction(() -> {
            LattView canvas = lattView;
            if (canvas != null) canvas.snap();
            LattLayout layout = lattLayout;
            if (layout != null) layout.snap();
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
        widthMenu.cancelAnimator();
        heightMenu.cancelAnimator();
        lattView.setAdapter(null);
        lattLayout.setAdapter(null);
        lattView = null;
        lattLayout = null;
        super.onDestroy();
    }

    private static final PerlinNoise2D NOISE = new PerlinNoise2D(20261117); // 固定种子的柏林噪声(确定性)
    private static final double NOISE_FREQ = 0.11; // 噪声采样频率

    // 单元格类型(柏林噪声分布:低谷空洞、峰顶色块、坡地按钮、其余文本)
    private static int typeOf(int col, int row) {
        if (row == 0) {
            return TYPE_HEADER;
        }
        double n = NOISE.fbm(col * NOISE_FREQ, row * NOISE_FREQ, 3, 0.5, 2.0);
        if (n < -0.2) {
            return TYPE_NULL;
        }
        if (n >= 0.22) {
            return TYPE_COLOR;
        }
        if (n >= 0.02) {
            return TYPE_BUTTON;
        }
        return TYPE_TEXT;
    }

    // 取系统提供的点击水波纹(主题决定风格，M3 主题下即 M3 水波纹)
    private Drawable selectableBackground() {
        return drawable(android.R.attr.selectableItemBackground);
    }

    // 组合背景:底色 + 边框 + 系统水波纹
    private Drawable cellBackground(int fillColor) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(fillColor);
        bg.setStroke(dp2px(0.5f), color(M_COLOR_OUTLINE_VARIANT));
        Drawable ripple = selectableBackground();
        return ripple != null ? new LayerDrawable(new Drawable[]{bg, ripple}) : bg;
    }

    // 圆角组合背景(按钮类型)
    private Drawable buttonBackground(int fillColor) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp2px(14));
        bg.setColor(fillColor);
        bg.setStroke(dp2px(0.5f), color(M_COLOR_OUTLINE_VARIANT));
        Drawable ripple = selectableBackground();
        return ripple != null ? new LayerDrawable(new Drawable[]{bg, ripple}) : bg;
    }

    // 画布端单元格基类(文本 + Drawable 背景 + 水波纹)
    private abstract class CanvasHolder extends LattView.LattHolder {

        protected final FakeTextView tv = new FakeTextView(); // 模拟文本单元
        protected int col; // 当前列
        protected int row; // 当前行

        CanvasHolder() {
            tv.setTextSize(dp2px(18));
            tv.setPadding(dp2px(16), dp2px(12));
            tv.setCentered(true);
            tv.setInvalidator(() -> CanvasHolder.this.invalidate()); // 背景重绘请求接到宿主
        }

        // 类型名(用于点击消息)
        protected abstract String typeLabel();

        // 按类型配置文本与背景
        protected abstract void configure();

        // 绑定逻辑坐标
        void bind(int col, int row) {
            this.col = col;
            this.row = row;
            tv.setAttached();
            configure();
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
            postText("单击 " + typeLabel() + " (" + col + ", " + row + ")");
        }

        @Override
        public void onLongClick() {
            postText("长按 " + typeLabel() + " (" + col + ", " + row + ")");
        }

    }

    // 画布端:普通文本
    private class TextCanvasHolder extends CanvasHolder {
        @Override
        protected String typeLabel() {
            return "文本";
        }
        @Override
        protected void configure() {
            tv.setText("文本 (" + col + ", " + row + ")");
            tv.setTextColor(color(M_COLOR_ON_SURFACE));
            tv.setBackground(cellBackground(0));
        }
    }

    // 画布端:表头
    private class HeaderCanvasHolder extends CanvasHolder {
        @Override
        protected String typeLabel() {
            return "表头";
        }
        @Override
        protected void configure() {
            tv.setText("表头 (" + col + ", " + row + ")");
            tv.setTextColor(color(M_COLOR_ON_PRIMARY_CONTAINER));
            tv.setBackground(cellBackground(color(M_COLOR_PRIMARY_CONTAINER)));
        }
    }

    // 画布端:色块
    private class ColorCanvasHolder extends CanvasHolder {
        @Override
        protected String typeLabel() {
            return "色块";
        }
        @Override
        protected void configure() {
            tv.setText("色块 (" + col + ", " + row + ")");
            tv.setTextColor(color(M_COLOR_ON_TERTIARY_CONTAINER));
            tv.setBackground(cellBackground(color(M_COLOR_TERTIARY_CONTAINER)));
        }
    }

    // 画布端:按钮
    private class ButtonCanvasHolder extends CanvasHolder {
        @Override
        protected String typeLabel() {
            return "按钮";
        }
        @Override
        protected void configure() {
            tv.setText("按钮 (" + col + ", " + row + ")");
            tv.setTextColor(color(M_COLOR_ON_SECONDARY_CONTAINER));
            tv.setBackground(buttonBackground(color(M_COLOR_SECONDARY_CONTAINER)));
        }
    }

    // 布局端单元格基类(TextView 直挂 + Drawable 背景)
    private abstract class LayoutHolderBase extends LattLayout.LattHolder {

        protected int col; // 当前列
        protected int row; // 当前行

        LayoutHolderBase() {
            super(build(text(tv -> {
                tv.textSizeDp(18)
                .paddingHorizontalDp(16)
                .paddingVerticalDp(12)
                .gravity(Gravity.CENTER);
            })));
            TextView tv = (TextView) contentView;
            tv.setOnClickListener(v -> postText("单击 " + typeLabel() + " (" + col + ", " + row + ")"));
            tv.setOnLongClickListener(v -> {
                postText("长按 " + typeLabel() + " (" + col + ", " + row + ")");
                return true;
            });
        }

        // 类型名(用于点击消息)
        protected abstract String typeLabel();

        // 按类型配置文本与背景
        protected abstract void configure();

        // 绑定逻辑坐标
        void bind(int col, int row) {
            this.col = col;
            this.row = row;
            configure();
        }

    }

    // 布局端:普通文本
    private class TextLayoutHolder extends LayoutHolderBase {
        @Override
        protected String typeLabel() {
            return "文本";
        }
        @Override
        protected void configure() {
            TextView tv = (TextView) contentView;
            tv.setText("文本 (" + col + ", " + row + ")");
            tv.setTextColor(color(M_COLOR_ON_SURFACE));
            tv.setBackground(cellBackground(0));
        }
    }

    // 布局端:表头
    private class HeaderLayoutHolder extends LayoutHolderBase {
        @Override
        protected String typeLabel() {
            return "表头";
        }
        @Override
        protected void configure() {
            TextView tv = (TextView) contentView;
            tv.setText("表头 (" + col + ", " + row + ")");
            tv.setTextColor(color(M_COLOR_ON_PRIMARY_CONTAINER));
            tv.setBackground(cellBackground(color(M_COLOR_PRIMARY_CONTAINER)));
        }
    }

    // 布局端:色块
    private class ColorLayoutHolder extends LayoutHolderBase {
        @Override
        protected String typeLabel() {
            return "色块";
        }
        @Override
        protected void configure() {
            TextView tv = (TextView) contentView;
            tv.setText("色块 (" + col + ", " + row + ")");
            tv.setTextColor(color(M_COLOR_ON_TERTIARY_CONTAINER));
            tv.setBackground(cellBackground(color(M_COLOR_TERTIARY_CONTAINER)));
        }
    }

    // 布局端:按钮
    private class ButtonLayoutHolder extends LayoutHolderBase {
        @Override
        protected String typeLabel() {
            return "按钮";
        }
        @Override
        protected void configure() {
            TextView tv = (TextView) contentView;
            tv.setText("按钮 (" + col + ", " + row + ")");
            tv.setTextColor(color(M_COLOR_ON_SECONDARY_CONTAINER));
            tv.setBackground(buttonBackground(color(M_COLOR_SECONDARY_CONTAINER)));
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
                        switch (type) {
                            case TYPE_HEADER:
                                return new HeaderCanvasHolder();
                            case TYPE_COLOR:
                                return new ColorCanvasHolder();
                            case TYPE_BUTTON:
                                return new ButtonCanvasHolder();
                            case TYPE_NULL:
                                return null; // 空单元格:框架跳过绑定与绘制
                            default:
                                return new TextCanvasHolder();
                        }
                    }
                    @Override
                    public int getHolderType(int col, int row) {
                        return typeOf(col, row);
                    }
                    @Override
                    public void onBindLattHolder(LattView.LattHolder holder, int col, int row) {
                        ((CanvasHolder) holder).bind(col, row);
                    }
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
                });
                view.seek(0, 0);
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
                        switch (type) {
                            case TYPE_HEADER:
                                return new HeaderLayoutHolder();
                            case TYPE_COLOR:
                                return new ColorLayoutHolder();
                            case TYPE_BUTTON:
                                return new ButtonLayoutHolder();
                            case TYPE_NULL:
                                return null; // 空单元格:框架跳过绑定与绘制
                            default:
                                return new TextLayoutHolder();
                        }
                    }
                    @Override
                    public int getHolderType(int col, int row) {
                        return typeOf(col, row);
                    }
                    @Override
                    public void onBindLattHolder(LattLayout.LattHolder holder, int col, int row) {
                        ((LayoutHolderBase) holder).bind(col, row);
                    }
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
                });
                view.seek(0, 0);
            });
        }));
    }

}
