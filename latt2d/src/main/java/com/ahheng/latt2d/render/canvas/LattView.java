/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d.render.canvas;

import android.content.Context;
import android.graphics.Canvas;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Choreographer;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import com.ahheng.latt2d.LayoutModel;
import com.ahheng.latt2d.render.AndroidViewRenderer;
import com.ahheng.latt2d.render.FreezePaneDividerStyle;
import com.ahheng.latt2d.render.LineFreezePaneDividerStyle;
import com.ahheng.latt2d.service.DebugPanel;
import com.ahheng.latt2d.service.EventListenerManager;
import com.ahheng.latt2d.service.FreezePanes;
import com.ahheng.latt2d.service.HolderManager;
import com.ahheng.latt2d.service.LayoutEngine;
import com.ahheng.latt2d.service.LayoutScope;
import com.ahheng.latt2d.service.MergeManager;
import com.ahheng.latt2d.service.MergeRect;
import com.ahheng.latt2d.service.PrefetchHolderManager;
import com.ahheng.latt2d.service.Scheduler;
import com.ahheng.latt2d.service.ServiceManager;
import com.ahheng.latt2d.service.SizeManager;
import com.ahheng.latt2d.service.UpdateService;
import com.ahheng.latt2d.service.UserInputHandler;
import com.ahheng.latt2d.service.Viewport;
import com.ahheng.latt2d.service.impl.LattDebugPanel;
import com.ahheng.latt2d.service.impl.LattScheduler;
import com.ahheng.latt2d.service.impl.LattUserInputEdgeEffect;
import com.ahheng.latt2d.service.impl.LattUserInputHandler;
import com.ahheng.latt2d.service.impl.holder.BaseLattAdapter;
import com.ahheng.latt2d.service.impl.holder.BaseLattHolder;


// 单元格画布
// 不需要线程安全
public class LattView extends View implements AndroidViewRenderer {

    private Scheduler scheduler; // 核心调度器
    private UserInputHandler userInputHandler; // 用户输入处理器
    private LattUserInputEdgeEffect edgeEffect; // 边缘触摸效果
    private FreezePaneDividerStyle freezePaneDividerStyle; // 冻结窗格分割线样式
    private LayoutScope scope; // 布局作用域
    private LattDebugPanel debugPanel; // 调试面板(仅调试期间存在实例)
    private boolean debugEnabled; // 调试面板开关
    private long prepStart; // 事务计时起点
    private boolean frameScheduled; // 帧回调是否已挂载
    private final Choreographer choreographer = Choreographer.getInstance(); // 帧回调驱动器
    private boolean requestLayout; // 在事务期间请求布局
    private int renderStamp; // 排版/绘制去重戳计数器

    private boolean firstStart = true; // 是否首次启动
    private boolean seekEnabled; // 是否有待 onLayout 执行的距离无关跳转
    private int seekCol; // 冷启动列号
    private int seekRow; // 冷启动行号
    private float seekDx; // 冷启动水平像素偏移
    private float seekDy; // 冷启动垂直像素偏移
    private boolean snapEnabled; // 是否有待 onLayout 执行的吸附

    private TouchTarget touchTargets; // 触摸目标链表(每个目标绑定一组指针)

