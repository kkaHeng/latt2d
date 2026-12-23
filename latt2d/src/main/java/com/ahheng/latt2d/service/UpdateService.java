/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d.service;

import com.ahheng.latt2d.Key;

// 数据更新与延迟跳转服务
// 事务期间或一帧内的多次请求全部合并，直到下次 onLayout 统一消费执行
public interface UpdateService extends Service {

    Key<UpdateService> KEY = Key.of("update.service", UpdateService.class);

    // 合并单个坐标(自动归一化到主格)
    void update(int col, int row);

    // 合并矩形范围(闭区间)
    void updateRange(int colStart, int rowStart, int colEnd, int rowEnd);

    // 合并整列(记录该列需要重测)
    void updateCol(int col);

    // 合并整行(记录该行需要重测)
    void updateRow(int row);

    // 全量刷新(优先级最高，覆盖之前所有脏标记)
    void updateAll();

    // 是否有待消费请求
    boolean hasPending();

    // 在 onLayout 时统一消费所有合并后的更新(消费时与当前视窗求交集，自动忽略跳转后失效的区域)
    void flush();

    // 注入布局请求回调(由渲染控件提供，例如 this::requestLayout；纯 Java 引用便于服务层触发重排)
    void setLayoutRequester(Runnable requester);

    // 丢弃所有未消费的请求(更换适配器等数据域整体替换时调用)
    void discardPending();

}
