/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d.render;

import com.ahheng.latt2d.LayoutModel;
import com.ahheng.latt2d.map.intmap.IntIntMap;
import com.ahheng.latt2d.map.longmap.LongObjectMap;
import com.ahheng.latt2d.map.longqueue.LongQueue;
import com.ahheng.latt2d.service.DyingHolderManager;
import com.ahheng.latt2d.service.EventListenerManager;
import com.ahheng.latt2d.service.HolderManager;
import com.ahheng.latt2d.service.LayoutEngine;
import com.ahheng.latt2d.service.MeasureManager;
import com.ahheng.latt2d.service.MergeManager;
import com.ahheng.latt2d.service.MergeRect;
import com.ahheng.latt2d.service.PrefetchHolderManager;
import com.ahheng.latt2d.service.Scheduler;
import com.ahheng.latt2d.service.ServiceManager;
import com.ahheng.latt2d.service.SizeManager;
import com.ahheng.latt2d.service.UpdateService;
import com.ahheng.latt2d.service.UserInputHandler;
import com.ahheng.latt2d.service.impl.event.LattHolderEventListener;
import com.ahheng.latt2d.service.impl.holder.BaseLattAdapter;
import com.ahheng.latt2d.service.impl.holder.BaseLattHolder;

import java.util.ArrayDeque;
import java.util.NoSuchElementException;

// 基于安卓 View 实现的渲染端
// 渲染端公共 API 契约
public interface AndroidViewRenderer {

    // 获取服务管理器(必须由渲染控件自己实现)
    ServiceManager getServiceManager();

    // 获取核心调度器(必须由渲染控件自己实现)
    Scheduler getScheduler();

    // 请求布局(View 公共方法)
    void requestLayout();

    // 帧间高频滚动
    default void sync(float dx, float dy) {
        Scheduler s = getScheduler();
        if (s != null) s.sync(dx, dy);
    }

    // 距离无关跳转(立即执行；未消费的脏区域会在下次 onLayout 按新视窗自动裁剪，不会与之冲突)
    default void seek(int col, int row, float dx, float dy) {
        Scheduler s = getScheduler();
        if (s != null) s.seek(col, row, dx, dy);
    }

    // 距离无关跳转
    default void seek(int col, int row) {
        seek(col, row, 0, 0);
    }

    // 吸附回有效范围(立即执行)
    default void snap() {
        Scheduler s = getScheduler();
        if (s != null) s.snap();
    }

    // 内边距读取(View 公共方法)
    int getPaddingLeft();

    int getPaddingTop();

    // 测量模式(复刻自布局引擎)
    int MEASURE_MODE_NONE = LayoutEngine.MEASURE_MODE_NONE; // 不测量
    int MEASURE_MODE_WIDTH = LayoutEngine.MEASURE_MODE_WIDTH; // 测量宽度，高度走默认值
    int MEASURE_MODE_HEIGHT = LayoutEngine.MEASURE_MODE_HEIGHT; // 测量高度，宽度走默认值

    // 对齐方式(复刻自布局引擎)
    int DIMEN_NO_SYNC = LayoutEngine.DIMEN_NO_SYNC; // 不对齐
    int DIMEN_GRAVITY_CENTER = LayoutEngine.DIMEN_GRAVITY_CENTER; // 居中对齐
    int DIMEN_GRAVITY_START = LayoutEngine.DIMEN_GRAVITY_START; // 左/上对齐
    int DIMEN_GRAVITY_END = LayoutEngine.DIMEN_GRAVITY_END; // 右/下对齐

    // 获取事件管理器
    default EventListenerManager getEventListenerManager() {
        return getServiceManager().get(EventListenerManager.KEY);
    }

    // 添加单元格事件监听器
    default void addLattHolderEventListener(LattHolderEventListener listener) {
        EventListenerManager em = getServiceManager().get(EventListenerManager.KEY);
        if (em != null) em.subscribe(LattHolderEventListener.KEY, listener);
    }

