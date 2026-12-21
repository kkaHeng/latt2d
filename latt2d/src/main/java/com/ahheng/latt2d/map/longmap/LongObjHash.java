/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d.map.longmap;

import java.util.Arrays;
import java.util.Objects;

// 长整数×对象 开放寻址哈希表(线性探测)
// 未命中时 get 返回 null，需要区分时配合 has 使用
public class LongObjHash <T> implements LongObjectMap<T> {

    private static final byte STATE_EMPTY = 0; // 空槽
    private static final byte STATE_USED = 1; // 占用
    private static final byte STATE_DEAD = 2; // 墓碑

    private static final float LOAD_FACTOR = 0.6f; // 扩容阈值

    private long[] keys; // 键表
    private Object[] values; // 值表
    private byte[] states; // 槽状态
    private int mask; // 容量掩码
    private int threshold; // 扩容阈值
    private int count; // 元素个数
    private int deadCount; // 墓碑个数

    // 双槽访问缓存：保存最近两次命中的槽位，交替访问两个键时都能命中
    private int cache0; // 最近命中槽
    private int cache1; // 次近命中槽

    public LongObjHash() {
        this(16);
    }

    // 指定初始容量(向上取 2 的幂)
    public LongObjHash(int capacity) {
        int size = 16;
        while (size < capacity) {
            size <<= 1;
        }
        keys = new long[size];
        values = new Object[size];
        states = new byte[size];
        mask = size - 1;
        threshold = (int) (size * LOAD_FACTOR);
        count = 0;
        deadCount = 0;
        cache0 = 0;
        cache1 = 0;
    }

    @Override
    @SuppressWarnings("unchecked")
    public T get(long key) {
        int slot = findSlot(key);
        if (slot < 0) {
            return null;
        }
        return (T) values[slot];
    }

    @Override
    public void put(long key, T value) {
        Objects.requireNonNull(value, "值不能为空");
        int slot = findInsertSlot(key);
        if (slot < 0) {
            // 键已存在，findInsertSlot 已把命中的槽放进 cache0
            values[cache0] = value;
            return;
        }
        if (states[slot] == STATE_DEAD) {
            deadCount--; // 复用墓碑
        }
        keys[slot] = key;
        values[slot] = value;
        states[slot] = STATE_USED;
        count++;
        cacheShift(slot);
        if (count + deadCount > threshold) {
            // 存活元素不过半时原地重排清墓碑，避免删除后下一次写入直接翻倍
            resize(count > (keys.length >> 1) ? keys.length << 1 : keys.length);
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public T remove(long key) {
        int slot = findSlot(key);
        if (slot < 0) {
            return null;
        }
        T value = (T) values[slot];
        states[slot] = STATE_DEAD;
        keys[slot] = 0L;
        values[slot] = null; // 释放引用
        count--;
        deadCount++;
        // 表过空时收缩
        if (keys.length > 16 && count < keys.length >> 2) {
            resize(keys.length >> 1);
        }
        return value;
    }

    @Override
    public int size() {
        return count;
    }

    @Override
    public boolean has(long key) {
        return findSlot(key) >= 0;
    }

    @Override
    public void clear() {
        Arrays.fill(values, null);
        Arrays.fill(states, STATE_EMPTY);
        count = 0;
        deadCount = 0;
        cache0 = 0;
        cache1 = 0;
    }

    // 墓碑删除零搬移，遍历方向不影响删除性能
    @Override
    public Iterator<T> it(boolean reverse) {
        return new TableIterator(reverse);
    }

    // 更新双槽缓存
    private void cacheShift(int slot) {
        if (slot != cache0) {
            cache1 = cache0;
            cache0 = slot;
        }
    }

    // 查找键所在槽，未命中返回 -1
    private int findSlot(long key) {
        if (states[cache0] == STATE_USED && keys[cache0] == key) {
            return cache0;
        }
        if (states[cache1] == STATE_USED && keys[cache1] == key) {
            cacheShift(cache1);
            return cache0;
        }
        int slot = hash(key);
        while (true) {
            int state = states[slot];
            if (state == STATE_EMPTY) {
                return -1; // 撞到空槽，键必然不存在
            }
            if (state == STATE_USED && keys[slot] == key) {
                cacheShift(slot);
                return slot;
            }
            slot = (slot + 1) & mask;
        }
    }

    // 查找可写入槽(复用沿途首个墓碑)，键已存在时返回 -1 并把该槽放进 cache0
    private int findInsertSlot(long key) {
        if (states[cache0] == STATE_USED && keys[cache0] == key) {
            return -1;
        }
        if (states[cache1] == STATE_USED && keys[cache1] == key) {
            cacheShift(cache1);
            return -1;
        }
        int slot = hash(key);
        int tombstone = -1; // 首个墓碑槽
        while (true) {
            int state = states[slot];
            if (state == STATE_EMPTY) {
                // 撞到空槽，键必然不存在，优先复用墓碑
                return tombstone >= 0 ? tombstone : slot;
            }
            if (state == STATE_DEAD) {
                if (tombstone < 0) {
                    tombstone = slot;
                }
            } else if (keys[slot] == key) {
                cacheShift(slot);
                return -1;
            }
            slot = (slot + 1) & mask;
        }
    }

    // 重排到新容量
    private void resize(int newCapacity) {
        long[] oldKeys = keys;
        Object[] oldValues = values;
        byte[] oldStates = states;
        int oldLength = oldKeys.length;

        keys = new long[newCapacity];
        values = new Object[newCapacity];
        states = new byte[newCapacity];
        mask = newCapacity - 1;
        threshold = (int) (newCapacity * LOAD_FACTOR);
        deadCount = 0;
        cache0 = 0;
        cache1 = 0;

        int moved = 0;
        for (int i = 0; i < oldLength && moved < count; i++) {
            if (oldStates[i] != STATE_USED) {
                continue;
            }
            int slot = hash(oldKeys[i]);
            while (states[slot] == STATE_USED) {
                slot = (slot + 1) & mask;
            }
            keys[slot] = oldKeys[i];
            values[slot] = oldValues[i];
            states[slot] = STATE_USED;
            moved++;
        }
    }

    // 键散列(64 位乘法散列 + 高低位折叠)
    private int hash(long key) {
        long h = key * -7046029254386353131L; // 0x9E3779B97F4A7C15
        return (int) (h ^ (h >>> 32)) & mask;
    }

    private class TableIterator implements Iterator<T> {

        private final boolean reverse; // 遍历方向
        private int cursor; // 游标
        private int slot; // 当前槽

        TableIterator(boolean reverse) {
            this.reverse = reverse;
            cursor = reverse ? keys.length : 0;
        }

        @Override
        public boolean next() {
            if (reverse) {
                while (cursor > 0) {
                    cursor--;
                    if (states[cursor] == STATE_USED) {
                        slot = cursor;
                        return true;
                    }
                }
            } else {
                while (cursor < keys.length) {
                    if (states[cursor] == STATE_USED) {
                        slot = cursor;
                        cursor++;
                        return true;
                    }
                    cursor++;
                }
            }
            return false;
        }

        @Override
        public long key() {
            return keys[slot];
        }

        @Override
        @SuppressWarnings("unchecked")
        public T value() {
            return (T) values[slot];
        }

        @Override
        public void remove() {
            states[slot] = STATE_DEAD;
            keys[slot] = 0L;
            values[slot] = null;
            count--;
            deadCount++;
        }

    }

}
