package com.ahheng.latt2d.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.viewpager.widget.PagerAdapter;
import androidx.viewpager.widget.ViewPager;

import com.ahheng.hdsl.HDSL;
import com.ahheng.hdsl.component.Component;
import com.ahheng.hdsl.component.layout.RefFrame;
import com.ahheng.latt2d.demo.DemoInfo;
import com.ahheng.latt2d.demo.ProxyActivity;
import com.ahheng.latt2d.demo.basic.BenchmarkDemo;
import com.ahheng.latt2d.demo.grid.BaseGridDemo;
import com.ahheng.latt2d.demo.grid.FreeScrollGridDemo;
import com.ahheng.latt2d.demo.grid.FreezeGridDemo;
import com.ahheng.latt2d.demo.grid.GridEditor;
import com.ahheng.latt2d.demo.grid.MergeGridDemo;
import com.ahheng.latt2d.demo.grid.MultiTypeGridDemo;
import com.ahheng.latt2d.demo.grid.PaintGridDemo;
import com.ahheng.latt2d.demo.grid.SizeGridDemo;
import com.ahheng.latt2d.demo.grid.TouchGridDemo;
import com.ahheng.latt2d.demo.grid.UpdateGridDemo;
import com.ahheng.latt2d.demo.grid.excel.ExcelGridDemo;
import com.ahheng.latt2d.demo.grid.widget.NoSwipeViewPager;
import com.ahheng.latt2d.demo.game.QuoridorDemo;
import com.ahheng.latt2d.demo.game.SnakeDemo;
import com.ahheng.latt2d.demo.game.TetrisDemo;
import com.ahheng.latt2d.demo.game.gomoku.GomokuDemo;
import com.ahheng.latt2d.demo.game.minesweeper.MinesweeperDemo;
import com.ahheng.latt2d.demo.game.world.WorldDemo;
import com.ahheng.latt2d.demo.mod.android.MResMod;
import com.ahheng.latt2d.demo.mod.android.UiMod;
import com.google.android.material.bottomnavigation.BottomNavigationView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import eightbitlab.com.blurview.BlurTarget;
import eightbitlab.com.blurview.BlurView;

// 主页:天方(磨砂玻璃风格，广度/深度分页)
public class HomeActivity extends AppCompatActivity implements HDSL, UiMod, MResMod {

    public static final String EXTRA_FIRST_START = "first_start"; // 首次启动:播放主页入场编排
    private static final long DOUBLE_BACK_EXIT_MS = 2000L; // 双击返回退出有效间隔