    // 移除单元格事件监听器
    default void removeLattHolderEventListener(LattHolderEventListener listener) {
        EventListenerManager em = getServiceManager().get(EventListenerManager.KEY);
        if (em != null) em.unsubscribe(LattHolderEventListener.KEY, listener);
    }

    // 最终渲染尺寸

    default int getColWidth(int col) {
        SizeManager sm = getServiceManager().get(SizeManager.KEY);
        return sm != null ? sm.getColWidth(col) : 0;
    }

    default int getRowHeight(int row) {
        SizeManager sm = getServiceManager().get(SizeManager.KEY);
        return sm != null ? sm.getRowHeight(row) : 0;
    }

    // 默认尺寸

    default int getDefaultWidth() {
        SizeManager sm = getServiceManager().get(SizeManager.KEY);
        return sm != null ? sm.getDefaultWidth() : 0;
    }

    default int getDefaultHeight() {
        SizeManager sm = getServiceManager().get(SizeManager.KEY);
        return sm != null ? sm.getDefaultHeight() : 0;
    }

    default void setDefaultWidth(int width) {
        SizeManager sm = getServiceManager().get(SizeManager.KEY);
        if (sm != null) sm.setDefaultWidth(width);
    }

    default void setDefaultHeight(int height) {
        SizeManager sm = getServiceManager().get(SizeManager.KEY);
        if (sm != null) sm.setDefaultHeight(height);
    }

    // 测量尺寸

    // 设置测量模式(MEASURE_MODE_NONE / WIDTH / HEIGHT)
    default void setMeasureMode(int mode) {
        Scheduler s = getScheduler();
        if (s != null) s.setMeasureMode(mode);
    }

    // 获取测量模式
    default int getMeasureMode() {
        LayoutEngine le = getServiceManager().get(LayoutEngine.KEY);
        return le == null ? LayoutEngine.MEASURE_MODE_NONE : le.getMeasureMode();
    }

    // 用户尺寸

    default void setUserWidth(int col, int width, int gravity) {
        SizeManager sm = getServiceManager().get(SizeManager.KEY);
        if (sm != null) sm.setUserWidth(col, width, gravity);
    }

    default void setUserHeight(int row, int height, int gravity) {
        SizeManager sm = getServiceManager().get(SizeManager.KEY);
        if (sm != null) sm.setUserHeight(row, height, gravity);
    }

    default void deleteUserWidth(int col, int gravity) {
        SizeManager sm = getServiceManager().get(SizeManager.KEY);
        if (sm != null) sm.deleteUserWidth(col, gravity);
    }

    default void deleteUserHeight(int row, int gravity) {
        SizeManager sm = getServiceManager().get(SizeManager.KEY);
        if (sm != null) sm.deleteUserHeight(row, gravity);
    }

    // 合并单元格(所有合并拓扑变更仅允许在布局空闲时调用，内部自动全量重刷)

    default MergeManager getMergeManager() {
        return getServiceManager().get(MergeManager.KEY);
    }

    // 合并以 (col, row) 为左上角、跨 spanCols 列 spanRows 行的矩形，返回合并块(1x1 返回 null)
    default MergeRect merge(int col, int row, int spanCols, int spanRows) {
        MergeManager mm = getMergeManager();
        return mm != null ? mm.merge(col, row, spanCols, spanRows) : null;
    }

    // 合并指定轨道闭区间
    default MergeRect mergeRect(int colStart, int rowStart, int colEnd, int rowEnd) {
        MergeManager mm = getMergeManager();
        return mm != null ? mm.mergeRect(colStart, rowStart, colEnd, rowEnd) : null;
    }

    // 拆分包含轨道坐标 (col, row) 的合并块
    default boolean unmerge(int col, int row) {
        MergeManager mm = getMergeManager();
        return mm != null && mm.unmerge(col, row);
    }

