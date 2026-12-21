/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d.service;

import com.ahheng.latt2d.Key;

import java.util.HashMap;
import java.util.Objects;

// 服务管理器
public class ServiceManager {

    private static final int SLOT_MIN = 16; // 初始槽数(2的幂，与运算定槽)
    private static final int SLOT_MAX = 256; // 槽数上限(防极端业务无限翻倍)

    private final HashMap<Key, Service> services; // 服务表(权威存储)

    private Key<?>[] slotKeys; // 缓存槽键
    private Service[] slotServices; // 缓存槽值
    private int slotMask; // 槽下标掩码(槽数-1)
    private int slotLimit; // 扩容水位(槽数×3/4，高水位不回缩)

    public ServiceManager() {
        services = new HashMap<>();
        rebuildSlots(SLOT_MIN);
    }

    // 获取服务(直接映射缓存:键哈希定槽，命中直接读，未命中查表回填，不搬移其他槽)
    public <T extends Service> T get(Key<T> key) {
        Objects.requireNonNull(key, "键不能为空");
        int slot = key.hash & slotMask;
        if (key.equals(slotKeys[slot])) {
            return (T) slotServices[slot];
        }
        Service service = services.get(key);
        if (service == null) {
            return null;
        }
        if (!key.clazz.isInstance(service)) {
            // 动态一致性验证不通过
            throw new IllegalArgumentException("服务类型错误，期望 " + key.clazz.getName() + "，实际为 " + service.getClass().getName());
        }
        slotKeys[slot] = key;
        slotServices[slot] = service;
        return (T) service;
    }

    // 安全获取服务
    public <T extends Service> T getServiceNotNull(Key<T> key) {
        return Objects.requireNonNull(get(key), "找不到服务：" + key.name);
    }

    // 注册服务
    public <T extends Service> void register(Key<T> key, T service) {
    	Objects.requireNonNull(key, "键不能为空");
        Objects.requireNonNull(service, "服务实例不能为空");
        if (!key.clazz.isInstance(service)) {
            // 动态一致性验证不通过
            throw new IllegalArgumentException("服务类型错误，期望 " + key.clazz.getName() + "，实际为 " + service.getClass().getName());
        }
        invalidateSlot(key);
        unregister(key); // 取消注册可能存在的旧实例
        services.put(key, service);
        service.onRegisted(this);
        if (services.size() > slotLimit) {
            growSlots(); // 注册数量超水位，翻倍扩容
        }
    }

    // 取消注册服务
    public void unregister(Key<? extends Service> key) {
    	Objects.requireNonNull(key, "键不能为空");
        invalidateSlot(key);
        Service service = services.get(key);
        if (service == null) {
            return; // 服务不存在
        }
        if (!key.clazz.isInstance(service)) {
            // 动态一致性验证不通过
            throw new IllegalArgumentException("服务类型错误，期望 " + key.clazz.getName() + "，实际为 " + service.getClass().getName());
        }
        service.onUnregisted(this);
        services.remove(key);
    }

    // 取消注册全部
    public void unregisterAll() {
    	for (HashMap.Entry<Key, Service> entry : services.entrySet()) {
            entry.getValue().onUnregisted(this);
        }
        services.clear();
        rebuildSlots(slotKeys.length); // 清槽重建，保留高水位防抖动
    }

    // 翻倍扩容(直接丢旧数组，新槽全空，等后续取用自然回填)
    private void growSlots() {
        int next = slotKeys.length << 1;
        if (next <= SLOT_MAX) {
            rebuildSlots(next);
        }
    }

    // 重建缓存槽
    private void rebuildSlots(int count) {
        slotKeys = new Key<?>[count];
        slotServices = new Service[count];
        slotMask = count - 1;
        slotLimit = count - (count >> 2); // 3/4 水位
    }

    // 使指定键的缓存槽失效(值语义匹配，等值键同样生效)
    private void invalidateSlot(Key<?> key) {
        int slot = key.hash & slotMask;
        if (key.equals(slotKeys[slot])) {
            slotKeys[slot] = null;
            slotServices[slot] = null;
        }
    }

}
