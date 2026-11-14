package com.ahheng.latt2d.service;

import com.ahheng.latt2d.Key;
import com.ahheng.latt2d.LayoutModel;

// 布局引擎接口
// offset 的取值范围：[-起始锚点尺寸, 0]
public interface LayoutEngine extends Service {

    Key<LayoutEngine> KEY = Key.of("layout.engine", LayoutEngine.class);

    // 更新尺寸时可用的补偿方式

    int DIMEN_GRAVITY_CENTER = 0; // 居中对齐
    int DIMEN_GRAVITY_START = -1; // 左对齐
    int DIMEN_GRAVITY_END = 1; // 右对齐

    // 自动测量模式

    int MEASURE_MODE_NONE = 0; // 不测量
    int MEASURE_MODE_WIDTH = 1; // 测量宽度，高度走默认值
    int MEASURE_MODE_HEIGHT = 2; // 测量高度，宽度走默认值

    // 同步视窗(帧间高频滚动)
    boolean sync(float dx, float dy);

    // 定义原点(距离无关跳转)
    boolean seek(int col, int row, float dx, float dy);

    // 定义原点(距离无关跳转)，但是不指定初始偏移
    default boolean seek(int col, int row) { return seek(col, row, 0, 0); };

    // 横向同步到 [-单元格宽度, 0]
    void horizontal(float dx);

    // 纵向同步到 [-单元格高度, 0]
    void vertical(float dy);

    // 对视窗内的尺寸变更事件进行位移补充
    void updateWidth(int col, int oldWidth, int newWidth, int gravity);

    void updateHeight(int row, int oldHeight, int newHeight, int gravity);

    void updateSize(int col, int oldWidth, int newWidth, int hGravity,
                    int row, int oldHeight, int newHeight, int vGravity);

    // 获取输出布局模型
    LayoutModel getLayoutModel();

    // 检查是否在边界内
    boolean checkLocationInBounds(int col, int row);

    // 检查边界是否为空
    boolean isEmpty();

    // 检查是否触及数据边界(像素级)
    boolean isAtLeftBound();

    boolean isAtTopBound();

    boolean isAtRightBound();

    boolean isAtBottomBound();

    // 一些简单的状态操作

    void reset();

    void setHorizontalScrollEnabled(boolean enabled);

    void setVerticalScrollEnabled(boolean enabled);

    boolean isHorizontalScrollEnabled();

    boolean isVerticalScrollEnabled();

    int getWindowWidth();

    int getWindowHeight();

    void setWindowWidth(int width);

    void setWindowHeight(int height);

    int getMeasureMode();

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

        // 预载指定列(测量探测)，按照给定的行范围测出该列的列宽
        void preCol(int col, int rowStart, int rowEnd);

        // 预载指定行(测量探测)，按照给定的列范围测出该行的行高
        void preRow(int row, int colStart, int colEnd);

        // 使指定单元格加载并进入视窗
        void enter(int col, int row);

        // 使指定单元格离开视窗
        void exit(int col, int row);

        // 新视窗计算完毕
        void onPreDiff(int colStart, int rowStart, int colEnd, int rowEnd);

        // 本次同步完毕
        void onPostDiff(LayoutModel model);

        // 获取指定列宽
        int getColWidth(int col);

        // 获取指定行高
        int getRowHeight(int row);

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

    // 超级压缩！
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