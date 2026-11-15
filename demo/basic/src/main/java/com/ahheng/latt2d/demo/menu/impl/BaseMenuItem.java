package com.ahheng.latt2d.demo.menu.impl;

import com.ahheng.latt2d.demo.menu.MenuItem;

public class BaseMenuItem implements MenuItem {

    private String name;
    private boolean checkMode;
    private MenuAction action;
    private boolean checked;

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

    @Override
    public boolean isChecked() {
    	return checked;
    }

    @Override
    public void setChecked(boolean checked) {
    	this.checked = checked;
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
