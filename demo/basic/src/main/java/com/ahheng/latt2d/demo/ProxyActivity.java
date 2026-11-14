package com.ahheng.latt2d.demo;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

import com.ahheng.hdsl.HDSL;

// Demo 代理宿主：清单唯一注册的 Activity，反射创建 Demo 页并转发生命周期
public class ProxyActivity extends AppCompatActivity implements HDSL {

    public static final String EXTRA_PAGE = "demo_page_class";
// Demo 代理宿主：清单唯一注册的 Demo Activity，反射创建 Demo 页并转发生命周期
    private DemoPage page; // 当前 Demo 页
    private LinearLayout contentLayout;

    // 构建 Demo 页启动 Intent（外部导航统一入口）
    public static Intent createIntent(Context context, Class<? extends DemoPage> pageClass) {
        return new Intent(context, ProxyActivity.class)
                .putExtra(EXTRA_PAGE, pageClass.getName());
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(buildToolbarLayout());

        page = createPage();
        page.attachActivity(this);
        page.onCreate(savedInstanceState);
    }

    // 工具栏布局：Toolbar + 内容容器
    private LinearLayout buildToolbarLayout() {
        Toolbar toolbar = new Toolbar(this);
        setSupportActionBar(toolbar);
        // 非根页面显示左上角关闭按钮
        if (getIntent().hasExtra(EXTRA_PAGE)) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        return build(linear((contentLayout = new LinearLayout(this)),l -> l
                .vertical()
                .view(toolbar, -1, new LinearLayout.LayoutParams(-1, -2))));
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

    // 反射创建 Demo 页（默认构造器）
    private DemoPage createPage() {
        String pageClass = getIntent().getStringExtra(EXTRA_PAGE);
        if (TextUtils.isEmpty(pageClass)) {
            throw new IllegalArgumentException("页面类名不能是空的");
        }
        try {
            Class<?> clazz = Class.forName(pageClass);
            if (!DemoPage.class.isAssignableFrom(clazz)) {
                throw new IllegalArgumentException("页面类必须继承自 DemoPage: " + clazz);
            }
            return (DemoPage) clazz.getDeclaredConstructor().newInstance();
        } catch (Exception e) {
            throw new IllegalArgumentException("页面加载失败: " + pageClass, e);
        }
    }

    // ========== 生命周期转发 ==========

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
    public void onBackPressed() {
        if (page != null && page.onBack()) return;
        super.onBackPressed();
    }

    // ========== 菜单转发 ==========

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        return page != null && page.onCreateOptionsMenu(menu) || super.onCreateOptionsMenu(menu);
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        // 左上角关闭按钮
        if (item.getItemId() == android.R.id.home) {
            onBackPressed();
            return true;
        }
        return page != null && page.onOptionsItemSelected(item) || super.onOptionsItemSelected(item);
    }

}