package com.ahheng.latt2d.render.layout;

import android.content.Context;
import android.graphics.Canvas;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Choreographer;
import android.view.View;
import android.view.MotionEvent;
import android.view.ViewGroup;

import com.ahheng.latt2d.LayoutModel;
import com.ahheng.latt2d.map.intmap.IntIntMap;
import com.ahheng.latt2d.map.longmap.LongObjectMap;
import com.ahheng.latt2d.map.longqueue.LongQueue;
import com.ahheng.latt2d.service.DebugPanel;
import com.ahheng.latt2d.service.EventListenerManager;
import com.ahheng.latt2d.service.HolderManager;
import com.ahheng.latt2d.service.LayoutEngine;
import com.ahheng.latt2d.service.Scheduler;
import com.ahheng.latt2d.service.ServiceManager;
import com.ahheng.latt2d.service.SizeManager;
import com.ahheng.latt2d.service.UserInputHandler;
import com.ahheng.latt2d.service.Viewport;
import com.ahheng.latt2d.service.impl.LattDebugPanel;
import com.ahheng.latt2d.service.impl.LattScheduler;
import com.ahheng.latt2d.service.impl.LattUserInputHandler;
import com.ahheng.latt2d.service.Recorder;
import com.ahheng.latt2d.service.impl.event.LattHolderEventListener;
import com.ahheng.latt2d.service.impl.holder.BaseLattAdapter;
import com.ahheng.latt2d.service.impl.holder.BaseLattHolder;

import java.util.ArrayDeque;
import java.util.Objects;

// 单元格布局
// 非线程安全:所有公开方法必须在主线程调用(同步串行是 UI 系统的通用常识，不提供任何同步保障)
public class LattLayout extends ViewGroup {

    public static final int DIMEN_GRAVITY_CENTER = LayoutEngine.DIMEN_GRAVITY_CENTER; // 居中对齐
    public static final int DIMEN_GRAVITY_START = LayoutEngine.DIMEN_GRAVITY_START; // 左/上对齐
    public static final int DIMEN_GRAVITY_END = LayoutEngine.DIMEN_GRAVITY_END; // 右/下对齐

    public static final int MEASURE_MODE_NONE = LayoutEngine.MEASURE_MODE_NONE; // 不测量
    public static final int MEASURE_MODE_WIDTH = LayoutEngine.MEASURE_MODE_WIDTH; // 测量宽度，高度走默认值
    public static final int MEASURE_MODE_HEIGHT = LayoutEngine.MEASURE_MODE_HEIGHT; // 测量高度，宽度走默认值

    private Scheduler scheduler; // 核心调度器
    private UserInputHandler userInputHandler; // 用户输入处理器
    private Recorder recorder; // 布局事务记录器
    private LattDebugPanel debugPanel; // 调试面板
    private boolean debugEnabled; // 调试面板开关
    private boolean clipToPaddingSaved; // 调试面板开启前的内边距裁剪状态
    private long prepStart; // 事务计时起点
    private Choreographer choreographer; // 帧回调驱动器
    private boolean frameScheduled; // 帧回调是否已挂载
    private boolean requestLayout; // 在事务期间请求布局

    private boolean firstStart = true; // 是否首次启动
    private boolean seekEnabled; // 距离无关跳转
    private int seekCol; // 冷启动列号
    private int seekRow; // 冷启动行号
    private float seekDx; // 冷启动水平像素偏移
    private float seekDy; // 冷启动垂直像素偏移

