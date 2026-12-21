/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d.map.longmap;

import android.util.LongSparseArray;

// 长整数×对象 稀疏数组哈希表(基于 LongSparseArray)
// 有序压缩数组 + 二分查找，键全域无限制，值不可为 null
public class LongObjSparse <T> implements LongObjectMap<T> {

    private final LongSparseArray<T> array; // 底层稀疏数组

    // 双槽访问缓存：保存最近两次命中的索引，交替访问两个键时都能命中
    private int cache0; // 最近命中索引
    private int cache1; // 次近命中索引
    private long cacheKey0; // 最近命中的键
    private long cacheKey1; // 次近命中的键
    private boolean valid0; // 最近缓存有效
    private boolean valid1; // 次近缓存有效

    public LongObjSparse() {
        array = new LongSparseArray<>();
        valid0 = false;
        valid1 = false;
    }

    // 指定初始容量
    public LongObjSparse(int capacity) {
        array = new LongSparseArray<>(capacity);
        valid0 = false;
        valid1 = false;
    }

    // 读取(未命中返回 null)
    @Override
    public T get(long key) {
        int index = findIndex(key);
        if (index < 0) {
            return null;
        }
        return array.valueAt(index);
    }

    // 查找键所在索引，未命中返回 -1
    private int findIndex(long key) {
        if (valid0 && cacheKey0 == key) {
            return cache0;
        }
        if (valid1 && cacheKey1 == key) {
            cacheShift(cache1, cacheKey1);
            return cache0;
        }
        int index = array.indexOfKey(key);
        if (index >= 0) {
            cacheShift(index, key);
        }
        return index;
    }

    // 更新双槽缓存
    private void cacheShift(int index, long key) {
        if (!valid0 || cacheKey0 != key) {
            cache1 = cache0;
            cacheKey1 = cacheKey0;
            valid1 = valid0;
            cache0 = index;
            cacheKey0 = key;
            valid0 = true;
        }
    }

    // 写入(键已存在则覆写)
    @Override
    public void put(long key, T value) {
        java.util.Objects.requireNonNull(value, "值不能为空");
        array.put(key, value); // 有序数组可能搬移，缓存全部失效
        valid0 = false;
        valid1 = false;
    }

    // 删除并返回值(未命中返回 null)
    @Override
    public T remove(long key) {
        int index = findIndex(key);
        if (index < 0) {
            return null;
        }
        T value = array.valueAt(index);
        array.removeAt(index); // 有序数组可能搬移，缓存全部失效
        valid0 = false;
        valid1 = false;
        return value;
    }

    // 元素个数
    @Override
    public int size() {
        return array.size();
    }

    // 是否包含键
    @Override
    public boolean has(long key) {
        return findIndex(key) >= 0;
    }

    // 清空
    @Override
    public void clear() {
        array.clear();
        valid0 = false;
        valid1 = false;
    }

    // 迭代(正序从头到尾，逆序从尾到头；逆序删除当前项无需搬移)
    @Override
    public Iterator<T> it(boolean reverse) {
        return new ArrayIterator(reverse);
    }

    private class ArrayIterator implements Iterator<T> {

        private final boolean reverse; // 遍历方向(true 为从尾到头)
        private int index; // 当前物理索引
        private boolean valid; // 当前项有效性

        ArrayIterator(boolean reverse) {
            this.reverse = reverse;
            index = reverse ? array.size() : -1;
            valid = false;
        }

        // 前进到下一项，无下一项返回 false
        @Override
        public boolean next() {
            if (reverse) {
                index--;
                if (index < 0) {
                    valid = false;
                    return false;
                }
            } else {
                index++;
                if (index >= array.size()) {
                    valid = false;
                    return false;
                }
            }
            valid = true;
            return true;
        }

        // 当前键
        @Override
        public long key() {
            return array.keyAt(index);
        }

        // 当前值
        @Override
        public T value() {
            return array.valueAt(index);
        }

        // 删除当前项
        @Override
        public void remove() {
            if (!valid) {
                return;
            }
            array.removeAt(index); // 逆向时删除无需搬移剩余元素
            valid0 = false;
            valid1 = false;
            valid = false;
        }

    }

}