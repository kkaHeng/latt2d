/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d.service;

import com.ahheng.latt2d.Key;
import com.ahheng.latt2d.service.impl.holder.BaseLattAdapter;

// 核心调度器
public interface Scheduler extends Service {

    Key<Scheduler> KEY = Key.of("scheduler", Scheduler.class);

    // 帧间增量同步
    void sync(float dx, float dy);

    // 距离无关跳转(可携带初始像素偏移)
    void seek(int col, int row, float dx, float dy);

    // 距离无关跳转(不指定初始偏移)
    default void seek(int col, int row) { seek(col, row, 0, 0); }

    // 将视窗吸附回数据边界内(越界时跳到最近合法锚点)
    void snap();

    // 设置测量模式(MEASURE_MODE_NONE / WIDTH / HEIGHT)，切换后旧测量结果作废
    void setMeasureMode(int mode);

    // 获取刷新范围:视窗/濒死/预取的最大包围盒(濒死/预取未记录时由视窗兜底)
    int getRefreshLeft();

    int getRefreshTop();

    int getRefreshRight();

    int getRefreshBottom();

    // 更新单元格(数据变化)
    void update(int col, int row);

    // 更新矩形范围(闭区间，数据变化)
    void updateRange(int colStart, int rowStart, int colEnd, int rowEnd);

    // 更新整列(数据变化)
    void updateCol(int col);

    // 更新整行(数据变化)
    void updateRow(int row);

    // 一键重刷
    void updateAll();

    // 获取服务管理器
    ServiceManager getServiceManager();

    // 初始化
    void init(ServiceManager manager);

    // 设置适配器
    void setAdapter(BaseLattAdapter adp);

    // 获取视窗起始横坐标
    int getWindowLeft();

    // 获取视窗起始纵坐标
    int getWindowTop();

    // 获取视窗宽度
    int getWindowWidth();

    // 获取视窗高度
    int getWindowHeight();

    // 获取视窗右缘(视图宽度 - 右内边距)
    int getWindowRight();

    // 获取视窗下缘(视图高度 - 下内边距)
    int getWindowBottom();

    // 设置整个 View 的宽高(含 padding)
    void setViewSize(int width, int height);

    // 获取整个 View 的宽度(含 padding)
    int getViewWidth();

    // 获取整个 View 的高度(含 padding)
    int getViewHeight();

    // 设置视窗范围
    void setWindowRect(int left, int top, int right, int bottom);

    // 检查数据边界是否为空
    boolean isEmpty();

}
