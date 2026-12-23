/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d.service.impl.holder;

// 基础单元格
public abstract class BaseLattHolder {

    private int measuredWidth; // 宽度测量结果
    private int measuredHeight; // 高度测量结果
    private int width; // 实际布局宽度
    private int height; // 实际布局高度
    private float left; // 布局横坐标
    private float top; // 布局纵坐标

    protected int col; // 列号(合并块内恒为主格列号)
    protected int row; // 行号(合并块内恒为主格行号)
    protected int type; // 类型
    private int renderStamp; // 排版/绘制去重戳(合并块跨多轨道槽位时一轮只处理一次)
    int spanWidth; // 合并块缓存总宽(轨道列宽变化时按增量补偿维护)
    int spanHeight; // 合并块缓存总高(轨道行高变化时按增量补偿维护)

    // 测量单元格
    // hasFixedWidth / hasFixedHeight 为 true 时表示 确定性 测量，width / height 为固定单元格尺寸
    // hasFixedWidth / hasFixedHeight 为 false 时表示 探测性 测量，对应 width / height 为 基准尺寸(用户表＞默认值)
    // 探测性 测量时单元格可按需自行测量，也可以直接复用给定的尺寸参数
    public void onMeasure(boolean hasFixedWidth, boolean hasFixedHeight, int width, int height) {}

    // 请求重绘(各子类按自己的承载方式实现)
    public abstract void invalidate();

    // 请求测量
    public void measure(boolean hasFixedWidth, boolean hasFixedHeight, int width, int height) {
    	if (hasFixedWidth) {
            measuredWidth = width;
        }
        if (hasFixedHeight) {
            measuredHeight = height;
        }
        onMeasure(hasFixedWidth, hasFixedHeight, width, height);
    }

    // 自己被排版完成
    public void onLayout(float l, float t, int w, int h) {}

    // 摆放单元格
    public void layout(float l, float t, int w, int h) {
    	left = l;
        top = t;
        width = w;
        height = h;
        onLayout(l, t, w, h);
    }

    // 自己被回收(记得释放资源)
    public void onRecycled() {}

    // 自己被加入视窗
    public void onEnter() {}

    // 自己被移出视窗
    public void onExit() {}

    // 设置理想的测量尺寸
    public void setMeasuredDimension(int width, int height) {
    	measuredWidth = width;
        measuredHeight = height;
    }

    // 获取自己的测量宽度
    public int getMeasuredWidth() {
    	return measuredWidth;
    }

    // 获取自己的测量高度
    public int getMeasuredHeight() {
    	return measuredHeight;
    }

    // 获取自己的实际宽度
    public int getWidth() {
    	return width;
    }

    // 获取自己的实际高度
    public int getHeight() {
    	return height;
    }

    // 获取自己的列号
    public int getCol() {
    	return col;
    }

    // 获取自己的行号
    public int getRow() {
    	return row;
    }

    // 获取自己的类型
    public int getType() {
    	return type;
    }

    // 获取单元格在视窗中的横坐标(基于视窗坐标系，含基础偏移，如边距)
    public float getLeft() {
    	return left;
    }

    // 获取单元格在视窗中的纵坐标(基于视窗坐标系，含基础偏移，如边距)
    public float getTop() {
    	return top;
    }

    // 获取排版/绘制去重戳
    public int getRenderStamp() {
        return renderStamp;
    }

    // 设置排版/绘制去重戳
    public void setRenderStamp(int renderStamp) {
        this.renderStamp = renderStamp;
    }

}