package com.ahheng.latt2d.service.impl;

import com.ahheng.latt2d.LayoutModel;
import com.ahheng.latt2d.service.EventListenerManager;
import com.ahheng.latt2d.service.HolderManager;
import com.ahheng.latt2d.service.LayoutEngine;
import com.ahheng.latt2d.service.LayoutScope;
import com.ahheng.latt2d.service.Scheduler;
import com.ahheng.latt2d.service.ServiceManager;
import com.ahheng.latt2d.service.SizeManager;
import com.ahheng.latt2d.service.impl.event.LattEventListenerManager;
import com.ahheng.latt2d.service.impl.holder.BaseLattAdapter;
import com.ahheng.latt2d.service.impl.holder.LattHolderManager;

// 核心调度器
// 谷歌会把所有摸多线程的人打飞
// 我怎么会为了错误的行为去让所有正常人支付代价？
public class LattScheduler extends BaseService implements Scheduler {

    private static final String TAG_SYNC = "sync"; // 帧间滚动
    private static final String TAG_SEEK = "seek"; // 距离无关跳转

    private LayoutEngine layoutEngine; // 布局引擎(软绑定)

    // 视窗范围(闭开区间，left/top 含，right/bottom 不含)
    private int windowLeft;
    private int windowTop;
    private int windowRight;
    private int windowBottom;

    public LattScheduler() {
        layoutEngine =
                new LattLayoutEngine(
                        new LayoutEngine.BoundaryInterface() {
                            @Override
                            public int getLeftBound() {
                                BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
                                // 没有适配器时返回空区间(左边界大于右边界)
                                return adp != null ? adp.getLeftBound() : 0;
                            }

                            @Override
                            public int getTopBound() {
                                BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
                                return adp != null ? adp.getTopBound() : 0;
                            }

                            @Override
                            public int getRightBound() {
                                BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
                                return adp != null ? adp.getRightBound() : -1;
                            }

                            @Override
                            public int getBottomBound() {
                                BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
                                return adp != null ? adp.getBottomBound() : -1;
                            }
                        },
                        new LayoutEngine.PlatformInterface() {
                            @Override
                            public void loadCol(int col, int rowStart, int rowEnd) {
                                withService(
                                        HolderManager.KEY, hm -> hm.peekCol(col, rowStart, rowEnd));
                            }

                            @Override
                            public void loadRow(int row, int colStart, int colEnd) {
                                withService(
                                        HolderManager.KEY, hm -> hm.peekRow(row, colStart, colEnd));
                            }

                            @Override
                            public void enter(int col, int row) {
                                withService(HolderManager.KEY, hm -> hm.enter(col, row));
                            }

                            @Override
                            public void exit(int col, int row) {
                                withService(HolderManager.KEY, hm -> hm.exit(col, row));
                            }

                            @Override
                            public int getColWidth(int col) {
                                SizeManager sm = getService(SizeManager.KEY);
                                return sm != null ? sm.getColWidth(col) : 0;
                            }

                            @Override
                            public int getRowHeight(int row) {
                                SizeManager sm = getService(SizeManager.KEY);
                                return sm != null ? sm.getRowHeight(row) : 0;
                            }

                            @Override
                            public void onPreDiff(
                                    int oldColStart,
                                    int oldRowStart,
                                    int oldColEnd,
                                    int oldRowEnd) {
                                // 裁剪濒死区与预取区，及时回收单元格，避免 diff 创建多余的
                                withService(
                                        HolderManager.KEY,
                                        hm -> {
                                            LayoutModel m = layoutEngine.getLayoutModel();
                                            hm.clipDying(
                                                    m.colStart, m.rowStart, m.colEnd, m.rowEnd);
                                            hm.clipPrefetch(
                                                    m.colStart, m.rowStart, m.colEnd, m.rowEnd);
                                        });
                            }

                            @Override
                            public void onPostDiff(LayoutModel model) {
                                // 清理未转正的暂存实例
                                withService(HolderManager.KEY, HolderManager::flushStaging);
                            }
                        });
    }

    @Override
    public void sync(float dx, float dy) {
        withService(LayoutScope.KEY, s -> s.enter(TAG_SYNC));
        try {
            layoutEngine.sync(dx, dy);
        } finally {
            withService(LayoutScope.KEY, LayoutScope::exit);
        }
    }