    private ViewPager viewPager; // 分页器
    private BottomNavigationView navigation; // 底部导航
    private BlurTarget blurTarget; // 被模糊的内容(背景)
    private BackdropView backdrop; // 彩色方块物理背景
    private View heroPanel; // 头部玻璃面板
    private View navPanel; // 底部导航外层面板
    private final List<View> breadthCards = new ArrayList<>(); // 广度页卡片
    private final List<View> depthCards = new ArrayList<>(); // 深度页卡片
    private final Handler introHandler = new Handler(Looper.getMainLooper());
    private final List<Runnable> introTasks = new ArrayList<>();
    private boolean introCancelled; // 页面销毁或进入后台时取消入场动画
    private boolean introRunning; // 入场编排是否仍在进行
    private long lastBackPressTime; // 上次按返回的时间，用于双击退出
    private final Typeface mediumTypeface = Typeface.create("sans-serif-medium", Typeface.NORMAL);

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
        new DemoInfo("Excel 表格", "电子表格编辑器", "深度", ExcelGridDemo.class),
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
        // 短时间连按两次返回才退出主页
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                var now = SystemClock.elapsedRealtime();
                if (now - lastBackPressTime <= DOUBLE_BACK_EXIT_MS) {
                    setEnabled(false);
                    finishAffinity(); // 清空并关闭整个任务栈的页面
                    android.os.Process.killProcess(android.os.Process.myPid()); // 彻底结束进程，不只退回桌面
                    System.exit(0);
                } else {
                    lastBackPressTime = now;
                    postText("再按一次退出应用");
                }
            }
        });
        // 内容延伸到系统栏后面，状态栏图标明暗由主题的 windowLightStatusBar 负责
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);

        blurTarget = new BlurTarget(this);
        backdrop = new BackdropView(this, color(M_COLOR_SURFACE),
            0xFFFF8A3D, // 橙
            0xFF3D7BFF, // 蓝
            0xFF9B5CFF, // 紫
            0xFF2FC4C9, // 青
            0xFFFF5C8A, // 粉
            0xFF4CD964, // 绿
            0xFFFFC93D); // 黄
        setContentView(Frame(root -> {
            root.size(-1, -1);
            root.layout(blurTarget, new FrameLayout.LayoutParams(-1, -1), target -> {
                target.view(backdrop, new FrameLayout.LayoutParams(-1, -1));
            });
            root.add(Linear(column -> {
                column.size(-1, -1).vertical();
                // 系统栏内边距由 insets 回调填充，兼容刘海/横屏/手势导航
                ViewCompat.setOnApplyWindowInsetsListener(column.ref(), (v, insets) -> {
                    Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
                    v.setPadding(dp2px(20) + bars.left, bars.top + dp2px(8),
                        dp2px(20) + bars.right, bars.bottom + dp2px(12));
                    return insets;
                });
                var hero = buildHero();
                heroPanel = hero.ref();
                column.add(hero);
                column.layout(NoSwipeViewPager.class, new LinearLayout.LayoutParams(-1, 0, 1), pagerLayout -> {
                    var pager = pagerLayout.ref();
                    pager.setAdapter(new HomePagerAdapter());
                    pager.addOnPageChangeListener(new ViewPager.SimpleOnPageChangeListener() {
                        @Override
                        public void onPageSelected(int position) {
                            if (navigation != null) {
                                navigation.setSelectedItemId(position);
                            }
                        }
                    });
                    viewPager = pager;
                });
                var navBar = buildNavPanel();
                navPanel = navBar.ref();
                column.add(navBar);
            }), new FrameLayout.LayoutParams(-1, -1));
        }).get());

        var firstStart = savedInstanceState == null
            && getIntent().getBooleanExtra(EXTRA_FIRST_START, false);
        if (firstStart) {
            viewPager.setOffscreenPageLimit(2); // 广度、深度两页都先创建好
            viewPager.setCurrentItem(0, false);
            viewPager.post(this::startFirstStartIntro);
        } else {
            // 默认进入深度页
            viewPager.setCurrentItem(1);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (backdrop != null) backdrop.resume();
    }

    @Override
    protected void onPause() {
        // 打开 Demo 时主页保留实例不销毁，只暂停背景物理动画和入场动画，停止后台性能消耗
        if (backdrop != null) backdrop.pause();
        if (introRunning) finishIntroImmediately();
        super.onPause();
    }

    private void finishIntroImmediately() {
        introCancelled = true;
        introRunning = false;
        introHandler.removeCallbacksAndMessages(null);
        for (var task : introTasks) {
            task.run(); // 取消视图动画并复位到最终位置
        }
        introTasks.clear();
    }

    @Override
    protected void onDestroy() {
        finishIntroImmediately();
        if (backdrop != null) {
            backdrop.pause();
            backdrop = null;
        }
        blurTarget = null;
        super.onDestroy();
    }

    // 头部:标签 + 标题 + 标语
    private Component<BlurView, RefFrame<BlurView, ?>> buildHero() {
        return Frame(BlurView.class, hero -> {
            hero.size(-1, -2).marginTopDp(4);
            setupBlurPanel(hero.ref(), 28, 20);
            hero.add(Linear(content -> {
                content.size(-1, -2).vertical().paddingDp(22, 20, 22, 20);
                content.add(Text(kicker -> {
                    kicker.text("LATT2D · 二维网格引擎");
                    kicker.textSize(11f)
                        .typeface(mediumTypeface)
                        .textColor(color(X_COLOR_PRIMARY));
                    kicker.ref().setLetterSpacing(0.18f);
                }));
                content.add(Text(title -> {
                    title.text("天方");
                    title.textSize(36f)
                        .typeface(mediumTypeface)
                        .textColor(color(M_COLOR_ON_SURFACE));
                    title.marginTopDp(6);
                }));
                content.add(Text(intro -> {
                    intro.text("支持 Int32 全域索引的二维虚拟化网格容器，提供画布与布局双渲染端。\n"
                        + "广度：横向展示引擎的单项能力。\n"
                        + "深度：在完整应用里综合运用多项能力。");
                    intro.textSize(14f)
                        .textColor(color(M_COLOR_ON_SURFACE_VARIANT));
                    intro.marginTopDp(8);
                    intro.ref().setLineSpacing(dp2px(4), 1f);
                }));
            }));
        });
    }

    // 磨砂玻璃面板(圆角 + 轮廓裁剪 + 背景模糊)
    private void setupBlurPanel(BlurView panel, float radiusDp, float blurDp) {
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
    }

    // 叠加透明度(保留 RGB)
    private int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    // 广度页:入口卡片列表
    private View breadthPage() {
        return demoList(breadthDemos, breadthCards);
    }

    // 深度页:入口卡片列表
    private View depthPage() {
        return demoList(depthDemos, depthCards);
    }

    // 入口卡片列表
    private View demoList(List<DemoInfo> demos, List<View> outCards) {
        outCards.clear();
        return Scroll(scroll -> {
            scroll.size(-1, -1).fill(true);
            scroll.ref().setClipToPadding(false);
            scroll.add(Linear(list -> {
                list.size(-1, -2).vertical().paddingDp(0, 14, 0, 8);
                for (var i = 0; i < demos.size(); i++) {
                    var card = demoCard(demos.get(i), i);
                    outCards.add(card.ref());
                    list.add(card);
                }
            }));
        }).get();
    }

    // 第七阶段入场:头部与广度页卡片 → 自动切深度页 → 深度页卡片 → 底部导航栏
    private void startFirstStartIntro() {
        if (introCancelled || introRunning || isFinishing() || isDestroyed()) {
            return;
        }
        introRunning = true;
        var screenH = getWindow().getDecorView().getHeight();
        if (screenH <= 0) {
            screenH = getScreenHeight();
        }
        var marginPx = dp2px(24);

        // 先把所有要入场的元素藏到屏幕底边以下，父容器临时放开裁剪，保证能从屏幕底部飞上来
        // 临时放开所有父容器的裁剪，让卡片能从列表框外飞上来
        setGroupClip(viewPager, false);
        for (var i = 0; i < viewPager.getChildCount(); i++) {
            setGroupClip(viewPager.getChildAt(i), false);
            var child = viewPager.getChildAt(i);
            if (child instanceof ViewGroup group) {
                for (var j = 0; j < group.getChildCount(); j++) {
                    setGroupClip(group.getChildAt(j), false);
                }
            }
        }

        var allViews = new ArrayList<View>();
        if (heroPanel != null) allViews.add(heroPanel);
        allViews.addAll(breadthCards);
        allViews.addAll(depthCards);
        if (navPanel != null) allViews.add(navPanel);

        for (var v : allViews) {
            var loc = new int[2];
            v.getLocationOnScreen(loc);
            // 让元素顶边刚好落在屏幕底边下方一点
            var startOffset = screenH - loc[1] + marginPx;
            v.setTranslationY(Math.max(marginPx, startOffset));
            v.setAlpha(0f);
        }

        introTasks.add(() -> {
            for (var v : allViews) {
                v.animate().cancel();
                v.setAlpha(1f);
                v.setTranslationY(0f);
            }
            viewPager.setOffscreenPageLimit(1);
        });

        // 1. 头部玻璃面板与广度页卡片从底部依次就位
        riseFromBottom(heroPanel, 0, 480);
        for (var i = 0; i < breadthCards.size(); i++) {
            riseFromBottom(breadthCards.get(i), 60 + i * 60L, 480);
        }

        // 2. 广度页就位后自动切到深度页，深度页卡片依次从底部就位
        scheduleIntro(1250, () -> {
            viewPager.setCurrentItem(1, true);
            navigation.setSelectedItemId(1);
        });
        for (var i = 0; i < depthCards.size(); i++) {
            riseFromBottom(depthCards.get(i), 1450 + i * 65L, 480);
        }

        // 3. 最后底部导航栏从底部就位，结束后恢复裁剪与预取设置
        riseFromBottom(navPanel, 2450, 500);
        scheduleIntro(3100, () -> {
            introRunning = false;
            setGroupClip(viewPager, true);
            for (var i = 0; i < viewPager.getChildCount(); i++) {
                setGroupClip(viewPager.getChildAt(i), true);
                var child = viewPager.getChildAt(i);
                if (child instanceof ViewGroup group) {
                    for (var j = 0; j < group.getChildCount(); j++) {
                        setGroupClip(group.getChildAt(j), true);
                    }
                }
            }
            viewPager.setOffscreenPageLimit(1);
            introTasks.clear();
        });
    }

    private void setGroupClip(View v, boolean clip) {
        if (v instanceof ViewGroup group) {
            group.setClipChildren(clip);
        }
    }

    private void riseFromBottom(View v, long delayMs, long durationMs) {
        if (v == null) {
            return;
        }
        scheduleIntro(delayMs, () -> v.animate()
            .translationY(0f)
            .alpha(1f)
            .setDuration(durationMs)
            .setInterpolator(new DecelerateInterpolator(2f))
            .start());
    }

    private void scheduleIntro(long delayMs, Runnable action) {
        introHandler.postDelayed(() -> {
            if (!introCancelled && !isDestroyed()) {
                action.run();
            }
        }, delayMs);
    }

    // 入口卡片(磨砂玻璃:背景模糊 + 细边框 + 序号徽标)
    private Component<BlurView, RefFrame<BlurView, ?>> demoCard(DemoInfo info, int index) {
        return Frame(BlurView.class, card -> {
            card.size(-1, -2).marginBottomDp(10);
            setupBlurPanel(card.ref(), 22, 12);
            card.onClick(v -> startActivity(ProxyActivity.createIntent(this, info.pageClass())));
            card.ref().setFocusable(true);
            card.add(Linear(row -> {
                row.size(-1, -2)
                    .horizontal()
                    .gravity(Gravity.CENTER_VERTICAL)
                    .paddingDp(16);
                row.add(Text(badge -> {
                    badge.text(String.format("%02d", index + 1));
                    badge.textSize(12f)
                        .typeface(mediumTypeface)
                        .gravity(Gravity.CENTER)
                        .textColor(color(X_COLOR_PRIMARY));
                    var badgeShape = new GradientDrawable();
                    badgeShape.setColor(withAlpha(color(X_COLOR_PRIMARY), 0x26));
                    badgeShape.setCornerRadius(dp2px(12));
                    badgeShape.setStroke(dp2px(1), withAlpha(color(X_COLOR_PRIMARY), 0x33));
                    badge.background(badgeShape);
                    badge.sizeDp(38);
                }));
                row.add(Linear(texts -> {
                    texts.width(0).height(-2).marginStartDp(14).vertical();
                    row.weight(texts, 1f);
                    texts.add(Text(title -> {
                        title.text(info.title());
                        title.textSize(16f)
                            .typeface(mediumTypeface)
                            .textColor(color(M_COLOR_ON_SURFACE));
                    }));
                    texts.add(Text(desc -> {
                        desc.text(info.description());
                        desc.textSize(13f).textColor(color(M_COLOR_ON_SURFACE_VARIANT));
                        desc.marginTopDp(4);
                        desc.ref().setLineSpacing(dp2px(3), 1f);
                    }));
                }));
            }));
        });
    }

    // 底部导航(玻璃面板内)
    private Component<BlurView, RefFrame<BlurView, ?>> buildNavPanel() {
        return Frame(BlurView.class, panel -> {
            panel.size(-1, -2).marginTopDp(8);
            setupBlurPanel(panel.ref(), 28, 18);
            panel.view(BottomNavigationView.class, -1, -2, navRef -> {
                var nav = navRef.ref();
                nav.setBackgroundColor(Color.TRANSPARENT);
                nav.getMenu().add(0, 0, 0, "广度").setIcon(R.drawable.ic_breadth);
                nav.getMenu().add(0, 1, 1, "深度").setIcon(R.drawable.ic_depth);
                nav.setOnItemSelectedListener(item -> {
                    viewPager.setCurrentItem(item.getItemId());
                    return true;
                });
                navigation = nav;
            });
        });
    }

    // 背景:多块彩色正方形在屏幕内碰撞、移动、旋转
    private static class BackdropView extends View {

        private final static float DIAGONAL = (float) Math.sqrt(2);

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Random random = new Random();
        private final int base; // 底色
        private final Body[] bodies;
        private boolean running; // 是否在动画中
        private long lastStep;

        private static class Body {
            float x, y; // 中心
            float vx, vy; // 线速度
            float angle, angularVelocity; // 旋转
            float half, invMass, cos, sin;
            int color;

            void updateAxes() {
                cos = (float) Math.cos(angle);
                sin = (float) Math.sin(angle);
            }
        }

        private final Runnable frame = new Runnable() {
            @Override
            public void run() {
                step();
                invalidate();
                if (running) postOnAnimation(this);
            }
        };

        BackdropView(Context context, int base, int... colors) {
            super(context);
            this.base = base;
            bodies = new Body[colors.length];
            for (var i = 0; i < colors.length; i++) {
                bodies[i] = new Body();
                bodies[i].color = colors[i];
            }
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            initBodies(w, h);
            lastStep = 0;
        }

        // 初始位置互不重叠，避免开局挤在一起
        private void initBodies(int w, int h) {
            var unit = Math.min(w, h);
            for (var i = 0; i < bodies.length; i++) {
                var body = bodies[i];
                var size = unit * (0.13f + random.nextFloat() * 0.09f);
                body.half = size / 2f;
                body.invMass = 1f / (size * size);
                body.angle = random.nextFloat() * (float) (Math.PI * 2);
                body.angularVelocity = (random.nextBoolean() ? 1f : -1f)
                    * (0.45f + random.nextFloat() * 0.85f);
                body.updateAxes();
                var radius = body.half * DIAGONAL;
                var x = radius;
                var y = radius;
                for (var attempt = 0; attempt < 40; attempt++) {
                    var nextX = radius + random.nextFloat() * Math.max(1f, w - radius * 2);
                    var nextY = radius + random.nextFloat() * Math.max(1f, h - radius * 2);
                    if (!overlaps(nextX, nextY, radius, i)) {
                        x = nextX;
                        y = nextY;
                        break;
                    }
                }
                body.x = x;
                body.y = y;
                var speed = unit * (0.14f + random.nextFloat() * 0.10f);
                var direction = random.nextFloat() * (float) (Math.PI * 2);
                body.vx = (float) Math.cos(direction) * speed;
                body.vy = (float) Math.sin(direction) * speed;
            }
        }

        private boolean overlaps(float x, float y, float radius, int count) {
            for (var i = 0; i < count; i++) {
                var other = bodies[i];
                var dx = x - other.x;
                var dy = y - other.y;
                var reach = radius + other.half * DIAGONAL;
                if (dx * dx + dy * dy < reach * reach) {
                    return true;
                }
            }
            return false;
        }

        // 每帧推进一步:移动、旋转、碰撞
        private void step() {
            var w = getWidth();
            var h = getHeight();
            if (w <= 0 || h <= 0) return;
            var now = SystemClock.uptimeMillis();
            var dt = lastStep == 0 ? 1f / 60f : Math.min(0.05f, (now - lastStep) / 1000f);
            lastStep = now;
            for (var body : bodies) {
                body.x += body.vx * dt;
                body.y += body.vy * dt;
                body.angle += body.angularVelocity * dt;
                body.updateAxes();
            }
            for (var pass = 0; pass < 2; pass++) {
                for (var i = 0; i < bodies.length; i++) {
                    for (var j = i + 1; j < bodies.length; j++) {
                        collidePair(bodies[i], bodies[j]);
                    }
                }
                for (var body : bodies) {
                    collideWalls(body, w, h);
                }
            }
        }

        // 旋转正方形与屏幕边界的碰撞
        private void collideWalls(Body body, int w, int h) {
            var extent = body.half * (Math.abs(body.cos) + Math.abs(body.sin));
            if (body.x - extent < 0) {
                body.x = extent;
                body.vx = Math.abs(body.vx);
            } else if (body.x + extent > w) {
                body.x = w - extent;
                body.vx = -Math.abs(body.vx);
            }
            if (body.y - extent < 0) {
                body.y = extent;
                body.vy = Math.abs(body.vy);
            } else if (body.y + extent > h) {
                body.y = h - extent;
                body.vy = -Math.abs(body.vy);
            }
        }

        // 分离轴判定两个旋转正方形，取最小重叠轴做弹性碰撞
        private void collidePair(Body a, Body b) {
            var dx = b.x - a.x;
            var dy = b.y - a.y;
            var axes = new float[]{
                a.cos, a.sin, -a.sin, a.cos,
                b.cos, b.sin, -b.sin, b.cos
            };
            var bestOverlap = Float.MAX_VALUE;
            var nx = 0f;
            var ny = 0f;
            for (var i = 0; i < 8; i += 2) {
                var ax = axes[i];
                var ay = axes[i + 1];
                var overlap = projectionRadius(a, ax, ay) + projectionRadius(b, ax, ay)
                    - Math.abs(dx * ax + dy * ay);
                if (overlap <= 0) return;
                if (overlap < bestOverlap) {
                    bestOverlap = overlap;
                    if (dx * ax + dy * ay < 0) {
                        nx = -ax;
                        ny = -ay;
                    } else {
                        nx = ax;
                        ny = ay;
                    }
                }
            }
            var inverseMass = a.invMass + b.invMass;
            if (inverseMass <= 0) return;
            var push = bestOverlap / inverseMass;
            a.x -= nx * push * a.invMass;
            a.y -= ny * push * a.invMass;
            b.x += nx * push * b.invMass;
            b.y += ny * push * b.invMass;
            var relativeX = b.vx - a.vx;
            var relativeY = b.vy - a.vy;
            var alongNormal = relativeX * nx + relativeY * ny;
            if (alongNormal > 0) return;
            var impulse = -2f * alongNormal / inverseMass;
            a.vx -= nx * impulse * a.invMass;
            a.vy -= ny * impulse * a.invMass;
            b.vx += nx * impulse * b.invMass;
            b.vy += ny * impulse * b.invMass;
        }

        private float projectionRadius(Body body, float ax, float ay) {
            return body.half * (Math.abs(ax * body.cos + ay * body.sin)
                + Math.abs(-ax * body.sin + ay * body.cos));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            canvas.drawColor(base);
            for (var body : bodies) {
                paint.setColor(body.color);
                canvas.save();
                canvas.translate(body.x, body.y);
                canvas.rotate((float) Math.toDegrees(body.angle));
                canvas.drawRect(-body.half, -body.half, body.half, body.half, paint);
                canvas.restore();
            }
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (!running) {
                running = true;
                lastStep = 0;
                postOnAnimation(frame);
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
            lastStep = 0;
            removeCallbacks(frame);
        }

        // 恢复动画(页面回到前台时调用)
        void resume() {
            if (running || !isAttachedToWindow()) return;
            running = true;
            lastStep = 0;
            postOnAnimation(frame);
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

}
