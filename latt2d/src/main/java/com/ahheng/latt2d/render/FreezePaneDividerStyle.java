/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d.render;

import android.graphics.Canvas;

// 冻结窗格分割线样式
public interface FreezePaneDividerStyle {

    void draw(Canvas canvas, float left, float top, float right, float bottom,
              float freezeWidth, float freezeHeight);

}
