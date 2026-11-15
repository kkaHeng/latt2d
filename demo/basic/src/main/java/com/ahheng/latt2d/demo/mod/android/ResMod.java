package com.ahheng.latt2d.demo.mod.android;

import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;

import androidx.annotation.AnyRes;
import androidx.annotation.AttrRes;
import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.ahheng.latt2d.demo.util.android.ResUtils;

// 安卓资源工具
// 快捷获取安卓资源
public interface ResMod extends CtxMod {

    // 获取颜色资源
    // 支持 R.color 和 R.attr
    @ColorInt
    default int color(@AnyRes int resId) {
        return ResUtils.getColor(myContext(), resId);
    }

    // 获取字符串资源
    // 支持 R.string 和 R.attr
    @NonNull
    default String string(@AnyRes int resId) {
        return ResUtils.getString(myContext(), resId);
    }

    // 获取字符串资源（带格式化参数）
    @NonNull
    default String string(@AnyRes int resId, Object... args) {
        return ResUtils.getString(myContext(), resId, args);
    }

    // 获取图标资源
    // 支持 R.drawable 和 R.mipmap 和 R.attr
    default @Nullable Drawable drawable(@AnyRes int resId) {
        return ResUtils.getDrawable(myContext(), resId);
    }

    // 获取图标资源（带染色）
    default @Nullable Drawable drawable(@AnyRes int resId, @ColorInt int tint) {
        return ResUtils.getDrawable(myContext(), resId, tint);
    }

    // 获取颜色状态表资源
    // 支持 R.color（含 selector）和 R.attr
    default @Nullable ColorStateList colorStateList(@AnyRes int resId) {
        return ResUtils.getColorStateList(myContext(), resId);
    }

    // 常用常量短引用
    @AttrRes int R_COLOR = android.R.attr.color; // 通用颜色值（drawable 用）
    @AttrRes int R_COLOR_ACCENT = android.R.attr.colorAccent; // 强调色（高亮/选中）
    @AttrRes int R_COLOR_BACKGROUND = android.R.attr.colorBackground; // 窗口/界面背景色
    @AttrRes int R_COLOR_CONTROL_ACTIVATED = android.R.attr.colorControlActivated; // 控件激活色（如开关打开）
    @AttrRes int R_COLOR_CONTROL_HIGHLIGHT = android.R.attr.colorControlHighlight; // 控件触摸高亮（水波纹）色
    @AttrRes int R_COLOR_CONTROL_NORMAL = android.R.attr.colorControlNormal; // 控件常态色（未选中）
    @AttrRes int R_COLOR_FOREGROUND = android.R.attr.colorForeground; // 通用前景色（控件主色）
    @AttrRes int R_COLOR_PRIMARY = android.R.attr.colorPrimary; // 主色调（AppBar 底色）
    @AttrRes int R_COLOR_PRIMARY_DARK = android.R.attr.colorPrimaryDark; // 主色调的深色版（旧状态栏色）
    @AttrRes int R_NAVIGATION_BAR_COLOR = android.R.attr.navigationBarColor; // 导航栏背景色
    @AttrRes int R_SHADOW_COLOR = android.R.attr.shadowColor; // 阴影颜色
    @AttrRes int R_STATUS_BAR_COLOR = android.R.attr.statusBarColor; // 状态栏背景色
    @AttrRes int R_TEXT_COLOR = android.R.attr.textColor; // 通用文字色
    @AttrRes int R_TEXT_COLOR_HIGHLIGHT = android.R.attr.textColorHighlight; // 文字选中底色
    @AttrRes int R_TEXT_COLOR_HINT = android.R.attr.textColorHint; // 输入提示文字色
    @AttrRes int R_TEXT_COLOR_LINK = android.R.attr.textColorLink; // 链接文字色
    @AttrRes int R_TEXT_COLOR_PRIMARY = android.R.attr.textColorPrimary; // 主要文字色（标题）
    @AttrRes int R_TEXT_COLOR_SECONDARY = android.R.attr.textColorSecondary; // 次要文字色（正文）
    @AttrRes int R_TEXT_COLOR_TERTIARY = android.R.attr.textColorTertiary; // 三级文字色（辅助说明）
}