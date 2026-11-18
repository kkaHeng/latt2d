package com.ahheng.latt2d.demo.menu.impl;

import com.ahheng.latt2d.demo.menu.MenuItem;

import java.util.ArrayList;
import java.util.List;

public class BaseMenuItem implements MenuItem {

    private String name;
    private boolean checkMode;
    private MenuAction action;
    private boolean checked;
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
    	this.checked = checked;
        onRun();
        if (action != null) action.run();
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public void run() {
        if (checkMode) {
            checked = !checked;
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
