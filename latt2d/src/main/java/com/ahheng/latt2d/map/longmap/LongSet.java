/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d.map.longmap;

// 长整数哈希集合接口
public interface LongSet {

    // 添加键；键已存在返回 false，新添加成功返回 true
    boolean add(long key);

    // 移除键，不存在返回 false
    boolean remove(long key);

    // 是否包含键
    boolean has(long key);

    // 元素个数
    int size();

    // 是否为空
    boolean isEmpty();

    // 清空
    void clear();

    // 迭代(正序)
    default Iterator it() {
        return it(false);
    }

    // 迭代(可指定方向)
    Iterator it(boolean reverse);

    // 迭代器
    interface Iterator {

        // 前进到下一项，无下一项返回 false
        boolean next();

        // 当前键
        long value();

        // 删除当前项
        void remove();

    }

}
