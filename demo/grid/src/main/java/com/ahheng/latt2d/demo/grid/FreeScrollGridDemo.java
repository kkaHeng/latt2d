package com.ahheng.latt2d.demo.grid;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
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
import com.ahheng.latt2d.LayoutModel;
import com.ahheng.latt2d.demo.UiPage;
import com.ahheng.latt2d.demo.menu.impl.DebugMenuItem;
import com.ahheng.latt2d.demo.menu.impl.Int32MenuItem;
import com.ahheng.latt2d.demo.menu.impl.RandomSizeMenu;
import com.ahheng.latt2d.demo.mod.android.MResMod;
import com.ahheng.latt2d.demo.mod.android.UiMod;
import com.ahheng.latt2d.demo.text.FakeTextView;
import com.ahheng.latt2d.render.AndroidViewRenderer;
import com.ahheng.latt2d.render.canvas.LattView;
import com.ahheng.latt2d.render.layout.LattLayout;
import com.ahheng.latt2d.service.SizeManager;

import java.util.concurrent.ThreadLocalRandom;

public class FreeScrollGridDemo extends UiPage implements HDSL, UiMod, MResMod {

    private static final int SIZE_DURATION = 400; // 单次尺寸动画时长
    private static final int[] WIDTH_SIZES = {90, 120, 150, 180, 210, 240, 280, 320}; // 宽度档位(dp)
    private static final int[] HEIGHT_SIZES = {60, 80, 100, 120, 150, 180, 220}; // 高度档位(dp)

