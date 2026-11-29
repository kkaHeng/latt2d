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

    // 使指定列的测量记录失效并重新探测
    void invalidateColMeasure(int col);

    // 使指定行的测量记录失效并重新探测
    void invalidateRowMeasure(int row);

    // 删除指定列的测量记录并刷新
    void deleteColMeasure(int col);

    // 删除指定行的测量记录并刷新
    void deleteRowMeasure(int row);

    // 删除全部测量记录
    void clearMeasuredDimens();

    // 是否可测量宽度
    boolean canMeasureWidth(int col);

    // 是否可测量高度
    boolean canMeasureHeight(int row);

    // 设置启用测量宽度
    void setMeasureWidthEnabled(boolean enabled);

    // 设置启用测量高度
    void setMeasureHeightEnabled(boolean enabled);

    // 检查启用测量宽度
    boolean isMeasureWidthEnabled();

    // 检查启用测量高度
    boolean isMeasureHeightEnabled();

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
