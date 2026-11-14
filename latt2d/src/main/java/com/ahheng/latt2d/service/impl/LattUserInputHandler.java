package com.ahheng.latt2d.service.impl;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.Scroller;

import com.ahheng.latt2d.service.LayoutEngine;
import com.ahheng.latt2d.service.Scheduler;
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

    public LattUserInputHandler(Context context) {
        scroller = new Scroller(context);
        ViewConfiguration vc = ViewConfiguration.get(context);
        minVelocity = vc.getScaledMinimumFlingVelocity();
        maxVelocity = (int) (vc.getScaledMaximumFlingVelocity() * 0.8f); // 取系统建议上限的 80%
        gestureDetector = new GestureDetector(context, new GestureListener());
        gestureDetector.setIsLongpressEnabled(false); // 不支持长按监听
    }

    // 分发触摸事件
    @Override
    public void onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();

        if (action == MotionEvent.ACTION_DOWN) {
            disallowIntercept = false;
            interacting = false;
            if (!scroller.isFinished()) scroller.abortAnimation();
        }

        if (!disallowIntercept) {
            gestureDetector.onTouchEvent(event);
        }

        if (action == MotionEvent.ACTION_CANCEL || action == MotionEvent.ACTION_UP) {
            disallowIntercept = false;
            interacting = false;
        }
    }

    @Override
    public boolean isInteracting() {
        return interacting || !scroller.isFinished();
    }

    @Override
    public void requestDisallowInterceptTouchEvent(boolean disallowIntercept) {
        this.disallowIntercept = disallowIntercept;
    }

    @Override
    public boolean computeScroll() {
        if (!scroller.computeScrollOffset()) {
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
        boolean scrolled = false; // 算出本帧是否有滚动增量
        if (dx != 0 && le != null && le.isHorizontalScrollEnabled()) scrolled = true;
        if (dy != 0 && le != null && le.isVerticalScrollEnabled()) scrolled = true;

        if (scrolled) {
            sync(dx, dy);
        }
        // 没移动也续杯，减速时会有一些帧无滚动
        return true;
    }

    private void sync(float dx, float dy) {
    	withService(Scheduler.KEY, s -> s.sync(dx, dy));
    }

    @Override
    public void cancel() {
        disallowIntercept = false;
        interacting = false;
        lastScrollerX = lastScrollerY = 0;
        cancelAnimator();
    }

    @Override
    public void cancelAnimator() {
        if (!scroller.isFinished()) scroller.abortAnimation();
    }

    // 手势监听
    private class GestureListener extends GestureDetector.SimpleOnGestureListener {

        // 拖动:位移取反后同步布局(内容跟随手指)
        @Override
        public boolean onScroll(MotionEvent e1, MotionEvent e2, float distanceX, float distanceY) {
            LayoutEngine le = getService(LayoutEngine.KEY);
            boolean scrolled = false;
            float dx = 0, dy = 0;
            if (le != null && le.isHorizontalScrollEnabled()) {
                dx = -distanceX;
                scrolled = true;
            }
            if (le != null && le.isVerticalScrollEnabled()) {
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
            boolean flingX = false, flingY = false;

            if (Math.abs(velocityX) >= minVelocity) {
                velocityX = velocityX < 0 ? Math.max(velocityX, -maxVelocity) : Math.min(velocityX, maxVelocity);
                flingX = true;
            } else {
                velocityX = 0;
            }

            if (Math.abs(velocityY) >= minVelocity) {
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
            scroller.fling(0, 0, (int) velocityX, (int) velocityY,
                    Integer.MIN_VALUE, Integer.MAX_VALUE,
                    Integer.MIN_VALUE, Integer.MAX_VALUE);
            sync(0, 0);
            return true;
        }
    }

}