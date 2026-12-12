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

    // 设置选中(notify=false 时只翻状态不触发回调，但勾选状态监听始终触发)
    void setChecked(boolean checked, boolean notify);

    // 勾选状态监听(页面用它同步系统菜单项的勾选显示)
    interface OnCheckedChangeListener {

        // 勾选状态变化
        void onCheckedChanged(MenuItem item, boolean checked);

    }

    // 设置勾选状态监听
    void setOnCheckedChangeListener(OnCheckedChangeListener listener);

    // 菜单动作
    interface MenuAction {

        void run();

    }

}
