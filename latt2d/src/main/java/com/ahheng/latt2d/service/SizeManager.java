package com.ahheng.latt2d.service;

import com.ahheng.latt2d.Key;
import com.ahheng.latt2d.map.intmap.IntIntMap;

// 尺寸管理器
public interface SizeManager extends Service {

    Key<SizeManager> KEY = Key.of("size.manager", SizeManager.class);

    // 获取列宽
    int getColWidth(int col);

    // 获取行高
    int getRowHeight(int row);

    // 获取默认列宽
    int getDefaultWidth();

    // 获取默认行高
    int getDefaultHeight();

    // 设置测量模式
    void setMeasureMode(int mode);

    // 获取测量模式
    int getMeasureMode();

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

    // 更新测量宽度
    void updateMeasuredWidth(int col, int width);

    // 更新测量高度
    void updateMeasuredHeight(int row, int height);

    // 使指定列的测量记录失效并重新探测(需在布局事务内调用)
    void invalidateColMeasure(int col);

    // 使指定行的测量记录失效并重新探测(需在布局事务内调用)
    void invalidateRowMeasure(int row);

    // 使全部测量记录失效
    void clearMeasured();

    // 获取列的测量模式
    int getColMeasureMode(int col);

    // 获取行的测量模式
    int getRowMeasureMode(int row);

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

    // 清除列宽测量结果(不立即重新测量)
    void clearMeasuredWidth(int col);

    // 清除行高测量结果(不立即重新测量)
    void clearMeasuredHeight(int row);

}
