package com.ahheng.latt2d.demo.menu.impl;

import java.util.concurrent.ThreadLocalRandom;

// 随机尺寸菜单
public class RandomSizeMenu extends BaseMenuItem {

    private int[] sizes;

    public RandomSizeMenu(int[] sizes, boolean isWidth, MenuAction action) {
        super(isWidth ? "随机修改宽度" : "随机修改高度", false, action);
        this.sizes = sizes;
    }

    // 获取一个随机尺寸
    public int random() {
        return sizes[ThreadLocalRandom.current().nextInt(sizes.length)];
    }

}
