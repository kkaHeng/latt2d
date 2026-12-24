package com.ahheng.latt2d.demo.util;

import android.view.MenuItem;

import com.ahheng.latt2d.demo.MenuTemplate;

// 可勾选菜单模板
public final class ToggleMenuTemplate implements MenuTemplate {

    private final CharSequence title; // 菜单标题
    private boolean checked; // 当前勾选状态
    private Runnable onChange; // 勾选变化回调

    public ToggleMenuTemplate(CharSequence title) {
        this.title = title;
    }

    // 设置勾选变化回调
    public void setOnChange(Runnable onChange) {
        this.onChange = onChange;
    }

    @Override
    public CharSequence getTitle() {
        return title;
    }

    public boolean isChecked() {
        return checked;
    }

    @Override
    public void bind(MenuItem item) {
        item.setCheckable(true);
        item.setChecked(checked);
        item.setOnMenuItemClickListener(v -> {
            boolean next = !v.isChecked();
            v.setChecked(next);
            checked = next;
            if (onChange != null) onChange.run();
            return true;
        });
    }

}
