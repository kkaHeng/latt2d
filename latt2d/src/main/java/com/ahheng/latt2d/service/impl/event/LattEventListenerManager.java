/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d.service.impl.event;

import com.ahheng.latt2d.Key;
import com.ahheng.latt2d.service.EventListenerManager;
import com.ahheng.latt2d.service.EventListenerManager.EventListener;
import com.ahheng.latt2d.service.EventListenerManager.ListenerAction;
import com.ahheng.latt2d.service.impl.BaseService;

import java.util.Arrays;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Objects;

// 事件监听管理器
public class LattEventListenerManager extends BaseService implements EventListenerManager {

    private static final EventListener[] EMPTY = new EventListener[0]; // 空数组

    private final HashMap<Key, EventListener[]> listeners; // 监听者表

    private Key<?> cacheKey; // 访问缓存键
    private EventListener[] cacheArray; // 访问缓存数组

    public LattEventListenerManager() {
        listeners = new HashMap<>();
    }

    @Override
    public <T extends EventListener> void subscribe(Key<T> type, T listener) {
        Objects.requireNonNull(type, "事件类型不能为空");
        Objects.requireNonNull(listener, "监听者不能为空");
        if (!type.clazz.isInstance(listener)) {
            // 动态一致性验证不通过
            throw new IllegalArgumentException("监听者类型错误，期望 " + type.clazz.getName() + "，实际为 " + listener.getClass().getName());
        }
        EventListener[] old = listeners.get(type);
        int n = old == null ? 0 : old.length;
        EventListener[] arr = new EventListener[n + 1];
        if (n > 0) {
            System.arraycopy(old, 0, arr, 0, n);
        }
        arr[n] = listener;
        listeners.put(type, arr);
        invalidateCache(type);
    }

    @Override
    public <T extends EventListener> void unsubscribe(Key<T> type, T listener) {
        Objects.requireNonNull(type, "事件类型不能为空");
        Objects.requireNonNull(listener, "监听者不能为空");
        if (!type.clazz.isInstance(listener)) {
            // 动态一致性验证不通过
            throw new IllegalArgumentException("监听者类型错误，期望 " + type.clazz.getName() + "，实际为 " + listener.getClass().getName());
        }
        EventListener[] old = listeners.get(type);
        if (old == null) return;
        int n = old.length;
        int idx = -1;
        for (int i = 0; i < n; i++) {
            if (old[i] == listener) {
                idx = i;
                break;
            }
        }
        if (idx < 0) return; // 未订阅
        if (n == 1) {
            listeners.remove(type);
        } else {
            EventListener[] arr = new EventListener[n - 1];
            System.arraycopy(old, 0, arr, 0, idx);
            System.arraycopy(old, idx + 1, arr, idx, n - idx - 1);
            listeners.put(type, arr);
        }
        invalidateCache(type);
    }

    @Override
    public <T extends EventListener> void unsubscribe(Key<T> type) {
        Objects.requireNonNull(type, "事件类型不能为空");
        listeners.remove(type);
        invalidateCache(type);
    }

    @Override
    public void clear() {
        listeners.clear();
        cacheKey = null;
        cacheArray = null;
    }

    // 使指定键的缓存失效
    private void invalidateCache(Key<?> type) {
        if (type == cacheKey) {
            cacheKey = null;
            cacheArray = null;
        }
    }

    // 获取监听者数组(未命中时查表并装入缓存)
    private EventListener[] getListenerArray(Key<?> type) {
        if (type == cacheKey) {
            return cacheArray;
        }
        EventListener[] arr = listeners.get(type);
        if (arr == null) {
            arr = EMPTY;
        }
        cacheKey = type;
        cacheArray = arr;
        return arr;
    }

    @Override
    public <T extends EventListener> T[] getListeners(Key<T> type) {
        Objects.requireNonNull(type, "事件类型不能为空");
        EventListener[] arr = getListenerArray(type);
        if (arr.length == 0) {
            return (T[]) EMPTY;
        }
        return (T[]) Arrays.copyOf(arr, arr.length);
    }

    @Override
    public <T extends EventListener> void fire(Key<T> type, ListenerAction<T> action) {
        Objects.requireNonNull(type, "事件类型不能为空");
        Objects.requireNonNull(action, "触发动作不能为空");
        EventListener[] arr = getListenerArray(type);
        if (arr.length == 0) return; // 0 个人在意窝
        List<Throwable> errors = null;
        for (EventListener listener : arr) {
            try {
                action.exec((T) listener);
            } catch (Exception e) {
                // 抬走，下一位
                if (errors == null) errors = new ArrayList<>(1);
                errors.add(e);
            }
        }
        if (errors == null) return;
        for (Throwable error : errors) {
            error.printStackTrace(); // 按序打印堆栈
        }
    }

}