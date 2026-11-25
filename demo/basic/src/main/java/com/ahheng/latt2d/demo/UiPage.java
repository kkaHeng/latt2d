package com.ahheng.latt2d.demo;

import android.content.Intent;
import android.os.Bundle;
import android.view.ContextThemeWrapper;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;

import com.ahheng.latt2d.demo.menu.MenuItem;

import java.util.ArrayList;
import java.util.List;

// UI 页面基类
public abstract class UiPage extends ContextThemeWrapper {

    private ProxyActivity activity; // 代理宿主
    private final List<MenuItem> menuItems = new ArrayList<>(); // 页面菜单(页面开头注册一次)

    // 挂载上下文

    final void attachActivity(ProxyActivity activity) {
        this.activity = activity;
        attachBaseContext(activity);
    }

    // 生命周期

    protected void onCreate(Bundle savedInstanceState) {
    }

    protected void onStart() {
    }

    protected void onResume() {
    }

    protected void onPause() {
    }

    protected void onStop() {
    }

    protected void onDestroy() {
    }

    // 保存页面状态(配置变更前调用)
    protected void onSaveInstanceState(Bundle outState) {
    }

    // 恢复页面状态(配置变更后调用)
    protected void onRestoreInstanceState(Bundle savedInstanceState) {
    }

    // 注册页面菜单(在页面开头调用，宿主每次开菜单读取缓存)
    protected void addMenuItem(MenuItem item) {
        menuItems.add(item);
    }

    // 获取页面菜单(缓存列表)
    protected List<MenuItem> getMenuItems() {
        return menuItems;
    }

    // 返回 true 表示消费返回事件，不执行默认出栈
    protected boolean onBack() {
        return false;
    }

    // 获取代理宿主
    protected AppCompatActivity getActivity() {
        return activity;
    }

    // 设置标题
    protected void setTitle(CharSequence title) {
        activity.setTitle(title);
    }

    // 设置页面内容
    protected void setContentView(View view) {
        activity.setContent(view);
    }

    // 启动其他 UI 页面
    protected void startPage(Class<? extends UiPage> pageClass) {
        startActivity(ProxyActivity.createIntent(activity, pageClass));
    }

    // 启动其他 UI 页面并携带数据
    protected void startPage(Class<? extends UiPage> pageClass, Intent intent) {
        intent.setClass(activity, ProxyActivity.class);
        intent.putExtra(ProxyActivity.EXTRA_PAGE, pageClass.getName());
        activity.startActivity(intent);
    }

    // 关闭页面
    protected void finish() {
        activity.finish();
    }

}
