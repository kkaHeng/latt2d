package com.ahheng.latt2d.demo.mod.android;

import androidx.annotation.AttrRes;

// 安卓扩展资源工具
// 在 ResMod 基础上追加 AndroidX(AppCompat) 与 Material 的颜色常量
// X_ 前缀 = androidx.appcompat.R.attr，M_ 前缀 = com.google.android.material.R.attr
public interface MResMod extends ResMod {

    // AppCompat 颜色
    @AttrRes int X_COLOR = androidx.appcompat.R.attr.color; // 通用颜色值
    @AttrRes int X_COLOR_ACCENT = androidx.appcompat.R.attr.colorAccent; // 强调色
    @AttrRes int X_COLOR_BACKGROUND_FLOATING = androidx.appcompat.R.attr.colorBackgroundFloating; // 浮层背景色
    @AttrRes int X_COLOR_BUTTON_NORMAL = androidx.appcompat.R.attr.colorButtonNormal; // 按钮常态底色
    @AttrRes int X_COLOR_CONTROL_ACTIVATED = androidx.appcompat.R.attr.colorControlActivated; // 控件激活色
    @AttrRes int X_COLOR_CONTROL_HIGHLIGHT = androidx.appcompat.R.attr.colorControlHighlight; // 控件触摸高亮色
    @AttrRes int X_COLOR_CONTROL_NORMAL = androidx.appcompat.R.attr.colorControlNormal; // 控件常态色
    @AttrRes int X_COLOR_ERROR = androidx.appcompat.R.attr.colorError; // 错误提示色
    @AttrRes int X_COLOR_PRIMARY = androidx.appcompat.R.attr.colorPrimary; // 主色调
    @AttrRes int X_COLOR_PRIMARY_DARK = androidx.appcompat.R.attr.colorPrimaryDark; // 主色调深色版
    @AttrRes int X_COLOR_SWITCH_THUMB_NORMAL = androidx.appcompat.R.attr.colorSwitchThumbNormal; // 开关滑块常态色

    // AppCompat 样式(Material 1.13 起不再自持 popupMenuStyle，改回 AppCompat)

    @AttrRes int X_POPUP_MENU_STYLE = androidx.appcompat.R.attr.popupMenuStyle; // 弹出菜单样式

    // Material 颜色（MD3 语义色）

