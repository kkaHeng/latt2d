package com.ahheng.latt2d.app;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;
import androidx.viewpager.widget.PagerAdapter;
import androidx.viewpager.widget.ViewPager;

import com.ahheng.latt2d.demo.DemoInfo;
import com.ahheng.latt2d.demo.ProxyActivity;
import com.ahheng.latt2d.demo.grid.BaseGridDemo;
import com.ahheng.latt2d.demo.grid.FreeScrollGridDemo;
import com.ahheng.latt2d.demo.grid.GridEditor;
import com.ahheng.latt2d.demo.grid.MultiTypeGridDemo;
import com.ahheng.latt2d.demo.grid.PaintGridDemo;
import com.ahheng.latt2d.demo.grid.SizeGridDemo;
import com.ahheng.latt2d.demo.grid.TouchGridDemo;
import com.ahheng.latt2d.demo.grid.UpdateGridDemo;
import com.ahheng.latt2d.demo.mod.android.MResMod;
import com.ahheng.latt2d.demo.mod.android.UiMod;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.card.MaterialCardView;

import java.util.List;

// 主页：天方(广度/深度分页，点击进入不关闭主页)
public class MainActivity extends AppCompatActivity implements UiMod, MResMod {

    private ViewPager viewPager; // 分页器
    private BottomNavigationView navigation; // 底部导航

