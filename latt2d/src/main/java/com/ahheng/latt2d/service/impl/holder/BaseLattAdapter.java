package com.ahheng.latt2d.service.impl.holder;

import com.ahheng.latt2d.Key;
import com.ahheng.latt2d.service.Service;

// 基础适配器
public abstract class BaseLattAdapter <T extends BaseLattHolder> implements Service {

    public static final Key<BaseLattAdapter> KEY = Key.of("adapter", BaseLattAdapter.class);

    // 创建单元格
    public abstract T onCreateLattHolder(int type);

    // 绑定单元格
    public abstract void onBindLattHolder(T holder, int col, int row);

    // 获取单元格类型
    public int getHolderType(int col, int row) {
    	return 0;
    }

    // 获取左边界(默认无限大)
    public int getLeftBound() {
    	return Integer.MIN_VALUE;
    }

    // 获取上边界(默认无限大)
    public int getTopBound() {
    	return Integer.MIN_VALUE;
    }

    // 获取右边界(默认无限大)
    public int getRightBound() {
    	return Integer.MAX_VALUE;
    }

    // 获取下边界(默认无限大)
    public int getBottomBound() {
    	return Integer.MAX_VALUE;
    }

}