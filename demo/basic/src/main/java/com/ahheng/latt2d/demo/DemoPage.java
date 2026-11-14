package com.ahheng.latt2d.demo;

import android.content.Intent;
import android.os.Bundle;
import android.view.ContextThemeWrapper;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;

// Demo 页基类：主题上下文包装器，由 ProxyActivity 反射创建（默认构造器）并转发
public abstract class DemoPage extends ContextThemeWrapper {

    private ProxyActivity activity; // 代理宿主

    // ========== 内部挂接 ==========

    final void attachActivity(ProxyActivity activity) {
        this.activity = activity;
        attachBaseContext(activity);
    }

    // ========== 生命周期（由代理转发，按需覆写） ==========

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

    // 右上角菜单。返回 true 表示本页有菜单
    protected boolean onCreateOptionsMenu(Menu menu) {
        return false;
    }

    // 菜单点击。返回 true 表示已消费
    protected boolean onOptionsItemSelected(MenuItem item) {
        return false;
    }

    // 返回 true 表示消费返回事件，不执行默认出栈
    protected boolean onBack() {
        return false;
    }

    // ========== 工具 ==========

    // 获取代理宿主
    protected AppCompatActivity getActivity() {
        return activity;
    }

    // 设置标题
    protected void setTitle(CharSequence title) {
        activity.setTitle(title);
    }

    // 设置页面内容（替换宿主内容容器里的视图）
    protected void setContentView(View view) {
        activity.setContent(view);
    }

    // 启动其他 Demo 页
    protected void startPage(Class<? extends DemoPage> pageClass) {
        startActivity(ProxyActivity.createIntent(activity, pageClass));
    }

    // 启动其他 Demo 页，携带额外数据
    protected void startPage(Class<? extends DemoPage> pageClass, Intent intent) {
        intent.setClass(activity, ProxyActivity.class);
        intent.putExtra(ProxyActivity.EXTRA_PAGE, pageClass.getName());
        activity.startActivity(intent);
    }

    // 关闭本页
    protected void finish() {
        activity.finish();
    }

}