    // 视窗
    private Viewport viewport = new Viewport() {
        @Override
        public void enterHolder(BaseLattHolder holder) {
            LattHolder h = (LattHolder) holder;
            addViewInLayout(h.contentView, -1, h.contentView.getLayoutParams(), false);
        }
        @Override
        public void exitHolder(BaseLattHolder holder) {
            removeViewInLayout(((LattHolder) holder).contentView);
        }
        @Override
        public void bindHolder(BaseLattHolder holder, int col, int row) {
            getServiceManager().withService(Adapter.KEY, adp -> {
                adp.onBindLattHolder(holder, col, row);
            });
        }
        @Override
        public BaseLattHolder createHolder(int holderType) {
            BaseLattAdapter adp = getServiceManager().get(Adapter.KEY);
            if (adp == null) return null;
            BaseLattHolder holder = adp.onCreateLattHolder(holderType);
            if (holder == null) {
                return null; // 稀疏支持
            }
            if (!(holder instanceof LattHolder)) {
                throw new ClassCastException(holder.getClass().getName() + " 不是或不继承 " + LattHolder.class.getName());
            }
            LattHolder h = (LattHolder) holder;
            if (h.contentView.getLayoutParams() == null) {
                h.contentView.setLayoutParams(new ViewGroup.MarginLayoutParams(-2, -2));
            }
            return holder;
        }
        @Override
        public void layoutHolders(LayoutModel model) {
            layout(model);
        }
        @Override
        public void clearHolders() {
            removeAllViews();
        }
    };

    // 布局阶段监听器
    private Recorder.LayoutEventListener layoutEventListener = new Recorder.LayoutEventListener() {
        @Override
        public void onStartLayout(Recorder recorder) {
            // 最外层事务开始，记录准备耗时起点
            if (recorder.getCurrentDepth() == 1) {
                prepStart = System.nanoTime();
            }
        }
        @Override
        public void onEndLayout(Recorder recorder) {
            // 只在最外层事务闭合时统一处理，嵌套的内层结束一律跳过
            if (!recorder.isFullyClosed()) {
                return;
            }
            LayoutEngine le = getServiceManager().get(LayoutEngine.KEY);
            if (le != null) layout(le.getLayoutModel());
            if (requestLayout) {
                requestLayout = false;
                requestLayout();
            } else {
                // 不管是谁发布的更新事件，最好还是刷新一下
                postInvalidateOnAnimation();
            }
            HolderManager hm = getServiceManager().get(HolderManager.KEY);
            if (hm != null && hm.hasPrefetchPending()) {
                // 预取区在运作
                postFrame();
            }
            // 准备耗时结算(含视图排版与刷新调度)
            if (prepStart != 0) {
                debugPanel.notePrepTime(System.nanoTime() - prepStart);
                prepStart = 0;
            }
        }
    };

    // 帧回调
    private final Choreographer.FrameCallback frameCallback = new Choreographer.FrameCallback() {
        @Override
        public void doFrame(long frameTimeNanos) {
            frameScheduled = false;
            HolderManager hm = getServiceManager().get(HolderManager.KEY);
            if (hm != null) {
                hm.drainPrefetch();
                if (hm.hasPrefetchPending()) {
                    // 续杯
                    postFrame();
                }
            }
        }
    };

