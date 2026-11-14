package com.ahheng.latt2d.map.intmap;

import android.util.SparseArray;

// 整数×对象 稀疏数组哈希表(基于 SparseArray)
// 有序压缩数组 + 二分查找，键全域无限制，值不可为 null
public class IntObjSparse <T> implements IntObjectMap<T> {

    private final SparseArray<T> array; // 底层稀疏数组

    public IntObjSparse() {
        array = new SparseArray<>();
    }

    // 指定初始容量
    public IntObjSparse(int capacity) {
        array = new SparseArray<>(capacity);
    }

    // 表 → 值 ? 空(null)(未命中需配合 has() 区分)
    @Override
    public T get(int key) {
        return array.get(key);
    }

    // 值 → 表
    @Override
    public void put(int key, T value) {
        java.util.Objects.requireNonNull(value, "值不能为空");
        array.put(key, value);
    }

    // 表 → 值×
    @Override
    public void remove(int key) {
        array.delete(key);
    }

    // 获取元素个数
    @Override
    public int size() {
        return array.size();
    }

    // 表 ? 值
    @Override
    public boolean has(int key) {
        return array.indexOfKey(key) >= 0;
    }

    // 表×
    @Override
    public void clear() {
        array.clear();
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
        public int key() {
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
            valid = false;
        }

    }

}