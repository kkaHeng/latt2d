package com.ahheng.latt2d.map.longmap;

import android.util.LongSparseArray;

// 长整数×对象 稀疏数组哈希表(基于 LongSparseArray)
// 有序压缩数组 + 二分查找，键全域无限制，值不可为 null
public class LongObjSparse <T> implements LongObjectMap<T> {

    private final LongSparseArray<T> array; // 底层稀疏数组

    // 连续访问缓存: 记录上次命中索引，比对时直接用索引处键值
    private int lastIndex; // 缓存索引
    private boolean lastValid; // 缓存有效性

    public LongObjSparse() {
        array = new LongSparseArray<>();
        lastValid = false;
    }

    // 指定初始容量
    public LongObjSparse(int capacity) {
        array = new LongSparseArray<>(capacity);
        lastValid = false;
    }

    // 表 → 值 ? 空(null)(未命中需配合 has() 区分)
    @Override
    public T get(long key) {
        // 缓存先行
        if (lastValid && array.keyAt(lastIndex) == key) {
            return array.valueAt(lastIndex);
        }
        int index = array.indexOfKey(key);
        if (index < 0) {
            return null;
        }
        lastIndex = index;
        lastValid = true;
        return array.valueAt(index);
    }

    // 值 → 表
    @Override
    public void put(long key, T value) {
        java.util.Objects.requireNonNull(value, "值不能为空");
        array.put(key, value);
        lastValid = false; // 插入可能搬移有序数组，缓存失效
    }

    // 表 → 值×
    @Override
    public void remove(long key) {
        array.delete(key);
        lastValid = false; // 删除会搬移有序数组，缓存失效
    }

    // 获取元素个数
    @Override
    public int size() {
        return array.size();
    }

    // 表 ? 值
    @Override
    public boolean has(long key) {
        return get(key) != null; // 值不可为 null，get 即 has，顺带喂缓存
    }

    // 表×
    @Override
    public void clear() {
        array.clear();
        lastValid = false;
    }

    // [值] ← 表
    // 正向(false): 从头到尾
    // 逆向(true): 从尾到头，删除当前项无需搬移剩余元素，性能最佳
    @Override
    public Iterator<T> it(boolean reverse) {
        return new ArrayIterator(reverse);
    }

    // 迭代器
    private class ArrayIterator implements Iterator<T> {

        private final boolean reverse; // 遍历方向(true 为从尾到头)
        private int index; // 当前物理索引
        private boolean valid; // 当前项有效性

        ArrayIterator(boolean reverse) {
            this.reverse = reverse;
            index = reverse ? array.size() : -1;
            valid = false;
        }

        // 检查是否有下一个，然后前进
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

        // 获取当前键
        @Override
        public long key() {
            return array.keyAt(index);
        }

        // 获取当前值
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
            lastValid = false; // 有序数组搬移，缓存失效
            valid = false;
        }

    }

}