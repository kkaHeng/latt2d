/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d.service;

import com.ahheng.latt2d.Key;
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

    // 一键去世
    void clearHolders();

    // 请求触发刷新布局(平台层可能需要)
    void refresh();

}
