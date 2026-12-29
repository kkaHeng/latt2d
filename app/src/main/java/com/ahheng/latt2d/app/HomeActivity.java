package com.ahheng.latt2d.app;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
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
import com.ahheng.hdsl.component.layout.RefLinear;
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
import com.google.android.material.card.MaterialCardView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

// 主页:Material 3 风格(顶部标题区 + 卡片列表 + 底部导航,广度/深度分页)
public class HomeActivity extends AppCompatActivity implements HDSL, UiMod, MResMod {

    public static final String EXTRA_FIRST_START = "first_start"; // 首次启动:播放主页入场编排
    private static final long DOUBLE_BACK_EXIT_MS = 2000L; // 双击返回退出有效间隔

    private ViewPager viewPager; // 分页器
    private BottomNavigationView navigation; // 底部导航
    private View heroPanel; // 头部标题区
    private View navPanel; // 底部导航容器
    private final List<View> breadthCards = new ArrayList<>(); // 广度页卡片
    private final List<View> depthCards = new ArrayList<>(); // 深度页卡片
    private final Handler introHandler = new Handler(Looper.getMainLooper());
    private final List<Runnable> introTasks = new ArrayList<>();
    private boolean introCancelled; // 页面销毁或进入后台时取消入场动画
    private boolean introRunning; // 入场编排是否仍在进行
    private long lastBackPressTime; // 上次按返回的时间，用于双击退出
    private final Typeface mediumTypeface = Typeface.create("sans-serif-medium", Typeface.NORMAL);

    // 介绍文案与 README 保持一致
    private final List<DemoInfo> breadthDemos = Arrays.asList(
        new DemoInfo("基础渲染", "验证引擎的行为正确性、双渲染端的同步性。(解锁菜单：调试面板)", "广度", BaseGridDemo.class),
        new DemoInfo("自由滚动", "验证自由滚动能力、体验惯性滚动与边缘回弹等效果。(解锁菜单：展开 Int32、快速旅行)", "广度", FreeScrollGridDemo.class),
        new DemoInfo("尺寸变化", "验证自动测量、频繁随机修改尺寸等功能。(解锁菜单：随机调整尺寸、测量模式)", "广度", SizeGridDemo.class),
        new DemoInfo("触摸事件", "验证触摸事件分发，体验点击与长按的单元格水波纹效果。", "广度", TouchGridDemo.class),
        new DemoInfo("多类型单元格", "验证多种类型同时存在的行为，并利用柏林噪声自动分配单元格类型。同时验证 null(空) 单元格的兼容性。", "广度", MultiTypeGridDemo.class),
        new DemoInfo("绘画白板", "验证单元格获取完整触摸事件权限的能力，避免与滚动功能冲突，可以体验在大画板单元格中绘图。", "广度", PaintGridDemo.class),
        new DemoInfo("数据更新", "验证各种更新数据的方法，定时更新指定数据以观察更新效果。", "广度", UpdateGridDemo.class),
        new DemoInfo("合并单元格", "验证大单元格的各种行为与生命周期，且单元格实例唯一，虚格不存在实例。表格场景的标配功能之一。(解锁菜单：合并全屏、清空合并)", "广度", MergeGridDemo.class),
        new DemoInfo("冻结窗格", "验证主视窗与三个副视窗的协作能力，表格初见端倪。表格场景的标配功能之一。(解锁菜单：冻结行数、冻结列数)", "广度", FreezeGridDemo.class),
        new DemoInfo("基准测试", "验证引擎的数学正确性与微观性能表现。", "广度", BenchmarkDemo.class)
    );

