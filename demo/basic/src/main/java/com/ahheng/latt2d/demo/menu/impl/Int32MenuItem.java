package com.ahheng.latt2d.demo.menu.impl;

// 大索引空间菜单
public class Int32MenuItem extends BaseMenuItem {

    // 当前边界
    private int leftBound = -1, topBound = -1;
    private int rightBound = 0, bottomBound;

    // 基准边界
    private int baseLeftBound = -1, baseTopBound = -1;
    private int baseRightBound = 0, baseBottomBound = 0;

    public Int32MenuItem(int left, int top, int right, int bottom) {
        setName("展开 Int32");
        setCheckMode(true);

        this.baseLeftBound = leftBound = left;
        this.baseTopBound = topBound = top;
        this.baseRightBound = rightBound = right;
        this.baseBottomBound = bottomBound = bottom;
    }

    @Override
    public void onRun() {
    	leftBound = isChecked() ? Integer.MIN_VALUE : baseLeftBound;
        topBound = isChecked() ? Integer.MIN_VALUE : baseTopBound;
        rightBound = isChecked() ? Integer.MAX_VALUE : baseRightBound;
        bottomBound = isChecked() ? Integer.MAX_VALUE : baseBottomBound;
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