    @Override
    public void seek(int col, int row, float dx, float dy) {
        withService(LayoutScope.KEY, s -> s.enter(TAG_SEEK));
        try {
            layoutEngine.seek(col, row, dx, dy);
        } finally {

            withService(LayoutScope.KEY, LayoutScope::exit);
        }
    }

    // 将视窗吸附回数据边界内(越界时跳到最近合法锚点)
    @Override
    public void snap() {
        BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
        if (adp == null) return;
        int left = adp.getLeftBound();
        int top = adp.getTopBound();
        int right = adp.getRightBound();
        int bottom = adp.getBottomBound();
        if (left > right || top > bottom) return;
        LayoutModel model = layoutEngine.getLayoutModel();
        boolean inRange =
                model.colStart >= left
                        && model.colEnd <= right
                        && model.rowStart >= top
                        && model.rowEnd <= bottom;
        if (inRange) return;
        // 越界的一侧作为新锚点
        int col;
        if (model.colEnd > right) {
            col = right;
        } else if (model.colStart < left) {
            col = left;
        } else {
            col = model.colStart;
        }
        int row;
        if (model.rowEnd > bottom) {
            row = bottom;
        } else if (model.rowStart < top) {
            row = top;
        } else {
            row = model.rowStart;
        }
        seek(col, row);
    }

    @Override
    public void init(ServiceManager manager) {
        if (manager == null) {
            throw new IllegalArgumentException("服务管理器不能为空");
        }
        if (getServiceManager() != null) {
            // 清理残留
            getServiceManager().unregisterAll();
        }
        manager.register(KEY, this); // 注册自己
        manager.register(LayoutEngine.KEY, layoutEngine);
        manager.register(EventListenerManager.KEY, new LattEventListenerManager());
        manager.register(LayoutScope.KEY, new LattScope());
        manager.register(HolderManager.KEY, new LattHolderManager());
        manager.register(SizeManager.KEY, new LattSizeManager());
    }

    @Override
    public void setUserWidth(int col, int width, int gravity) {
        withService(SizeManager.KEY, sm -> sm.setUserWidth(col, width, gravity));
    }

    @Override
    public void setUserHeight(int row, int height, int gravity) {
        withService(SizeManager.KEY, sm -> sm.setUserHeight(row, height, gravity));
    }

    @Override
    public void setDefaultWidth(int width) {
        withService(SizeManager.KEY, sm -> sm.setDefaultWidth(width));
    }

    @Override
    public void setDefaultHeight(int height) {
        withService(SizeManager.KEY, sm -> sm.setDefaultHeight(height));
    }

    // 设置测量模式(引擎与尺寸管理器同步写入，调度器是唯一入口)
    @Override
    public void setMeasureMode(int mode) {
        layoutEngine.setMeasureMode(mode);
        withService(SizeManager.KEY, sm -> sm.setMeasureMode(mode));
    }

    // 获取测量模式
    @Override
    public int getMeasureMode() {
        return layoutEngine.getMeasureMode();
    }

    // 设置适配器
    @Override
    public void setAdapter(BaseLattAdapter adp) {
        clearAdapter();
        if (adp != null) {
            getServiceManager().register(BaseLattAdapter.KEY, adp);
        }
    }

    @Override
    public int getWindowLeft() {
        return windowLeft;
    }

    @Override
    public int getWindowTop() {
        return windowTop;
    }

    @Override
    public int getWindowWidth() {
        return windowRight - windowLeft;
    }

    @Override
    public int getWindowHeight() {
        return windowBottom - windowTop;
    }

    @Override
    public int getWindowRight() {
        return windowRight;
    }

    @Override
    public int getWindowBottom() {
        return windowBottom;
    }

    @Override
    public void setWindowRect(int left, int top, int right, int bottom) {
        windowLeft = left;
        windowTop = top;
        windowRight = right;
        windowBottom = bottom;
        layoutEngine.setWindowWidth(right - left);
        layoutEngine.setWindowHeight(bottom - top);
        sync(0, 0);
    }

    @Override
    public boolean isEmpty() {
        BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
        if (adp == null) return true;
        return adp.getLeftBound() > adp.getRightBound() || adp.getTopBound() > adp.getBottomBound();
    }

    // 清除适配器
    private void clearAdapter() {
        getServiceManager().unregister(BaseLattAdapter.KEY);
        layoutEngine.reset();
        withService(HolderManager.KEY, HolderManager::clear);
        withService(SizeManager.KEY, SizeManager::clear);
    }
}
