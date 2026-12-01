package com.ahheng.latt2d.map.longqueue;

// 长整数 先进先出队列
public interface LongQueue {

    // 入队
    void enqueue(long value);

    // 出队
    long dequeue();

    // 元素个数
    int size();

    // 清空
    void clear();

}