/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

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
import com.ahheng.latt2d.render.AndroidViewRenderer;
import com.ahheng.latt2d.service.DebugPanel;
import com.ahheng.latt2d.service.EventListenerManager;
import com.ahheng.latt2d.service.HolderManager;
import com.ahheng.latt2d.service.LayoutEngine;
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
import com.ahheng.latt2d.service.LayoutScope;
import com.ahheng.latt2d.service.MergeManager;
import com.ahheng.latt2d.service.MergeRect;
import com.ahheng.latt2d.service.impl.holder.BaseLattAdapter;
import com.ahheng.latt2d.service.impl.holder.BaseLattHolder;

import java.util.Objects;

// 单元格布局
// 不需要线程安全
public class LattLayout extends ViewGroup implements AndroidViewRenderer {

    private Scheduler scheduler; // 核心调度器
    private UserInputHandler userInputHandler; // 用户输入处理器
    private LayoutScope scope; // 布局作用域
    private LattDebugPanel debugPanel; // 调试面板(仅调试期间存在实例)
    private boolean debugEnabled; // 调试面板开关
    private boolean clipToPaddingSaved; // 调试面板开启前的内边距裁剪状态
    private long prepStart; // 事务计时起点
    private Choreographer choreographer; // 帧回调驱动器
    private boolean frameScheduled; // 帧回调是否已挂载
    private boolean requestLayout; // 请求布局
    private int renderStamp; // 排版/测量去重戳计数器

    private LattUserInputEdgeEffect edgeEffect; // 边缘触摸效果