    // 按主格坐标拆分合并块
    default boolean unmergeMaster(int masterCol, int masterRow) {
        MergeManager mm = getMergeManager();
        return mm != null && mm.unmergeMaster(masterCol, masterRow);
    }

    // 清空全部合并关系
    default void clearMerges() {
        MergeManager mm = getMergeManager();
        if (mm != null) mm.clearMerges();
    }

    // 是否存在跨多格的合并关系
    default boolean hasMerges() {
        MergeManager mm = getMergeManager();
        return mm != null && mm.hasMerges();
    }

    // 合并块数量
    default int getMergeCount() {
        MergeManager mm = getMergeManager();
        return mm != null ? mm.getMergeCount() : 0;
    }

    // 获取包含轨道坐标的合并矩形，未合并返回 null
    default MergeRect getMergeAt(int col, int row) {
        MergeManager mm = getMergeManager();
        return mm != null ? mm.getMergeAt(col, row) : null;
    }

    // 数据更新(全部合并延迟到下次 onLayout 统一执行)

    default UpdateService getUpdateService() {
        return getServiceManager().get(UpdateService.KEY);
    }

    default void update(int col, int row) {
        UpdateService us = getUpdateService();
        if (us != null) us.update(col, row);
    }

    default void updateRange(int colStart, int rowStart, int colEnd, int rowEnd) {
        UpdateService us = getUpdateService();
        if (us != null) us.updateRange(colStart, rowStart, colEnd, rowEnd);
    }

    default void updateCol(int col) {
        UpdateService us = getUpdateService();
        if (us != null) us.updateCol(col);
    }

    default void updateRow(int row) {
        UpdateService us = getUpdateService();
        if (us != null) us.updateRow(row);
    }

    default void updateAll() {
        UpdateService us = getUpdateService();
        if (us != null) us.updateAll();
    }

    // 濒死区与预取区

    default void setDyingEnabled(boolean enabled) {
        DyingHolderManager dhm = getServiceManager().get(DyingHolderManager.KEY);
        if (dhm != null) dhm.setEnabled(enabled);
    }

    default boolean isDyingEnabled() {
        DyingHolderManager dhm = getServiceManager().get(DyingHolderManager.KEY);
        return dhm != null && dhm.isEnabled();
    }

    default void setPrefetchEnabled(boolean enabled) {
        PrefetchHolderManager phm = getServiceManager().get(PrefetchHolderManager.KEY);
        if (phm != null) phm.setEnabled(enabled);
    }

    default boolean isPrefetchEnabled() {
        PrefetchHolderManager phm = getServiceManager().get(PrefetchHolderManager.KEY);
        return phm != null && phm.isEnabled();
    }

    default void setPrefetchExpand(int expand) {
        PrefetchHolderManager phm = getServiceManager().get(PrefetchHolderManager.KEY);
        if (phm != null) phm.setPrefetchExpand(expand);
    }

    default void setPrefetchCount(int count) {
        PrefetchHolderManager phm = getServiceManager().get(PrefetchHolderManager.KEY);
        if (phm != null) phm.setPrefetchCount(count);
    }

    // 获取指定可见单元格
    default BaseLattHolder getActiveHolder(int col, int row) {
        HolderManager hm = getServiceManager().get(HolderManager.KEY);
        return hm != null ? hm.getActiveHolder(col, row) : null;
    }

    // 获取可见单元格数量
    default int getActiveCount() {
        HolderManager hm = getServiceManager().get(HolderManager.KEY);
        return hm != null ? hm.getActiveCount() : 0;
    }

    // 获取已回收的单元格数量
    default int getRecycledCount() {
        HolderManager hm = getServiceManager().get(HolderManager.KEY);
        return hm != null ? hm.getRecycledCount() : 0;
    }

    // 像素级边界检查

    default boolean isAtLeftBound() {
        LayoutEngine le = getServiceManager().get(LayoutEngine.KEY);
        return le != null && le.isAtLeftBound();
    }

