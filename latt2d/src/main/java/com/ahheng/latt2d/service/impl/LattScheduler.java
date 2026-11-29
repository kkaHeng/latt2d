package com.ahheng.latt2d.service.impl;

import com.ahheng.latt2d.LayoutModel;
import com.ahheng.latt2d.service.EventListenerManager;
import com.ahheng.latt2d.service.HolderManager;
import com.ahheng.latt2d.service.LayoutEngine;
import com.ahheng.latt2d.service.Recorder;
import com.ahheng.latt2d.service.Scheduler;
import com.ahheng.latt2d.service.ServiceManager;
import com.ahheng.latt2d.service.SizeManager;
import com.ahheng.latt2d.service.impl.event.LattEventListenerManager;
import com.ahheng.latt2d.service.impl.holder.BaseLattAdapter;
import com.ahheng.latt2d.service.impl.holder.LattHolderManager;
import com.ahheng.latt2d.util.WindowRect;

// 核心调度器
// 谷歌会把所有摸多线程的人打飞
// 我怎么会为了错误的行为去让所有正常人支付代价？
public class LattScheduler extends BaseService implements Scheduler {

    private LayoutEngine layoutEngine; // 布局引擎(软绑定)
    private WindowRect windowRect; // 视窗范围

    public LattScheduler() {
        windowRect = new WindowRect();
        layoutEngine = new LattLayoutEngine(new LayoutEngine.BoundaryInterface() {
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
        }, new LayoutEngine.PlatformInterface() {
            @Override
            public void enterCol(int col, int rowStart, int rowEnd) {
                withService(HolderManager.KEY, hm -> hm.enterCol(col, rowStart, rowEnd));
            }
            @Override
            public void exitCol(int col, int rowStart, int rowEnd) {
                withService(HolderManager.KEY, hm -> hm.exitCol(col, rowStart, rowEnd));
            }
            @Override
            public void enterRow(int row, int colStart, int colEnd) {
                withService(HolderManager.KEY, hm -> hm.enterRow(row, colStart, colEnd));
            }
            @Override
            public void exitRow(int row, int colStart, int colEnd) {
                withService(HolderManager.KEY, hm -> hm.exitRow(row, colStart, colEnd));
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
        });
    }

    @Override
    public void sync(float dx, float dy) {
        withService(Recorder.KEY, Recorder::startLayout);
        try {
            preSync();
            LayoutModel model = layoutEngine.getLayoutModel();
            int oldColStart = model.colStart;
            int oldRowStart = model.rowStart;
            int oldColEnd = model.colEnd;
            int oldRowEnd = model.rowEnd;
            layoutEngine.sync(dx, dy);
            withService(HolderManager.KEY, hm -> hm.exactly(
                oldColStart, oldRowStart, oldColEnd, oldRowEnd,
                model.colStart, model.rowStart, model.colEnd, model.rowEnd
            ));
        } finally {
            withService(Recorder.KEY, Recorder::endLayout);
        }
    }

    @Override
    public void seek(int col, int row, float dx, float dy) {
        withService(Recorder.KEY, Recorder::startLayout);
        try {
            preSync();
            LayoutModel model = layoutEngine.getLayoutModel();
            int oldColStart = model.colStart;
            int oldRowStart = model.rowStart;
            int oldColEnd = model.colEnd;
            int oldRowEnd = model.rowEnd;
            layoutEngine.seek(col, row, dx, dy);
            withService(HolderManager.KEY, hm -> hm.exactly(
                oldColStart, oldRowStart, oldColEnd, oldRowEnd,
                model.colStart, model.rowStart, model.colEnd, model.rowEnd
            ));
        } finally {
            withService(Recorder.KEY, Recorder::endLayout);
        }
    }

    private void preSync() {
    	// 裁剪濒死区与预取区，及时回收单元格，避免 diff 没有单元格而创建多余的
        withService(HolderManager.KEY, h -> {
            LayoutModel model = layoutEngine.getLayoutModel();
            int colStart = model.colStart;
            int rowStart = model.rowStart;
            int colEnd = model.colEnd;
            int rowEnd = model.rowEnd;
            h.clipDying(colStart, rowStart, colEnd, rowEnd);
            h.clipPrefetch(colStart, rowStart, colEnd, rowEnd);
        });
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
        boolean inRange = model.colStart >= left && model.colEnd <= right
                && model.rowStart >= top && model.rowEnd <= bottom;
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
        manager.register(Recorder.KEY, new LattRecorder());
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
        return windowRect.left;
    }

    @Override
    public int getWindowTop() {
        return windowRect.top;
    }

    @Override
    public int getWindowWidth() {
        return windowRect.width();
    }

    @Override
    public int getWindowHeight() {
        return windowRect.height();
    }

    @Override
    public int getWindowRight() {
        return windowRect.right;
    }

    @Override
    public int getWindowBottom() {
        return windowRect.bottom;
    }

    @Override
    public void setWindowRect(int left, int top, int right, int bottom) {
        windowRect.set(left, top, right, bottom);
        layoutEngine.setWindowWidth(windowRect.width());
        layoutEngine.setWindowHeight(windowRect.height());
        sync(0, 0);
    }

    @Override
    public boolean isEmpty() {
        BaseLattAdapter adp = getService(BaseLattAdapter.KEY);
        if (adp == null) return true;
        return adp.getLeftBound() > adp.getRightBound() ||
               adp.getTopBound() > adp.getBottomBound();
    }

    // 清除适配器
    private void clearAdapter() {
    	getServiceManager().unregister(BaseLattAdapter.KEY);
        layoutEngine.reset();
        withService(HolderManager.KEY, HolderManager::clear);
        withService(SizeManager.KEY, SizeManager::clear);
    }

}
