/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d.service;

import com.ahheng.latt2d.Key;
import com.ahheng.latt2d.LayoutModel;

// 布局引擎接口
// offset 的取值范围：[-起始锚点尺寸, 0]
public interface LayoutEngine extends Service {

    Key<LayoutEngine> KEY = Key.of("layout.engine", LayoutEngine.class);

    // 测量模式(全局只有一档，两轴互斥)

    int MEASURE_MODE_NONE = 0; // 不测量
    int MEASURE_MODE_WIDTH = 1; // 测量宽度，高度走默认值
    int MEASURE_MODE_HEIGHT = 2; // 测量高度，宽度走默认值

    // 更新尺寸时可用的补偿方式

    int DIMEN_NO_SYNC = 0; // 不同步
    int DIMEN_GRAVITY_CENTER = 1; // 居中对齐
    int DIMEN_GRAVITY_START = 2; // 左对齐
    int DIMEN_GRAVITY_END = 3; // 右对齐

    // 同步视窗(帧间高频滚动)
    boolean sync(float dx, float dy);

    // 定义原点(距离无关跳转)
    boolean seek(int col, int row, float dx, float dy);

    // 定义原点(距离无关跳转)，但是不指定初始偏移
    default boolean seek(int col, int row) { return seek(col, row, 0, 0); };

    // 对视窗内的尺寸变更事件进行位移补充
    void updateWidth(int col, int oldWidth, int newWidth, int gravity);

    void updateHeight(int row, int oldHeight, int newHeight, int gravity);

    void updateSize(int col, int oldWidth, int newWidth, int hGravity,
                    int row, int oldHeight, int newHeight, int vGravity);

    // 获取输出布局模型
    LayoutModel getLayoutModel();

    // 检查是否触及数据边界(像素级)
    boolean isAtLeftBound();

    boolean isAtTopBound();

    boolean isAtRightBound();

    boolean isAtBottomBound();

    // 一些简单的状态操作

    void reset();

    int getWindowWidth();

    int getWindowHeight();

    void setWindowWidth(int width);

    void setWindowHeight(int height);

    // 获取测量模式
    int getMeasureMode();

    // 设置测量模式
    void setMeasureMode(int mode);

    // 数据边界接口(闭区间)
    interface BoundaryInterface {

        // 获取左边界(支持 MIN_VALUE)
        int getLeftBound();

        // 获取上边界(支持 MIN_VALUE)
        int getTopBound();

        // 获取右边界(支持 MAX_VALUE)
        int getRightBound();

        // 获取下边界(支持 MAX_VALUE)
        int getBottomBound();

    }

    // 平台交互接口
    interface PlatformInterface {

        // 预加载一列单元格
        void loadCol(int col, int rowStart, int rowEnd);

        // 预加载一行单元格
        void loadRow(int row, int colStart, int colEnd);

        // 一个单元格入职
        void enter(int col, int row);

        // 一个单元格离职
        void exit(int col, int row);

        // 获取指定列宽
        int getColWidth(int col);

        // 获取指定行高
        int getRowHeight(int row);

        // 准备处理单元格(新视窗，此时轴迭代已完成、output 尚未更新，裁濒死用参数别自取)
        void onPreDiff(int colStart, int rowStart, int colEnd, int rowEnd);

        // 单元格处理完毕(新模型)
        void onPostDiff(LayoutModel model);

    }

    // 跨平台跨语言兼容方法

    static int min(int a, int b) {
        if (a <= b) {
            return a;
        } else {
            return b;
        }
    }

    static int max(int a, int b) {
        if (a >= b) {
            return a;
        } else {
            return b;
        }
    }

    static float min(float a, float b) {
        if (a != a) {
            return a;
        }
        if (b != b) {
            return b;
        }
        if (a <= b) {
            return a;
        } else {
            return b;
        }
    }

    static float max(float a, float b) {
        if (a != a) {
            return a;
        }
        if (b != b) {
            return b;
        }
        if (a >= b) {
            return a;
        } else {
            return b;
        }
    }

    // 降维打击！
    static long toId(int col, int row) {
        return ((long) col << 32) | (row & 0xFFFFFFFFL);
    }

    // 解码列号
    static int col(long id) {
        return (int) (id >> 32);
    }

    // 解码行号
    static int row(long id) {
        return (int) (id & 0xFFFFFFFFL);
    }

    @Override
    default void onUnregisted(ServiceManager manager) {
        reset();
    }

}