    private final List<DemoInfo> breadthDemos = List.of(
        new DemoInfo("基础渲染", "验证单元格的基础绘制：文本测量换行、表头底色与描边", "广度", BaseGridDemo.class),
        new DemoInfo("自由滚动", "验证自由滚动与越界效果：拖动、甩动惯性与边缘回弹", "广度", FreeScrollGridDemo.class),
        new DemoInfo("尺寸变化", "验证单元格宽高的动态调整与居中扩展动画", "广度", SizeGridDemo.class),
        new DemoInfo("触摸事件", "验证单元格的触摸反馈：水波纹、单击与长按", "广度", TouchGridDemo.class),
        new DemoInfo("多类型单元格", "柏林噪声分布：空单元格与 N 种不同背景色的单元格", "广度", MultiTypeGridDemo.class),
        new DemoInfo("绘画白板", "原点白板按下即请求不拦截事件并绘图，旧笔迹逐次淡出", "广度", PaintGridDemo.class),
        new DemoInfo("数据更新", "定时器每秒换色，仅更新目标单元格/列/行/范围可见，其余为 null", "广度", UpdateGridDemo.class),
        new DemoInfo("表格编辑", "CSV/TSV表格编辑", "广度", GridEditor.class)
    );

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // 状态栏透明，内容延伸到顶部(渐变自屏幕顶开始)，图标颜色随明暗自动切换
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        boolean night = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView()).setAppearanceLightStatusBars(!night);
        int statusBarRes = getResources().getIdentifier("status_bar_height", "dimen", "android");
        int statusBarInsets = statusBarRes > 0 ? getResources().getDimensionPixelSize(statusBarRes) : dp2px(24);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        setContentView(page);

        // 头部(玻璃片:主题色三段渐隐 + 底部大圆角，不依赖实时模糊)
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setPadding(dp2px(20), statusBarInsets + dp2px(16), dp2px(20), dp2px(20));
        GradientDrawable glow = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{
                        withAlpha(color(X_COLOR_PRIMARY), 0x59),
                        withAlpha(color(X_COLOR_PRIMARY), 0x26),
                        withAlpha(color(X_COLOR_PRIMARY), 0x00)});
        glow.setCornerRadii(new float[]{0, 0, 0, 0, dp2px(36), dp2px(36), dp2px(36), dp2px(36)});
        hero.setBackground(glow);
        page.addView(hero, new LinearLayout.LayoutParams(-1, -2));

        // 标语区
        TextView title = new TextView(this);
        title.setText("天方");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 32);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setTextColor(color(X_COLOR_PRIMARY));
        hero.addView(title);
        TextView intro = new TextView(this);
        intro.setText("支持 Int32 全域索引的二维虚拟化网格容器，提供画布与布局双渲染端。");
        intro.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        intro.setTextColor(color(M_COLOR_ON_SURFACE_VARIANT));
        LinearLayout.LayoutParams introLp = new LinearLayout.LayoutParams(-2, -2);
        introLp.topMargin = dp2px(6);
        intro.setLayoutParams(introLp);
        hero.addView(intro);

        // 内容区(分页器)
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp2px(20), 0, dp2px(20), 0);
        content.setLayoutParams(new LinearLayout.LayoutParams(-1, 0, 1));
        page.addView(content);

        // 分页器(换页只走底部导航栏)
        NoSwipeViewPager pager = new NoSwipeViewPager(this);
        pager.setLayoutParams(new LinearLayout.LayoutParams(-1, 0, 1));
        pager.setAdapter(new HomePagerAdapter());
        pager.addOnPageChangeListener(new ViewPager.SimpleOnPageChangeListener() {
            @Override
            public void onPageSelected(int position) {
                navigation.setSelectedItemId(position);
            }
        });
        viewPager = pager;
        content.addView(pager);

        // 底部导航(整宽，不受内容区内边距影响)
        BottomNavigationView nav = new BottomNavigationView(this);
        nav.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        nav.getMenu().add(0, 0, 0, "广度").setIcon(R.drawable.ic_breadth);
        nav.getMenu().add(0, 1, 1, "深度").setIcon(R.drawable.ic_depth);
        nav.setOnItemSelectedListener(item -> {
            pager.setCurrentItem(item.getItemId());
            return true;
        });
        navigation = nav;
        page.addView(nav);
    }

    // 叠加透明度(保留 RGB)
    private int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    // 卡片配色(硬编码调色板，新增 Demo 时按序取用)
    private static final int[] CARD_BG = {
            0xFFEADDFF, 0xFFE8DEF8, 0xFFFFD8E4, 0xFFFFE3C4, 0xFFD7E3FF, 0xFFC8EDCB
    };
    private static final int[] CARD_ON = {
            0xFF21005D, 0xFF1D192B, 0xFF31111D, 0xFF2E1500, 0xFF001B3F, 0xFF00210A
    };

    // 广度页:入口卡片列表
    private View breadthPage() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, dp2px(4), 0, dp2px(8));
        scroll.addView(list);
        int index = 0;
        for (DemoInfo info : breadthDemos) {
            list.addView(demoCard(info, index++));
        }
        return scroll;
    }

    // 深度页:占位
    private View depthPage() {
        TextView placeholder = new TextView(this);
        placeholder.setText("深度测试(游戏引擎)准备中");
        placeholder.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        placeholder.setTextColor(color(M_COLOR_ON_SURFACE_VARIANT));
        placeholder.setGravity(Gravity.CENTER);
        placeholder.setLayoutParams(new ViewGroup.LayoutParams(-1, -1));
        return placeholder;
    }

    // 入口卡片(Material 卡片:圆角 + 阴影 + 点击涟漪，硬编码配色按序轮换)
    private View demoCard(DemoInfo info, int index) {
        int container = CARD_BG[index % CARD_BG.length];
        int onContainer = CARD_ON[index % CARD_ON.length];
        MaterialCardView card = new MaterialCardView(this);
        card.setRadius(dp2px(16));
        card.setCardBackgroundColor(container);
        card.setCardElevation(dp2px(4));
        card.setClickable(true);
        card.setFocusable(true);
        card.setOnClickListener(v -> startActivity(ProxyActivity.createIntent(this, info.getPageClass())));
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp2px(16), dp2px(16), dp2px(16), dp2px(16));
        card.addView(box, new ViewGroup.LayoutParams(-1, -2));
        // 标题
        TextView title = new TextView(this);
        title.setText(info.getTitle());
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setTextColor(onContainer);
        box.addView(title);
        // 描述
        TextView desc = new TextView(this);
        desc.setText(info.getDescription());
        desc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        desc.setTextColor(onContainer);
        desc.setPadding(0, dp2px(4), 0, 0);
        box.addView(desc);
        // 卡片间距(外边距给阴影留出空间，避免水平截断)
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(-1, -2);
        cardLp.setMargins(dp2px(8), 0, dp2px(8), dp2px(8));
        card.setLayoutParams(cardLp);
        return card;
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
