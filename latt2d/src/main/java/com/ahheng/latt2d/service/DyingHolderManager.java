/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d.service;

import com.ahheng.latt2d.Key;
import com.ahheng.latt2d.map.longmap.LongObjectMap;
import com.ahheng.latt2d.service.impl.holder.BaseLattHolder;

// 濒死区单元格管理器
public interface DyingHolderManager extends Service {

    Key<DyingHolderManager> KEY = Key.of("dying.holder.manager", DyingHolderManager.class);

    // 濒死区开关
    void setEnabled(boolean enabled);

    // 是否启用濒死区
    boolean isEnabled();

    // 设置濒死区扩展范围
    void setDyingExpand(int expand);

    // 获取濒死区扩展范围
    int getDyingExpand();

    // 替换濒死单元格容器
    boolean setDyingHolders(LongObjectMap<BaseLattHolder> map);

    // 获取濒死单元格数量
    int getDyingCount();

    // 获取濒死区范围(关闭时保持与视窗一致)

    int getDyingLeft();

    int getDyingTop();

    int getDyingRight();

    int getDyingBottom();

    // 裁剪濒死区
    void clip(int colStart, int rowStart, int colEnd, int rowEnd);

    // 将单元格放入濒死区
    void push(BaseLattHolder holder);

    // 将单元格移出濒死区
    BaseLattHolder pull(long id);

    // 查看濒死区单元格
    BaseLattHolder peek(long id);

    // 检查单元格是否存在濒死区里
    boolean has(long id);

    // 清理濒死区
    void clear();

}