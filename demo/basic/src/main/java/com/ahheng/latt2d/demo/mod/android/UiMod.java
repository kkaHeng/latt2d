package com.ahheng.latt2d.demo.mod.android;

import android.app.Activity;
import android.graphics.Bitmap;
import android.view.View;

import androidx.annotation.NonNull;

import com.ahheng.latt2d.demo.util.android.UiUtils;

// UI 工具
public interface UiMod extends CtxMod {

    // 单位转换

    default float dpToPx(float dp) {
        return UiUtils.dpToPx(myContext(), dp);
    }

    default float pxToDp(float px) {
        return UiUtils.pxToDp(myContext(), px);
    }

    default float spToPx(float sp) {
        return UiUtils.spToPx(myContext(), sp);
    }

    default float pxToSp(float px) {
        return UiUtils.pxToSp(myContext(), px);
    }

    default int dp2px(float dp) {
        return UiUtils.dp2px(myContext(), dp);
    }

    default int px2dp(float px) {
        return UiUtils.px2dp(myContext(), px);
    }

    default int sp2px(float sp) {
        return UiUtils.sp2px(myContext(), sp);
    }

    default int px2sp(float px) {
        return UiUtils.px2sp(myContext(), px);
    }

    // 屏幕信息

    default int getScreenWidth() {
        return UiUtils.getScreenWidth(myContext());
    }

    default int getScreenHeight() {
        return UiUtils.getScreenHeight(myContext());
    }

    default boolean isDarkMode() {
        return UiUtils.isDarkMode(myContext());
    }

    default boolean isLandscape() {
        return UiUtils.isLandscape(myContext());
    }

    default int getStatusBarHeight() {
        return UiUtils.getStatusBarHeight(myContext());
    }

    default int getNavigationBarHeight() {
        return UiUtils.getNavigationBarHeight(myContext());
    }

    // 截图

    default Bitmap getActivityScreenShot(@NonNull Activity activity) {
        return UiUtils.getActivityScreenShot(activity);
    }

    default Bitmap getViewScreenShot(@NonNull View view) {
        return UiUtils.getViewScreenShot(view);
    }

    // 提示与线程

    // 弹出提示
    // 上下文切到全局应用上下文：Toast 用 Activity 也能跑，但静态持有它的 UiUtils 会顺带拖住 Activity
    default void postText(@NonNull CharSequence text) {
        UiUtils.postText(myContext().getApplicationContext(), text);
    }

    // 切到主线程执行
    default void runOnUI(@NonNull Runnable action) {
        UiUtils.runOnUI(myContext(), action);
    }

}