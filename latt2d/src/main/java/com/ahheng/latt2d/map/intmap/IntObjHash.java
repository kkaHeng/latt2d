package com.ahheng.latt2d.map.intmap;

import java.util.Arrays;
import java.util.Objects;

// 整数×对象 开放寻址哈希表(线性探测)
// get 未命中时返回 null，调用方需配合 has() 区分
public class IntObjHash <T> implements IntObjectMap<T> {

    private static final byte STATE_EMPTY = 0; // 槽状态: 空
    private static final byte STATE_USED = 1; // 槽状态: 占用
    private static final byte STATE_DEAD = 2; // 槽状态: 墓碑

    private static final float LOAD_FACTOR = 0.6f; // 扩容阈值

    private int[] keys; // 键表
    private Object[] values; // 值表
    private byte[] states; // 槽状态表
    private int mask; // 容量掩码(容量-1)
    private int threshold; // 扩容阈值
    private int count; // 元素个数
    private int deadCount; // 墓碑个数

    // 连续访问缓存: 记录上次命中槽，比对时直接用槽内键值
    private int lastSlot; // 缓存槽
    private boolean lastValid; // 缓存有效性

    public IntObjHash() {
        this(16);
    }

    // 指定初始容量(自动向上取 2 的幂)
    public IntObjHash(int capacity) {
        int size = 16;
        while (size < capacity) {
            size <<= 1;
        }
        keys = new int[size];
        values = new Object[size];
        states = new byte[size];
        mask = size - 1;
        threshold = (int) (size * LOAD_FACTOR);
        count = 0;
        deadCount = 0;
        lastValid = false;
    }

    // 表 → 值 ? 空(null)(未命中需配合 has() 区分)
    @Override
    @SuppressWarnings("unchecked")
    public T get(int key) {
        int slot = findSlot(key);
        if (slot < 0) {
            return null;
        }
        return (T) values[slot];
    }

    // 值 → 表
    @Override
    public void put(int key, T value) {
        Objects.requireNonNull(value, "值不能为空");
        int slot = findInsertSlot(key);
        if (slot < 0) {
            // 键已存在，直接覆写(缓存槽即命中槽)
            values[lastSlot] = value;
            return;
        }
        if (states[slot] == STATE_DEAD) {
            deadCount--; // 复用墓碑
        }
        keys[slot] = key;
        values[slot] = value;
        states[slot] = STATE_USED;
        count++;
        lastSlot = slot;
        lastValid = true;
        if (count + deadCount > threshold) {
            // 存活元素不过半:原地重排清墓碑不扩容，避免删除后的下一次 put 翻倍到极低占用率
            resize(count > (keys.length >> 1) ? keys.length << 1 : keys.length);
        }
    }

    // 表 → 值×
    @Override
    public void remove(int key) {
        int slot = findSlot(key);
        if (slot < 0) {
            return;
        }
        states[slot] = STATE_DEAD;
        keys[slot] = 0;
        values[slot] = null; // 释放引用
        count--;
        deadCount++;
        if (lastValid && lastSlot == slot) {
            lastValid = false; // 缓存项被删，失效
        }
        // 表过空时收缩
        if (keys.length > 16 && count < keys.length >> 2) {
            resize(keys.length >> 1);
        }
    }

    // 获取元素个数
    @Override
    public int size() {
        return count;
    }

    // 表 ? 值
    @Override
    public boolean has(int key) {
        return findSlot(key) >= 0;
    }

    // 表×
    @Override
    public void clear() {
        Arrays.fill(values, null);
        Arrays.fill(states, (byte) STATE_EMPTY);
        count = 0;
        deadCount = 0;
        lastValid = false;
    }

    // [值] ← 表
    // 删除性能与遍历方向无关(墓碑删除零搬移)
    @Override
    public Iterator<T> it(boolean reverse) {
        return new TableIterator(reverse);
    }

    // 探测键所在槽，未命中返回 -1
    private int findSlot(int key) {
        // 缓存先行
        if (lastValid && keys[lastSlot] == key) {
            return lastSlot;
        }
        int slot = hash(key);
        while (true) {
            int state = states[slot];
            if (state == STATE_EMPTY) {
                return -1; // 撞到空槽，键必不存在
            }
            if (state == STATE_USED && keys[slot] == key) {
                lastSlot = slot;
                lastValid = true;
                return slot;
            }
            slot = (slot + 1) & mask; // 线性探测
        }
    }

    // 探测可插入槽(复用沿途墓碑)，键已存在时返回 -1
    private int findInsertSlot(int key) {
        // 缓存先行
        if (lastValid && keys[lastSlot] == key && states[lastSlot] == STATE_USED) {
            return -1;
        }
        int slot = hash(key);
        int tombstone = -1; // 首个墓碑槽
        while (true) {
            int state = states[slot];
            if (state == STATE_EMPTY) {
                // 撞到空槽，键必不存在，用墓碑或当前槽
                return tombstone >= 0 ? tombstone : slot;
            }
            if (state == STATE_DEAD) {
                if (tombstone < 0) {
                    tombstone = slot;
                }
            } else if (keys[slot] == key) {
                lastSlot = slot;
                lastValid = true;
                return -1; // 键已存在
            }
            slot = (slot + 1) & mask;
        }
    }

    // 重排到新容量
    private void resize(int newCapacity) {
        int[] oldKeys = keys;
        Object[] oldValues = values;
        byte[] oldStates = states;
        int oldLength = oldKeys.length;

        keys = new int[newCapacity];
        values = new Object[newCapacity];
        states = new byte[newCapacity];
        mask = newCapacity - 1;
        threshold = (int) (newCapacity * LOAD_FACTOR);
        deadCount = 0;
        lastValid = false;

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

    // 键散列(乘法散列 + 高位混合)
    private int hash(int key) {
        int h = key * -1640531527; // 0x9E3779B9
        h ^= h >>> 16;
        return h & mask;
    }

    // 迭代器
    private class TableIterator implements Iterator<T> {

        private final boolean reverse; // 遍历方向
        private int cursor; // 游标
        private int slot; // 当前槽

        TableIterator(boolean reverse) {
            this.reverse = reverse;
            cursor = reverse ? keys.length : 0;
        }

        // 检查是否有下一个，然后前进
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

        // 获取当前键
        @Override
        public int key() {
            return keys[slot];
        }

        // 获取当前值
        @Override
        @SuppressWarnings("unchecked")
        public T value() {
            return (T) values[slot];
        }

        // 删除当前项
        @Override
        public void remove() {
            states[slot] = STATE_DEAD;
            keys[slot] = 0;
            values[slot] = null; // 释放引用
            count--;
            deadCount++;
            if (lastValid && lastSlot == slot) {
                lastValid = false; // 缓存项被删，失效
            }
        }

    }

}