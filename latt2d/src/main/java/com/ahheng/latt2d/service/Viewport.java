package com.ahheng.latt2d.service;

import com.ahheng.latt2d.Key;
import com.ahheng.latt2d.LayoutModel;
import com.ahheng.latt2d.service.impl.holder.BaseLattHolder;

// 视窗
public interface Viewport extends Service {

    Key<Viewport> KEY = Key.of("viewport", Viewport.class);

    // 载入单元格
    void enterHolder(BaseLattHolder holder);

    // 卸载单元格
    void exitHolder(BaseLattHolder holder);

    // 绑定单元格
    void bindHolder(BaseLattHolder holder, int col, int row);

    // 创建单元格
    BaseLattHolder createHolder(int holderType);

    // 进行视窗排版
    void layoutHolders(LayoutModel model);

    // 一键去世
    void clearHolders();

}