    public LattLayout(Context context) {
        super(context);
        init(context);
    }
    public LattLayout(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }
    private void init(Context context) {
    	scheduler = new LattScheduler();
        choreographer = Choreographer.getInstance();
        scheduler.init(new ServiceManager());
        recorder = getServiceManager().get(Recorder.KEY);
        getServiceManager().register(Viewport.KEY, viewport);
        userInputHandler = new LattUserInputHandler(context);
        getServiceManager().register(UserInputHandler.KEY, userInputHandler);
        debugPanel = new LattDebugPanel(context);
        debugPanel.setRedrawAction(this::invalidate);
        getServiceManager().register(DebugPanel.KEY, debugPanel);
        getServiceManager().get(EventListenerManager.KEY).subscribe(Recorder.LayoutEventListener.KEY, layoutEventListener);
        getServiceManager().withService(SizeManager.KEY, sm -> {
            // 默认 80dp * 45dp
            sm.setDefaultWidth((int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 80, getResources().getDisplayMetrics()));
            sm.setDefaultHeight((int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 45, getResources().getDisplayMetrics()));
        });
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        Adapter adp = getAdapter();
        if (adp != null) {
            if (seekEnabled) {
                // 用户冷启动
                seekEnabled = false;
                scheduler.seek(seekCol, seekRow, seekDx, seekDy);
            } else if (firstStart) {
                // 自动冷启动
                firstStart = false;
                scheduler.seek(adp.getLeftBound(), adp.getTopBound());
            }
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        if (requestLayout) {
            LayoutEngine le = getServiceManager().get(LayoutEngine.KEY);
            if (le != null) measure(le.getLayoutModel());
        }
    }

    // 内边距变化时同步刷新视窗边界
    @Override
    public void setPadding(int left, int top, int right, int bottom) {
        super.setPadding(left, top, right, bottom);
        updateBounds();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        updateBounds();
    }

    @Override
    public void requestLayout() {
        if (recorder != null && recorder.getCurrentDepth() != 0) {
            requestLayout = true;
            return;
        }
        super.requestLayout();
    }

    // 视窗排版
    private void layout(LayoutModel model) {
        SizeManager sm = getServiceManager().get(SizeManager.KEY);
        HolderManager hm = getServiceManager().get(HolderManager.KEY);
        if (sm == null || hm == null) return;
        // 小数部分只在原点截断一次，之后网格整体走纯整数，过零格不吸收误差
    	int x = (int) (getPaddingLeft() + model.offsetX);
        int col = model.colStart;
        while (col <= model.colEnd) {
            int row = model.rowStart;
            int width = sm.getColWidth(col);
            int y = (int) (getPaddingTop() + model.offsetY);
            while (row <= model.rowEnd) {
                int height = sm.getRowHeight(row);
                LattHolder holder = (LattHolder) hm.getActiveHolder(col, row);
                if (holder != null) {
                    holder.layout(x, y, width, height);
                }
                y += height;
                if (row == model.rowEnd) break;
                row++;
            }
            x += width;
            if (col == model.colEnd) break;
            col++;
        }
        postInvalidateOnAnimation();
    }

    // 视窗测量
    private void measure(LayoutModel model) {
        SizeManager sm = getServiceManager().get(SizeManager.KEY);
        HolderManager hm = getServiceManager().get(HolderManager.KEY);
        if (sm == null || hm == null) return;
    	int col = model.colStart;
        while (col <= model.colEnd) {
            int width = sm.getColWidth(col);
            int row = model.rowStart;
            while (row <= model.rowEnd) {
                int height = sm.getRowHeight(row);
                LattHolder holder = (LattHolder) hm.getActiveHolder(col, row);
                if (holder != null) {
                    holder.measure(true, true, width, height);
                }
                if (row == model.rowEnd) break;
                row++;
            }
            if (col == model.colEnd) break;
            col++;
        }
    }

    // 挂载帧回调(未附加窗口或已在帧队列中则跳过)
    private void postFrame() {
        if (!isAttachedToWindow()) return;
        if (!frameScheduled) {
            frameScheduled = true;
            choreographer.postFrameCallback(frameCallback);
        }
    }

    // 摘除帧回调
    private void cancelFrame() {
        if (frameScheduled) {
            frameScheduled = false;
            choreographer.removeFrameCallback(frameCallback);
        }
    }

    // 更新视窗范围
    private void updateBounds() {
        scheduler.setWindowRect(getPaddingLeft(), getPaddingTop(), getWidth() - getPaddingRight(), getHeight() - getPaddingBottom());
    }

    // 获取服务管理器
    public ServiceManager getServiceManager() {
    	return scheduler.getServiceManager();
    }

    // 获取适配器
    public Adapter getAdapter() {
    	return (Adapter) getServiceManager().get(Adapter.KEY);
    }

    // 设置适配器
    public void setAdapter(Adapter adapter) {
        if (recorder != null && !recorder.isFullyClosed()) {
            throw new IllegalStateException("不能在布局过程中修改适配器");
        }
        cancelUserInput();
    	scheduler.setAdapter(adapter);
        firstStart = true;
        seekEnabled = false;
        requestLayout();
    }

    // 设置用户列宽
    public void setUserWidth(int col, int width, int gravity) {
        scheduler.setUserWidth(col, width, gravity);
    }

    // 设置用户行高
    public void setUserHeight(int row, int height, int gravity) {
        scheduler.setUserHeight(row, height, gravity);
    }

    // 设置默认列宽
    public void setDefaultWidth(int width) {
        scheduler.setDefaultWidth(width);
    }

    // 设置默认行高
    public void setDefaultHeight(int height) {
        scheduler.setDefaultHeight(height);
    }

    // 删除用户列宽记录(回退测量/默认值)
    public void deleteUserWidth(int col, int gravity) {
        getServiceManager().withService(SizeManager.KEY, sm -> sm.deleteUserWidth(col, gravity));
    }

    // 删除用户行高记录(回退测量/默认值)
    public void deleteUserHeight(int row, int gravity) {
        getServiceManager().withService(SizeManager.KEY, sm -> sm.deleteUserHeight(row, gravity));
    }

    // 更新单元格(数据变化)
    public void update(int col, int row) {
        getServiceManager().withService(HolderManager.KEY, hm -> hm.update(col, row));
    }

    // 更新矩形范围(闭区间，数据变化)
    public void updateRange(int colStart, int rowStart, int colEnd, int rowEnd) {
        getServiceManager().withService(HolderManager.KEY, hm -> hm.updateRange(colStart, rowStart, colEnd, rowEnd));
    }

    // 更新整列(数据变化)
    public void updateColumn(int col) {
        getServiceManager().withService(HolderManager.KEY, hm -> hm.updateColumn(col));
    }

    // 更新整行(数据变化)
    public void updateRow(int row) {
        getServiceManager().withService(HolderManager.KEY, hm -> hm.updateRow(row));
    }

    // 更新全部数据(所有缓存实例重绑，测量记录全部失效)
    public void updateAll() {
        getServiceManager().withService(SizeManager.KEY, SizeManager::clearMeasured);
        getServiceManager().withService(HolderManager.KEY, HolderManager::recycleData);
        LayoutEngine le = getServiceManager().get(LayoutEngine.KEY);
        if (le == null) return;
        LayoutModel model = le.getLayoutModel();
        scheduler.seek(model.colStart, model.rowStart, model.offsetX, model.offsetY);
    }

    // 濒死区开关
    public void setDyingEnabled(boolean enabled) {
        getServiceManager().withService(HolderManager.KEY, hm -> hm.setDyingEnabled(enabled));
    }

    // 预取区开关
    public void setPrefetchEnabled(boolean enabled) {
        getServiceManager().withService(HolderManager.KEY, hm -> hm.setPrefetchEnabled(enabled));
    }

    // 设置濒死区扩展范围
    public void setDyingExpand(int expand) {
        getServiceManager().withService(HolderManager.KEY, hm -> hm.setDyingExpand(expand));
    }

    // 设置预取区扩展范围
    public void setPrefetchExpand(int expand) {
        getServiceManager().withService(HolderManager.KEY, hm -> hm.setPrefetchExpand(expand));
    }

    // 设置每帧预取数量上限
    public void setPrefetchPerFrame(int count) {
        getServiceManager().withService(HolderManager.KEY, hm -> hm.setPrefetchPerFrame(count));
    }

    // 调试面板开关
    public void setDebugPanelEnabled(boolean enabled) {
        if (enabled && !debugEnabled) {
            // 调试面板绘制在左上角，开启期间不裁剪内边距，关闭后恢复原状态
            clipToPaddingSaved = getClipToPadding();
            setClipToPadding(false);
        } else if (!enabled && debugEnabled) {
            setClipToPadding(clipToPaddingSaved);
        }
        debugEnabled = enabled;
        if (enabled) {
            debugPanel.start();
        } else {
            debugPanel.end();
        }
        invalidate(); // 主动重绘一次，开关立即生效
    }

    // 是否启用调试面板
    public boolean isDebugPanelEnabled() {
        return debugEnabled;
    }

    // 获取濒死区保留范围
    public int getDyingLeft() {
        return getHolderManager().getDyingLeft();
    }

    public int getDyingTop() {
        return getHolderManager().getDyingTop();
    }

    public int getDyingRight() {
        return getHolderManager().getDyingRight();
    }

    public int getDyingBottom() {
        return getHolderManager().getDyingBottom();
    }

    // 获取预取区范围
    public int getPrefetchLeft() {
        return getHolderManager().getPrefetchLeft();
    }

    public int getPrefetchTop() {
        return getHolderManager().getPrefetchTop();
    }

    public int getPrefetchRight() {
        return getHolderManager().getPrefetchRight();
    }

    public int getPrefetchBottom() {
        return getHolderManager().getPrefetchBottom();
    }

    // 检查预取队列是否仍有待消费的坐标
    public boolean hasPrefetchPending() {
        return getHolderManager().hasPrefetchPending();
    }

    // 获取指定坐标的活跃单元格
    public BaseLattHolder getActiveHolder(int col, int row) {
        return getHolderManager().getActiveHolder(col, row);
    }

    // 获取活跃单元格数量
    public int getActiveCount() {
        return getHolderManager().getActiveCount();
    }

    // 获取濒死单元格数量
    public int getDyingCount() {
        return getHolderManager().getDyingCount();
    }

    // 获取预取单元格数量
    public int getPrefetchCount() {
        return getHolderManager().getPrefetchCount();
    }

    // 获取回收池单元格数量
    public int getRecycledCount() {
        return getHolderManager().getRecycledCount();
    }

    // 获取预取队列历史峰值
    public int getPrefetchQueuePeak() {
        return getHolderManager().getPrefetchQueuePeak();
    }

    // 获取事件管理器
    public EventListenerManager getEventListenerManager() {
        return getServiceManager().get(EventListenerManager.KEY);
    }

    // 添加单元格事件监听器
    public void addLattHolderEventListener(LattHolderEventListener listener) {
        getServiceManager().withService(EventListenerManager.KEY, em -> em.subscribe(LattHolderEventListener.KEY, listener));
    }

    // 移除单元格事件监听器
    public void removeLattHolderEventListener(LattHolderEventListener listener) {
        getServiceManager().withService(EventListenerManager.KEY, em -> em.unsubscribe(LattHolderEventListener.KEY, listener));
    }

    // 替换活跃单元格容器(数据迁移到新容器)
    public void setActiveHolders(LongObjectMap<BaseLattHolder> map) {
        getHolderManager().setActiveHolders(map);
    }

    // 替换濒死单元格容器(数据迁移到新容器)
    public void setDyingHolders(LongObjectMap<BaseLattHolder> map) {
        getHolderManager().setDyingHolders(map);
    }

    // 替换预取单元格容器(数据迁移到新容器)
    public void setPrefetchHolders(LongObjectMap<BaseLattHolder> map) {
        getHolderManager().setPrefetchHolders(map);
    }

    // 替换预取队列(迁移未消费坐标)
    public void setPrefetchQueue(LongQueue queue) {
        getHolderManager().setPrefetchQueue(queue);
    }

    // 替换单元格回收池(迁移已回收实例)
    public void setRecycledHolders(LongObjectMap<ArrayDeque<BaseLattHolder>> map) {
        getHolderManager().setRecycledHolders(map);
    }

    // 替换用户列宽表(数据迁移到新容器)
    public void setUserWidths(IntIntMap map) {
        getServiceManager().withService(SizeManager.KEY, sm -> sm.setUserWidths(map));
    }

    // 替换用户行高表(数据迁移到新容器)
    public void setUserHeights(IntIntMap map) {
        getServiceManager().withService(SizeManager.KEY, sm -> sm.setUserHeights(map));
    }

    // 替换测量列宽表(数据迁移到新容器)
    public void setMeasuredWidths(IntIntMap map) {
        getServiceManager().withService(SizeManager.KEY, sm -> sm.setMeasuredWidths(map));
    }

    // 替换测量行高表(数据迁移到新容器)
    public void setMeasuredHeights(IntIntMap map) {
        getServiceManager().withService(SizeManager.KEY, sm -> sm.setMeasuredHeights(map));
    }

    // 获取指定列的视窗横坐标(视窗坐标系，含内边距与基础偏移)
    // 适用范围：目标列需在数据边界内；列宽可变无前缀和，距锚点越远逐格累加越久，
    // 这是可变尺寸的固有成本，不提供前缀和缓存
    public float getCellX(int col) {
        LayoutEngine le = getServiceManager().get(LayoutEngine.KEY);
        SizeManager sm = getServiceManager().get(SizeManager.KEY);
        if (le == null || sm == null) return 0;
        LayoutModel model = le.getLayoutModel();
        float x = getPaddingLeft() + model.offsetX;
        int c = model.colStart;
        while (c < col) {
            x += sm.getColWidth(c);
            c++;
        }
        while (c > col) {
            c--;
            x -= sm.getColWidth(c);
        }
        return x;
    }

    // 获取指定行的视窗纵坐标(视窗坐标系，含内边距与基础偏移)
    // 适用范围：目标行需在数据边界内；行高可变无前缀和，距锚点越远逐格累加越久，
    // 这是可变尺寸的固有成本，不提供前缀和缓存
    public float getCellY(int row) {
        LayoutEngine le = getServiceManager().get(LayoutEngine.KEY);
        SizeManager sm = getServiceManager().get(SizeManager.KEY);
        if (le == null || sm == null) return 0;
        LayoutModel model = le.getLayoutModel();
        float y = getPaddingTop() + model.offsetY;
        int r = model.rowStart;
        while (r < row) {
            y += sm.getRowHeight(r);
            r++;
        }
        while (r > row) {
            r--;
            y -= sm.getRowHeight(r);
        }
        return y;
    }

    // 查找视窗横坐标对应的逻辑列(视窗坐标系，含内边距与基础偏移)
    // 适用范围：仅视窗覆盖的范围可命中；列宽可变无前缀和，逐列累加为 O(视窗列数)，
    // 未命中返回 Integer.MIN_VALUE
    public int findColumn(float x) {
        LayoutEngine le = getServiceManager().get(LayoutEngine.KEY);
        SizeManager sm = getServiceManager().get(SizeManager.KEY);
        if (le == null || sm == null) return Integer.MIN_VALUE;
        LayoutModel model = le.getLayoutModel();
        if (model.colStart > model.colEnd) return Integer.MIN_VALUE;
        float px = x - getPaddingLeft();
        if (px < model.offsetX || px > model.offsetX + model.contentWidth) return Integer.MIN_VALUE;
        int col = model.colStart;
        float cellStart = model.offsetX;
        while (col <= model.colEnd) {
            int width = sm.getColWidth(col);
            if (px < cellStart + width) return col;
            cellStart += width;
            if (col == model.colEnd) break;
            col++;
        }
        return Integer.MIN_VALUE;
    }

    // 查找视窗纵坐标对应的逻辑行(视窗坐标系，含内边距与基础偏移)
    // 适用范围：仅视窗覆盖的范围可命中；行高可变无前缀和，逐行累加为 O(视窗行数)，
    // 未命中返回 Integer.MIN_VALUE
    public int findRow(float y) {
        LayoutEngine le = getServiceManager().get(LayoutEngine.KEY);
        SizeManager sm = getServiceManager().get(SizeManager.KEY);
        if (le == null || sm == null) return Integer.MIN_VALUE;
        LayoutModel model = le.getLayoutModel();
        if (model.rowStart > model.rowEnd) return Integer.MIN_VALUE;
        float py = y - getPaddingTop();
        if (py < model.offsetY || py > model.offsetY + model.contentHeight) return Integer.MIN_VALUE;
        int row = model.rowStart;
        float cellStart = model.offsetY;
        while (row <= model.rowEnd) {
            int height = sm.getRowHeight(row);
            if (py < cellStart + height) return row;
            cellStart += height;
            if (row == model.rowEnd) break;
            row++;
        }
        return Integer.MIN_VALUE;
    }

    // 获取生效列宽
    public int getColWidth(int col) {
        SizeManager sm = getServiceManager().get(SizeManager.KEY);
        return sm != null ? sm.getColWidth(col) : 0;
    }

    // 获取生效行高
    public int getRowHeight(int row) {
        SizeManager sm = getServiceManager().get(SizeManager.KEY);
        return sm != null ? sm.getRowHeight(row) : 0;
    }

    // 获取默认列宽
    public int getDefaultWidth() {
        SizeManager sm = getServiceManager().get(SizeManager.KEY);
        return sm != null ? sm.getDefaultWidth() : 0;
    }

    // 获取默认行高
    public int getDefaultHeight() {
        SizeManager sm = getServiceManager().get(SizeManager.KEY);
        return sm != null ? sm.getDefaultHeight() : 0;
    }

    // 获取指定列的测量模式
    public int getColMeasureMode(int col) {
        SizeManager sm = getServiceManager().get(SizeManager.KEY);
        return sm != null ? sm.getColMeasureMode(col) : MEASURE_MODE_NONE;
    }

    // 获取指定行的测量模式
    public int getRowMeasureMode(int row) {
        SizeManager sm = getServiceManager().get(SizeManager.KEY);
        return sm != null ? sm.getRowMeasureMode(row) : MEASURE_MODE_NONE;
    }

    // 获取原始输出模型(引擎内部引用，外部修改会直接污染引擎状态，谨慎使用)
    public LayoutModel getOriginalLayoutModel() {
        LayoutEngine le = getServiceManager().get(LayoutEngine.KEY);
        return le != null ? le.getLayoutModel() : null;
    }

    // 获取输出模型的副本(推荐读取方式)
    public LayoutModel getLayoutModel() {
        LayoutEngine le = getServiceManager().get(LayoutEngine.KEY);
        return le != null ? le.getLayoutModel().newInstance() : null;
    }

    // 是否触及数据左边界(像素级)
    public boolean isAtLeftBound() {
        LayoutEngine le = getServiceManager().get(LayoutEngine.KEY);
        return le != null && le.isAtLeftBound();
    }

    // 是否触及数据上边界(像素级)
    public boolean isAtTopBound() {
        LayoutEngine le = getServiceManager().get(LayoutEngine.KEY);
        return le != null && le.isAtTopBound();
    }

    // 是否触及数据右边界(像素级)
    public boolean isAtRightBound() {
        LayoutEngine le = getServiceManager().get(LayoutEngine.KEY);
        return le != null && le.isAtRightBound();
    }

    // 是否触及数据下边界(像素级)
    public boolean isAtBottomBound() {
        LayoutEngine le = getServiceManager().get(LayoutEngine.KEY);
        return le != null && le.isAtBottomBound();
    }

    // 设置水平滚动开关
    public void setHorizontalScrollEnabled(boolean enabled) {
        getServiceManager().withService(LayoutEngine.KEY, le -> le.setHorizontalScrollEnabled(enabled));
    }

    // 设置垂直滚动开关
    public void setVerticalScrollEnabled(boolean enabled) {
        getServiceManager().withService(LayoutEngine.KEY, le -> le.setVerticalScrollEnabled(enabled));
    }

    // 是否允许水平滚动
    public boolean isHorizontalScrollEnabled() {
        LayoutEngine le = getServiceManager().get(LayoutEngine.KEY);
        return le == null || le.isHorizontalScrollEnabled();
    }

    // 是否允许垂直滚动
    public boolean isVerticalScrollEnabled() {
        LayoutEngine le = getServiceManager().get(LayoutEngine.KEY);
        return le == null || le.isVerticalScrollEnabled();
    }

    // 获取刷新范围(视窗/濒死/预取的最大包围盒)
    public int getRefreshLeft() {
        return getHolderManager().getRefreshLeft();
    }

    public int getRefreshTop() {
        return getHolderManager().getRefreshTop();
    }

    public int getRefreshRight() {
        return getHolderManager().getRefreshRight();
    }

    public int getRefreshBottom() {
        return getHolderManager().getRefreshBottom();
    }

    // 获取单元格管理器
    private HolderManager getHolderManager() {
        HolderManager hm = getServiceManager().get(HolderManager.KEY);
        if (hm == null) {
            throw new IllegalStateException("单元格管理器未就绪");
        }
        return hm;
    }

    // 获取测量模式
    public int getMeasureMode() {
    	LayoutEngine le = getServiceManager().get(LayoutEngine.KEY);
        return le != null ? le.getMeasureMode() : MEASURE_MODE_NONE;
    }

    // 设置测量模式
    public void setMeasureMode(int mode) {
    	scheduler.setMeasureMode(mode);
    }

    // 距离无关跳转(冷启动)
    public void seek(int col, int row) {
        seek(col, row, 0, 0);
    }

    // 距离无关跳转(冷启动，可携带初始像素偏移)
    public void seek(int col, int row, float dx, float dy) {
    	seekEnabled = true;
        seekCol = col;
        seekRow = row;
        seekDx = dx;
        seekDy = dy;
        requestLayout();
    }

    // 将视窗吸附回数据边界内
    public void snap() {
        cancelAnimator();
        scheduler.snap();
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) {
            return false;
        }
        return !scheduler.isEmpty() && isInteracting();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        return !scheduler.isEmpty();
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        if (!scheduler.isEmpty()) {
            userInputHandler.onTouchEvent(event);
        }
        return super.dispatchTouchEvent(event);
    }