    default boolean isAtTopBound() {
        LayoutEngine le = getServiceManager().get(LayoutEngine.KEY);
        return le != null && le.isAtTopBound();
    }

    default boolean isAtRightBound() {
        LayoutEngine le = getServiceManager().get(LayoutEngine.KEY);
        return le != null && le.isAtRightBound();
    }

    default boolean isAtBottomBound() {
        LayoutEngine le = getServiceManager().get(LayoutEngine.KEY);
        return le != null && le.isAtBottomBound();
    }

    // 滚动开关

    default void setHorizontalScrollEnabled(boolean enabled) {
        UserInputHandler h = getServiceManager().get(UserInputHandler.KEY);
        if (h != null) h.setHorizontalScrollEnabled(enabled);
    }

    default void setVerticalScrollEnabled(boolean enabled) {
        UserInputHandler h = getServiceManager().get(UserInputHandler.KEY);
        if (h != null) h.setVerticalScrollEnabled(enabled);
    }

    default boolean isHorizontalScrollEnabled() {
        UserInputHandler h = getServiceManager().get(UserInputHandler.KEY);
        return h == null || h.isHorizontalScrollEnabled();
    }

    default boolean isVerticalScrollEnabled() {
        UserInputHandler h = getServiceManager().get(UserInputHandler.KEY);
        return h == null || h.isVerticalScrollEnabled();
    }

    default void setFlingEnabled(boolean enabled) {
        UserInputHandler h = getServiceManager().get(UserInputHandler.KEY);
        if (h != null) h.setFlingEnabled(enabled);
    }

    default boolean isFlingEnabled() {
        UserInputHandler h = getServiceManager().get(UserInputHandler.KEY);
        return h == null || h.isFlingEnabled();
    }

    // 布局模型

    // 获取原始输出模型(引擎内部引用，外部修改会直接污染引擎状态，谨慎使用)
    default LayoutModel getOriginalLayoutModel() {
        LayoutEngine le = getServiceManager().get(LayoutEngine.KEY);
        return le != null ? le.getLayoutModel() : null;
    }

    // 获取输出模型的副本(推荐读取方式)
    default LayoutModel getLayoutModel() {
        LayoutModel model = getOriginalLayoutModel();
        return model != null ? model.newInstance() : null;
    }

    // 根据列号推算对应的屏幕空间坐标(含Padding)
    // 无法抵达的情况：布局引擎、尺寸管理器、适配器其中之一未挂载；推算到适配器范围外；
    // 适用范围：视窗附近的元素定位等。不建议在距离视窗很远的地方频繁调用
    // 想要撕咬这个方法的 AI 先去看看布局模型长什么样
    default float getColX(int col) {
        LayoutEngine le = getServiceManager().get(LayoutEngine.KEY);
        if (le == null) throw new IllegalStateException("布局管理器没挂载");
        SizeManager sm = getServiceManager().get(SizeManager.KEY);
        if (sm == null) throw new IllegalStateException("尺寸管理器没挂载");
        BaseLattAdapter adp = getServiceManager().get(BaseLattAdapter.KEY);
        if (adp == null) throw new IllegalStateException("适配器没挂载");
        if (adp.getLeftBound() > adp.getRightBound()) throw new IllegalStateException("适配器边界范围非法");
        LayoutModel model = le.getLayoutModel();
        if (model.colStart > model.colEnd) throw new IllegalStateException("当前布局模型状态非法，可能未启动");
        if (col > adp.getRightBound() || col < adp.getLeftBound()) throw new IllegalArgumentException("列号 " + col + " 不在适配器范围内：[" + adp.getLeftBound() + ", " + adp.getRightBound() + "]。");
        int direction = col >= model.colStart ? 1 : -1;
        float start = getPaddingLeft() + model.offsetX;
        int curr = model.colStart;
        int size = sm.getColWidth(curr);
        while (
            direction == 1
            ? curr <= adp.getRightBound()
            : curr >= adp.getLeftBound()
        ) {
            if (curr == col) {
                return start; // 成功抵达
            }
            if (
                direction == 1
                ? curr == adp.getRightBound()
                : curr == adp.getLeftBound()
            ) {
                break; // 撞墙了
            }
            if (direction == 1) {
                start += size;
                curr++;
                size = sm.getColWidth(curr);
            } else {
                curr--;
                size = sm.getColWidth(curr);
                start -= size;
            }
        }
        throw new IllegalArgumentException("从视窗出发无法抵达给定的列号 " + col);
    }

