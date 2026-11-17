package com.ahheng.latt2d.demo.menu;

// 通用菜单
public interface MenuItem {

    // 获取菜单名
    String getName();

    // 执行
    void run();

    // 是多选模式
    boolean isCheckMode();

    // 已被选中
    boolean isChecked();

    // 是否有子项
    boolean hasItems();

    // 获取子项
    MenuItem[] getItems();

    // 设置选中
    void setChecked(boolean checked);

    // 菜单动作
    interface MenuAction {

        void run();

    }

}
