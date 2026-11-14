package com.ahheng.latt2d.render.view;

import android.content.Context;
import android.graphics.Canvas;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Choreographer;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import com.ahheng.latt2d.LayoutModel;
import com.ahheng.latt2d.map.intmap.IntIntMap;
import com.ahheng.latt2d.map.longmap.LongObjectMap;
import com.ahheng.latt2d.map.longqueue.LongQueue;
import com.ahheng.latt2d.service.DebugPanel;
import com.ahheng.latt2d.service.EventListenerManager;
import com.ahheng.latt2d.service.HolderManager;
import com.ahheng.latt2d.service.LayoutEngine;
import com.ahheng.latt2d.service.Recorder;
import com.ahheng.latt2d.service.Scheduler;
import com.ahheng.latt2d.service.ServiceManager;
import com.ahheng.latt2d.service.SizeManager;
import com.ahheng.latt2d.service.UserInputHandler;
import com.ahheng.latt2d.service.Viewport;
import com.ahheng.latt2d.service.impl.LattDebugPanel;
import com.ahheng.latt2d.service.impl.LattScheduler;
import com.ahheng.latt2d.service.impl.LattUserInputHandler;
import com.ahheng.latt2d.service.impl.event.LattHolderEventListener;
import com.ahheng.latt2d.service.impl.holder.BaseLattAdapter;
import com.ahheng.latt2d.service.impl.holder.BaseLattHolder;

import java.util.ArrayDeque;

// 单元格画布
// 非线程安全:所有公开方法必须在主线程调用(同步串行是 UI 系统的通用常识，不提供任何同步保障)
// 与 LattLayout 的区别:单元格不挂载为子视图，排版后由 onDraw 遍历布局模型调度绘制，
// float 坐标直传画布不做取整，单元格默认拒绝测量(直接使用提供的尺寸参数)
public class LattView extends View {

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
    private long prepStart; // 事务计时起点
    private boolean frameScheduled; // 帧回调是否已挂载
    private final Choreographer choreographer = Choreographer.getInstance(); // 帧回调驱动器

    private boolean firstStart = true; // 是否首次启动
    private boolean seekEnabled; // 距离无关跳转
    private int seekCol; // 冷启动列号
    private int seekRow; // 冷启动行号
    private float seekDx; // 冷启动水平像素偏移
    private float seekDy; // 冷启动垂直像素偏移

    private LattHolder touchTarget; // 触摸命中的单元格
    private final int[] touchTargetPos = new int[2]; // 命中单元格的锚点
    private final float[] touchTargetLoc = new float[2]; // 命中单元格的内容坐标
    private float touchDownX; // 按下横坐标
    private float touchDownY; // 按下纵坐标
    private boolean isClickCandidate; // 是否为点击候选
    private Runnable longPressRunnable; // 待触发的长按回调
    private int touchSlop; // 触发滑动的最小位移
    private long longPressTimeout = 400L; // 长按判定时长
    private boolean disallowIntercept; // 是否禁止拦截事件(不处理输入，让单元格接管事件)

    // 视窗(画布端:单元格不挂载为子视图，进出场无事可做)
    private Viewport viewport = new Viewport() {
        @Override
        public void enterHolder(BaseLattHolder holder) {
        }
        @Override
        public void exitHolder(BaseLattHolder holder) {
        }
        @Override
        public void bindHolder(BaseLattHolder holder, int col, int row) {
            ((LattHolder) holder).bind(LattView.this);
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
            return holder;
        }
        @Override
        public void layoutHolders(LayoutModel model) {
            layout(model);
        }
        @Override
        public void clearHolders() {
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
            // 准备耗时结算(含画布排版与失效调度)
            if (prepStart != 0) {
                debugPanel.notePrepTime(System.nanoTime() - prepStart);
                prepStart = 0;
            }
            invalidate(); // 数据与位置已就绪，重绘
            HolderManager hm = getServiceManager().get(HolderManager.KEY);
            if (hm != null && hm.hasPrefetchPending()) {
                // 预取区在运行
                postFrame();
            }
        }
    };