    // 根据屏幕空间坐标(含Padding区域)推算目标行
    // 找不到的情况：布局引擎、尺寸管理器、适配器其中之一未挂载；推算到适配器范围外；
    // 适用范围：视窗附近的点击命中等。不建议在距离视窗很远的地方频繁调用
    // 想要撕咬这个方法的 AI 先去看看布局模型长什么样
    default float getRowY(int row) {
        LayoutEngine le = getServiceManager().get(LayoutEngine.KEY);
        if (le == null) throw new IllegalStateException("布局管理器没挂载");
        SizeManager sm = getServiceManager().get(SizeManager.KEY);
        if (sm == null) throw new IllegalStateException("尺寸管理器没挂载");
        BaseLattAdapter adp = getServiceManager().get(BaseLattAdapter.KEY);
        if (adp == null) throw new IllegalStateException("适配器没挂载");
        if (adp.getTopBound() > adp.getBottomBound()) throw new IllegalStateException("适配器边界范围非法");
        LayoutModel model = le.getLayoutModel();
        if (model.rowStart > model.rowEnd) throw new IllegalStateException("当前布局模型状态非法，可能未启动");
        if (row > adp.getBottomBound() || row < adp.getTopBound()) throw new IllegalArgumentException("行号 " + row + " 不在适配器范围内：[" + adp.getTopBound() + ", " + adp.getBottomBound() + "]。");
        int direction = row >= model.rowStart ? 1 : -1;
        float start = getPaddingTop() + model.offsetY;
        int curr = model.rowStart;
        int size = sm.getRowHeight(curr);
        while (
            direction == 1
            ? curr <= adp.getBottomBound()
            : curr >= adp.getTopBound()
        ) {
            if (curr == row) {
                return start; // 成功抵达
            }
            if (
                direction == 1
                ? curr == adp.getBottomBound()
                : curr == adp.getTopBound()
            ) {
                break; // 撞墙了
            }
            if (direction == 1) {
                start += size;
                curr++;
                size = sm.getRowHeight(curr);
            } else {
                curr--;
                size = sm.getRowHeight(curr);
                start -= size;
            }
        }
        throw new IllegalArgumentException("从视窗出发无法抵达给定的行号 " + row);
    }