    @Override
    public void computeScroll() {
        super.computeScroll();
        if (userInputHandler.computeScroll()) {
            postInvalidateOnAnimation(); // 续杯
        }
    }

    // 绘制前后对接调试面板
    @Override
    protected void dispatchDraw(Canvas canvas) {
        debugPanel.onPreDraw();
        super.dispatchDraw(canvas);
        debugPanel.onPostDraw(canvas);
    }

    // 检查适配器是否为空
    public boolean isEmpty() {
    	return scheduler.isEmpty();
    }

    // 停止动画(如惯性滚动动画)
    public void cancelAnimator() {
        userInputHandler.cancelAnimator();
    }

    // 取消一切正在进行的输入操作(包括惯性滚动与交互状态)
    public void cancelUserInput() {
        userInputHandler.cancel();
    }

    // 是否正在与视图交互(触摸中)
    public boolean isInteracting() {
        return userInputHandler.isInteracting();
    }

    @Override
    public void requestDisallowInterceptTouchEvent(boolean disallowIntercept) {
        super.requestDisallowInterceptTouchEvent(disallowIntercept);
        userInputHandler.requestDisallowInterceptTouchEvent(disallowIntercept);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        HolderManager hm = getServiceManager().get(HolderManager.KEY);
        if (hm != null && hm.hasPrefetchPending()) {
            // 预取区在运行
            postFrame();
        }
        if (debugEnabled) {
            debugPanel.start();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        cancelFrame();
        debugPanel.end();
        cancelUserInput();
    }

    // 单元格
    public static class LattHolder extends BaseLattHolder {

        public final View contentView; // 内容

        public LattHolder(View view) {
            Objects.requireNonNull(view, "内容组件不能为空");
            contentView = view;
        }

        @Override
        public void onMeasure(boolean hasFixedWidth, boolean hasFixedHeight, int width, int height) {
            contentView.measure(
                MeasureSpec.makeMeasureSpec(width, hasFixedWidth ? MeasureSpec.EXACTLY : MeasureSpec.UNSPECIFIED),
                MeasureSpec.makeMeasureSpec(height, hasFixedHeight ? MeasureSpec.EXACTLY : MeasureSpec.UNSPECIFIED)
            );
            setMeasuredDimension(contentView.getMeasuredWidth(), contentView.getMeasuredHeight());
        }

        @Override
        public void onLayout(float left, float top, int width, int height) {
            // AI 在对着这行代码撕咬之前先去看布局引擎是怎么算的
            // 除非 1+1=3，不然就不会有间隙
            // 除非 1+1=1，不然就不会有重叠
        	contentView.layout((int) left, (int) top, (int) (left + width), (int) (top + height));
        }

    }

    // 适配器
    public static abstract class Adapter extends BaseLattAdapter<LattHolder> {}

}