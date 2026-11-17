package com.ahheng.latt2d.demo.menu.impl;

import com.ahheng.latt2d.render.AndroidViewRenderer;

import java.util.concurrent.ThreadLocalRandom;

// 快速旅行
public class TravellerMenuItem extends BaseMenuItem {

    private final Target target; // 目标提供者

    public TravellerMenuItem(Target target) {
        super("快速旅行", false, null);
        this.target = target;
        addItem(new BaseMenuItem("回到原点", false, () -> travel(0, 0)));
        addItem(new BaseMenuItem("去左上角", false, () -> travel(minCol(), minRow())));
        addItem(new BaseMenuItem("去最上面", false, () -> travel(0, minRow())));
        addItem(new BaseMenuItem("去右上角", false, () -> travel(maxCol(), minRow())));
        addItem(new BaseMenuItem("去最右边", false, () -> travel(maxCol(), 0)));
        addItem(new BaseMenuItem("去右下角", false, () -> travel(maxCol(), maxRow())));
        addItem(new BaseMenuItem("去最下面", false, () -> travel(0, maxRow())));
        addItem(new BaseMenuItem("去左下角", false, () -> travel(minCol(), maxRow())));
        addItem(new BaseMenuItem("去最左边", false, () -> travel(minCol(), 0)));
        addItem(new BaseMenuItem("随机传送", false, this::travelRandom));
    }

    // 只驱动当前显示的渲染端
    private void travel(int col, int row) {
        AndroidViewRenderer renderer = target.getRenderer();
        if (renderer != null) {
            renderer.seek(col, row);
        }
    }

    // 随机传送(在适配器边界内)
    private void travelRandom() {
        AndroidViewRenderer renderer = target.getRenderer();
        if (renderer == null) {
            return;
        }
        renderer.seek(randomBetween(target.getLeftBound(), target.getRightBound()),
                randomBetween(target.getTopBound(), target.getBottomBound()));
    }

    // 最小列
    private int minCol() {
        return target.getLeftBound();
    }

    // 最大列
    private int maxCol() {
        return target.getRightBound();
    }

    // 最小行
    private int minRow() {
        return target.getTopBound();
    }

    // 最大行
    private int maxRow() {
        return target.getBottomBound();
    }

    // 闭区间随机(long 承载范围，避免相减溢出)
    private static int randomBetween(int lo, int hi) {
        if (lo >= hi) {
            return lo;
        }
        return (int) (lo + ThreadLocalRandom.current().nextLong((long) hi - lo + 1));
    }

    // 目标提供者:适配器边界 + 让当前显示的渲染端跳转
    public interface Target {

        int getLeftBound();

        int getTopBound();

        int getRightBound();

        int getBottomBound();

        // 当前显示的渲染端(没有显示中的返回 null)
        AndroidViewRenderer getRenderer();

    }

}