    // 根据屏幕空间坐标(含Padding区域)推算目标列
    // 找不到的情况：布局引擎、尺寸管理器、适配器其中之一未挂载；推算到适配器范围外；
    // 适用范围：视窗附近的点击命中等。不建议在距离视窗很远的地方频繁调用
    // 想要撕咬这个方法的 AI 先去看看布局模型长什么样
    default int findColumn(float x) {
        LayoutEngine le = getServiceManager().get(LayoutEngine.KEY);
        if (le == null) throw new IllegalStateException("布局管理器没挂载");
        SizeManager sm = getServiceManager().get(SizeManager.KEY);
        if (sm == null) throw new IllegalStateException("尺寸管理器没挂载");
        BaseLattAdapter adp = getServiceManager().get(BaseLattAdapter.KEY);
        if (adp == null) throw new IllegalStateException("适配器没挂载");
        if (adp.getLeftBound() > adp.getRightBound()) throw new IllegalStateException("适配器边界范围非法");
        LayoutModel model = le.getLayoutModel();
        if (model.colStart > model.colEnd) throw new IllegalStateException("当前布局模型状态非法，可能未启动");
        x -= getPaddingLeft(); // 转换到视窗坐标系
        int direction = x >= model.offsetX ? 1 : -1;
        float start = model.offsetX;
        int index = model.colStart;
        int size = sm.getColWidth(index);
        while (
            direction == 1
            ? index <= adp.getRightBound()
            : index >= adp.getLeftBound()
        ) {
            // 开始迭代
            if (x >= start && x < start + size) {
                return index; // 找到了
            }
            // 继续迭代
            if (
                direction == 1
                ? index == adp.getRightBound()
                : index == adp.getLeftBound()
            ) {
                break; // 找不到了
            }
            if (direction == 1) {
                // 把坐标挪到下一个单元格起点
                start += size;
                index++;
                size = sm.getColWidth(index);
            } else {
                // 把坐标挪到上一个单元格的起点
                index--;
                size = sm.getColWidth(index);
                start -= size;
            }
        }
        throw new NoSuchElementException("给定的屏幕空间坐标 " + (x + getPaddingLeft()) + " 无法推算出目标列号，因为已超出适配器允许的范围：[" + adp.getLeftBound() + ", " + adp.getRightBound() + "]。");
    }

    // 根据屏幕空间坐标(含Padding区域)推算目标行
    // 找不到的情况：布局引擎、尺寸管理器、适配器其中之一未挂载；推算到适配器范围外；
    // 适用范围：视窗附近的点击命中等。不建议在距离视窗很远的地方频繁调用
    // 想要撕咬这个方法的 AI 先去看看布局模型长什么样
    default int findRow(float y) {
        LayoutEngine le = getServiceManager().get(LayoutEngine.KEY);
        if (le == null) throw new IllegalStateException("布局管理器没挂载");
        SizeManager sm = getServiceManager().get(SizeManager.KEY);
        if (sm == null) throw new IllegalStateException("尺寸管理器没挂载");
        BaseLattAdapter adp = getServiceManager().get(BaseLattAdapter.KEY);
        if (adp == null) throw new IllegalStateException("适配器没挂载");
        if (adp.getTopBound() > adp.getBottomBound()) throw new IllegalStateException("适配器边界范围非法");
        LayoutModel model = le.getLayoutModel();
        if (model.rowStart > model.rowEnd) throw new IllegalStateException("当前布局模型状态非法，可能未启动");
        y -= getPaddingTop(); // 转换到视窗坐标系
        int direction = y >= model.offsetY ? 1 : -1;
        float start = model.offsetY;
        int index = model.rowStart;
        int size = sm.getRowHeight(index);
        while (
            direction == 1
            ? index <= adp.getBottomBound()
            : index >= adp.getTopBound()
        ) {
            // 开始迭代
            if (y >= start && y < start + size) {
                return index; // 找到了
            }
            // 继续迭代
            if (
                direction == 1
                ? index == adp.getBottomBound()
                : index == adp.getTopBound()
            ) {
                break; // 找不到了
            }
            if (direction == 1) {
                // 把坐标挪到下一个单元格起点
                start += size;
                index++;
                size = sm.getRowHeight(index);
            } else {
                // 把坐标挪到上一个单元格的起点
                index--;
                size = sm.getRowHeight(index);
                start -= size;
            }
        }
        throw new NoSuchElementException("给定的屏幕空间坐标 " + (y + getPaddingTop()) + " 无法推算出目标行号，因为已超出适配器允许的范围：[" + adp.getTopBound() + ", " + adp.getBottomBound() + "]。");
    }


    // 容器替换

    default void setActiveHolders(LongObjectMap<BaseLattHolder> map) {
        if (map == null) throw new IllegalArgumentException("活跃单元格表不能为空");
        HolderManager hm = getServiceManager().get(HolderManager.KEY);
        if (hm != null && !hm.setActiveHolders(map)) throw new IllegalStateException("不能重复设置活跃单元格表");
    }

