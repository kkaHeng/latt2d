package com.ahheng.latt2d.service;

import com.ahheng.latt2d.Key;
import com.ahheng.latt2d.map.longmap.LongObjectMap;
import com.ahheng.latt2d.service.impl.holder.BaseLattHolder;

import java.util.ArrayDeque;

// 单元格管理器
public interface HolderManager extends Service {

    Key<HolderManager> KEY = Key.of("holder.manager", HolderManager.class);

    // 探测一列的列宽(暂存区托管，行高钉死不动)
    void peekCol(int col, int rowStart, int rowEnd);

    // 探测一行的行高(暂存区托管，列宽钉死不动)
    void peekRow(int row, int colStart, int colEnd);

    // 单元格入职(进入视窗，双轴确定性测量)
    void enter(int col, int row);

    // 单元格离职(离开视窗)
    void exit(int col, int row);

    // 回收指定单元格
    void recycle(BaseLattHolder holder);

    // 复用或创建单元格
    BaseLattHolder obtain(int type);

    // 清空暂存区
    void flushStaging();

    // 同步单元格尺寸
    void resize(int col, int row, int width, int height);

    // 获取活跃单元格
    BaseLattHolder getActiveHolder(int col, int row);

    // 重建单元格，只重建视窗内的，濒死区/预取区里的直接回收
    void rebuild(int col, int row);

    // 按现状重探整列宽度
    void rescanCol(int col, int rowStart, int rowEnd);

    // 按现状重探整行高度
    void rescanRow(int row, int colStart, int colEnd);

    // 探测性测量
    void unspecified(BaseLattHolder holder);

    // 回收全部数据池实例(活跃/濒死/预取/预载，回收池保留)
    void recycleData();

    // 替换活跃单元格容器(数据迁移到新容器)
    void setActiveHolders(LongObjectMap<BaseLattHolder> map);

    // 替换单元格回收池(迁移已回收实例)
    void setRecycledHolders(LongObjectMap<ArrayDeque<BaseLattHolder>> map);

    // 获取活跃单元格数量
    int getActiveCount();

    // 获取回收池单元格数量
    int getRecycledCount();

    // 一键去世
    void clear();

}
