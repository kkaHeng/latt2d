/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d.map.longmap;

import java.util.Arrays;

// 长整数哈希集合(开放寻址,线性探测)
public class LongHashSet implements LongSet {

    private static final byte STATE_EMPTY = 0; // 空槽
    private static final byte STATE_USED = 1; // 占用
    private static final byte STATE_DEAD = 2; // 墓碑

    private static final float LOAD_FACTOR = 0.6f; // 扩容阈值

    private long[] keys; // 键表
    private byte[] states; // 槽状态
    private int mask; // 容量掩码
    private int threshold; // 扩容阈值
    private int count; // 元素个数
    private int deadCount; // 墓碑个数

    public LongHashSet() {
        this(16);
    }

    // 指定初始容量(向上取 2 的幂)
    public LongHashSet(int capacity) {
        int size = 16;
        while (size < capacity) {
            size <<= 1;
        }
        keys = new long[size];
        states = new byte[size];
        mask = size - 1;
        threshold = (int) (size * LOAD_FACTOR);
        count = 0;
        deadCount = 0;
    }

    @Override
    public boolean add(long key) {
        int slot = findInsertSlot(key);
        if (slot < 0) {
            return false; // 已存在
        }
        if (states[slot] == STATE_DEAD) {
            deadCount--; // 复用墓碑
        }
        keys[slot] = key;
        states[slot] = STATE_USED;
        count++;
        if (count + deadCount > threshold) {
            // 存活元素不过半时原地重排清墓碑，避免删除后下一次写入直接翻倍
            resize(count > (keys.length >> 1) ? keys.length << 1 : keys.length);
        }
        return true;
    }

    @Override
    public boolean remove(long key) {
        int slot = findSlot(key);
        if (slot < 0) {
            return false;
        }
        states[slot] = STATE_DEAD;
        count--;
        deadCount++;
        // 表过空时收缩
        if (keys.length > 16 && count < keys.length >> 2) {
            resize(keys.length >> 1);
        }
        return true;
    }

    @Override
    public boolean has(long key) {
        return findSlot(key) >= 0;
    }

    @Override
    public int size() {
        return count;
    }

    @Override
    public boolean isEmpty() {
        return count == 0;
    }

    // 迭代(正序)
    @Override
    public Iterator it() {
        return new TableIterator(false);
    }

    @Override
    public void clear() {
        if (count == 0 && deadCount == 0) {
            return; // 本来就空,省一次整表清扫
        }
        Arrays.fill(states, STATE_EMPTY);
        count = 0;
        deadCount = 0;
    }

    // 墓碑删除零搬移，遍历方向不影响删除性能
    public Iterator it(boolean reverse) {
        return new TableIterator(reverse);
    }

    // 查找键所在槽，未命中返回 -1
    private int findSlot(long key) {
        int slot = hash(key);
        while (true) {
            int state = states[slot];
            if (state == STATE_EMPTY) {
                return -1; // 撞到空槽，键必然不存在
            }
            if (state == STATE_USED && keys[slot] == key) {
                return slot;
            }
            slot = (slot + 1) & mask;
        }
    }

    // 查找可写入槽(复用沿途首个墓碑)，键已存在时返回 -1
    private int findInsertSlot(long key) {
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
                return -1;
            }
            slot = (slot + 1) & mask;
        }
    }

    // 重排到新容量
    private void resize(int newCapacity) {
        long[] oldKeys = keys;
        byte[] oldStates = states;
        int oldLength = oldKeys.length;

        keys = new long[newCapacity];
        states = new byte[newCapacity];
        mask = newCapacity - 1;
        threshold = (int) (newCapacity * LOAD_FACTOR);
        deadCount = 0;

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
            states[slot] = STATE_USED;
            moved++;
        }
    }

    // 键散列(64 位乘法散列 + 高低位折叠)
    private int hash(long key) {
        long h = key * -7046029254386353131L; // 0x9E3779B97F4A7C15
        return (int) (h ^ (h >>> 32)) & mask;
    }

    public class TableIterator implements Iterator {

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
        public long value() {
            return keys[slot];
        }

        @Override
        public void remove() {
            states[slot] = STATE_DEAD;
            keys[slot] = 0L;
            count--;
            deadCount++;
        }

    }

}
