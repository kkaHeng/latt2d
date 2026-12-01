package com.ahheng.latt2d.service;

import com.ahheng.latt2d.Key;
import com.ahheng.latt2d.map.intmap.IntIntMap;

// 尺寸管理器
public interface SizeManager extends Service {

    Key<SizeManager> KEY = Key.of("size.manager", SizeManager.class);

    // 获取列宽(用户表＞测量表＞默认值，不受测量开关影响)
    int getColWidth(int col);

    // 获取行高(用户表＞测量表＞默认值，不受测量开关影响)
    int getRowHeight(int row);

    // 获取默认列宽
    int getDefaultWidth();

    // 获取默认行高
    int getDefaultHeight();

    // 设置用户宽度
    void setUserWidth(int col, int width, int gravity);

    // 设置用户高度
    void setUserHeight(int row, int height, int gravity);

    // 删除用户宽度记录(回退测量/默认值)
    void deleteUserWidth(int col, int gravity);

    // 删除用户高度记录(回退测量/默认值)
    void deleteUserHeight(int row, int gravity);

    // 设置默认宽度
    void setDefaultWidth(int width);

    // 设置默认高度
    void setDefaultHeight(int height);

    // 更新测量宽度(reflow 为 true 时整列重绑并补偿位移)
    void updateMeasuredWidth(int col, int width, boolean reflow);

    // 更新测量高度(reflow 为 true 时整行重绑并补偿位移)
    void updateMeasuredHeight(int row, int height, boolean reflow);

    // 丢弃指定列的测量记录，按视窗现状重探并刷新
    void rescanCol(int col);

    // 丢弃指定行的测量记录，按视窗现状重探并刷新
    void rescanRow(int row);

    // 删除指定列的测量记录并刷新
    void deleteColMeasure(int col);

    // 删除指定行的测量记录并刷新
    void deleteRowMeasure(int row);

    // 删除全部测量记录
    void clearMeasuredDimens();

    // 设置测量模式(由调度器统一写入)
    void setMeasureMode(int mode);

    // 获取测量模式
    int getMeasureMode();

    // 获取列的测量模式(用户定了宽度的列返回 NONE)
    int getColMeasureMode(int col);

    // 获取行的测量模式(用户定了高度的行返回 NONE)
    int getRowMeasureMode(int row);

    // 检查是否包含测量宽度
    boolean hasMeasuredWidth(int col);

    // 检查是否包含测量高度
    boolean hasMeasuredHeight(int row);

    // 替换用户列宽表(数据迁移到新容器)
    void setUserWidths(IntIntMap map);

    // 替换用户行高表(数据迁移到新容器)
    void setUserHeights(IntIntMap map);

    // 替换测量列宽表(数据迁移到新容器)
    void setMeasuredWidths(IntIntMap map);

    // 替换测量行高表(数据迁移到新容器)
    void setMeasuredHeights(IntIntMap map);

    // 清空一切
    void clear();

}