    private LattView lattView; // 画布端引用
    private LattLayout lattLayout; // 布局端引用
    private ViewPager viewPager; // 分页器
    private BottomNavigationView navigation; // 底部导航
    private final DebugMenuItem debugMenuItem = new DebugMenuItem(); // 调试面板菜单
    private final Int32MenuItem int32MenuItem = new Int32MenuItem(-30, -50, 30, 50);
    private final RandomSizeMenu widthMenu = new RandomSizeMenu(WIDTH_SIZES, true, () -> animateSize(false)); // 随机宽度菜单
    private final RandomSizeMenu heightMenu = new RandomSizeMenu(HEIGHT_SIZES, false, () -> animateSize(true)); // 随机高度菜单
    private ValueAnimator sizeAnim; // 当前尺寸动画(新触发时旧动画立即完成，再播放新的)

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("自由滚动");
        // 页面开头注册菜单(缓存于 UiPage)
        addMenuItem(debugMenuItem);
        addMenuItem(int32MenuItem);
        addMenuItem(widthMenu);
        addMenuItem(heightMenu);
        // 调试面板动作注入(菜单状态翻转时应用到双端)
        debugMenuItem.setAction(() -> {
            LattView canvas = lattView;
            if (canvas != null) canvas.setDebugPanelEnabled(debugMenuItem.isChecked());
            LattLayout layout = lattLayout;
            if (layout != null) layout.setDebugPanelEnabled(debugMenuItem.isChecked());
        });
        // Int32 边界切换后吸附回有效范围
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
        if (sizeAnim != null) {
            sizeAnim.cancel();
            sizeAnim = null;
        }
        lattView.setAdapter(null);
        lattLayout.setAdapter(null);
        lattView = null;
        lattLayout = null;
        super.onDestroy();
    }

    // 尺寸动画:随机数量的列/行(2 的倍数，含视窗中间列/行)，双端共享计划(旧动画立即完成)
    private void animateSize(boolean height) {
        LattView canvas = lattView;
        LattLayout layout = lattLayout;
        View anchor = canvas != null ? canvas : layout;
        if (anchor == null) {
            return;
        }
        LayoutModel model = ((AndroidViewRenderer) anchor).getLayoutModel();
        if (model == null || (height ? model.rowStart > model.rowEnd : model.colStart > model.colEnd)) {
            return;
        }
        int lo = height ? int32MenuItem.getTopBound() : int32MenuItem.getLeftBound();
        int hi = height ? int32MenuItem.getBottomBound() : int32MenuItem.getRightBound();
        if (hi < lo) {
            return;
        }
        // 目标集合:中间列/行 + 随机列/行，总数取偶数且不超适配器范围
        int count = randomCount(lo, hi);
        int middle = middle(anchor, height, model);
        int[] targets = new int[count];
        targets[0] = middle;
        int n = 1;
        while (n < count) {
            int index = randomIndex(lo, hi);
            boolean dup = false;
            for (int i = 0; i < n; i++) {
                if (targets[i] == index) {
                    dup = true;
                    break;
                }
            }
            if (!dup) {
                targets[n++] = index;
            }
        }
        // 计划:每个目标记录当前值与目标值，动画 0→1 各自插值
        int dp = (height ? heightMenu : widthMenu).random();
        int size = dp2px(dp) & ~1; // 偶数尺寸，居中扩展两侧对称
        int[][] plan = new int[count][];
        for (int i = 0; i < count; i++) {
            plan[i] = planOf(anchor, targets[i], height, size);
        }
        // 旧动画立即跳到终点完成，再播放新动画(新动画起始值即旧终点)
        if (sizeAnim != null) {
            sizeAnim.end();
        }
        ValueAnimator anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(SIZE_DURATION);
        anim.addUpdateListener(a -> {
            float f = a.getAnimatedFraction();
            apply(canvas, plan, height, f);
            apply(layout, plan, height, f);
        });
        sizeAnim = anim; // 覆盖引用，旧动画已在上面立即完成
        anim.start();
        postText(count + " " + (height ? "行" : "列") + "的尺寸变更为 " + dp + "dp");
    }

    // 随机数量(2 的倍数):上限取范围二进制位宽(超大范围也只有几十的量级)
    private int randomCount(int lo, int hi) {
        long range = (long) hi - lo + 1;
        long bits = 64L - Long.numberOfLeadingZeros(range - 1);
        long max = Math.min(range, bits);
        if (max < 2) {
            return (int) Math.max(max, 1);
        }
        return 2 * (ThreadLocalRandom.current().nextInt((int) (max / 2)) + 1);
    }

    // 视窗中间列/行(优先屏幕中点，推算失败时回落到可见范围中位)
    private int middle(View view, boolean height, LayoutModel model) {
        try {
            AndroidViewRenderer renderer = (AndroidViewRenderer) view;
            int index = height ? renderer.findRow(view.getHeight() / 2f) : renderer.findColumn(view.getWidth() / 2f);
            if (index >= 0) {
                return index;
            }
        } catch (RuntimeException ignored) {
        }
        return height ? model.rowStart + (model.rowEnd - model.rowStart) / 2
                : model.colStart + (model.colEnd - model.colStart) / 2;
    }

    // 以 0 为分界点取随机索引(避免边界相减溢出，覆盖完整适配器范围)
    private int randomIndex(int lo, int hi) {
        if (lo >= 0) {
            return (int) (ThreadLocalRandom.current().nextLong((long) hi - lo + 1) + lo);
        }
        if (hi <= 0) {
            return (int) (ThreadLocalRandom.current().nextLong((long) hi - lo + 1) + lo);
        }
        if (ThreadLocalRandom.current().nextBoolean()) {
            return (int) (ThreadLocalRandom.current().nextLong(1L - lo) + lo); // [lo, 0]
        }
        return (int) ThreadLocalRandom.current().nextLong((long) hi + 1); // [0, hi]
    }

    // 单项计划:起始值读当前尺寸，结束值为本次统一目标值
    private int[] planOf(View view, int index, boolean height, int size) {
        return new int[]{index, current(view, index, height), size};
    }

    // 读取当前列宽/行高
    private int current(View view, int index, boolean height) {
        int[] out = new int[1];
        ((AndroidViewRenderer) view).getServiceManager().withService(SizeManager.KEY,
                sm -> out[0] = height ? sm.getRowHeight(index) : sm.getColWidth(index));
        return out[0];
    }

    // 插值应用(宽度右对齐，高度居中，沿用原 Demo 对齐方式)
    private void apply(View view, int[][] plan, boolean height, float f) {
        if (view == null || plan == null) {
            return;
        }
        AndroidViewRenderer renderer = (AndroidViewRenderer) view;
        for (int[] p : plan) {
            int value = (int) (p[1] + (p[2] - p[1]) * f);
            if (height) {
                renderer.setUserHeight(p[0], value, LattView.DIMEN_GRAVITY_CENTER);
            } else {
                renderer.setUserWidth(p[0], value, LattView.DIMEN_GRAVITY_CENTER);
            }
        }
    }

    // 画布单元格(模拟文本单元驱动:表头容器底色，正文透明)
    private class CanvasHolder extends LattView.LattHolder {

        private final FakeTextView tv = new FakeTextView(); // 模拟文本单元

        CanvasHolder() {
            tv.setBgColor(Color.TRANSPARENT);
            tv.setBorderColor(color(M_COLOR_OUTLINE_VARIANT));
            tv.setBorderWidth(dp2px(0.5f));
            tv.setTextSize(dp2px(18));
            tv.setPadding(dp2px(16), dp2px(12));
            tv.setCentered(true);
        }

        // 绑定文本与配色(表头容器底色，正文前景色)
        void bind(String text, boolean header) {
            tv.setText(text);
            tv.setBgColor(header ? color(M_COLOR_TERTIARY_CONTAINER) : Color.TRANSPARENT);
            tv.setTextColor(header ? color(M_COLOR_ON_TERTIARY_CONTAINER) : color(M_COLOR_ON_SURFACE));
        }

        // 绑定逻辑坐标(内容即坐标本身，正常走测量)
        void bind(int col, int row) {
            bind("(" + col + ", " + row + ")", false);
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

    }

    // 布局单元格(TextView 直挂，样式与画布端一致)
    private class LayoutHolder extends LattLayout.LattHolder {

        LayoutHolder() {
            super(build(text(tv -> {
                GradientDrawable gd = new GradientDrawable();
                gd.setStroke(dp2px(0.5f), color(M_COLOR_OUTLINE_VARIANT));
                tv.textSizeDp(18)
                .paddingHorizontalDp(16)
                .paddingVerticalDp(12)
                .gravity(Gravity.CENTER)
                .background(gd);
            })));
        }

        // 绑定文本与配色(正文前景色)
        void bind(int col, int row) {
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