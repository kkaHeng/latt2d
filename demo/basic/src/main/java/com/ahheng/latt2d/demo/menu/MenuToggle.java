package com.ahheng.latt2d.demo.menu;

import android.view.Menu;
import android.view.MenuItem;

import java.util.concurrent.atomic.AtomicInteger;

// 菜单复选开关项：运行时分配 ID，不依赖安卓固定整数 ID，可跨 Demo 复用
public class MenuToggle {

    private static final AtomicInteger NEXT_ID = new AtomicInteger(1); // 运行时 ID 分配器

    private final int id; // 本项的运行时 ID
    private final String title; // 菜单标题
    private final Callback callback; // 状态变化回调
    private boolean checked; // 当前选中状态

    public MenuToggle(String title, boolean initial, Callback callback) {
        id = NEXT_ID.incrementAndGet();
        this.title = title;
        this.callback = callback;
        checked = initial;
    }

    // 添加到菜单(自监听点击，宿主无需转发 onOptionsItemSelected)
    public void addTo(Menu menu) {
        menu.add(Menu.NONE, id, Menu.NONE, title)
                .setCheckable(true)
                .setChecked(checked)
                .setOnMenuItemClickListener(this::handleClick);
    }

    // 点击处理
    public boolean handleClick(MenuItem item) {
        if (item.getItemId() != id) return false;
        checked = !checked;
        item.setChecked(checked);
        callback.onChanged(checked);
        return true;
    }

    public boolean isChecked() {
        return checked;
    }

    // 状态变化回调
    public interface Callback {
        void onChanged(boolean checked);
    }

}