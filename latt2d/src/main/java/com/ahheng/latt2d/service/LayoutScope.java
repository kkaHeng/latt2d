/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d.service;

import com.ahheng.latt2d.Key;

// 《天方》布局作用域
// 记录布局事务的嵌套深度，进出时通知监听器
public interface LayoutScope extends Service {

    String DEFAULT_TAG = "scope";

    Key<LayoutScope> KEY = Key.of("layout.scope", LayoutScope.class);

    // 进入作用域
    void enter(String tag);

    // 离开作用域
    void exit();

    // 检查是否已全部退出
    boolean isIdle();

    // 获取当前嵌套层数
    int getDepth();

    // 获取当前标签
    String getCurrentTag();

    // 布局作用域监听器
    interface LayoutEventListener extends EventListenerManager.EventListener {

        Key<LayoutEventListener> KEY = Key.of("event.layout", LayoutEventListener.class);

        // 进入作用域
        void onEnterScope(LayoutScope scope);

        // 离开作用域
        void onExitScope(LayoutScope scope);

    }

}
