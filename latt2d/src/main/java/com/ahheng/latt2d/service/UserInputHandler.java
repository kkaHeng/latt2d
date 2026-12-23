/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d.service;

import android.content.Context;
import android.view.MotionEvent;

import com.ahheng.latt2d.Key;

// 用户输入处理器
public interface UserInputHandler extends Service {

    Key<UserInputHandler> KEY = Key.of("user.input.handler", UserInputHandler.class);

    // 处理用户输入
    void onTouchEvent(MotionEvent event);

    // 检查用户手指是否正在拖动交互
    boolean isInteracting();

    // 惯性滚动中(手指已离屏,滚动还未停)
    boolean isFlinging();

    // 请求是否禁止拦截事件(不处理输入，让单元格接管事件)
    void requestDisallowInterceptTouchEvent(boolean disallowIntercept);

    // 当前是否处于禁止拦截状态
    default boolean isDisallowIntercept() { return false; }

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

    // 惯性滚动(松手后的甩动滑行)开关
    void setFlingEnabled(boolean enabled);

    boolean isFlingEnabled();

}
