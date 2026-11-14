package com.ahheng.latt2d.map.intmap;

// 整数×整数 哈希表
public interface IntIntMap {

    // 表 → 值 ? 空
    int get(int key);

    // 值 → 表
    void put(int key, int value);

    // 表 → 值×
    void remove(int key);

    // 获取元素个数
    int size();

    // 表 ? 值
    boolean has(int key);

    // 表×
    void clear();

    // 表 → [值]
    default Iterator it() {
        return it(false);
    }

    // [值] ← 表
    Iterator it(boolean reverse);

    // 迭代器
    interface Iterator {

        // 检查是否有下一个，然后前进
        boolean next();

        // 获取当前键
        int key();

        // 获取当前值
        int value();

        // 删除当前项
        void remove();

    }

}
