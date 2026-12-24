package com.ahheng.latt2d.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.viewpager.widget.PagerAdapter;
import androidx.viewpager.widget.ViewPager;

import com.ahheng.latt2d.demo.DemoInfo;
import com.ahheng.latt2d.demo.ProxyActivity;
import com.ahheng.latt2d.demo.basic.BenchmarkDemo;
import com.ahheng.latt2d.demo.grid.BaseGridDemo;
import com.ahheng.latt2d.demo.grid.FreeScrollGridDemo;
import com.ahheng.latt2d.demo.grid.FreezeGridDemo;
import com.ahheng.latt2d.demo.grid.GridEditor;
import com.ahheng.latt2d.demo.grid.excel.ExcelGridDemo;
import com.ahheng.latt2d.demo.grid.MergeGridDemo;
import com.ahheng.latt2d.demo.grid.MultiTypeGridDemo;
import com.ahheng.latt2d.demo.grid.PaintGridDemo;
import com.ahheng.latt2d.demo.grid.SizeGridDemo;
import com.ahheng.latt2d.demo.grid.TouchGridDemo;
import com.ahheng.latt2d.demo.grid.UpdateGridDemo;
import com.ahheng.latt2d.demo.game.QuoridorDemo;
import com.ahheng.latt2d.demo.game.SnakeDemo;
import com.ahheng.latt2d.demo.game.TetrisDemo;
import com.ahheng.latt2d.demo.game.gomoku.GomokuDemo;
import com.ahheng.latt2d.demo.game.minesweeper.MinesweeperDemo;
import com.ahheng.latt2d.demo.game.world.WorldDemo;
import com.ahheng.latt2d.demo.mod.android.MResMod;
import com.ahheng.latt2d.demo.mod.android.UiMod;
import com.google.android.material.bottomnavigation.BottomNavigationView;

import java.util.Arrays;
import java.util.List;
import java.util.Random;

import eightbitlab.com.blurview.BlurTarget;
import eightbitlab.com.blurview.BlurView;

// 主页:天方(磨砂玻璃风格，广度/深度分页)
public class MainActivity extends AppCompatActivity implements UiMod, MResMod {

    private ViewPager viewPager; // 分页器
    private BottomNavigationView navigation; // 底部导航
    private BlurTarget blurTarget; // 被模糊的内容(背景)
    private BackdropView backdrop; // 漂浮光斑背景

    private final List<DemoInfo> breadthDemos = Arrays.asList(
        new DemoInfo("基础渲染", "网格摆放样式化文本：自动测量换行、底色与描边", "广度", BaseGridDemo.class),
        new DemoInfo("自由滚动", "在大画布上拖动与甩动，体验惯性滚动与边缘回弹", "广度", FreeScrollGridDemo.class),
        new DemoInfo("尺寸变化", "调节行列尺寸，观察单元格布局随尺寸变化", "广度", SizeGridDemo.class),
        new DemoInfo("触摸事件", "点击与长按单元格，体验水波纹等触摸反馈", "广度", TouchGridDemo.class),
        new DemoInfo("多类型单元格", "多种颜色的单元格按柏林噪声分布，同色自然成片", "广度", MultiTypeGridDemo.class),
        new DemoInfo("绘画白板", "在网格画布上自由涂鸦，笔迹随时间缓缓淡出", "广度", PaintGridDemo.class),
        new DemoInfo("数据更新", "单元格内容定时变化，可按格子/行/列/区域单独刷新", "广度", UpdateGridDemo.class),
        new DemoInfo("合并单元格", "严格矩形合并：虚格共享主格实例，跨块滑动不重建，支持随机合并与 Int32 全域", "广度", MergeGridDemo.class),
        new DemoInfo("冻结窗格", "预置表格：冻结顶部行与左侧列、长按选择合并拆分、随机尺寸、快速旅行与 Int32 扩展", "广度", FreezeGridDemo.class),
        new DemoInfo("基准测试", "引擎性能基准：滚动吞吐、索引查找与数据一致性", "广度", BenchmarkDemo.class)
    );

