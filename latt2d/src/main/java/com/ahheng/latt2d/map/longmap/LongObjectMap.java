/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d.map.longmap;

// 长整数×对象 哈希表
public interface LongObjectMap <T> {

    // 读取(未命中返回 null)
    T get(long key);

    // 写入(键已存在则覆写)
    void put(long key, T value);

    // 删除并返回值(未命中返回 null)
    T remove(long key);

    // 元素个数
    int size();

    // 是否包含键
    boolean has(long key);

    // 清空
    void clear();

    // 迭代(正序)
    default Iterator<T> it() {
        return it(false);
    }

    // 迭代(可指定方向)
    Iterator<T> it(boolean reverse);

    // 迭代器
    interface Iterator <T> {

        // 前进到下一项，无下一项返回 false
        boolean next();

        // 当前键
        long key();

        // 当前值
        T value();

        // 删除当前项
        void remove();

    }

}
