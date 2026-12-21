/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d.service;

import android.graphics.Canvas;
import android.widget.EdgeEffect;

import com.ahheng.latt2d.Key;

// 触摸边缘效果
public interface UserInputEdgeEffect extends Service {

    Key<UserInputEdgeEffect> KEY = Key.of("user.input.edge.effect", UserInputEdgeEffect.class);

    // 获取左侧边缘效果
    EdgeEffect getEdgeEffectLeft();

    // 获取顶部边缘效果
    EdgeEffect getEdgeEffectTop();

    // 获取右侧边缘效果
    EdgeEffect getEdgeEffectRight();

    // 获取底部边缘效果
    EdgeEffect getEdgeEffectBottom();

    // 越界拖拽
    void pull(float dx, float dy);

    // 越界甩动
    void absorb(float vx, float vy);

    // 松手回弹
    void release();

    // 立即复位
    void finish();

    // 绘制边缘效果(返回是否需要续杯)
    boolean draw(Canvas canvas);

}