    private final List<DemoInfo> depthDemos = Arrays.asList(
        new DemoInfo("表格编辑", "探索基础的表格编辑能力，支持 CSV 与 TSV 格式，并且能够互相转换。", "深度", GridEditor.class),
        new DemoInfo("Excel 表格", "探索经典电子表格的基础编辑功能，充分利用了引擎的各种特性。", "深度", ExcelGridDemo.class),
        new DemoInfo("步步为营", "探索经典固定棋盘对弈，考验网格吸附支持，支持人机对决与机机对决。", "深度", QuoridorDemo.class),
        new DemoInfo("贪吃蛇", "探索经典游戏中频繁局部更新状态的能力，支持 AI 托管。", "深度", SnakeDemo.class),
        new DemoInfo("五子棋", "探索经典游戏中状态变更与交互的能力，支持人机对决与机机对决。", "深度", GomokuDemo.class),
        new DemoInfo("俄罗斯方块", "探索经典游戏中与网格相似的流式数据源适配能力，支持 AI 托管。", "深度", TetrisDemo.class),
        new DemoInfo("扫雷", "探索经典游戏在超大范围中区块化数据交互的能力，支持 AI 托管。", "深度", MinesweeperDemo.class),
        new DemoInfo("大世界", "探索函数式生成数据源的交互能力，结合不存档的子线程区块化生成，创造一张巨大的世界地图。", "深度", WorldDemo.class)
    );

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // 短时间连按两次返回才彻底退出进程
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                var now = SystemClock.elapsedRealtime();
                if (now - lastBackPressTime <= DOUBLE_BACK_EXIT_MS) {
                    setEnabled(false);
                    finishAffinity();
                    android.os.Process.killProcess(android.os.Process.myPid());
                    System.exit(0);
                } else {
                    lastBackPressTime = now;
                    postText("再按一次退出应用");
                }
            }
        });
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(color(M_COLOR_SURFACE));

        setContentView(Frame(root -> {
            root.size(-1, -1);
            root.backgroundColor(color(M_COLOR_SURFACE));
            root.add(Linear(column -> {
                column.size(-1, -1).vertical();
                // 系统栏内边距由 insets 回调填充
                ViewCompat.setOnApplyWindowInsetsListener(column.ref(), (v, insets) -> {
                    Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
                    v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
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

                var navContainer = buildNavPanel();
                navPanel = navContainer.ref();
                column.add(navContainer);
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
    protected void onPause() {
        if (introRunning) finishIntroImmediately();
        super.onPause();
    }

    private void finishIntroImmediately() {
        introCancelled = true;
        introRunning = false;
        introHandler.removeCallbacksAndMessages(null);
        for (var task : introTasks) {
            task.run();
        }
        introTasks.clear();
    }

    @Override
    protected void onDestroy() {
        finishIntroImmediately();
        super.onDestroy();
    }

    // 头部:顶部应用栏式标题 + 简介,纯背景不加卡片
    private Component<LinearLayout, RefLinear<LinearLayout, ?>> buildHero() {
        return Linear(hero -> {
            hero.size(-1, -2).vertical().paddingDp(20, 14, 20, 8);
            hero.add(Text(kicker -> {
                kicker.text("LATT2D");
                kicker.textSize(12f)
                    .typeface(mediumTypeface)
                    .textColor(color(X_COLOR_PRIMARY));
                kicker.ref().setLetterSpacing(0.18f);
            }));
            hero.add(Text(title -> {
                title.text("天方");
                title.textSize(34f)
                    .typeface(mediumTypeface)
                    .textColor(color(M_COLOR_ON_SURFACE));
                title.marginTopDp(2);
            }));
            hero.add(Text(intro -> {
                intro.text("二维可滚动网格容器，支持 Int32 全域索引。\n广度验证单项能力，深度探索综合应用。");
                intro.textSize(14f)
                    .textColor(color(M_COLOR_ON_SURFACE_VARIANT));
                intro.marginTopDp(6);
                intro.ref().setLineSpacing(dp2px(3), 1f);
            }));
        });
    }

    // 广度页:入口卡片列表
    private View breadthPage() {
        return demoList(breadthDemos, breadthCards);
    }

    // 深度页:入口卡片列表
    private View depthPage() {
        return demoList(depthDemos, depthCards);
    }

    // 信息页:项目仓库与包托管跳转卡片
    private View infoPage() {
        return Scroll(scroll -> {
            scroll.size(-1, -1).fill(true);
            scroll.ref().setClipToPadding(false);
            scroll.add(Linear(list -> {
                list.size(-1, -2).vertical().paddingDp(16, 6, 16, 16);
                list.add(Text(section -> {
                    section.text("仓库与依赖获取");
                    section.textSize(13f)
                        .typeface(mediumTypeface)
                        .textColor(color(X_COLOR_PRIMARY));
                    section.marginDp(4, 4, 4, 10);
                }));
                list.add(linkCard("Gitee", "更新最频繁 · gitee.com/kkaheng/latt2d",
                    "G", "https://gitee.com/kkaheng/latt2d"));
                list.add(linkCard("GitHub", "github.com/kkaHeng/latt2d",
                    "GH", "https://github.com/kkaHeng/latt2d"));
                list.add(linkCard("JitPack", "依赖版本发布 · jitpack.io",
                    "J", "https://jitpack.io/#kkaHeng/latt2d"));
            }));
        }).get();
    }

    private Component<MaterialCardView, RefFrame<MaterialCardView, ?>> linkCard(String title, String subtitle,
                                                                                String badgeText, String url) {
        return Frame(MaterialCardView.class, card -> {
            card.ref().setCardBackgroundColor(color(M_COLOR_SURFACE_CONTAINER_LOW));
            card.ref().setCardElevation(0f);
            card.ref().setRadius(dp2px(16));
            card.ref().setStrokeWidth(0);
            card.ref().setClickable(true);
            card.ref().setFocusable(true);
            card.onClick(v -> openExternalUrl(url));
            card.size(-1, -2).marginBottomDp(10);

            var row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            var pad = dp2px(16);
            row.setPadding(pad, dp2px(14), pad, dp2px(14));

            var badge = new TextView(this);
            badge.setText(badgeText);
            badge.setTextSize(13f);
            badge.setTypeface(mediumTypeface);
            badge.setGravity(Gravity.CENTER);
            badge.setTextColor(color(M_COLOR_ON_PRIMARY_CONTAINER));
            var shape = new GradientDrawable();
            shape.setColor(color(M_COLOR_PRIMARY_CONTAINER));
            shape.setCornerRadius(dp2px(20));
            badge.setBackground(shape);
            row.addView(badge, new LinearLayout.LayoutParams(dp2px(38), dp2px(38)));

            var texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            var titleView = new TextView(this);
            titleView.setText(title);
            titleView.setTextSize(16f);
            titleView.setTypeface(mediumTypeface);
            titleView.setTextColor(color(M_COLOR_ON_SURFACE));
            texts.addView(titleView);

            var subView = new TextView(this);
            subView.setText(subtitle);
            subView.setTextSize(13f);
            subView.setTextColor(color(M_COLOR_ON_SURFACE_VARIANT));
            subView.setLineSpacing(dp2px(2), 1f);
            var subLp = new LinearLayout.LayoutParams(-2, -2);
            subLp.topMargin = dp2px(4);
            texts.addView(subView, subLp);

            var textLp = new LinearLayout.LayoutParams(0, -2, 1f);
            textLp.setMarginStart(dp2px(14));
            row.addView(texts, textLp);

            var arrow = new TextView(this);
            arrow.setText("↗");
            arrow.setTextSize(20f);
            arrow.setTextColor(color(M_COLOR_ON_SURFACE_VARIANT));
            var arrowLp = new LinearLayout.LayoutParams(-2, -2);
            arrowLp.setMarginStart(dp2px(8));
            row.addView(arrow, arrowLp);

            card.ref().addView(row);
        });
    }

    private void openExternalUrl(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (ActivityNotFoundException e) {
            postText("未找到可打开链接的应用");
        }
    }

    // 入口卡片列表
    private View demoList(List<DemoInfo> demos, List<View> outCards) {
        outCards.clear();
        return Scroll(scroll -> {
            scroll.size(-1, -1).fill(true);
            scroll.ref().setClipToPadding(false);
            scroll.ref().setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
            scroll.add(Linear(list -> {
                list.size(-1, -2).vertical().paddingDp(16, 6, 16, 16);
                for (var i = 0; i < demos.size(); i++) {
                    var card = demoCard(demos.get(i), i);
                    outCards.add(card.ref());
                    list.add(card);
                }
            }));
        }).get();
    }

    // 入口卡片:Material 3 Filled Card(圆角容器底 + 序号胶囊徽标 + 标题 + 介绍)
    private Component<MaterialCardView, RefFrame<MaterialCardView, ?>> demoCard(DemoInfo info, int index) {
        return Frame(MaterialCardView.class, card -> {
            card.ref().setCardBackgroundColor(color(M_COLOR_SURFACE_CONTAINER_LOW));
            card.ref().setCardElevation(0f);
            card.ref().setRadius(dp2px(16));
            card.ref().setStrokeWidth(0);
            card.ref().setClickable(true);
            card.ref().setFocusable(true);
            card.onClick(v -> startActivity(ProxyActivity.createIntent(this, info.pageClass())));
            card.size(-1, -2).marginBottomDp(10);
            card.ref().addView(buildCardContent(info, index));
        });
    }

    private View buildCardContent(DemoInfo info, int index) {
        var row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        var pad = dp2px(16);
        row.setPadding(pad, dp2px(14), pad, dp2px(14));

        var badge = new TextView(this);
        badge.setText(String.format("%02d", index + 1));
        badge.setTextSize(12f);
        badge.setTypeface(mediumTypeface);
        badge.setGravity(Gravity.CENTER);
        badge.setTextColor(color(M_COLOR_ON_PRIMARY_CONTAINER));
        var badgeShape = new GradientDrawable();
        badgeShape.setColor(color(M_COLOR_PRIMARY_CONTAINER));
        badgeShape.setCornerRadius(dp2px(20));
        badge.setBackground(badgeShape);
        var badgeLp = new LinearLayout.LayoutParams(dp2px(38), dp2px(38));
        row.addView(badge, badgeLp);

        var texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        var title = new TextView(this);
        title.setText(info.title());
        title.setTextSize(16f);
        title.setTypeface(mediumTypeface);
        title.setTextColor(color(M_COLOR_ON_SURFACE));
        texts.addView(title);

        var desc = new TextView(this);
        desc.setText(info.description());
        desc.setTextSize(13f);
        desc.setTextColor(color(M_COLOR_ON_SURFACE_VARIANT));
        desc.setLineSpacing(dp2px(2), 1f);
        var descLp = new LinearLayout.LayoutParams(-2, -2);
        descLp.topMargin = dp2px(4);
        texts.addView(desc, descLp);

        var textLp = new LinearLayout.LayoutParams(0, -2, 1f);
        textLp.setMarginStart(dp2px(14));
        row.addView(texts, textLp);
        return row;
    }

    // 底部导航:原生 Material 3 BottomNavigationView(自带选中胶囊指示器与水波纹)
    private Component<FrameLayout, RefFrame<FrameLayout, ?>> buildNavPanel() {
        return Frame(navWrap -> {
            navWrap.size(-1, -2);
            navWrap.backgroundColor(color(M_COLOR_SURFACE_CONTAINER));
            navWrap.view(BottomNavigationView.class, -1, -2, navRef -> {
                var nav = navRef.ref();
                nav.setBackgroundColor(Color.TRANSPARENT);
                nav.getMenu().add(0, 0, 0, "广度").setIcon(R.drawable.ic_breadth);
                nav.getMenu().add(0, 1, 1, "深度").setIcon(R.drawable.ic_depth);
                nav.getMenu().add(0, 2, 2, "信息").setIcon(R.drawable.ic_info);
                nav.setOnItemSelectedListener(item -> {
                    viewPager.setCurrentItem(item.getItemId());
                    return true;
                });
                navigation = nav;
            });
        });
    }

    // 第七阶段入场(M3 Emphasized 曲线):
    // 广度页标题区 → 广度卡片依次浮起 → 导航栏上浮就位 → 切到深度页并卡片依次浮起
    private void startFirstStartIntro() {
        if (introCancelled || introRunning || isFinishing() || isDestroyed()) {
            return;
        }
        introRunning = true;
        viewPager.setClipChildren(true);

        // 1. 预先给待入场元素设定起始位移/缩放/透明度
        var offsetTitle = dp2px(24);
        var offsetCard = dp2px(32);
        prepareStage(heroPanel, offsetTitle, 0.98f, 0f);
        prepareStage(navPanel, dp2px(48), 1f, 0f);
        for (var card : breadthCards) prepareStage(card, offsetCard, 0.97f, 0f);
        for (var card : depthCards) prepareStage(card, offsetCard, 0.97f, 0f);

        introTasks.add(() -> {
            for (var v : allAnimatedViews()) {
                v.animate().cancel();
                v.setAlpha(1f);
                v.setTranslationY(0f);
                v.setScaleX(1f);
                v.setScaleY(1f);
            }
            viewPager.setOffscreenPageLimit(1);
        });

        // 广度阶段:标题区先落位,随后卡片按 35ms 级联浮起
        playRise(heroPanel, 0, 420);
        for (var i = 0; i < breadthCards.size(); i++) {
            playRise(breadthCards.get(i), 80 + i * 35L, 440);
        }
        playRise(navPanel, 380, 460);

        // 深度阶段:740ms 时切到深度页,让广度退场与深度进场自然交叠
        scheduleIntro(740, () -> {
            if (viewPager != null) viewPager.setCurrentItem(1, true);
            if (navigation != null) navigation.setSelectedItemId(1);
        });
        for (var i = 0; i < depthCards.size(); i++) {
            playRise(depthCards.get(i), 860 + i * 40L, 460);
        }

        // 收尾:恢复预取页数并标记入场结束
        scheduleIntro(2150, () -> {
            introRunning = false;
            viewPager.setOffscreenPageLimit(1);
            introTasks.clear();
        });
    }

    private ArrayList<View> allAnimatedViews() {
        var list = new ArrayList<View>();
        if (heroPanel != null) list.add(heroPanel);
        list.addAll(breadthCards);
        list.addAll(depthCards);
        if (navPanel != null) list.add(navPanel);
        return list;
    }

    private void prepareStage(View v, float translateY, float scale, float alpha) {
        if (v == null) {
            return;
        }
        v.setTranslationY(translateY);
        v.setScaleX(scale);
        v.setScaleY(scale);
        v.setAlpha(alpha);
    }

    // M3 EmphasizedDecelerate 曲线近似(前段快、尾段长缓收)
    private void playRise(View v, long delayMs, long durationMs) {
        if (v == null) {
            return;
        }
        scheduleIntro(delayMs, () -> {
            var interpolator = new android.view.animation.PathInterpolator(
                0.05f, 0.7f, 0.1f, 1f); // Material 3 EmphasizedDecelerate 控制点
            v.animate()
                .translationY(0f)
                .scaleX(1f)
                .scaleY(1f)
                .alpha(1f)
                .setDuration(durationMs)
                .setInterpolator(interpolator)
                .start();
        });
    }

    private void scheduleIntro(long delayMs, Runnable action) {
        introHandler.postDelayed(() -> {
            if (!introCancelled && !isDestroyed()) {
                action.run();
            }
        }, delayMs);
    }

    // 分页适配器(页面构建一次复用:0 广度, 1 深度, 2 信息)
    private class HomePagerAdapter extends PagerAdapter {

        private final View[] pages = new View[3];

        @Override
        public int getCount() {
            return pages.length;
        }

        @Override
        public boolean isViewFromObject(@NonNull View view, @NonNull Object object) {
            return view == object;
        }

        @NonNull
        @Override
        public Object instantiateItem(@NonNull ViewGroup container, int position) {
            if (pages[position] == null) {
                pages[position] = switch (position) {
                    case 0 -> breadthPage();
                    case 1 -> depthPage();
                    default -> infoPage();
                };
            }
            container.addView(pages[position]);
            return pages[position];
        }

        @Override
        public void destroyItem(@NonNull ViewGroup container, int position, @NonNull Object object) {
            container.removeView((View) object); // 页面对象保留复用
        }

    }

}
