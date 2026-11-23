package com.ahheng.latt2d.service;

import android.content.Context;
import android.view.MotionEvent;

import com.ahheng.latt2d.Key;

// 用户输入处理器
public interface UserInputHandler extends Service {

    Key<UserInputHandler> KEY = Key.of("user.input.handler", UserInputHandler.class);

    // 处理用户输入
    void onTouchEvent(MotionEvent event);

    // 检查用户是否正在进行交互
    boolean isInteracting();

    // 请求是否禁止拦截事件(不处理输入，让单元格接管事件)
    void requestDisallowInterceptTouchEvent(boolean disallowIntercept);

    // 处理滚动动画(返回是否续杯)
    boolean computeScroll();

    // 取消一切正在进行的操作(包括动画)
    void cancel();

    // 停止滚动动画
    void cancelAnimator();

    // 滚动控制

    void setHorizontalScrollEnabled(boolean enabled);

    void setVerticalScrollEnabled(boolean enabled);

    boolean isHorizontalScrollEnabled();

    boolean isVerticalScrollEnabled();

}
