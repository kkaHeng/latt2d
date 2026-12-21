/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d.service;

import com.ahheng.latt2d.Key;
import com.ahheng.latt2d.map.intmap.IntIntMap;

// 尺寸管理器
public interface SizeManager extends Service {

    Key<SizeManager> KEY = Key.of("size.manager", SizeManager.class);

    // 获取列宽(用户表＞测量表＞默认值，不受测量开关影响)
    int getColWidth(int col);

    // 获取行高(用户表＞测量表＞默认值，不受测量开关影响)
    int getRowHeight(int row);

    // 获取默认列宽
    int getDefaultWidth();

    // 获取默认行高
    int getDefaultHeight();

    // 设置用户宽度
    void setUserWidth(int col, int width, int gravity);

    // 设置用户高度
    void setUserHeight(int row, int height, int gravity);

    // 删除用户宽度记录(回退测量/默认值)
    void deleteUserWidth(int col, int gravity);

    // 删除用户高度记录(回退测量/默认值)
    void deleteUserHeight(int row, int gravity);

    // 是否有用户宽度
    boolean hasUserWidth(int col);

    // 是否有用户高度
    boolean hasUserHeight(int row);

    // 设置默认宽度
    void setDefaultWidth(int width);

    // 设置默认高度
    void setDefaultHeight(int height);

    // 替换用户列宽表
    boolean setUserWidths(IntIntMap map);

    // 替换用户行高表
    boolean setUserHeights(IntIntMap map);

    // 清空一切
    void clear();

}
