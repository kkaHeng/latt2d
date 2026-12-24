package com.ahheng.latt2d.demo;

import android.view.MenuItem;

// 预定义菜单模板：菜单项仍由页面基类创建，模板只提供标题并绑定行为
public interface MenuTemplate {

    // 菜单标题
    CharSequence getTitle();

    // 绑定到刚创建的原生菜单项
    void bind(MenuItem item);

}
