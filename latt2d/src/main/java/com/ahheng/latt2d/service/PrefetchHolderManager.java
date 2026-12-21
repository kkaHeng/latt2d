/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d.service;

import com.ahheng.latt2d.Key;
import com.ahheng.latt2d.map.longmap.LongObjectMap;
import com.ahheng.latt2d.map.longqueue.LongQueue;
import com.ahheng.latt2d.service.impl.holder.BaseLattHolder;

// 预取区单元格管理器
public interface PrefetchHolderManager extends Service {

    Key<PrefetchHolderManager> KEY = Key.of("prefetch.holder.manager", PrefetchHolderManager.class);

    // 预取区开关
    void setEnabled(boolean enabled);

    // 是否启用预取区
    boolean isEnabled();

    // 设置预取区扩展范围
    void setPrefetchExpand(int expand);

    // 设置每帧预取数量上限
    void setPrefetchCount(int count);

    // 替换预取单元格容器
    boolean setPrefetchHolders(LongObjectMap<BaseLattHolder> map);

    // 替换预取队列(迁移未消费坐标)
    boolean setPrefetchQueue(LongQueue queue);

    // 获取预取单元格数量
    int getPrefetchCount();

    // 获取预取队列当前数量
    int getPrefetchQueueSize();

    // 获取预取队列历史峰值
    int getPrefetchQueuePeak();

    // 获取预取区范围

    int getPrefetchLeft();

    int getPrefetchTop();

    int getPrefetchRight();

    int getPrefetchBottom();

    // 将单元格移出预取区
    BaseLattHolder pull(long id);

    // 查看预取区单元格
    BaseLattHolder peek(long id);

    // 检查单元格是否存在预取区里
    boolean has(long id);

    // 规划预取区(按视窗位移方向重划预取矩形，淘汰出界实例并重建预取队列)
    void clip(int colStart, int rowStart, int colEnd, int rowEnd);

    // 消化预取队列(单次不超过每帧预算)
    void drain();

    // 检查预取队列是否仍有待消费的坐标
    boolean hasPending();

    // 直接加入预取区队列
    void add(long id);

    // 清理预取区
    void clear();

}
