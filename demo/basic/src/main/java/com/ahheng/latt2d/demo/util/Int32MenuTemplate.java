package com.ahheng.latt2d.demo.util;

import android.view.MenuItem;

import com.ahheng.latt2d.demo.MenuTemplate;

// 展开 Int32 菜单模板
public final class Int32MenuTemplate implements MenuTemplate {

    private final int baseLeftBound; // 基准左边界
    private final int baseTopBound; // 基准上边界
    private final int baseRightBound; // 基准右边界
    private final int baseBottomBound; // 基准下边界
    private int leftBound; // 当前左边界
    private int topBound; // 当前上边界
    private int rightBound; // 当前右边界
    private int bottomBound; // 当前下边界
    private boolean expanded; // 是否已展开
    private Runnable onChange; // 展开状态变化回调

    public Int32MenuTemplate(int left, int top, int right, int bottom) {
        baseLeftBound = leftBound = left;
        baseTopBound = topBound = top;
        baseRightBound = rightBound = right;
        baseBottomBound = bottomBound = bottom;
    }

    // 设置展开状态变化回调
    public void setOnChange(Runnable onChange) {
        this.onChange = onChange;
    }

    @Override
    public CharSequence getTitle() {
        return "展开 Int32";
    }

    @Override
    public void bind(MenuItem item) {
        item.setCheckable(true);
        item.setChecked(expanded);
        item.setOnMenuItemClickListener(v -> {
            boolean next = !v.isChecked();
            v.setChecked(next);
            expanded = next;
            leftBound = next ? Integer.MIN_VALUE : baseLeftBound;
            topBound = next ? Integer.MIN_VALUE : baseTopBound;
            rightBound = next ? Integer.MAX_VALUE : baseRightBound;
            bottomBound = next ? Integer.MAX_VALUE : baseBottomBound;
            if (onChange != null) onChange.run();
            return true;
        });
    }

    public boolean isExpanded() {
        return expanded;
    }

    public int getLeftBound() {
        return leftBound;
    }

    public int getTopBound() {
        return topBound;
    }

    public int getRightBound() {
        return rightBound;
    }

    public int getBottomBound() {
        return bottomBound;
    }

}