    private boolean firstStart = true; // 是否首次启动
    private boolean seekEnabled; // 是否有待 onLayout 执行的距离无关跳转
    private int seekCol; // 冷启动列号
    private int seekRow; // 冷启动行号
    private float seekDx; // 冷启动水平像素偏移
    private float seekDy; // 冷启动垂直像素偏移
    private boolean snapEnabled; // 是否有待 onLayout 执行的吸附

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
            LattHolder h = (LattHolder) holder;
            if (h.contentView.getLayoutParams() == null) {
                h.contentView.setLayoutParams(new ViewGroup.MarginLayoutParams(-2, -2));
            }
            return holder;
        }
        @Override
        public void clearHolders() {
            removeAllViews();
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
            if (requestLayout) {
                // 直接合并到下一次 onLayout 时
                requestLayout = false;
                requestLayout();
            } else {
                // 可能没什么用，兜底一下
                LayoutEngine le = getServiceManager().get(LayoutEngine.KEY);
                if (le != null) layout(le.getLayoutModel()); // 立即排版
            }
            PrefetchHolderManager phm = getServiceManager().get(PrefetchHolderManager.KEY);
            if (phm != null && phm.hasPending()) {
                // 预取区在运作
                postFrame();
            }
            // 准备耗时结算(含视图排版与刷新调度)
            if (debugPanel != null && prepStart != 0) {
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
            PrefetchHolderManager phm = getServiceManager().get(PrefetchHolderManager.KEY);
            if (phm != null) {
                phm.drain();
                if (phm.hasPending()) {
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
        scope = getServiceManager().get(LayoutScope.KEY);
        getServiceManager().register(Viewport.KEY, viewport);
        UpdateService us = getServiceManager().get(UpdateService.KEY);
        if (us != null) us.setLayoutRequester(this::requestLayout);
        userInputHandler = new LattUserInputHandler(context);
        getServiceManager().register(UserInputHandler.KEY, userInputHandler);
        getServiceManager().register(LattUserInputEdgeEffect.KEY, (
            edgeEffect = new LattUserInputEdgeEffect(context))
        );
        getServiceManager().get(EventListenerManager.KEY).subscribe(LayoutScope.LayoutEventListener.KEY, layoutEventListener);
        SizeManager sm = getServiceManager().get(SizeManager.KEY);
        if (sm != null) {
            // 默认 80dp * 45dp
            sm.setDefaultWidth((int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 80, getResources().getDisplayMetrics()));
            sm.setDefaultHeight((int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 45, getResources().getDisplayMetrics()));
        }
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        Adapter adp = getAdapter();
        if (adp != null) {
            if (seekEnabled) {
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
        if (us != null) us.flush(); // 统一消费合并后的脏区域更新
        requestLayout = false;
        LayoutEngine leNow = getServiceManager().get(LayoutEngine.KEY);
        if (leNow != null) layout(leNow.getLayoutModel());
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        // 默认复用父布局给出的尺寸作为理想尺寸(EXACTLY/AT_MOST 直接填满,UNSPECIFIED 沿用当前尺寸)
        setMeasuredDimension(
                resolveSize(measureIdeal(widthMeasureSpec, getWidth()), widthMeasureSpec),
                resolveSize(measureIdeal(heightMeasureSpec, getHeight()), heightMeasureSpec));
        if (requestLayout) {
            // 单元格可能会被 addView，不知道是哪个单元格，这里补一下测量
            // 否则被添加的 View 不会被布局、显示
            // 比如单元格内容是布局，自己动态添加 View 时
            LayoutEngine le = getServiceManager().get(LayoutEngine.KEY);
            if (le != null) measure(le.getLayoutModel());
        }
    }

    // 取父布局给出的尺寸(UNSPECIFIED 时退回当前尺寸)
    private int measureIdeal(int spec, int current) {
        return MeasureSpec.getMode(spec) == MeasureSpec.UNSPECIFIED ? current : MeasureSpec.getSize(spec);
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
        requestLayout = true; // 无条件发放，避免存在漏掉的子孙 View
        if (scope != null && scope.getDepth() != 0) {
            return;
        }
        super.requestLayout();
    }

    // 视窗排版
    private void layout(LayoutModel model) {
        SizeManager sm = getServiceManager().get(SizeManager.KEY);
        HolderManager hm = getServiceManager().get(HolderManager.KEY);
        if (sm == null || hm == null) return;
        MergeManager mm = getServiceManager().get(MergeManager.KEY);
        boolean hasMerge = mm != null && mm.hasMerges();
        int stamp = ++renderStamp;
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
        // 不管是谁发布的更新事件，最好还是刷新一下
        postInvalidateOnAnimation();
    }

    // 视窗测量
    private void measure(LayoutModel model) {
        SizeManager sm = getServiceManager().get(SizeManager.KEY);
        HolderManager hm = getServiceManager().get(HolderManager.KEY);
        if (sm == null || hm == null) return;
        MergeManager mm = getServiceManager().get(MergeManager.KEY);
        boolean hasMerge = mm != null && mm.hasMerges();
        int stamp = ++renderStamp;
    	int col = model.colStart;
        while (col <= model.colEnd) {
            int width = sm.getColWidth(col);
            int row = model.rowStart;
            while (row <= model.rowEnd) {
                int height = sm.getRowHeight(row);
                LattHolder holder = (LattHolder) hm.getActiveHolder(col, row);
                if (holder != null) {
                    if (hasMerge) {
                        if (holder.getRenderStamp() == stamp) {
                            if (row == model.rowEnd) break;
                            row++;
                            continue;
                        }
                        holder.setRenderStamp(stamp);
                        MergeRect rect = mm.getMergeByMaster(LayoutEngine.toId(holder.getCol(), holder.getRow()));
                        if (rect != null) {
                            holder.measure(true, true,
                                    mm.sumWidth(rect.colStart, rect.colEnd),
                                    mm.sumHeight(rect.rowStart, rect.rowEnd));
                        } else {
                            holder.measure(true, true, width, height);
                        }
                    } else {
                        holder.measure(true, true, width, height);
                    }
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
        scheduler.setViewSize(getWidth(), getHeight());
        scheduler.setWindowRect(getPaddingLeft(), getPaddingTop(), getWidth() - getPaddingRight(), getHeight() - getPaddingBottom());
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
    	scheduler.setAdapter(adapter);
        firstStart = true;
        seekEnabled = false;
        snapEnabled = false;
        UpdateService us = getServiceManager().get(UpdateService.KEY);
        if (us != null) us.discardPending();
        requestLayout();
    }

    // 调试面板开关(面板仅调试期间存在实例)
    public void setDebugPanelEnabled(boolean enabled) {
        if (enabled) {
            if (debugPanel == null) {
                debugPanel = new LattDebugPanel(getContext());
                debugPanel.setRedrawAction(this::invalidate);
                getServiceManager().register(DebugPanel.KEY, debugPanel);
            }
            if (!debugEnabled) {
                // 调试面板绘制在左上角，开启期间不裁剪内边距，关闭后恢复原状态
                clipToPaddingSaved = getClipToPadding();
                setClipToPadding(false);
            }
            debugPanel.start();
        } else {
            if (debugPanel != null) {
                debugPanel.end();
                getServiceManager().unregister(DebugPanel.KEY);
                debugPanel = null;
            }
            prepStart = 0; // 事务中途关闭时丢弃未结算的计时起点
            if (debugEnabled) {
                setClipToPadding(clipToPaddingSaved);
            }
        }
        debugEnabled = enabled;
        invalidate(); // 主动重绘一次，开关立即生效
    }

    // 是否启用调试面板
    public boolean isDebugPanelEnabled() {
        return debugEnabled;
    }

    // 距离无关跳转(立即执行；若窗口尺寸尚未就绪未生效则暂存到 onLayout 补执行)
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
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) {
            return false;
        }
        if (userInputHandler != null && userInputHandler.isDisallowIntercept()) {
            return false; // 已申请不拦截时父容器绝不拦截
        }
        return !scheduler.isEmpty() && isInteracting();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        return !scheduler.isEmpty();
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        if (debugPanel != null && debugPanel.onTouchEvent(event)) {
            return true; // 面板消费,子视图当无事发生
        }
        if (!scheduler.isEmpty()) {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN || !userInputHandler.isDisallowIntercept()) {
                userInputHandler.onTouchEvent(event);
            }
        }
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            edgeEffect.finish();
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            edgeEffect.release();
            postInvalidateOnAnimation();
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

    // 绘制前后对接调试面板(面板仅调试期间存在)
    @Override
    protected void dispatchDraw(Canvas canvas) {
        if (debugPanel != null) debugPanel.onPreDraw();
        super.dispatchDraw(canvas);
        if (edgeEffect.draw(canvas)) {
            postInvalidateOnAnimation();
        }
        if (debugPanel != null) debugPanel.onPostDraw(canvas);
    }

    public void requestDisallowInterceptTouchEvent(boolean disallowIntercept) {
        super.requestDisallowInterceptTouchEvent(disallowIntercept);
        userInputHandler.requestDisallowInterceptTouchEvent(disallowIntercept);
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
        if (debugPanel != null) debugPanel.end();
        cancelUserInput();
        prepStart = 0; // 分离时丢弃未结算的计时起点
    }

    // 单元格
    public static class LattHolder extends BaseLattHolder {

        public final View contentView; // 内容

        public LattHolder(View view) {
            Objects.requireNonNull(view, "内容组件不能为空");
            contentView = view;
        }

        @Override
        public void invalidate() {
            contentView.invalidate();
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

        // 位置以内容视图为准(View 布局状态是排版的最终结果，也是事件分发变换的依据)
        @Override
        public float getLeft() {
            return contentView.getLeft();
        }

        @Override
        public float getTop() {
            return contentView.getTop();
        }

    }

    // 适配器
    public static abstract class Adapter extends BaseLattAdapter<LattHolder> {

        @Override
        public abstract LattLayout.LattHolder onCreateLattHolder(int type);

        @Override
        public abstract void onBindLattHolder(LattLayout.LattHolder holder, int col, int row);

    }

}