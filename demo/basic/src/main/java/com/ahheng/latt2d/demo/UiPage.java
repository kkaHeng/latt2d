package com.ahheng.latt2d.demo;

import android.content.Intent;
import android.os.Bundle;
import android.view.ContextThemeWrapper;
import android.view.Menu;
import android.view.MenuItem;
import android.view.SubMenu;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;

import java.util.ArrayDeque;

// UI 页面基类
public abstract class UiPage extends ContextThemeWrapper {

    // 子页:实例由页面持有复用，内容首次进入时创建；返回键或 Toolbar 关闭出栈
    public abstract static class SubUiPage {
        private View contentView; // 首次进入时创建并保存

        protected abstract View onCreateContentView(); // 首次进入时创建内容
        public abstract CharSequence getTitle(); // 进入时的标题

        // 生命周期转发(与页面同调，栈内全部子页都收到；子页间切换不触发)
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

        protected void onSaveInstanceState(Bundle outState) {
        }

        protected void onRestoreInstanceState(Bundle savedInstanceState) {
        }

        // 出栈时回调(返回键/程序性关闭共用)
        protected void onExit() {
        }

        // 入栈时回调(每次进入都触发,内容已就位;与 onExit 成对,进出状态在这对钩子里处理)
        protected void onEnter() {
        }

        // 内容整体重建后换引用(实例复用，视图可替换)
        public final void setContentView(View view) {
            contentView = view;
        }

        final View requireContentView() {
            if (contentView == null) {
                contentView = onCreateContentView();
            }
            return contentView;
        }
    }

    private ProxyActivity activity; // 代理宿主
    private Menu menu; // 当前构建中的宿主菜单
    private int menuId = 1; // 页面实例内菜单 ID 计数器
    private View content; // 页面本体内容(子页全部出栈后恢复)
    private final ArrayDeque<SubUiPage> screens = new ArrayDeque<>(); // 子页栈
    private CharSequence baseTitle; // 页面标题(进入首个子页前记录)

    // 挂载上下文

    final void attachActivity(ProxyActivity activity) {
        this.activity = activity;
        attachBaseContext(activity);
    }

    // 生命周期(转发给栈内全部子页)

    protected void onCreate(Bundle savedInstanceState) {
    }

    protected void onStart() {
        for (SubUiPage s : screens) {
            s.onStart();
        }
    }

    protected void onResume() {
        for (SubUiPage s : screens) {
            s.onResume();
        }
    }

    protected void onPause() {
        for (SubUiPage s : screens) {
            s.onPause();
        }
    }

    protected void onStop() {
        for (SubUiPage s : screens) {
            s.onStop();
        }
    }

    protected void onDestroy() {
        for (SubUiPage s : screens) {
            s.onDestroy();
        }
        screens.clear();
    }

    // 保存页面状态(配置变更前调用，转发给子页)
    protected void onSaveInstanceState(Bundle outState) {
        for (SubUiPage s : screens) {
            s.onSaveInstanceState(outState);
        }
    }

    // 恢复页面状态(配置变更后调用，转发给子页)
    protected void onRestoreInstanceState(Bundle savedInstanceState) {
        for (SubUiPage s : screens) {
            s.onRestoreInstanceState(savedInstanceState);
        }
    }

    // 宿主重建菜单时调用
    final void createMenuItems(Menu menu) {
        this.menu = menu;
        menuId = 1;
        onCreateMenuItems();
    }

    // 页面构建菜单树
    protected void onCreateMenuItems() {
    }

    // 按标题创建菜单项
    protected MenuItem addMenuItem(CharSequence title) {
        return addMenuItem(menu, title);
    }

    // 按标题创建子菜单项
    protected MenuItem addMenuItem(Menu parent, CharSequence title) {
        return addMenuItem(parent, Menu.NONE, title);
    }

    // 按标题创建带分组的菜单项
    protected MenuItem addMenuItem(Menu parent, int group, CharSequence title) {
        return parent.add(group, menuId++, Menu.NONE, title);
    }

    // 按标题创建子菜单
    protected SubMenu addSubMenu(CharSequence title) {
        return addSubMenu(menu, title);
    }

    // 按标题在指定菜单下创建子菜单
    protected SubMenu addSubMenu(Menu parent, CharSequence title) {
        return parent.addSubMenu(Menu.NONE, menuId++, Menu.NONE, title);
    }

    // 按模板创建菜单项
    protected MenuItem addMenuItem(MenuTemplate template) {
        return addMenuItem(menu, template);
    }

    // 按模板在指定菜单下创建菜单项
    protected MenuItem addMenuItem(Menu parent, MenuTemplate template) {
        MenuItem item = addMenuItem(parent, template.getTitle());
        template.bind(item);
        return item;
    }

    // 返回 true 表示消费返回事件，不执行默认出栈
    protected boolean onBack() {
        return false;
    }

    // 返回事件分发:子页栈优先出栈，其次页面自身处理，最后关页面
    final boolean dispatchBack() {
        if (!screens.isEmpty()) {
            popScreen();
            return true;
        }
        return onBack();
    }

    // 进入子页(标题随界面换，返回键/Toolbar 出栈回上一层)
    protected void enterSubUiPage(SubUiPage screen) {
        if (screens.isEmpty()) {
            baseTitle = activity.getTitle();
        }
        screens.push(screen);
        activity.setContent(screen.requireContentView());
        activity.setTitle(screen.getTitle());
        screen.onEnter(); // 入栈钩子(内容已就位)
    }

    // 关闭当前子页(等价按返回)
    protected void exitSubUiPage() {
        popScreen();
    }

    // 是否停在某个子页上
    protected boolean inSubUiPage() {
        return !screens.isEmpty();
    }

    // 当前子页内容重建后回显(配合子页 setContentView 换引用)
    protected void refreshSubUiPage() {
        if (!screens.isEmpty()) {
            activity.setContent(screens.peek().requireContentView());
        }
    }

    // 出栈并恢复上一层子页或页面本体
    private void popScreen() {
        SubUiPage top = screens.pop();
        top.onExit(); // 退出钩子(返回键/程序性关闭共用)
        SubUiPage below = screens.peek();
        if (below == null) {
            activity.setContent(content);
            activity.setTitle(baseTitle);
        } else {
            activity.setContent(below.requireContentView());
            activity.setTitle(below.getTitle());
            below.onEnter(); // 回到下一层子页也算进入
        }
    }

    // 获取代理宿主
    public AppCompatActivity getActivity() {
        return activity;
    }

    // 设置标题
    protected void setTitle(CharSequence title) {
        activity.setTitle(title);
    }

    // 设置页面内容(记录本体，供子页出栈恢复)
    protected void setContentView(View view) {
        content = view;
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
