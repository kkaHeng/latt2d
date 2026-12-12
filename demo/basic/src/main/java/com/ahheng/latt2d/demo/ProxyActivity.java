package com.ahheng.latt2d.demo;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Menu;
import android.view.SubMenu;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.ahheng.hdsl.HDSL;
import com.ahheng.latt2d.demo.menu.MenuItem;
import com.ahheng.latt2d.map.intmap.IntObjHash;
import com.ahheng.latt2d.map.intmap.IntObjectMap;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

// UI 页面代理宿主
public class ProxyActivity extends AppCompatActivity implements HDSL {

    public static final String EXTRA_PAGE = "demo_page_class";

    private UiPage page;
    private LinearLayout contentLayout;
    private IntObjectMap<MenuItem> menus = new IntObjHash<>();

    // 构建 UI 页启动 Intent
    public static Intent createIntent(Context context, Class<? extends UiPage> pageClass) {
        return new Intent(context, ProxyActivity.class)
                .putExtra(EXTRA_PAGE, pageClass.getName());
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(buildToolbarLayout());
        // 系统返回走分发器(高版本目标 SDK 的预测性返回不调用 onBackPressed 重写)
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (page != null && page.dispatchBack()) return; // 子页出栈或页面消费
                setEnabled(false); // 都不消费:交还默认行为(关页面)
                getOnBackPressedDispatcher().onBackPressed();
                setEnabled(true);
            }
        });

        page = createPage();
        page.attachActivity(this);
        page.onCreate(savedInstanceState);
    }

    // 页面布局
    private LinearLayout buildToolbarLayout() {
        var toolbar = new Toolbar(this);
        setSupportActionBar(toolbar);
        getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        contentLayout = new LinearLayout(this);
        var root = Linear(contentLayout, l -> l
                .vertical()
                .view(toolbar, -1, -2)).get();
        // 系统栏内边距由 insets 回调填充，避免 Toolbar 顶进状态栏
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        return root;
    }

    public void setContent(View view) {
    	if (view.getLayoutParams() == null) {
            view.setLayoutParams(new ViewGroup.MarginLayoutParams(-1, -1));
        }
        if (contentLayout.getChildCount() > 1) {
            contentLayout.removeViewAt(1);
        }
        contentLayout.addView(view);
    }

    // 反射创建 UI 页
    private UiPage createPage() {
        String pageClass = getIntent().getStringExtra(EXTRA_PAGE);
        if (TextUtils.isEmpty(pageClass)) {
            throw new IllegalArgumentException("页面类名不能是空的");
        }
        try {
            Class<?> clazz = Class.forName(pageClass);
            if (!UiPage.class.isAssignableFrom(clazz)) {
                throw new IllegalArgumentException("页面类必须继承自 UiPage: " + clazz);
            }
            return (UiPage) clazz.getDeclaredConstructor().newInstance();
        } catch (Exception e) {
            throw new IllegalArgumentException("页面加载失败: " + pageClass, e);
        }
    }

    // 生命周期

    @Override
    protected void onStart() {
        super.onStart();
        if (page != null) page.onStart();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (page != null) page.onResume();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (page != null) page.onPause();
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (page != null) page.onStop();
    }

    @Override
    protected void onDestroy() {
        if (page != null) {
            page.onDestroy();
            page = null;
        }
        super.onDestroy();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (page != null) page.onSaveInstanceState(outState);
    }

    @Override
    protected void onRestoreInstanceState(@NonNull Bundle savedInstanceState) {
        super.onRestoreInstanceState(savedInstanceState);
        if (page != null) page.onRestoreInstanceState(savedInstanceState);
    }

    // ========== 菜单转发 ==========

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        var items = page != null ? page.getMenuItems() : null;
        if (items != null) {
            menus.clear(); // 重建时清空旧注册
            addMenuItems(menu, items, new AtomicInteger(1)); // 单 Activity 内不重复
            return true;
        }
        return page != null || super.onCreateOptionsMenu(menu);
    }

    // 递归转换菜单树(层级不预设，叶子项注册 id 映射)
    private void addMenuItems(Menu menu, List<MenuItem> items, AtomicInteger ids) {
        for (MenuItem item : items) {
            int id = ids.getAndIncrement();
            if (item.hasItems()) {
                // 子项菜单:父项只作为入口
                SubMenu sub = menu.addSubMenu(0, id, 0, item.getName());
                addMenuItems(sub, Arrays.asList(item.getItems()), ids);
            } else {
                android.view.MenuItem view = menu.add(0, id, 0, item.getName());
                if (item.isCheckMode()) {
                    view.setCheckable(true);
                    view.setChecked(item.isChecked()); // 同步菜单项的既有状态
                    // 勾选状态变化时同步系统菜单项(含单选互斥静默取消的兄弟项)
                    item.setOnCheckedChangeListener((mi, checked) -> view.setChecked(checked));
                }
                menus.put(view.getItemId(), item);
            }
        }
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull android.view.MenuItem item) {
        // 左上角关闭按钮:走分发器，与系统返回同一条路
        if (item.getItemId() == android.R.id.home) {
            getOnBackPressedDispatcher().onBackPressed();
            return true;
        }
        MenuItem menuItem = menus.get(item.getItemId());
        if (menuItem != null) {
            menuItem.run(); // 菜单内部翻转自身状态并执行动作，勾选显示由状态监听同步
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

}