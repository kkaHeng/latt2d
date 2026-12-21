/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d;

// 布局模型
public class LayoutModel {

    // 逻辑范围(闭区间)，start > end 表示空范围
    public int colStart;
    public int rowStart;
    public int colEnd = -1;
    public int rowEnd = -1;

    // 内容整体偏移量
    public float offsetX;
    public float offsetY;

    // 内容尺寸(视窗覆盖范围)，通常略大于视窗尺寸
    public int contentWidth;
    public int contentHeight;

    // 创建新副本
    public LayoutModel newInstance() {
        LayoutModel model = new LayoutModel();
        copyTo(model);
        return model;
    }

    // 复制状态
    public void copyTo(LayoutModel model) {
        model.colStart = this.colStart;
        model.rowStart = this.rowStart;
        model.colEnd = this.colEnd;
        model.rowEnd = this.rowEnd;

        model.offsetX = this.offsetX;
        model.offsetY = this.offsetY;

        model.contentWidth = this.contentWidth;
        model.contentHeight = this.contentHeight;
    }
    
    // 重置状态
    public void reset() {
        colStart = 0;
        rowStart = 0;
        colEnd = -1;
        rowEnd = -1;

        offsetX = 0f;
        offsetY = 0f;

        contentWidth = 0;
        contentHeight = 0;
    }

    // 检查布局模型是否非法(为空)
    public boolean isEmpty() {
    	return colStart > colEnd || rowStart > rowEnd;
    }

}
