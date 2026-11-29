package com.ahheng.latt2d.render;

import com.ahheng.latt2d.LayoutModel;
import com.ahheng.latt2d.map.intmap.IntIntMap;
import com.ahheng.latt2d.map.longmap.LongObjectMap;
import com.ahheng.latt2d.map.longqueue.LongQueue;
import com.ahheng.latt2d.service.EventListenerManager;
import com.ahheng.latt2d.service.HolderManager;
import com.ahheng.latt2d.service.LayoutEngine;
import com.ahheng.latt2d.service.Scheduler;
import com.ahheng.latt2d.service.ServiceManager;
import com.ahheng.latt2d.service.SizeManager;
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

    // 距离无关跳转
    default void seek(int col, int row, float dx, float dy) {
        Scheduler s = getScheduler();
        if (s != null) s.seek(col, row, dx, dy);
    }

    // 距离无关跳转
    default void seek(int col, int row) {
        seek(col, row, 0, 0);
    }

    // 吸附回有效范围
    default void snap() {
        Scheduler s = getScheduler();
        if (s != null) s.snap();
    }

    // 内边距读取(View 公共方法)
    int getPaddingLeft();

    int getPaddingTop();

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
        getServiceManager().withService(EventListenerManager.KEY,
            em -> em.subscribe(LattHolderEventListener.KEY, listener)
        );
    }

    // 移除单元格事件监听器
    default void removeLattHolderEventListener(LattHolderEventListener listener) {
        getServiceManager().withService(EventListenerManager.KEY,
            em -> em.unsubscribe(LattHolderEventListener.KEY, listener)
        );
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
        Scheduler s = getScheduler();
        if (s != null) s.setDefaultWidth(width);
    }

    default void setDefaultHeight(int height) {
        Scheduler s = getScheduler();
        if (s != null) s.setDefaultHeight(height);
    }

    // 测量尺寸

    default void setMeasureWidthEnabled(boolean enabled) {
        getServiceManager().withService(SizeManager.KEY, sm -> sm.setMeasureWidthEnabled(enabled));
    }

    default void setMeasureHeightEnabled(boolean enabled) {
        getServiceManager().withService(SizeManager.KEY, sm -> sm.setMeasureHeightEnabled(enabled));
    }

    default boolean isMeasureWidthEnabled() {
        SizeManager sm = getServiceManager().get(SizeManager.KEY);
        return sm == null || sm.isMeasureWidthEnabled();
    }

    default boolean isMeasureHeightEnabled() {
        SizeManager sm = getServiceManager().get(SizeManager.KEY);
        return sm == null || sm.isMeasureHeightEnabled();
    }

    default void deleteColMeasure(int col) {
        getServiceManager().withService(SizeManager.KEY, sm -> sm.deleteColMeasure(col));
    }

    default void deleteRowMeasure(int row) {
        getServiceManager().withService(SizeManager.KEY, sm -> sm.deleteRowMeasure(row));
    }

    default void clearMeasuredDimens() {
        updateAll();
    }

    default boolean hasMeasuredWidth(int col) {
        SizeManager sm = getServiceManager().getServiceNotNull(SizeManager.KEY);
        return sm != null ? sm.hasMeasuredWidth(col) : false;
    }

    default boolean hasMeasuredHeight(int row) {
        SizeManager sm = getServiceManager().getServiceNotNull(SizeManager.KEY);
        return sm != null ? sm.hasMeasuredHeight(row) : false;
    }

    // 用户尺寸

    default void setUserWidth(int col, int width, int gravity) {
        Scheduler s = getScheduler();
        if (s != null) s.setUserWidth(col, width, gravity);
    }

    default void setUserHeight(int row, int height, int gravity) {
        Scheduler s = getScheduler();
        if (s != null) s.setUserHeight(row, height, gravity);
    }

    default void deleteUserWidth(int col, int gravity) {
        getServiceManager().withService(SizeManager.KEY, sm -> sm.deleteUserWidth(col, gravity));
    }

    default void deleteUserHeight(int row, int gravity) {
        getServiceManager().withService(SizeManager.KEY, sm -> sm.deleteUserHeight(row, gravity));
    }

    // 数据更新

    default void update(int col, int row) {
        getServiceManager().withService(HolderManager.KEY, hm -> hm.update(col, row));
    }

    default void updateRange(int colStart, int rowStart, int colEnd, int rowEnd) {
        getServiceManager().withService(HolderManager.KEY, hm -> hm.updateRange(colStart, rowStart, colEnd, rowEnd));
    }

    default void updateCol(int col) {
        getServiceManager().withService(HolderManager.KEY, hm -> hm.updateCol(col));
    }

    default void updateRow(int row) {
        getServiceManager().withService(HolderManager.KEY, hm -> hm.updateRow(row));
    }

    default void updateAll() {
        getServiceManager().withService(HolderManager.KEY, HolderManager::updateAll);
    }

    // 濒死区与预取区

    default void setDyingEnabled(boolean enabled) {
        getServiceManager().withService(HolderManager.KEY, hm -> hm.setDyingEnabled(enabled));
    }

    default void setPrefetchEnabled(boolean enabled) {
        getServiceManager().withService(HolderManager.KEY, hm -> hm.setPrefetchEnabled(enabled));
    }

    default void setPrefetchMeasureEnabled(boolean enabled) {
        getServiceManager().withService(HolderManager.KEY, hm -> hm.setPrefetchMeasureEnabled(enabled));
    }

    default boolean isPrefetchMeasureEnabled() {
        HolderManager hm = getServiceManager().get(HolderManager.KEY);
        return hm == null || hm.isPrefetchMeasureEnabled();
    }

    default void setDyingExpand(int expand) {
        getServiceManager().withService(HolderManager.KEY, hm -> hm.setDyingExpand(expand));
    }

    default void setPrefetchExpand(int expand) {
        getServiceManager().withService(HolderManager.KEY, hm -> hm.setPrefetchExpand(expand));
    }

    default void setPrefetchPerFrame(int count) {
        getServiceManager().withService(HolderManager.KEY, hm -> hm.setPrefetchPerFrame(count));
    }

    default int getDyingLeft() {
        HolderManager hm = getServiceManager().get(HolderManager.KEY);
        return hm != null ? hm.getDyingLeft() : 0;
    }

    default int getDyingTop() {
        HolderManager hm = getServiceManager().get(HolderManager.KEY);
        return hm != null ? hm.getDyingTop() : 0;
    }

    default int getDyingRight() {
        HolderManager hm = getServiceManager().get(HolderManager.KEY);
        return hm != null ? hm.getDyingRight() : 0;
    }

    default int getDyingBottom() {
        HolderManager hm = getServiceManager().get(HolderManager.KEY);
        return hm != null ? hm.getDyingBottom() : 0;
    }

    default int getPrefetchLeft() {
        HolderManager hm = getServiceManager().get(HolderManager.KEY);
        return hm != null ? hm.getPrefetchLeft() : 0;
    }

    default int getPrefetchTop() {
        HolderManager hm = getServiceManager().get(HolderManager.KEY);
        return hm != null ? hm.getPrefetchTop() : 0;
    }

    default int getPrefetchRight() {
        HolderManager hm = getServiceManager().get(HolderManager.KEY);
        return hm != null ? hm.getPrefetchRight() : 0;
    }

    default int getPrefetchBottom() {
        HolderManager hm = getServiceManager().get(HolderManager.KEY);
        return hm != null ? hm.getPrefetchBottom() : 0;
    }

    default boolean hasPrefetchPending() {
        HolderManager hm = getServiceManager().get(HolderManager.KEY);
        return hm != null && hm.hasPrefetchPending();
    }

    // 获取刷新范围(视窗/濒死/预取的最大包围盒)
    default int getRefreshLeft() {
        HolderManager hm = getServiceManager().get(HolderManager.KEY);
        return hm != null ? hm.getRefreshLeft() : 0;
    }

    default int getRefreshTop() {
        HolderManager hm = getServiceManager().get(HolderManager.KEY);
        return hm != null ? hm.getRefreshTop() : 0;
    }

    default int getRefreshRight() {
        HolderManager hm = getServiceManager().get(HolderManager.KEY);
        return hm != null ? hm.getRefreshRight() : 0;
    }

    default int getRefreshBottom() {
        HolderManager hm = getServiceManager().get(HolderManager.KEY);
        return hm != null ? hm.getRefreshBottom() : 0;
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

    // 获取濒死区里的单元格数量
    default int getDyingCount() {
        HolderManager hm = getServiceManager().get(HolderManager.KEY);
        return hm != null ? hm.getDyingCount() : 0;
    }

    // 获取预取区里的单元格数量
    default int getPrefetchCount() {
        HolderManager hm = getServiceManager().get(HolderManager.KEY);
        return hm != null ? hm.getPrefetchCount() : 0;
    }

    // 获取已回收的单元格数量
    default int getRecycledCount() {
        HolderManager hm = getServiceManager().get(HolderManager.KEY);
        return hm != null ? hm.getRecycledCount() : 0;
    }

    // 获取预取队列的峰值
    default int getPrefetchQueuePeak() {
        HolderManager hm = getServiceManager().get(HolderManager.KEY);
        return hm != null ? hm.getPrefetchQueuePeak() : 0;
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
        getServiceManager().withService(UserInputHandler.KEY,
                h -> h.setHorizontalScrollEnabled(enabled));
    }

    default void setVerticalScrollEnabled(boolean enabled) {
        getServiceManager().withService(UserInputHandler.KEY,
                h -> h.setVerticalScrollEnabled(enabled));
    }

    default boolean isHorizontalScrollEnabled() {
        UserInputHandler h = getServiceManager().get(UserInputHandler.KEY);
        return h == null || h.isHorizontalScrollEnabled();
    }

    default boolean isVerticalScrollEnabled() {
        UserInputHandler h = getServiceManager().get(UserInputHandler.KEY);
        return h == null || h.isVerticalScrollEnabled();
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
        getServiceManager().withService(HolderManager.KEY, hm -> hm.setActiveHolders(map));
    }

    default void setDyingHolders(LongObjectMap<BaseLattHolder> map) {
        getServiceManager().withService(HolderManager.KEY, hm -> hm.setDyingHolders(map));
    }

    default void setPrefetchHolders(LongObjectMap<BaseLattHolder> map) {
        getServiceManager().withService(HolderManager.KEY, hm -> hm.setPrefetchHolders(map));
    }

    default void setPrefetchQueue(LongQueue queue) {
        getServiceManager().withService(HolderManager.KEY, hm -> hm.setPrefetchQueue(queue));
    }

    default void setRecycledHolders(LongObjectMap<ArrayDeque<BaseLattHolder>> map) {
        getServiceManager().withService(HolderManager.KEY, hm -> hm.setRecycledHolders(map));
    }

    default void setUserWidths(IntIntMap map) {
        getServiceManager().withService(SizeManager.KEY, sm -> sm.setUserWidths(map));
    }

    default void setUserHeights(IntIntMap map) {
        getServiceManager().withService(SizeManager.KEY, sm -> sm.setUserHeights(map));
    }

    default void setMeasuredWidths(IntIntMap map) {
        getServiceManager().withService(SizeManager.KEY, sm -> sm.setMeasuredWidths(map));
    }

    default void setMeasuredHeights(IntIntMap map) {
        getServiceManager().withService(SizeManager.KEY, sm -> sm.setMeasuredHeights(map));
    }

    // 杂项

    default void cancelAnimator() {
        getServiceManager().withService(UserInputHandler.KEY, UserInputHandler::cancelAnimator);
    }

    default void cancelUserInput() {
        getServiceManager().withService(UserInputHandler.KEY, UserInputHandler::cancel);
    }

    default boolean isInteracting() {
        UserInputHandler uh = getServiceManager().get(UserInputHandler.KEY);
        return uh != null && uh.isInteracting();
    }

    default boolean isEmpty() {
        Scheduler s = getScheduler();
        return s == null || s.isEmpty();
    }

}
