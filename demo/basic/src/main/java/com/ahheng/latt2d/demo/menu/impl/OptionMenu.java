package com.ahheng.latt2d.demo.menu.impl;

import java.util.ArrayList;
import java.util.List;

// 单选菜单(子项单选互斥，选中即回调，不允许空选)
public abstract class OptionMenu extends BaseMenuItem {

    // 单选选项
    public class OptionItem extends BaseMenuItem {

        private final int value; // 选项值

        public OptionItem(int value, String name) {
            super(name, true, null);
            this.value = value;
        }

        // 获取选项值
        public int getValue() {
            return value;
        }

        @Override
        public void onRun() {
            if (!isChecked()) {
                // 点已选中的项会翻成取消，单选组不允许空选，恢复勾选
                // 当前打开的系统菜单是快照，恢复后的勾选下次打开才可见
                if (selected == this) {
                    setChecked(true, false);
                }
                return;
            }
            select(this);
        }

    }

    private final List<OptionItem> options = new ArrayList<>(); // 选项池
    private OptionItem selected; // 当前选中项

    protected OptionMenu(String name) {
        super(name, false, null);
    }

    // 添加选项(菜单树在页面创建时确定)
    protected OptionItem addOption(int value, String name) {
        OptionItem item = new OptionItem(value, name);
        addItem(item);
        options.add(item);
        return item;
    }

    // 设置默认选中(不触发回调，构造阶段 targets 尚未就绪)
    protected void selectDefault(int value) {
        for (int i = 0; i < options.size(); i++) {
            OptionItem item = options.get(i);
            if (item.value == value) {
                selected = item;
                item.setChecked(true, false);
                return;
            }
        }
    }

    // 当前选中值(无选中返回 Integer.MIN_VALUE)
    public int getValue() {
        return selected != null ? selected.value : Integer.MIN_VALUE;
    }

    // 按值恢复选中(不触发回调，用于外部校验失败后回滚菜单显示)
    public void restoreValue(int value) {
        for (int i = 0; i < options.size(); i++) {
            OptionItem item = options.get(i);
            if (item.value != value) continue;
            selected = item;
            for (int j = 0; j < options.size(); j++) {
                OptionItem other = options.get(j);
                other.setChecked(other == item, false);
            }
            return;
        }
    }

    // 选择切换(静默取消兄弟，选中项再触发回调)
    protected void select(OptionItem item) {
        if (selected == item) {
            return;
        }
        selected = item;
        for (int i = 0; i < options.size(); i++) {
            OptionItem other = options.get(i);
            if (other != item && other.isChecked()) {
                other.setChecked(false, false);
            }
        }
        onSelect(item.value);
    }

    // 选择变更回调(value 为选项值)
    protected abstract void onSelect(int value);

}