    // 触摸目标(持有者 + 指针位集合)
    private static class TouchTarget {
        LattHolder holder; // 命中的单元格
        int pointerIdBits; // 绑定的指针位集合
        TouchTarget next; // 下一个目标
    }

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
            BaseLattAdapter adp = getServiceManager().get(Adapter.KEY);
            if (adp != null) adp.onBindLattHolder(holder, col, row);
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
        public void clearHolders() {
        }
        @Override
        public void refresh() {
            LattView.this.requestLayout();
        }
    };

    // 布局阶段监听器
    private LayoutScope.LayoutEventListener layoutEventListener = new LayoutScope.LayoutEventListener() {
        @Override
        public void onEnterScope(LayoutScope scope) {
            // 最外层事务开始，记录准备耗时起点
            if (debugPanel != null && scope.getDepth() == 1) {
                prepStart = System.nanoTime();
            }
        }
        @Override
        public void onExitScope(LayoutScope scope) {
            // 只在最外层事务闭合时统一处理，嵌套的内层结束一律跳过
            if (!scope.isIdle()) {
                return;
            }
            LayoutEngine le = getServiceManager().get(LayoutEngine.KEY);
            if (le != null) layoutAll();
            if (requestLayout) {
                requestLayout = false;
                requestLayout();
            } else {
                invalidate(); // 数据与位置已就绪，重绘
            }
            PrefetchHolderManager phm = getServiceManager().get(PrefetchHolderManager.KEY);
            if (phm != null && phm.hasPending()) {
                // 预取区在运行
                postFrame();
            }
            // 准备耗时结算(含画布排版与失效调度)
            if (debugPanel != null && prepStart != 0) {
                debugPanel.notePrepTime(System.nanoTime() - prepStart);
                prepStart = 0;
            }
        }
    };

    // 帧回调(预取消化等帧级任务由这里驱动)
    private final Choreographer.FrameCallback frameCallback = new Choreographer.FrameCallback() {
        @Override
        public void doFrame(long frameTimeNanos) {
            frameScheduled = false;
            PrefetchHolderManager phm = getServiceManager().get(PrefetchHolderManager.KEY);
            if (phm != null) {
                phm.drain();
                if (phm.hasPending()) {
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
        scope = getServiceManager().get(LayoutScope.KEY);
        getServiceManager().register(Viewport.KEY, viewport);
        getServiceManager().register(UserInputHandler.KEY, (
            userInputHandler = new LattUserInputHandler(context))
        );
        getServiceManager().register(LattUserInputEdgeEffect.KEY, (
            edgeEffect = new LattUserInputEdgeEffect(context))
        );
        freezePaneDividerStyle = new LineFreezePaneDividerStyle(context);
        getServiceManager().get(EventListenerManager.KEY).subscribe(LayoutScope.LayoutEventListener.KEY, layoutEventListener);
        setClickable(true); // 画布端自行消费触摸
        SizeManager sm = getServiceManager().get(SizeManager.KEY);
        if (sm != null) {
            // 默认 80dp * 45dp
            sm.setDefaultWidth((int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 80, getResources().getDisplayMetrics()));
            sm.setDefaultHeight((int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 45, getResources().getDisplayMetrics()));
        }
    }

    @Override
    public FreezePaneDividerStyle getFreezePaneDividerStyle() {
        return freezePaneDividerStyle;
    }

    @Override
    public void setFreezePaneDividerStyle(FreezePaneDividerStyle style) {
        freezePaneDividerStyle = style;
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        // 默认复用父布局给出的尺寸作为理想尺寸(EXACTLY/AT_MOST 直接填满,UNSPECIFIED 沿用当前尺寸)
        setMeasuredDimension(
                resolveSize(measureIdeal(widthMeasureSpec, getWidth()), widthMeasureSpec),
                resolveSize(measureIdeal(heightMeasureSpec, getHeight()), heightMeasureSpec));
    }

    // 取父布局给出的尺寸(UNSPECIFIED 时退回当前尺寸)
    private int measureIdeal(int spec, int current) {
        return MeasureSpec.getMode(spec) == MeasureSpec.UNSPECIFIED ? current : MeasureSpec.getSize(spec);
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        Adapter adp = getAdapter();
        if (adp != null) {
            if (seekEnabled) {
                // 用户跳转
                seekEnabled = false;
                scheduler.seek(seekCol, seekRow, seekDx, seekDy);
                firstStart = false;
            } else if (firstStart) {
                // 自动冷启动
                firstStart = false;
                scheduler.seek(adp.getLeftBound(), adp.getTopBound());
            }
            if (snapEnabled) {
                snapEnabled = false;
                scheduler.snap();
            }
        }
        UpdateService us = getServiceManager().get(UpdateService.KEY);
        if (us != null) us.flush(); // 消费更新请求
        LayoutEngine le = getServiceManager().get(LayoutEngine.KEY);
        if (le != null) layoutAll();
    }

    // 全部窗格排版
    private void layoutAll() {
        SizeManager sm = getServiceManager().get(SizeManager.KEY);
        HolderManager hm = getServiceManager().get(HolderManager.KEY);
        if (sm == null || hm == null) return;
        LayoutEngine le = getServiceManager().get(LayoutEngine.KEY);
        if (le == null) return;
        MergeManager mm = getServiceManager().get(MergeManager.KEY);
        boolean hasMerge = mm != null && mm.hasMerges();
        FreezePanes fp = getServiceManager().get(FreezePanes.KEY);
        int contentLeft = getPaddingLeft();
        int contentTop = getPaddingTop();
        int width = scheduler.getWindowWidth();
        int height = scheduler.getWindowHeight();
        int freezeWidth = fp != null ? fp.getFreezeWidth() : 0;
        int freezeHeight = fp != null ? fp.getFreezeHeight() : 0;
        int bodyWidth = width - freezeWidth;
        int bodyHeight = height - freezeHeight;
        int stamp = ++renderStamp;
        if (bodyWidth > 0 && bodyHeight > 0) {
            layoutPane(le.getLayoutModel(), contentLeft + freezeWidth, contentTop + freezeHeight,
                    stamp, hasMerge, sm, hm, mm);
        }
        if (fp != null) {
            if (freezeWidth > 0 && bodyHeight > 0) {
                layoutPane(fp.getLeftLayoutModel(), contentLeft, contentTop + freezeHeight,
                        stamp, hasMerge, sm, hm, mm);
            }
            if (freezeWidth > 0 && freezeHeight > 0) {
                layoutPane(fp.getFirstLayoutModel(), contentLeft, contentTop,
                        stamp, hasMerge, sm, hm, mm);
            }
            if (freezeHeight > 0 && bodyWidth > 0) {
                layoutPane(fp.getTopLayoutModel(), contentLeft + freezeWidth, contentTop,
                        stamp, hasMerge, sm, hm, mm);
            }
        }
    }

    // 单个窗格排版
    private void layoutPane(LayoutModel model, float baseX, float baseY, int stamp, boolean hasMerge,
                            SizeManager sm, HolderManager hm, MergeManager mm) {
        if (model == null || model.isEmpty()) return;
        int col = model.colStart;
        float x = baseX + model.offsetX;
        while (col <= model.colEnd) {
            int row = model.rowStart;
            int width = sm.getColWidth(col);
            float y = baseY + model.offsetY;
            while (row <= model.rowEnd) {
                int height = sm.getRowHeight(row);
                BaseLattHolder holder = hm.getActiveHolder(col, row);
                if (holder != null) {
                    if (hasMerge) {
                        if (holder.getRenderStamp() == stamp) {
                            y += height;
                            if (row == model.rowEnd) break;
                            row++;
                            continue;
                        }
                        holder.setRenderStamp(stamp);
                        MergeRect rect = mm.getMergeByMaster(LayoutEngine.toId(holder.getCol(), holder.getRow()));
                        if (rect != null) {
                            holder.layout(getColX(rect.colStart), getRowY(rect.rowStart),
                                    mm.sumWidth(rect.colStart, rect.colEnd),
                                    mm.sumHeight(rect.rowStart, rect.rowEnd));
                        } else {
                            holder.layout(x, y, width, height);
                        }
                    } else {
                        holder.layout(x, y, width, height);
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
    }

    @Override
    protected void onDraw(Canvas canvas) {
        // 遍历各窗格调度绘制(坐标信任单元格自己的排版结果)
        HolderManager hm = getServiceManager().get(HolderManager.KEY);
        if (hm == null) return;
        LayoutEngine le = getServiceManager().get(LayoutEngine.KEY);
        if (le == null) return;
        int save = canvas.save();
        if (debugPanel != null) {
            debugPanel.onPreDraw();
        } else {
            // 非调试期间裁剪视窗，避免画进内边距区域
            canvas.clipRect(scheduler.getWindowLeft(), scheduler.getWindowTop(),
                    scheduler.getWindowLeft() + scheduler.getWindowWidth(),
                    scheduler.getWindowTop() + scheduler.getWindowHeight());
        }
        MergeManager mm = getServiceManager().get(MergeManager.KEY);
        boolean hasMerge = mm != null && mm.hasMerges();
        FreezePanes fp = getServiceManager().get(FreezePanes.KEY);
        int contentLeft = scheduler.getWindowLeft();
        int contentTop = scheduler.getWindowTop();
        int contentRight = contentLeft + scheduler.getWindowWidth();
        int contentBottom = contentTop + scheduler.getWindowHeight();
        int freezeWidth = fp != null ? fp.getFreezeWidth() : 0;
        int freezeHeight = fp != null ? fp.getFreezeHeight() : 0;
        int stamp = ++renderStamp;
        drawPane(canvas, le.getLayoutModel(), contentLeft + freezeWidth, contentTop + freezeHeight,
                contentRight, contentBottom, stamp, hasMerge, hm);
        if (fp != null) {
            drawPane(canvas, fp.getLeftLayoutModel(), contentLeft, contentTop + freezeHeight,
                    contentLeft + freezeWidth, contentBottom, stamp, hasMerge, hm);
            drawPane(canvas, fp.getFirstLayoutModel(), contentLeft, contentTop,
                    contentLeft + freezeWidth, contentTop + freezeHeight, stamp, hasMerge, hm);
            drawPane(canvas, fp.getTopLayoutModel(), contentLeft + freezeWidth, contentTop,
                    contentRight, contentTop + freezeHeight, stamp, hasMerge, hm);
        }
        if (edgeEffect.draw(canvas)) {
            postInvalidateOnAnimation();
        }
        canvas.restoreToCount(save);
        drawFreezePaneDivider(canvas);
        if (debugPanel != null) debugPanel.onPostDraw(canvas);
    }

    // 绘制单个窗格
    private void drawPane(Canvas canvas, LayoutModel model, int left, int top, int right, int bottom,
                          int stamp, boolean hasMerge, HolderManager hm) {
        if (model == null || model.isEmpty() || left >= right || top >= bottom) return;
        int save = canvas.save();
        canvas.clipRect(left, top, right, bottom);
        int col = model.colStart;
        while (col <= model.colEnd) {
            int row = model.rowStart;
            while (row <= model.rowEnd) {
                BaseLattHolder holder = hm.getActiveHolder(col, row);
                if (holder != null && (!hasMerge || holder.getRenderStamp() != stamp)) {
                    holder.setRenderStamp(stamp);
                    LattHolder lattHolder = (LattHolder) holder;
                    float l = lattHolder.getLeft();
                    float t = lattHolder.getTop();
                    canvas.translate(l, t);
                    lattHolder.draw(canvas);
                    canvas.translate(-l, -t);
                }
                if (row == model.rowEnd) break;
                row++;
            }
            if (col == model.colEnd) break;
            col++;
        }
        canvas.restoreToCount(save);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (debugPanel != null && debugPanel.onTouchEvent(event)) {
            return true; // 面板消费，网格当无事发生
        }
        if (scheduler.isEmpty()) {
            return super.onTouchEvent(event);
        }

        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            userInputHandler.requestDisallowInterceptTouchEvent(false);
            userInputHandler.onTouchEvent(event);
            edgeEffect.finish();
            clearTouchTargets();
            addTouchTarget(findHolderAt(event.getX(), event.getY()),
                    1 << event.getPointerId(0), event, 0);
            return true;
        }
        if (!userInputHandler.isDisallowIntercept()) {
            userInputHandler.onTouchEvent(event);
        }

        if (action == MotionEvent.ACTION_POINTER_DOWN) {
            if (!userInputHandler.isDisallowIntercept()) {
                int index = event.getActionIndex();
                addTouchTarget(findHolderAt(event.getX(index), event.getY(index)),
                        1 << event.getPointerId(index), event, index);
            }
            return true;
        }

        if (action == MotionEvent.ACTION_MOVE) {
            if (!userInputHandler.isDisallowIntercept() && userInputHandler.isInteracting()) {
                cancelTouchTargets();
            } else {
                dispatchMoveToTargets(event);
            }
            return true;
        }

        if (action == MotionEvent.ACTION_POINTER_UP) {
            releasePointer(event);
            return true;
        }

        if (action == MotionEvent.ACTION_UP) {
            int pointerIndex = event.getActionIndex() < event.getPointerCount() ? event.getActionIndex() : 0;
            for (TouchTarget t = touchTargets; t != null; t = t.next) {
                int idx = findTargetPointerIndex(event, t.pointerIdBits);
                if (idx < 0) idx = pointerIndex;
                dispatchHolderEvent(t, MotionEvent.ACTION_UP, event.getX(idx), event.getY(idx));
            }
            clearTouchTargets();
            userInputHandler.requestDisallowInterceptTouchEvent(false);
            edgeEffect.release();
            postInvalidateOnAnimation();
            return true;
        }

        if (action == MotionEvent.ACTION_CANCEL) {
            cancelTouchTargets();
            userInputHandler.requestDisallowInterceptTouchEvent(false);
            edgeEffect.release();
            postInvalidateOnAnimation();
            return true;
        }

        return true;
    }

    // 取持有者已有的目标
    private TouchTarget getTouchTarget(LattHolder holder) {
        for (TouchTarget t = touchTargets; t != null; t = t.next) {
            if (t.holder == holder) {
                return t;
            }
        }
        return null;
    }

    // 添加目标(已有目标则并入指针位)，并向持有者派发按下
    private TouchTarget addTouchTarget(LattHolder holder, int pointerIdBits, MotionEvent event, int index) {
        if (holder == null) {
            return null;
        }
        TouchTarget target = getTouchTarget(holder);
        if (target != null) {
            target.pointerIdBits |= pointerIdBits;
            return target;
        }
        target = new TouchTarget();
        target.holder = holder;
        target.pointerIdBits = pointerIdBits;
        target.next = touchTargets;
        touchTargets = target;
        MotionEvent down = MotionEvent.obtain(event.getDownTime(), event.getEventTime(),
                MotionEvent.ACTION_DOWN, event.getX(index) - holder.getLeft(),
                event.getY(index) - holder.getTop(), 0);
        holder.dispatchTouch(down);
        down.recycle();
        return target;
    }

    // 按目标首指针构造单元格事件并派发移动
    private void dispatchMoveToTargets(MotionEvent event) {
        for (TouchTarget t = touchTargets; t != null; t = t.next) {
            int index = findTargetPointerIndex(event, t.pointerIdBits);
            if (index < 0) {
                continue;
            }
            MotionEvent move = MotionEvent.obtain(event.getDownTime(), event.getEventTime(),
                    MotionEvent.ACTION_MOVE, event.getX(index) - t.holder.getLeft(),
                    event.getY(index) - t.holder.getTop(), 0);
            t.holder.dispatchTouch(move);
            move.recycle();
        }
    }

    // 取目标第一个指针在当前事件中的索引
    private int findTargetPointerIndex(MotionEvent event, int pointerIdBits) {
        for (int i = 0; i < event.getPointerCount(); i++) {
            if ((pointerIdBits & (1 << event.getPointerId(i))) != 0) {
                return i;
            }
        }
        return -1;
    }

    // 指针抬起:最后一指抬起时结束该目标
    private void releasePointer(MotionEvent event) {
        int index = event.getActionIndex();
        int bit = 1 << event.getPointerId(index);
        for (TouchTarget t = touchTargets; t != null; t = t.next) {
            if ((t.pointerIdBits & bit) == 0) {
                continue;
            }
            t.pointerIdBits &= ~bit;
            if (t.pointerIdBits != 0) {
                return;
            }
            dispatchHolderEvent(t, MotionEvent.ACTION_UP, event.getX(index), event.getY(index));
            removeTouchTarget(t);
            return;
        }
    }

    // 向持有者派发带视图坐标的结束事件(平移为单元格本地坐标)
    private void dispatchHolderEvent(TouchTarget target, int action, float viewX, float viewY) {
        long now = SystemClock.uptimeMillis();
        MotionEvent event = MotionEvent.obtain(now, now, action,
                viewX - target.holder.getLeft(), viewY - target.holder.getTop(), 0);
        target.holder.dispatchTouch(event);
        event.recycle();
    }

    // 取消全部目标(派发取消事件)
    private void cancelTouchTargets() {
        long now = SystemClock.uptimeMillis();
        MotionEvent cancel = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, 0, 0, 0);
        for (TouchTarget t = touchTargets; t != null; t = t.next) {
            t.holder.dispatchTouch(cancel);
        }
        cancel.recycle();
        touchTargets = null;
    }

    // 移除单个目标
    private void removeTouchTarget(TouchTarget target) {
        TouchTarget prev = null;
        for (TouchTarget t = touchTargets; t != null; t = t.next) {
            if (t == target) {
                if (prev == null) {
                    touchTargets = t.next;
                } else {
                    prev.next = t.next;
                }
                return;
            }
            prev = t;
        }
    }

    // 清空目标(取消待触发的长按)
    private void clearTouchTargets() {
        for (TouchTarget t = touchTargets; t != null; t = t.next) {
            t.holder.cancelTouch();
        }
        touchTargets = null;
    }

    // 获取服务管理器
    @Override
    public ServiceManager getServiceManager() {
        return scheduler.getServiceManager();
    }

    // 获取核心调度器
    @Override
    public Scheduler getScheduler() {
        return scheduler;
    }

    // 获取适配器
    public Adapter getAdapter() {
        return (Adapter) getServiceManager().get(Adapter.KEY);
    }

    // 设置适配器
    public void setAdapter(Adapter adapter) {
        if (scope != null && !scope.isIdle()) {
            throw new IllegalStateException("不能在布局过程中修改适配器");
        }
        cancelUserInput();
        clearTouchTargets();
        scheduler.setAdapter(adapter);
        firstStart = true;
        seekEnabled = false;
        snapEnabled = false;
        UpdateService us = getServiceManager().get(UpdateService.KEY);
        if (us != null) us.clear(); // 换适配器时丢弃旧数据域遗留的脏请求
        requestLayout();
    }

    // 命中单元格
    private LattHolder findHolderAt(float viewX, float viewY) {
        HolderManager hm = getServiceManager().get(HolderManager.KEY);
        if (hm == null) return null;
        try {
            int col = findColumn(viewX);
            int row = findRow(viewY);
            return (LattHolder) hm.getActiveHolder(col, row);
        } catch (RuntimeException e) {
            return null; // 坐标落在适配器范围外
        }
    }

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

    // 事务期间挂起布局请求，闭合后统一执行
    @Override
    public void requestLayout() {
        if (scope != null && scope.getDepth() != 0) {
            requestLayout = true;
            return;
        }
        super.requestLayout();
    }

    // 更新视窗范围
    private void updateBounds() {
        scheduler.setViewSize(getWidth(), getHeight());
        scheduler.setWindowRect(getPaddingLeft(), getPaddingTop(), getWidth() - getPaddingRight(), getHeight() - getPaddingBottom());
    }

    public void requestDisallowInterceptTouchEvent(boolean disallowIntercept) {
        userInputHandler.requestDisallowInterceptTouchEvent(disallowIntercept);
    }

    // 调试面板开关(面板仅调试期间存在实例)
    public void setDebugPanelEnabled(boolean enabled) {
        if (enabled) {
            if (debugPanel == null) {
                debugPanel = new LattDebugPanel(getContext());
                debugPanel.setRedrawAction(this::invalidate);
                getServiceManager().register(DebugPanel.KEY, debugPanel);
            }
            debugPanel.start();
        } else {
            if (debugPanel != null) {
                debugPanel.end();
                getServiceManager().unregister(DebugPanel.KEY);
                debugPanel = null;
            }
            prepStart = 0; // 事务中途关闭时丢弃未结算的计时起点
        }
        debugEnabled = enabled;
        invalidate(); // 主动重绘一次，开关立即生效
    }

    // 是否启用调试面板
    public boolean isDebugPanelEnabled() {
        return debugEnabled;
    }

    // 距离无关跳转(渲染层延迟到 onLayout 执行)
    @Override
    public void seek(int col, int row) {
        seek(col, row, 0, 0);
    }

    @Override
    public void seek(int col, int row, float dx, float dy) {
        seekEnabled = true;
        snapEnabled = false;
        seekCol = col;
        seekRow = row;
        seekDx = dx;
        seekDy = dy;
        requestLayout();
    }

    // 将视窗吸附回数据边界内(渲染层延迟到 onLayout 执行)
    @Override
    public void snap() {
        snapEnabled = true;
        cancelAnimator();
        requestLayout();
    }

    @Override
    public void computeScroll() {
        if (userInputHandler.computeScroll()) {
            invalidate(); // 续杯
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

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        PrefetchHolderManager phm = getServiceManager().get(PrefetchHolderManager.KEY);
        if (phm != null && phm.hasPending()) {
            // 预取区在运行
            postFrame();
        }
        if (debugPanel != null) {
            debugPanel.start();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        cancelFrame();
        clearTouchTargets();
        if (debugPanel != null) debugPanel.end();
        cancelUserInput();
        prepStart = 0; // 分离时丢弃未结算的计时起点
    }

    // 单元格(数据单元，子类携带数据并绘制自身内容)
    public static class LattHolder extends BaseLattHolder {

        private LattView view; // 宿主视图

        private static final long LONG_PRESS_TIMEOUT = 400L; // 长按判定时长

        private float downX; // 按下横坐标(单元格坐标)
        private float downY; // 按下纵坐标(单元格坐标)
        private boolean clickCandidate; // 是否为点击候选
        private float touchSlop; // 触发滑动的最小位移
        private final Runnable longPressRunnable = () -> {
            if (clickCandidate) {
                clickCandidate = false;
                onLongClick();
            }
        }; // 待触发的长按回调

        // 绑定宿主视图
        private void bind(LattView view) {
            this.view = view;
        }

        // 处理触摸(单击与长按由单元格自身判定)
        public void dispatchTouch(MotionEvent event) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                downX = event.getX();
                downY = event.getY();
                clickCandidate = true;
                if (touchSlop == 0 && view != null) {
                    touchSlop = ViewConfiguration.get(view.getContext()).getScaledTouchSlop();
                }
                if (view != null) {
                    view.postDelayed(longPressRunnable, LONG_PRESS_TIMEOUT);
                }
            } else if (action == MotionEvent.ACTION_MOVE) {
                if (Math.abs(event.getX() - downX) > touchSlop
                        || Math.abs(event.getY() - downY) > touchSlop) {
                    clickCandidate = false;
                    cancelLongPress();
                }
            } else if (action == MotionEvent.ACTION_UP) {
                cancelLongPress();
                if (clickCandidate) {
                    clickCandidate = false;
                    onClick();
                }
            } else if (action == MotionEvent.ACTION_CANCEL) {
                cancelLongPress();
                clickCandidate = false;
            }
            onTouchEvent(event);
        }

        // 取消待触发的长按
        public void cancelTouch() {
            cancelLongPress();
            clickCandidate = false;
        }

        // 摘除长按回调
        private void cancelLongPress() {
            if (view != null) {
                view.removeCallbacks(longPressRunnable);
            }
        }

        // 默认拒绝测量，直接使用提供的尺寸参数
        @Override
        public void onMeasure(boolean hasFixedWidth, boolean hasFixedHeight, int width, int height) {
            setMeasuredDimension(width, height);
        }

        // 绘制单元格(画布已平移到单元格左上角，裁剪自身区域后交给 onDraw)
        public void draw(Canvas canvas) {
            int saveCount = canvas.save();
            canvas.clipRect(0, 0, getWidth(), getHeight());
            onDraw(canvas);
            canvas.restoreToCount(saveCount);
        }

        // 绘制内容(画布已平移并裁剪到单元格区域)
        public void onDraw(Canvas canvas) {
        }

        // 触摸事件(坐标已平移到单元格本地)
        public void onTouchEvent(MotionEvent event) {
        }

        // 单元格被点击
        public void onClick() {
        }

        // 单元格被长按
        public void onLongClick() {
        }

        // 请求重绘
        @Override
        public void invalidate() {
            if (view != null) {
                view.invalidate();
            }
        }

        // 请求宿主不要拦截事件
        public void requestDisallowInterceptTouchEvent(boolean disallowIntercept) {
            if (view != null) {
                view.requestDisallowInterceptTouchEvent(disallowIntercept);
            }
        }

        // 回收时解绑宿主视图
        @Override
        public void onRecycled() {
            cancelLongPress();
            view = null;
        }

    }

    // 适配器
    public static abstract class Adapter extends BaseLattAdapter<LattHolder> {

        @Override
        public abstract LattView.LattHolder onCreateLattHolder(int type);

        @Override
        public abstract void onBindLattHolder(LattView.LattHolder holder, int col, int row);

    }

}