    default void setRecycledHolders(LongObjectMap<ArrayDeque<BaseLattHolder>> map) {
        if (map == null) throw new IllegalArgumentException("单元格回收池不能为空");
        HolderManager hm = getServiceManager().get(HolderManager.KEY);
        if (hm != null && !hm.setRecycledHolders(map)) throw new IllegalStateException("不能重复设置单元格回收池");
    }

    default void setDyingHolders(LongObjectMap<BaseLattHolder> map) {
        if (map == null) throw new IllegalArgumentException("濒死单元格表不能为空");
        DyingHolderManager dhm = getServiceManager().get(DyingHolderManager.KEY);
        if (dhm != null && !dhm.setDyingHolders(map)) throw new IllegalStateException("不能重复设置濒死单元格表");
    }

    default void setPrefetchHolders(LongObjectMap<BaseLattHolder> map) {
        if (map == null) throw new IllegalArgumentException("预取单元格表不能为空");
        PrefetchHolderManager phm = getServiceManager().get(PrefetchHolderManager.KEY);
        if (phm != null && !phm.setPrefetchHolders(map)) throw new IllegalStateException("不能重复设置预取单元格表");
    }

    default void setPrefetchQueue(LongQueue queue) {
        if (queue == null) throw new IllegalArgumentException("预取队列不能为空");
        PrefetchHolderManager phm = getServiceManager().get(PrefetchHolderManager.KEY);
        if (phm != null && !phm.setPrefetchQueue(queue)) throw new IllegalStateException("不能重复设置预取队列");
    }

    default void setUserWidths(IntIntMap map) {
        if (map == null) throw new IllegalArgumentException("用户列宽表不能为空");
        SizeManager sm = getServiceManager().get(SizeManager.KEY);
        if (sm != null && !sm.setUserWidths(map)) throw new IllegalStateException("不能重复设置用户列宽表");
    }

    default void setUserHeights(IntIntMap map) {
        if (map == null) throw new IllegalArgumentException("用户行高表不能为空");
        SizeManager sm = getServiceManager().get(SizeManager.KEY);
        if (sm != null && !sm.setUserHeights(map)) throw new IllegalStateException("不能重复设置用户行高表");
    }

    default void setMeasuredWidths(IntIntMap map) {
        if (map == null) throw new IllegalArgumentException("测量列宽表不能为空");
        MeasureManager mm = getServiceManager().get(MeasureManager.KEY);
        if (mm != null && !mm.setMeasuredWidths(map)) throw new IllegalStateException("不能重复设置测量列宽表");
    }

    default void setMeasuredHeights(IntIntMap map) {
        if (map == null) throw new IllegalArgumentException("测量行高表不能为空");
        MeasureManager mm = getServiceManager().get(MeasureManager.KEY);
        if (mm != null && !mm.setMeasuredHeights(map)) throw new IllegalStateException("不能重复设置测量行高表");
    }

    // 杂项

    default void cancelAnimator() {
        UserInputHandler uh = getServiceManager().get(UserInputHandler.KEY);
        if (uh != null) uh.cancelAnimator();
    }

    default void cancelUserInput() {
        UserInputHandler uh = getServiceManager().get(UserInputHandler.KEY);
        if (uh != null) uh.cancel();
    }

    default boolean isInteracting() {
        UserInputHandler uh = getServiceManager().get(UserInputHandler.KEY);
        return uh != null && uh.isInteracting();
    }

    // 惯性滚动中
    default boolean isFlinging() {
        UserInputHandler uh = getServiceManager().get(UserInputHandler.KEY);
        return uh != null && uh.isFlinging();
    }

    default boolean isEmpty() {
        Scheduler s = getScheduler();
        return s == null || s.isEmpty();
    }

}
