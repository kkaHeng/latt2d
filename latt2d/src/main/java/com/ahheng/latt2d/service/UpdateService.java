/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d.service;

import com.ahheng.latt2d.Key;

// 数据更新
public interface UpdateService extends Service {

    Key<UpdateService> KEY = Key.of("update.service", UpdateService.class);

    // 更新一格
    void update(int col, int row);

    // 范围更新
    void updateRange(int colStart, int rowStart, int colEnd, int rowEnd);

    // 更新一列
    void updateCol(int col);

    // 更新一行
    void updateRow(int row);

    // 全量刷新(优先级最高，最省事)
    void updateAll();

    // 检查是否有待消费请求
    boolean hasPending();

    // 消费所有更新请求(在布局阶段)
    void flush();

    // 丢弃所有未消费的请求
    void clear();

}