    private final List<DemoInfo> depthDemos = Arrays.asList(
        new DemoInfo("表格编辑", "网格电子表格：CSV/TSV 导入导出、单元格编辑与行列增删排序", "深度", GridEditor.class),
        new DemoInfo("Excel 表格", "电子表格编辑器（开发中）", "深度", ExcelGridDemo.class),
        new DemoInfo("步步为营", "经典桌游 Quoridor：移动棋子或放挡板拦路，先抵达对边者胜", "深度", QuoridorDemo.class),
        new DemoInfo("贪吃蛇", "经典贪吃蛇：吃苹果成长提速，撞墙撞身即败，支持双操控方式，菜单可开 AI 托管代玩", "深度", SnakeDemo.class),
        new DemoInfo("五子棋", "五子连线即胜：人机/机机对战，四档 AI 难度，支持大棋盘", "深度", GomokuDemo.class),
        new DemoInfo("俄罗斯方块", "经典俄罗斯方块：拼满整行即消，软硬降与踢墙旋转，菜单可开 AI 托管代玩", "深度", TetrisDemo.class),
        new DemoInfo("扫雷", "经典扫雷：数字提示周围雷数，长按插旗、点数字快速展开，支持展开 Int32 无限盘，全部模式可开 AI 托管代玩", "深度", MinesweeperDemo.class),
        new DemoInfo("大世界", "固定 Int32 无限大陆：16×16 原始区块合成为 256dp 渲染单元格，后台线程生成俯视地形", "深度", WorldDemo.class)
    );

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // 内容延伸到系统栏后面，状态栏图标明暗由主题的 windowLightStatusBar 负责
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);

        // 根容器:被模糊的背景 + 玻璃面板列
        var root = new FrameLayout(this);
        blurTarget = new BlurTarget(this);
        backdrop = new BackdropView(this, color(M_COLOR_SURFACE),
            withAlpha(0xFFFF8A3D, 0x80), // 橙
            withAlpha(0xFF3D7BFF, 0x80), // 蓝
            withAlpha(0xFF9B5CFF, 0x73), // 紫
            withAlpha(0xFF2FC4C9, 0x66)); // 青
        blurTarget.addView(backdrop, new FrameLayout.LayoutParams(-1, -1));
        root.addView(blurTarget, new FrameLayout.LayoutParams(-1, -1));
        var column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        root.addView(column, new FrameLayout.LayoutParams(-1, -1));
        // 系统栏内边距由 insets 回调填充，兼容刘海/横屏/手势导航
        ViewCompat.setOnApplyWindowInsetsListener(column, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(dp2px(20) + bars.left, bars.top + dp2px(8), dp2px(20) + bars.right, bars.bottom + dp2px(12));
            return insets;
        });
        setContentView(root);

        // 头部玻璃面板
        column.addView(buildHero(), new LinearLayout.LayoutParams(-1, -2));

        // 分页器(换页只走底部导航栏)
        var pager = new NoSwipeViewPager(this);
        pager.setLayoutParams(new LinearLayout.LayoutParams(-1, 0, 1));
        pager.setAdapter(new HomePagerAdapter());
        pager.addOnPageChangeListener(new ViewPager.SimpleOnPageChangeListener() {
            @Override
            public void onPageSelected(int position) {
                navigation.setSelectedItemId(position);
            }
        });
        viewPager = pager;
        column.addView(pager);

        // 底部导航(玻璃面板内)
        var navPanel = blurPanel(28, 18);
        var navLp = new LinearLayout.LayoutParams(-1, -2);
        navLp.topMargin = dp2px(8);
        navPanel.setLayoutParams(navLp);
        var nav = new BottomNavigationView(this);
        nav.setBackgroundColor(Color.TRANSPARENT);
        nav.getMenu().add(0, 0, 0, "广度").setIcon(R.drawable.ic_breadth);
        nav.getMenu().add(0, 1, 1, "深度").setIcon(R.drawable.ic_depth);
        nav.setOnItemSelectedListener(item -> {
            pager.setCurrentItem(item.getItemId());
            return true;
        });
        navPanel.addView(nav, new FrameLayout.LayoutParams(-1, -2));
        navigation = nav;
        column.addView(navPanel);

        // 默认进入深度页
        pager.setCurrentItem(1);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (backdrop != null) backdrop.resume();
    }

    @Override
    protected void onPause() {
        if (backdrop != null) backdrop.pause();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (backdrop != null) {
            backdrop.pause();
            backdrop = null;
        }
        blurTarget = null;
        super.onDestroy();
    }

    // 头部:标签 + 标题 + 标语
    private View buildHero() {
        var hero = blurPanel(28, 20);
        var heroLp = new LinearLayout.LayoutParams(-1, -2);
        heroLp.topMargin = dp2px(4);
        hero.setLayoutParams(heroLp);
        var content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp2px(22), dp2px(20), dp2px(22), dp2px(20));
        hero.addView(content, new FrameLayout.LayoutParams(-1, -2));

        var kicker = new TextView(this);
        kicker.setText("LATT2D · 二维网格引擎");
        kicker.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        kicker.setLetterSpacing(0.18f);
        kicker.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        kicker.setTextColor(color(X_COLOR_PRIMARY));
        content.addView(kicker);

        var title = new TextView(this);
        title.setText("天方");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 36);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setTextColor(color(M_COLOR_ON_SURFACE));
        var titleLp = new LinearLayout.LayoutParams(-2, -2);
        titleLp.topMargin = dp2px(6);
        title.setLayoutParams(titleLp);
        content.addView(title);

        var intro = new TextView(this);
        intro.setText("支持 Int32 全域索引的二维虚拟化网格容器，提供画布与布局双渲染端。\n"
            + "广度：横向展示引擎的单项能力。\n"
            + "深度：在完整应用里综合运用多项能力。");
        intro.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        intro.setTextColor(color(M_COLOR_ON_SURFACE_VARIANT));
        intro.setLineSpacing(dp2px(4), 1f);
        var introLp = new LinearLayout.LayoutParams(-2, -2);
        introLp.topMargin = dp2px(8);
        intro.setLayoutParams(introLp);
        content.addView(intro);
        return hero;
    }

    // 磨砂玻璃面板(圆角 + 轮廓裁剪 + 背景模糊)
    private BlurView blurPanel(float radiusDp, float blurDp) {
        var panel = new BlurView(this);
        // 透明圆角背景只用来提供轮廓，避免遮挡模糊内容
        var shape = new GradientDrawable();
        shape.setColor(Color.TRANSPARENT);
        shape.setCornerRadius(dp2px(radiusDp));
        shape.setStroke(dp2px(1), withAlpha(color(M_COLOR_ON_SURFACE), 0x1A));
        panel.setBackground(shape);
        panel.setOutlineProvider(ViewOutlineProvider.BACKGROUND);
        panel.setClipToOutline(true);
        panel.setupWith(blurTarget)
            .setBlurRadius(dp2px(blurDp))
            .setOverlayColor(withAlpha(color(M_COLOR_SURFACE), 0x4D));
        return panel;
    }

    // 叠加透明度(保留 RGB)
    private int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    // 广度页:入口卡片列表
    private View breadthPage() {
        return demoList(breadthDemos);
    }

    // 深度页:入口卡片列表
    private View depthPage() {
        return demoList(depthDemos);
    }

    // 入口卡片列表
    private View demoList(List<DemoInfo> demos) {
        var scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        var list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, dp2px(14), 0, dp2px(8));
        scroll.addView(list);
        int index = 0;
        for (DemoInfo info : demos) {
            list.addView(demoCard(info, index++));
        }
        return scroll;
    }

    // 入口卡片(磨砂玻璃:背景模糊 + 细边框 + 序号徽标)
    private View demoCard(DemoInfo info, int index) {
        var card = blurPanel(22, 12);
        card.setClickable(true);
        card.setFocusable(true);
        card.setOnClickListener(v -> startActivity(ProxyActivity.createIntent(this, info.pageClass())));
        var cardLp = new LinearLayout.LayoutParams(-1, -2);
        cardLp.setMargins(0, 0, 0, dp2px(10));
        card.setLayoutParams(cardLp);

        var row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp2px(16), dp2px(16), dp2px(16), dp2px(16));
        card.addView(row, new FrameLayout.LayoutParams(-1, -2));

        // 序号徽标
        var badge = new TextView(this);
        badge.setText(String.format("%02d", index + 1));
        badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        badge.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        badge.setGravity(Gravity.CENTER);
        badge.setTextColor(color(X_COLOR_PRIMARY));
        var badgeShape = new GradientDrawable();
        badgeShape.setColor(withAlpha(color(X_COLOR_PRIMARY), 0x26));
        badgeShape.setCornerRadius(dp2px(12));
        badgeShape.setStroke(dp2px(1), withAlpha(color(X_COLOR_PRIMARY), 0x33));
        badge.setBackground(badgeShape);
        var badgeLp = new LinearLayout.LayoutParams(dp2px(38), dp2px(38));
        badge.setLayoutParams(badgeLp);
        row.addView(badge);

        // 标题与描述
        var texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        var textsLp = new LinearLayout.LayoutParams(0, -2, 1);
        textsLp.leftMargin = dp2px(14);
        texts.setLayoutParams(textsLp);
        row.addView(texts);

        var title = new TextView(this);
        title.setText(info.title());
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setTextColor(color(M_COLOR_ON_SURFACE));
        texts.addView(title);

        var desc = new TextView(this);
        desc.setText(info.description());
        desc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        desc.setTextColor(color(M_COLOR_ON_SURFACE_VARIANT));
        desc.setLineSpacing(dp2px(3), 1f);
        var descLp = new LinearLayout.LayoutParams(-2, -2);
        descLp.topMargin = dp2px(4);
        desc.setLayoutParams(descLp);
        texts.addView(desc);
        return card;
    }

    // 背景:四块柔边彩色光斑，缓慢随机漂浮
    private static class BackdropView extends View {

        private static final int FRAME_MS = 40; // 25fps 足够表现缓慢漂浮

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Random random = new Random();
        private final int base; // 底色
        private final int[] colors; // 光斑颜色
        private final float[] x; // 当前位置
        private final float[] y;
        private final float[] targetX; // 漂浮目标
        private final float[] targetY;
        private boolean running; // 是否在动画中

        private final Runnable frame = new Runnable() {
            @Override
            public void run() {
                step();
                invalidate();
                if (running) postDelayed(this, FRAME_MS);
            }
        };

        BackdropView(Context context, int base, int... colors) {
            super(context);
            this.base = base;
            this.colors = colors;
            x = new float[colors.length];
            y = new float[colors.length];
            targetX = new float[colors.length];
            targetY = new float[colors.length];
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            for (var i = 0; i < x.length; i++) {
                x[i] = random.nextFloat() * w;
                y[i] = random.nextFloat() * h;
                newTarget(i, w, h);
            }
        }

        // 每帧朝目标缓慢移动，到达后换新目标
        private void step() {
            var w = getWidth();
            var h = getHeight();
            if (w == 0 || h == 0) return;
            var speed = Math.max(1f, Math.min(w, h) * 0.0032f);
            for (var i = 0; i < x.length; i++) {
                var dx = targetX[i] - x[i];
                var dy = targetY[i] - y[i];
                var distance = (float) Math.hypot(dx, dy);
                if (distance <= speed) {
                    x[i] = targetX[i];
                    y[i] = targetY[i];
                    newTarget(i, w, h);
                } else {
                    x[i] += dx / distance * speed;
                    y[i] += dy / distance * speed;
                }
            }
        }

        // 生成新目标(允许略微越界，让光斑从边缘进出)
        private void newTarget(int index, int w, int h) {
            targetX[index] = random.nextFloat() * (w * 1.2f) - w * 0.1f;
            targetY[index] = random.nextFloat() * (h * 1.2f) - h * 0.1f;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            canvas.drawColor(base);
            var unit = Math.min(getWidth(), getHeight());
            for (var i = 0; i < x.length; i++) {
                var radius = unit * (0.45f + 0.08f * (i % 3));
                var color = colors[i];
                // 中心实色、边缘渐隐，看起来像一颗被模糊过的光斑
                paint.setShader(new RadialGradient(x[i], y[i], radius,
                    new int[]{color, color, withAlpha(color, 0)},
                    new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
                canvas.drawCircle(x[i], y[i], radius, paint);
                paint.setShader(null);
            }
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (!running) {
                running = true;
                postDelayed(frame, FRAME_MS);
            }
        }

        @Override
        protected void onDetachedFromWindow() {
            pause();
            super.onDetachedFromWindow();
        }

        // 暂停动画(页面不可见时调用)
        void pause() {
            running = false;
            removeCallbacks(frame);
        }

        // 恢复动画(页面回到前台时调用)
        void resume() {
            if (running || !isAttachedToWindow()) return;
            running = true;
            postDelayed(frame, FRAME_MS);
        }

        // 叠加透明度(保留 RGB)
        private static int withAlpha(int color, int alpha) {
            return (color & 0x00FFFFFF) | (alpha << 24);
        }

    }

    // 分页适配器(页面构建一次复用)
    private class HomePagerAdapter extends PagerAdapter {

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
                pages[position] = position == 0 ? breadthPage() : depthPage();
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
    private static class NoSwipeViewPager extends ViewPager {

        NoSwipeViewPager(Context context) {
            super(context);
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent ev) {
            return false;
        }

        @Override
        public boolean onTouchEvent(MotionEvent ev) {
            return false;
        }

    }

}