    @AttrRes int M_COLOR_CONTAINER = com.google.android.material.R.attr.colorContainer; // 容器底色
    @AttrRes int M_COLOR_ERROR_CONTAINER = com.google.android.material.R.attr.colorErrorContainer; // 错误容器底色
    @AttrRes int M_COLOR_ON_BACKGROUND = com.google.android.material.R.attr.colorOnBackground; // 背景上的内容色
    @AttrRes int M_COLOR_ON_CONTAINER = com.google.android.material.R.attr.colorOnContainer; // 容器上的内容色
    @AttrRes int M_COLOR_ON_ERROR = com.google.android.material.R.attr.colorOnError; // 错误色上的内容色
    @AttrRes int M_COLOR_ON_ERROR_CONTAINER = com.google.android.material.R.attr.colorOnErrorContainer; // 错误容器上的内容色
    @AttrRes int M_COLOR_ON_PRIMARY = com.google.android.material.R.attr.colorOnPrimary; // 主色上的内容色
    @AttrRes int M_COLOR_ON_PRIMARY_CONTAINER = com.google.android.material.R.attr.colorOnPrimaryContainer; // 主色容器上的内容色
    @AttrRes int M_COLOR_ON_PRIMARY_FIXED = com.google.android.material.R.attr.colorOnPrimaryFixed; // 固定主色上的内容色
    @AttrRes int M_COLOR_ON_PRIMARY_FIXED_VARIANT = com.google.android.material.R.attr.colorOnPrimaryFixedVariant; // 固定主色的低强调内容色
    @AttrRes int M_COLOR_ON_SECONDARY = com.google.android.material.R.attr.colorOnSecondary; // 次要色上的内容色
    @AttrRes int M_COLOR_ON_SECONDARY_CONTAINER = com.google.android.material.R.attr.colorOnSecondaryContainer; // 次要容器上的内容色
    @AttrRes int M_COLOR_ON_SECONDARY_FIXED = com.google.android.material.R.attr.colorOnSecondaryFixed; // 固定次要色上的内容色
    @AttrRes int M_COLOR_ON_SECONDARY_FIXED_VARIANT = com.google.android.material.R.attr.colorOnSecondaryFixedVariant; // 固定次要色的低强调内容色
    @AttrRes int M_COLOR_ON_SURFACE = com.google.android.material.R.attr.colorOnSurface; // 表面上的内容色
    @AttrRes int M_COLOR_ON_SURFACE_INVERSE = com.google.android.material.R.attr.colorOnSurfaceInverse; // 反色表面上的内容色
    @AttrRes int M_COLOR_ON_SURFACE_VARIANT = com.google.android.material.R.attr.colorOnSurfaceVariant; // 表面弱内容色
    @AttrRes int M_COLOR_ON_TERTIARY = com.google.android.material.R.attr.colorOnTertiary; // 三级色上的内容色
    @AttrRes int M_COLOR_ON_TERTIARY_CONTAINER = com.google.android.material.R.attr.colorOnTertiaryContainer; // 三级容器上的内容色
    @AttrRes int M_COLOR_ON_TERTIARY_FIXED = com.google.android.material.R.attr.colorOnTertiaryFixed; // 固定三级色上的内容色
    @AttrRes int M_COLOR_ON_TERTIARY_FIXED_VARIANT = com.google.android.material.R.attr.colorOnTertiaryFixedVariant; // 固定三级色的低强调内容色
    @AttrRes int M_COLOR_OUTLINE = com.google.android.material.R.attr.colorOutline; // 描边色
    @AttrRes int M_COLOR_OUTLINE_VARIANT = com.google.android.material.R.attr.colorOutlineVariant; // 弱描边色
    @AttrRes int M_COLOR_PRIMARY_CONTAINER = com.google.android.material.R.attr.colorPrimaryContainer; // 主色容器底色
    @AttrRes int M_COLOR_PRIMARY_FIXED = com.google.android.material.R.attr.colorPrimaryFixed; // 固定主色（明暗模式不变）
    @AttrRes int M_COLOR_PRIMARY_FIXED_DIM = com.google.android.material.R.attr.colorPrimaryFixedDim; // 固定主色的暗版
    @AttrRes int M_COLOR_PRIMARY_INVERSE = com.google.android.material.R.attr.colorPrimaryInverse; // 反色主色
    @AttrRes int M_COLOR_SECONDARY = com.google.android.material.R.attr.colorSecondary; // 次要色
    @AttrRes int M_COLOR_SECONDARY_CONTAINER = com.google.android.material.R.attr.colorSecondaryContainer; // 次要容器底色
    @AttrRes int M_COLOR_SECONDARY_FIXED = com.google.android.material.R.attr.colorSecondaryFixed; // 固定次要色
    @AttrRes int M_COLOR_SECONDARY_FIXED_DIM = com.google.android.material.R.attr.colorSecondaryFixedDim; // 固定次要色的暗版
    @AttrRes int M_COLOR_SURFACE = com.google.android.material.R.attr.colorSurface; // 表面底色（卡片/面板）
    @AttrRes int M_COLOR_SURFACE_BRIGHT = com.google.android.material.R.attr.colorSurfaceBright; // 高亮表面
    @AttrRes int M_COLOR_SURFACE_CONTAINER = com.google.android.material.R.attr.colorSurfaceContainer; // 表面容器底色
    @AttrRes int M_COLOR_SURFACE_CONTAINER_HIGH = com.google.android.material.R.attr.colorSurfaceContainerHigh; // 高层级表面容器
    @AttrRes int M_COLOR_SURFACE_CONTAINER_HIGHEST = com.google.android.material.R.attr.colorSurfaceContainerHighest; // 最高层级表面容器
    @AttrRes int M_COLOR_SURFACE_CONTAINER_LOW = com.google.android.material.R.attr.colorSurfaceContainerLow; // 低层级表面容器
    @AttrRes int M_COLOR_SURFACE_CONTAINER_LOWEST = com.google.android.material.R.attr.colorSurfaceContainerLowest; // 最低层级表面容器
    @AttrRes int M_COLOR_SURFACE_DIM = com.google.android.material.R.attr.colorSurfaceDim; // 暗淡表面
    @AttrRes int M_COLOR_SURFACE_INVERSE = com.google.android.material.R.attr.colorSurfaceInverse; // 反色表面（Snackbar 等）
    @AttrRes int M_COLOR_SURFACE_VARIANT = com.google.android.material.R.attr.colorSurfaceVariant; // 表面弱底色
    @AttrRes int M_COLOR_TERTIARY = com.google.android.material.R.attr.colorTertiary; // 三级色
    @AttrRes int M_COLOR_TERTIARY_CONTAINER = com.google.android.material.R.attr.colorTertiaryContainer; // 三级容器底色
    @AttrRes int M_COLOR_TERTIARY_FIXED = com.google.android.material.R.attr.colorTertiaryFixed; // 固定三级色
    @AttrRes int M_COLOR_TERTIARY_FIXED_DIM = com.google.android.material.R.attr.colorTertiaryFixedDim; // 固定三级色的暗版
    @AttrRes int M_ELEVATION_OVERLAY_ACCENT_COLOR = com.google.android.material.R.attr.elevationOverlayAccentColor; // 阴影叠加强调色
    @AttrRes int M_ELEVATION_OVERLAY_COLOR = com.google.android.material.R.attr.elevationOverlayColor; // 阴影叠加色调

}