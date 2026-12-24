package com.ahheng.latt2d.service;

import com.ahheng.latt2d.Key;
import com.ahheng.latt2d.LayoutModel;

// 冻结窗格
public interface FreezePanes extends Service {

    Key<FreezePanes> KEY = Key.of("freeze.panes", FreezePanes.class);

    int PANE_MAIN = 0; // 主体
    int PANE_FIRST = 1; // 左上角固定区
    int PANE_TOP = 2; // 顶部横向滚动区
    int PANE_LEFT = 3; // 左侧纵向滚动区

    // 帧间高频滚动
    void sync(float dx, float dy);

    // 距离无关跳转
    void seek(int col, int row, float ofx, float ofy);

    // 距离无关跳转
    default void seek(int col, int row) {
        seek(col, row, 0, 0);
    }

    // 设置冻结行数
    void setFreezeRows(int count);

    // 设置冻结列数
    void setFreezeCols(int count);

    // 获取冻结行数
    int getFreezeRows();

    // 获取冻结列数
    int getFreezeCols();

    // 获取冻结列宽(不超过内容区宽度)
    int getFreezeWidth();

    // 获取冻结行高(不超过内容区高度)
    int getFreezeHeight();

    // 设置内容区尺寸(不含 padding)
    void setWindowSize(int width, int height);

    // 获取单元格所属窗格
    int getPane(int col, int row);

    // 获取左上角固定区布局模型
    LayoutModel getFirstLayoutModel();

    // 获取顶部横向滚动区布局模型
    LayoutModel getTopLayoutModel();

    // 获取左侧纵向滚动区布局模型
    LayoutModel getLeftLayoutModel();

    // 冻结列范围(闭区间，无冻结时为空区间)
    int getFrozenColStart();

    int getFrozenColEnd();

    // 冻结行范围(闭区间，无冻结时为空区间)
    int getFrozenRowStart();

    int getFrozenRowEnd();

    // 是否存在可见冻结列
    boolean hasVisibleFrozenCols();

    // 是否存在可见冻结行
    boolean hasVisibleFrozenRows();

    // 可见冻结列终点(仅 hasVisibleFrozenCols 时有效，否则返回 -1)
    int getVisibleFrozenColEnd();

    // 可见冻结行终点(仅 hasVisibleFrozenRows 时有效，否则返回 -1)
    int getVisibleFrozenRowEnd();

    // 是否存在可滚动列
    boolean hasScrollCols();

    // 是否存在可滚动行
    boolean hasScrollRows();

    // 获取第一条可滚动列(无滚动列时返回右边界)
    int getFirstScrollCol();

    // 获取第一条可滚动行(无滚动行时返回下边界)
    int getFirstScrollRow();

    // 设置测量模式
    void setMeasureMode(int mode);

    // 测量冻结行列尺寸(在主体布局之后调用)
    void measureFrozenTracks();

    // 列宽变更
    void updateWidth(int col, int oldWidth, int newWidth, int gravity);

    // 行高变更
    void updateHeight(int row, int oldHeight, int newHeight, int gravity);

    // 重置全部副窗格引擎
    void reset();

    // 检查合并矩形是否跨越冻结线(数量可传入待校验值)
    boolean crosses(int colStart, int rowStart, int colEnd, int rowEnd, int freezeCols, int freezeRows);

    // 一键清空
    void clear();

}