    // 帧回调(预取消化等帧级任务由这里驱动)
    private final Choreographer.FrameCallback frameCallback = new Choreographer.FrameCallback() {
        @Override
        public void doFrame(long frameTimeNanos) {
            frameScheduled = false;
            HolderManager hm = getServiceManager().get(HolderManager.KEY);
            if (hm != null) {
                hm.drainPrefetch();
                if (hm.hasPrefetchPending()) {
                    postFrame();
                }
            }
        }
    };

    public LattView(Context context) {
        super(context);
        init(context);
    }
    public LattView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }
    private void init(Context context) {
    	scheduler = new LattScheduler();
        scheduler.init(new ServiceManager());
        recorder = getServiceManager().get(Recorder.KEY);
        getServiceManager().register(Viewport.KEY, viewport);
        userInputHandler = new LattUserInputHandler(context);
        getServiceManager().register(UserInputHandler.KEY, userInputHandler);
        debugPanel = new LattDebugPanel(context);
        getServiceManager().register(DebugPanel.KEY, debugPanel);
        getServiceManager().get(EventListenerManager.KEY).subscribe(Recorder.LayoutEventListener.KEY, layoutEventListener);
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        setClickable(true); // 画布端自行消费触摸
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

    // 视窗排版(float 坐标直传，不做取整)
    private void layout(LayoutModel model) {
        SizeManager sm = getServiceManager().get(SizeManager.KEY);
        HolderManager hm = getServiceManager().get(HolderManager.KEY);
        if (sm == null || hm == null) return;
    	int col = model.colStart;
        float x = getPaddingLeft() + model.offsetX;
        while (col <= model.colEnd) {
            int row = model.rowStart;
            int width = sm.getColWidth(col);
            float y = getPaddingTop() + model.offsetY;
            while (row <= model.rowEnd) {
                int height = sm.getRowHeight(row);
                BaseLattHolder holder = hm.getActiveHolder(col, row);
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
    }

    @Override
    protected void onDraw(Canvas canvas) {
        // 遍历布局模型调度绘制(不遍历活跃区本身)
        SizeManager sm = getServiceManager().get(SizeManager.KEY);
        HolderManager hm = getServiceManager().get(HolderManager.KEY);
        if (sm == null || hm == null) return;
        LayoutEngine le = getServiceManager().get(LayoutEngine.KEY);
        LayoutModel model = le != null ? le.getLayoutModel() : null;
        if (model == null) return;
        debugPanel.onPreDraw();
        // 视窗级裁剪:非调试模式裁剪到视窗范围，避免画进内边距区域(调试模式放开，便于观察越界)
        if (!debugEnabled) {
            canvas.clipRect(scheduler.getWindowLeft(), scheduler.getWindowTop(),
                    scheduler.getWindowLeft() + scheduler.getWindowWidth(),
                    scheduler.getWindowTop() + scheduler.getWindowHeight());
        }
        int col = model.colStart;
        float x = getPaddingLeft() + model.offsetX;
        while (col <= model.colEnd) {
            int row = model.rowStart;
            int width = sm.getColWidth(col);
            float y = getPaddingTop() + model.offsetY;
            while (row <= model.rowEnd) {
                int height = sm.getRowHeight(row);
                BaseLattHolder holder = hm.getActiveHolder(col, row);
                if (holder != null) {
                    LattHolder lattHolder = (LattHolder) holder;
                    if (lattHolder.unboundedDrawing) {
                        // 申请了不限制绘制范围:平移直绘，无局部裁剪
                        canvas.translate(x, y);
                        lattHolder.draw(canvas, width, height);
                        canvas.translate(-x, -y);
                    } else {
                        // 默认:局部裁剪到单元格自身范围(裁剪无逆向，经画板保存与恢复撤销；偏移仍走逆向)
                        int saveCount = canvas.save();
                        canvas.clipRect(x, y, x + width, y + height);
                        canvas.translate(x, y);
                        lattHolder.draw(canvas, width, height);
                        canvas.translate(-x, -y);
                        canvas.restoreToCount(saveCount);
                    }
                }
                y += height;
                if (row == model.rowEnd) break;
                row++;
            }
            x += width;
            if (col == model.colEnd) break;
            col++;
        }
        debugPanel.onPostDraw(canvas);
    }

    // 触摸事件:命中单元格则转发给单元格，同时处理点击/长按/滚动判定
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (scheduler.isEmpty()) {
            return super.onTouchEvent(event);
        }

        int action = event.getActionMasked();
        userInputHandler.onTouchEvent(event);

        if (action == MotionEvent.ACTION_DOWN) {
            disallowIntercept = false;
            userInputHandler.requestDisallowInterceptTouchEvent(false);

            touchTarget = findHolderAt(event.getX(), event.getY(), touchTargetPos, touchTargetLoc);

            if (touchTarget != null) {
                MotionEvent holderEvent = toHolderEvent(event);
                touchTarget.onTouchEvent(holderEvent);
                holderEvent.recycle();
            }
            touchDownX = event.getX();
            touchDownY = event.getY();
            isClickCandidate = true;

            removeLongPress();
            longPressRunnable = () -> {
                if (touchTarget != null && !userInputHandler.isInteracting()) {
                    touchTarget.onLongClick();
                    isClickCandidate = false;
                }
            };
            postDelayed(longPressRunnable, longPressTimeout);

            return true;
        }

        if (touchTarget != null) {
            boolean isScrolling = userInputHandler.isInteracting();
            boolean intercepted = !disallowIntercept && isScrolling;

            MotionEvent holderEvent = toHolderEvent(event);
            if (intercepted || action == MotionEvent.ACTION_CANCEL) {
                holderEvent.setAction(MotionEvent.ACTION_CANCEL);
                touchTarget.onTouchEvent(holderEvent);
                holderEvent.recycle();
                resetTouchTarget();
                removeLongPress();
                isClickCandidate = false;
            } else {
                touchTarget.onTouchEvent(holderEvent);
                holderEvent.recycle();

                if (action == MotionEvent.ACTION_MOVE) {
                    if (Math.abs(event.getX() - touchDownX) > touchSlop
                            || Math.abs(event.getY() - touchDownY) > touchSlop) {
                        isClickCandidate = false;
                        removeLongPress();
                    }
                }
            }
        }

        if (action == MotionEvent.ACTION_UP) {
            removeLongPress();
            if (touchTarget != null && isClickCandidate && !userInputHandler.isInteracting()) {
                touchTarget.onClick();
            }
            resetTouchTarget();
        }

        return true;
    }

    // 查找视图坐标命中的单元格，同时输出锚点与内容坐标
    private LattHolder findHolderAt(float viewX, float viewY, int[] outPos, float[] outLoc) {
        SizeManager sm = getServiceManager().get(SizeManager.KEY);
        HolderManager hm = getServiceManager().get(HolderManager.KEY);
        LayoutEngine le = getServiceManager().get(LayoutEngine.KEY);
        if (sm == null || hm == null || le == null) return null;
        LayoutModel model = le.getLayoutModel();
        if (model == null) return null;
        float x = getPaddingLeft() + model.offsetX;
        int col = model.colStart;
        while (col <= model.colEnd) {
            float y = getPaddingTop() + model.offsetY;
            int width = sm.getColWidth(col);
            int row = model.rowStart;
            while (row <= model.rowEnd) {
                int height = sm.getRowHeight(row);
                if (viewX >= x && viewX < x + width && viewY >= y && viewY < y + height) {
                    if (outPos != null) {
                        outPos[0] = col;
                        outPos[1] = row;
                    }
                    if (outLoc != null) {
                        // 转回内容坐标，兼容触摸事件转换
                        outLoc[0] = x - getPaddingLeft();
                        outLoc[1] = y - getPaddingTop();
                    }
                    return (LattHolder) hm.getActiveHolder(col, row);
                }
                y += height;
                if (row == model.rowEnd) break;
                row++;
            }
            x += width;
            if (col == model.colEnd) break;
            col++;
        }
        return null;
    }

    // 视图事件坐标转换为单元格本地坐标
    private MotionEvent toHolderEvent(MotionEvent viewEvent) {
        MotionEvent holderEvent = MotionEvent.obtain(viewEvent);
        float offsetX = getPaddingLeft() + touchTargetLoc[0];
        float offsetY = getPaddingTop() + touchTargetLoc[1];
        holderEvent.offsetLocation(-offsetX, -offsetY);
        return holderEvent;
    }

    // 重置触摸目标与坐标缓存
    private void resetTouchTarget() {
        touchTarget = null;
        touchTargetPos[0] = 0;
        touchTargetPos[1] = 0;
        touchTargetLoc[0] = 0;
        touchTargetLoc[1] = 0;
    }

    // 移除待触发的长按回调
    private void removeLongPress() {
        if (longPressRunnable != null) {
            removeCallbacks(longPressRunnable);
            longPressRunnable = null;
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
        cancelUserInput();
        resetTouchTarget();
    	scheduler.setAdapter(adapter);
        firstStart = true;
        seekEnabled = false;
        invalidate();
    }

    // 父容器拦截开关(View 未声明此方法，仅供 Holder 与外部调用透传输入处理器)
    public void requestDisallowInterceptTouchEvent(boolean disallowIntercept) {
        this.disallowIntercept = disallowIntercept;
        userInputHandler.requestDisallowInterceptTouchEvent(disallowIntercept);
    }

    // 设置用户列宽(最高权威，立即生效)
    public void setUserWidth(int col, int width, int gravity) {
        scheduler.setUserWidth(col, width, gravity);
    }

    // 设置用户行高(最高权威，立即生效)
    public void setUserHeight(int row, int height, int gravity) {
        scheduler.setUserHeight(row, height, gravity);
    }

    // 删除用户列宽记录(回退测量/默认值)
    public void deleteUserWidth(int col, int gravity) {
        getServiceManager().withService(SizeManager.KEY, sm -> sm.deleteUserWidth(col, gravity));
    }

    // 删除用户行高记录(回退测量/默认值)
    public void deleteUserHeight(int row, int gravity) {
        getServiceManager().withService(SizeManager.KEY, sm -> sm.deleteUserHeight(row, gravity));
    }

    // 设置默认列宽
    public void setDefaultWidth(int width) {
        scheduler.setDefaultWidth(width);
    }

    // 设置默认行高
    public void setDefaultHeight(int height) {
        scheduler.setDefaultHeight(height);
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
        return getOriginalLayoutModel().newInstance();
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

    // 获取单元格管理器
    private HolderManager getHolderManager() {
        HolderManager hm = getServiceManager().get(HolderManager.KEY);
        if (hm == null) {
            throw new IllegalStateException("单元格管理器未就绪");
        }
        return hm;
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
    public void computeScroll() {
        if (userInputHandler.computeScroll()) {
            invalidate(); // 续杯
        }
    }

    // 检查数据边界是否为空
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

    // 挂载帧回调(已在帧队列中则跳过)
    private void postFrame() {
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
        removeLongPress();
        resetTouchTarget();
        debugPanel.end();
        cancelUserInput();
    }

    // 单元格(数据单元，子类携带数据并绘制自身内容)
    public static class LattHolder extends BaseLattHolder {

        private LattView view; // 宿主视图
        public boolean unboundedDrawing; // 请求不限制自己的绘制范围(true 时 LattView 不裁剪该单元格)

        // 绑定宿主视图
        void bind(LattView view) {
            this.view = view;
        }

        // 拒绝测量，直接使用提供的尺寸参数
        @Override
        public void onMeasure(boolean hasFixedWidth, boolean hasFixedHeight, int width, int height) {
            setMeasuredDimension(width, height);
        }

        // 绘制内容(画布已平移到单元格左上角)
        public void draw(Canvas canvas, int width, int height) {
        }

        // 触摸事件(坐标已平移到单元格本地)
        public boolean onTouchEvent(MotionEvent event) {
            return false;
        }

        // 单元格被点击
        public boolean onClick() {
            return false;
        }

        // 单元格被长按
        public boolean onLongClick() {
            return false;
        }

        // 请求重绘
        public void postInvalidate() {
            if (view == null) {
                throw new IllegalStateException("单元格不在宿主视图内，无法请求重绘");
            }
            view.invalidate();
        }

        // 请求宿主不要拦截事件
        public void requestDisallowInterceptTouchEvent(boolean disallowIntercept) {
            if (view == null) {
                throw new IllegalStateException("单元格不在宿主视图内，无法调整事件拦截");
            }
            view.requestDisallowInterceptTouchEvent(disallowIntercept);
        }

        // 回收时解绑宿主视图
        @Override
        public void onRecycled() {
            view = null;
        }

    }

    // 适配器
    public static abstract class Adapter extends BaseLattAdapter<LattHolder> {}

}
