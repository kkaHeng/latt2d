package com.ahheng.latt2d.map.longqueue;

// 长整数 先进先出队列
public interface LongQueue {

    // 队列 ← 值
    void enqueue(long value);

    // 值 ← 队列
    long dequeue();

    // 获取元素个数
    int size();

    // 队列×
    void clear();

}