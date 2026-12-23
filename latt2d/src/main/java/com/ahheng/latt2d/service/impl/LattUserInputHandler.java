/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d.service.impl;

import android.content.Context;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.Scroller;

import com.ahheng.latt2d.service.LayoutEngine;
import com.ahheng.latt2d.service.Scheduler;
import com.ahheng.latt2d.service.UserInputEdgeEffect;
import com.ahheng.latt2d.service.UserInputHandler;

// 用户输入处理器
public class LattUserInputHandler extends BaseService implements UserInputHandler {

    private Scroller scroller; // 惯性滚动器
    private GestureDetector gestureDetector; // 手势识别器
    private int minVelocity; // 触发甩动的最小速度
    private int maxVelocity; // 甩动速度上限(压缩到系统上限的 80%)

    private boolean disallowIntercept; // 是否禁止拦截事件(不处理输入，让单元格接管事件)
    private boolean interacting; // 是否正在与视图交互
    private int lastScrollerX; // 上次滚动位置(用于计算增量)
    private int lastScrollerY;
    private boolean absorbX; // 本次甩动水平轴是否已吸收速度
    private boolean absorbY; // 本次甩动垂直轴是否已吸收速度
    private boolean horizontalScrollEnabled = true; // 是否允许横向滚动
    private boolean verticalScrollEnabled = true; // 是否允许纵向滚动
    private boolean flingEnabled = true; // 是否允许松手后的惯性滚动

    private UserInputEdgeEffect edgeEffect; // 触摸边缘效果(缓存)

    public LattUserInputHandler(Context context) {
        scroller = new Scroller(context);
        ViewConfiguration vc = ViewConfiguration.get(context);
        minVelocity = vc.getScaledMinimumFlingVelocity();
        maxVelocity = (int) (vc.getScaledMaximumFlingVelocity() * 0.8f); // 取系统建议上限的 80%
        gestureDetector = new GestureDetector(context, new GestureListener());
        gestureDetector.setIsLongpressEnabled(false); // 不支持长按监听
        gestureDetector.setOnDoubleTapListener(null); // 关闭双击检测
    }

    // 分发触摸事件
    @Override
    public void onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();

        if (action == MotionEvent.ACTION_DOWN) {
            disallowIntercept = false;
            interacting = false;
            if (!scroller.isFinished()) scroller.abortAnimation();
            edgeEffect = getService(UserInputEdgeEffect.KEY);
        }

        if (disallowIntercept) return; // 禁止拦截期间不喂给手势识别器，杜绝网格自行滚动
        gestureDetector.onTouchEvent(event);

