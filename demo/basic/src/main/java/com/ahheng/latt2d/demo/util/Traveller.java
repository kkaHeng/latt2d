package com.ahheng.latt2d.demo.util;

import com.ahheng.latt2d.demo.util.math.RandomUtils;
import com.ahheng.latt2d.render.AndroidViewRenderer;

import java.util.concurrent.ThreadLocalRandom;

// 快速旅行动作
public class Traveller {

    // 方位菜单标题(顺序与 travel 参数一致)
    public static final String[] LABELS = {
        "回到原点", "去左上角", "去最上面", "去右上角", "去最右边",
        "去右下角", "去最下面", "去左下角", "去最左边", "随机传送"
    };

    private final Target target; // 目标提供者

    public Traveller(Target target) {
        this.target = target;
    }

    // 按方位跳转(索引对应 LABELS)
    public void travel(int index) {
        switch (index) {
            case 0: travel(0, 0); break;
            case 1: travel(minCol(), minRow()); break;
            case 2: travel(0, minRow()); break;
            case 3: travel(maxCol(), minRow()); break;
            case 4: travel(maxCol(), 0); break;
            case 5: travel(maxCol(), maxRow()); break;
            case 6: travel(0, maxRow()); break;
            case 7: travel(minCol(), maxRow()); break;
            case 8: travel(minCol(), 0); break;
            default: travelRandom(); break;
        }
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
        return RandomUtils.nextInt(ThreadLocalRandom.current(), lo, hi);
    }

    // 目标提供者：适配器边界 + 让当前显示的渲染端跳转
    public interface Target {

        int getLeftBound();

        int getTopBound();

        int getRightBound();

        int getBottomBound();

        // 当前显示的渲染端(没有显示中的返回 null)
        AndroidViewRenderer getRenderer();

    }

}
