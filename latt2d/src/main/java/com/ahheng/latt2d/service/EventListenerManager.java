/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d.service;

import com.ahheng.latt2d.Key;
import com.ahheng.latt2d.util.Action;

import java.util.List;

// 事件监听管理器
// 事件监听者必须是 顺序无关 的副作用，不得存在依赖其他监听者的行为
// 需要依赖的事件通知应该直接转发，不必走事件监听器
public interface EventListenerManager extends Service {

    Key<EventListenerManager> KEY = Key.of("event.listener.service", EventListenerManager.class);

    // 订阅事件
    <T extends EventListener> void subscribe(Key<T> type, T listener);

    // 取消订阅
    <T extends EventListener> void unsubscribe(Key<T> type, T listener);

    // 取消所有相关事件的订阅者
    <T extends EventListener> void unsubscribe(Key<T> type);

    // 清除全部事件与相关订阅者
    void clear();

    // 获取快照
    <T extends EventListener> T[] getListeners(Key<T> type);

    // 发布事件(监听者异常不打断后续，执行完毕按序打印堆栈)
    <T extends EventListener> void fire(Key<T> type, ListenerAction<T> action);

    // 事件触发动作
    interface ListenerAction <T extends EventListener> extends Action<T> {}

    // 基础事件接口
    interface EventListener {}

}