        if (action == MotionEvent.ACTION_CANCEL || action == MotionEvent.ACTION_UP) {
            disallowIntercept = false;
            interacting = false;
        }
    }

    @Override
    public boolean isInteracting() {
        return !disallowIntercept && interacting;
    }

    @Override
    public boolean isFlinging() {
        return !disallowIntercept && flingEnabled && !scroller.isFinished();
    }

    @Override
    public void requestDisallowInterceptTouchEvent(boolean disallowIntercept) {
        this.disallowIntercept = disallowIntercept;
        if (disallowIntercept) {
            interacting = false;
            cancelAnimator();
        }
    }

    @Override
    public boolean isDisallowIntercept() {
        return disallowIntercept;
    }

    @Override
    public boolean computeScroll() {
        if (!flingEnabled || !scroller.computeScrollOffset()) {
            return false; // 算完了，退出
        }
        int currX = scroller.getCurrX();
        int currY = scroller.getCurrY();
        // 不使用绝对坐标，使用帧间差值
        float dx = currX - lastScrollerX;
        float dy = currY - lastScrollerY;
        lastScrollerX = currX;
        lastScrollerY = currY;

        LayoutEngine le = getService(LayoutEngine.KEY);
        UserInputEdgeEffect edge = edgeEffect();
        boolean scrolled = false; // 算出本帧是否有滚动增量
        boolean blockedX = false; // 水平轴是否被边界挡住
        boolean blockedY = false; // 垂直轴是否被边界挡住
        // 撞边的轴丢弃增量并只吸收一次速度，另一轴继续惯性
        if (dx != 0 && isHorizontalScrollEnabled()) {
            if (le != null && ((dx > 0 && le.isAtLeftBound()) || (dx < 0 && le.isAtRightBound()))) {
                blockedX = true;
                if (!absorbX && edge != null) {
                    absorbX = true;
                    float v = scroller.getCurrVelocity();
                    edge.absorb(dx > 0 ? v : -v, 0);
                }
                dx = 0;
            } else {
                scrolled = true;
            }
        }
        if (dy != 0 && isVerticalScrollEnabled()) {
            if (le != null && ((dy > 0 && le.isAtTopBound()) || (dy < 0 && le.isAtBottomBound()))) {
                blockedY = true;
                if (!absorbY && edge != null) {
                    absorbY = true;
                    float v = scroller.getCurrVelocity();
                    edge.absorb(0, dy > 0 ? v : -v);
                }
                dy = 0;
            } else {
                scrolled = true;
            }
        }
        if (blockedX && blockedY) {
            scroller.abortAnimation(); // 两轴都被挡住，惯性无处可去
        }

        if (scrolled) {
            sync(dx, dy);
        }
        // 没移动也续杯，减速时会有一些帧无滚动
        return true;
    }

    // 同步布局,撞到边界时把未消费的增量交给边缘反馈
    private void sync(float dx, float dy) {
        float ox = 0, oy = 0;
        LayoutEngine le = getService(LayoutEngine.KEY);
        if (le != null) {
            if (dx > 0 && le.isAtLeftBound()) ox = dx;
            else if (dx < 0 && le.isAtRightBound()) ox = dx;
            if (dy > 0 && le.isAtTopBound()) oy = dy;
            else if (dy < 0 && le.isAtBottomBound()) oy = dy;
        }
        Scheduler s = getService(Scheduler.KEY);
        if (s != null) s.sync(dx, dy);
        if (ox != 0 || oy != 0) {
            UserInputEdgeEffect edge = edgeEffect();
            if (edge != null) edge.pull(ox, oy);
        }
    }

    // 获取边缘效果服务(触摸按下时已缓存,兜底再取一次)
    private UserInputEdgeEffect edgeEffect() {
        if (edgeEffect == null) edgeEffect = getService(UserInputEdgeEffect.KEY);
        return edgeEffect;
    }

    @Override
    public void cancel() {
        disallowIntercept = false;
        interacting = false;
        lastScrollerX = lastScrollerY = 0;
        absorbX = false;
        absorbY = false;
        cancelAnimator();
    }

    @Override
    public void cancelAnimator() {
        if (!scroller.isFinished()) scroller.abortAnimation();
    }

    @Override
    public void setHorizontalScrollEnabled(boolean enabled) {
        horizontalScrollEnabled = enabled;
    }

    @Override
    public void setVerticalScrollEnabled(boolean enabled) {
        verticalScrollEnabled = enabled;
    }

    @Override
    public boolean isHorizontalScrollEnabled() {
        return horizontalScrollEnabled;
    }

    @Override
    public boolean isVerticalScrollEnabled() {
        return verticalScrollEnabled;
    }

    @Override
    public void setFlingEnabled(boolean enabled) {
        flingEnabled = enabled;
        if (!enabled) {
            cancelAnimator();
        }
    }

    @Override
    public boolean isFlingEnabled() {
        return flingEnabled;
    }

    // 手势监听
    private class GestureListener extends GestureDetector.SimpleOnGestureListener {

        // 拖动:位移取反后同步布局(内容跟随手指)
        @Override
        public boolean onScroll(MotionEvent e1, MotionEvent e2, float distanceX, float distanceY) {
            boolean scrolled = false;
            float dx = 0, dy = 0;
            if (isHorizontalScrollEnabled()) {
                dx = -distanceX;
                scrolled = true;
            }
            if (isVerticalScrollEnabled()) {
                dy = -distanceY;
                scrolled = true;
            }
            interacting = scrolled;
            if (scrolled) {
                sync(dx, dy);
                return true;
            }
            return false;
        }

        @Override
        public boolean onFling(MotionEvent e1, MotionEvent e2, float velocityX, float velocityY) {
            if (!flingEnabled) {
                return false;
            }
            boolean flingX = false, flingY = false;

            if (isHorizontalScrollEnabled() && Math.abs(velocityX) >= minVelocity) {
                velocityX = velocityX < 0 ? Math.max(velocityX, -maxVelocity) : Math.min(velocityX, maxVelocity);
                flingX = true;
            } else {
                velocityX = 0;
            }

            if (isVerticalScrollEnabled() && Math.abs(velocityY) >= minVelocity) {
                velocityY = velocityY < 0 ? Math.max(velocityY, -maxVelocity) : Math.min(velocityY, maxVelocity);
                flingY = true;
            } else {
                velocityY = 0;
            }

            if (!flingX && !flingY) {
                return false;
            }

            lastScrollerX = 0;
            lastScrollerY = 0;
            absorbX = false;
            absorbY = false;
            scroller.fling(0, 0, (int) velocityX, (int) velocityY,
                    Integer.MIN_VALUE, Integer.MAX_VALUE,
                    Integer.MIN_VALUE, Integer.MAX_VALUE);
            sync(0, 0);
            return true;
        }
    }

}