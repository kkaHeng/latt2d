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
import com.ahheng.latt2d.render.AndroidViewRenderer;
import com.ahheng.latt2d.render.canvas.LattView;
import com.ahheng.latt2d.render.layout.LattLayout;


// 触摸事件 Demo
public class TouchGridDemo extends UiPage implements HDSL, UiMod, MResMod {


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
            return TouchGridDemo.this.dp2px(dp);
        }
        @Override
        public void postText(String text) {
            TouchGridDemo.this.postText(text);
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

    // 取系统提供的点击水波纹(主题决定风格，M3 主题下即 M3 水波纹)
    private Drawable selectableBackground() {
        return drawable(android.R.attr.selectableItemBackground);
    }

    // 画布单元格(背景委托 Drawable:边框 + 水波纹，点击/长按由宿主分发)
    private class CanvasHolder extends LattView.LattHolder {

        private final FakeTextView tv = new FakeTextView(); // 模拟文本单元
        private int col; // 当前列
        private int row; // 当前行

        CanvasHolder() {
            tv.setTextSize(dp2px(18));
            tv.setPadding(dp2px(16), dp2px(12));
            tv.setCentered(true);
            tv.setInvalidator(() -> CanvasHolder.this.invalidate()); // 背景重绘请求接到宿主
            // 边框 + 系统水波纹:背景一律通过 Drawable 组合实现
            GradientDrawable border = new GradientDrawable();
            border.setStroke(dp2px(0.5f), color(M_COLOR_OUTLINE_VARIANT));
            Drawable ripple = selectableBackground();
            tv.setBackground(ripple != null
                    ? new LayerDrawable(new Drawable[]{border, ripple})
                    : border);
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
        public void draw(Canvas canvas, int width, int height) {
            tv.draw(canvas, width, height);
        }

        // 触目时以按下点为热点展开水波纹，抬起释放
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

    // 布局单元格(水波纹背景，点击/长按用视图自身监听)
    private class LayoutHolder extends LattLayout.LattHolder {

        private int col; // 当前列
        private int row; // 当前行

        LayoutHolder() {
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
                        return new CanvasHolder();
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
                        return new LayoutHolder();
                    }
                    @Override
                    public void onBindLattHolder(LattLayout.LattHolder holder, int col, int row) {
                        ((LayoutHolder) holder).bind(col, row);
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
