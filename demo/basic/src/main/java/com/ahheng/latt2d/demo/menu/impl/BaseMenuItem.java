package com.ahheng.latt2d.demo.menu.impl;

import com.ahheng.latt2d.demo.menu.MenuItem;

import java.util.ArrayList;
import java.util.List;

public class BaseMenuItem implements MenuItem {

    private String name;
    private boolean checkMode;
    private MenuAction action;
    private boolean checked;
    private OnCheckedChangeListener listener; // 勾选状态监听(页面同步系统菜单)
    private final List<MenuItem> items = new ArrayList<>(); // 子项

    public BaseMenuItem() {
    }

    public BaseMenuItem(String name, boolean checkMode, MenuAction action) {
        this.name = name;
        this.checkMode = checkMode;
        this.action = action;
    }

    public void setName(String name) {
        this.name = name;
    }

    public void setCheckMode(boolean checkMode) {
        this.checkMode = checkMode;
    }

    public void setAction(MenuAction action) {
        this.action = action;
    }

    // 添加子项(菜单树在页面创建时确定，创建后不允许动态增删，避免菜单 id 映射失效)
    public void addItem(MenuItem item) {
        if (item != null) {
            items.add(item);
        }
    }

    @Override
    public boolean hasItems() {
        return !items.isEmpty();
    }

    @Override
    public MenuItem[] getItems() {
        return items.toArray(new MenuItem[0]);
    }

    @Override
    public boolean isChecked() {
    	return checked;
    }

    @Override
    public void setChecked(boolean checked) {
        setChecked(checked, true);
    }

    // 设置选中(notify=false 时只翻状态不触发回调，但勾选状态监听始终触发)
    public void setChecked(boolean checked, boolean notify) {
        if (this.checked == checked) {
            return;
        }
        this.checked = checked;
        if (listener != null) {
            listener.onCheckedChanged(this, checked); // 静默取消也要同步系统菜单显示
        }
        if (notify) {
            onRun();
            if (action != null) action.run();
        }
    }

    @Override
    public void setOnCheckedChangeListener(OnCheckedChangeListener listener) {
        this.listener = listener;
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public void run() {
        if (checkMode) {
            setChecked(!checked, true); // 状态翻转与监听统一走 setChecked
            return;
        }
        onRun();
        if (action != null) action.run();
    }

    public void onRun() {
    }

    @Override
    public boolean isCheckMode() {
        return checkMode;
    }

}
