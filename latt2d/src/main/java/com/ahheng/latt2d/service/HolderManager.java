package com.ahheng.latt2d.service;

import com.ahheng.latt2d.Key;
import com.ahheng.latt2d.LayoutModel;
import com.ahheng.latt2d.map.longmap.LongObjectMap;
import com.ahheng.latt2d.map.longqueue.LongQueue;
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

    // 清空暂存区
    void flushStaging();

    // 同步单元格尺寸
    void resize(int col, int row, int width, int height);

    // 获取活跃单元格
    BaseLattHolder getActiveHolder(int col, int row);

    // 获取刷新范围:视窗/濒死/预取的最大包围盒(濒死/预取未记录时由视窗兜底)
    int getRefreshLeft();

    int getRefreshTop();

    int getRefreshRight();

    int getRefreshBottom();

    // 预取区范围(未启用或方向未知时退化为视窗边界)
    int getPrefetchLeft();

    int getPrefetchTop();

    int getPrefetchRight();

    int getPrefetchBottom();

    // 丢弃预取区的指定单元格(跨帧重建分摊成本)
    void discardPrefetch(int col, int row);

    // 规划预取区(按视窗位移方向重划预取矩形，淘汰出界实例并重建预取队列)
    void clipPrefetch(int colStart, int rowStart, int colEnd, int rowEnd);

    // 消化预取队列(单次不超过每帧预算)
    void drainPrefetch();

    // 检查预取队列是否仍有待消费的坐标
    boolean hasPrefetchPending();

    // 按现状重探整列宽度
    void rescanCol(int col, int rowStart, int rowEnd);

    // 按现状重探整行高度
    void rescanRow(int row, int colStart, int colEnd);

    // 探测性测量
    void unspecified(BaseLattHolder holder);

    // 预取区开关
    void setPrefetchEnabled(boolean enabled);

    // 设置预取区扩展范围
    void setPrefetchExpand(int expand);

    // 设置每帧预取数量上限
    void setPrefetchPerFrame(int count);

    // 更新单元格(数据变化)
    void update(int col, int row);

    // 更新矩形范围(闭区间，数据变化)
    void updateRange(int colStart, int rowStart, int colEnd, int rowEnd);

    // 更新整列(数据变化)
    void updateCol(int col);

    // 更新整行(数据变化)
    void updateRow(int row);

    // 一键重刷
    void updateAll();

    // 回收全部数据池实例(活跃/濒死/预取/预载，回收池保留)
    void recycleData();

    // 替换活跃单元格容器(数据迁移到新容器)
    void setActiveHolders(LongObjectMap<BaseLattHolder> map);

    // 替换预取单元格容器(数据迁移到新容器)
    void setPrefetchHolders(LongObjectMap<BaseLattHolder> map);

    // 替换预取队列(迁移未消费坐标)
    void setPrefetchQueue(LongQueue queue);

    // 替换单元格回收池(迁移已回收实例)
    void setRecycledHolders(LongObjectMap<ArrayDeque<BaseLattHolder>> map);

    // 获取活跃单元格数量
    int getActiveCount();

    // 获取预取单元格数量
    int getPrefetchCount();

    // 获取回收池单元格数量
    int getRecycledCount();

    // 获取预取队列当前数量
    int getPrefetchQueueSize();

    // 获取预取队列历史峰值
    int getPrefetchQueuePeak();

    // 一键去世
    void clear();

}
