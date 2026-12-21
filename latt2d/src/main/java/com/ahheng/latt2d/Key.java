/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d;

import java.util.Objects;

// 类型键
public class Key <T> {

    public final String name;
    public final Class<T> clazz;
    public final int hash; // 预计算的非负哈希(缓存定槽用)

    // 通过 of 方法创建
    private Key(String name, Class<T> clazz) {
        if (name == null || name.isEmpty()) {
            throw new IllegalArgumentException("名称不能为空");
        }
        if (clazz == null) {
            throw new IllegalArgumentException("类型不能为空");
        }
        this.name = name;
        this.clazz = clazz;
        this.hash = name.hashCode() & 0x7fffffff;
    }

    @Override
    public boolean equals(Object target) {
        if (target == null) {
            return false;
        }
        if (target == this) {
            return true;
        }
        if (target instanceof Key) {
            Key<?> key = (Key<?>) target;
            if (name.equals(key.name) && clazz.equals(key.clazz)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public int hashCode() {
        return Objects.hash(name, clazz);
    }

    @Override
    public String toString() {
        return name + ":" + clazz.getName();
    }

    public static <T> Key<T> of(String name, Class<T> clazz) {
    	return new Key<>(name, clazz);
    }

}
