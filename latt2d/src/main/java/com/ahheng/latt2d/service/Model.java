package com.ahheng.latt2d.service;

import com.ahheng.latt2d.Key;

// 布局模型
public interface Model extends Service {

    Key<Model> KEY = Key.of("model", Model.class);

    // 获取起始列
    int colStart();

    // 获取起始行
    int rowStart();

    // 获取结尾列
    int colEnd();

    // 获取结尾行
    int rowEnd();

    // 获取整体横向偏移
    float offsetX();

    // 获取整体纵向偏移
    float offsetY();

    // 获取内容宽度(视窗覆盖的)
    int contentWidth();

    // 获取内容高度(视窗覆盖的)
    int contentHeight();

    // 模型是否为空
    boolean isEmpty();

}
