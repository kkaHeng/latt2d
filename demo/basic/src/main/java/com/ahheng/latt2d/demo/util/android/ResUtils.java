package com.ahheng.latt2d.demo.util.android;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.util.TypedValue;

import androidx.annotation.AnyRes;
import androidx.annotation.AttrRes;
import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;


import java.util.Locale;

// 安卓资源工具类
public class ResUtils {

    private ResUtils() {
        throw new IllegalStateException("非法创建工具类");
    }

    // 获取图标
    public static @Nullable Drawable getDrawable(@NonNull Context context, @AnyRes int resId) {
        Resources res = context.getResources();
        String type = res.getResourceTypeName(resId);
        if ("attr".equals(type)) {
            // 解析资源
            TypedValue value = resolve(context.getTheme(), resId);
            if (value.resourceId != 0) {
                return ContextCompat.getDrawable(context, value.resourceId);
            } else {
                if (value.type >= TypedValue.TYPE_FIRST_COLOR_INT &&
                    value.type <= TypedValue.TYPE_LAST_COLOR_INT) {
                    return new ColorDrawable(value.data);
                } else {
                    throw new IllegalArgumentException(res.getResourceName(resId) + " 不是可绘制对象或颜色值");
                }
            }
        } else if ("drawable".equals(type) || "mipmap".equals(type) || "color".equals(type)) {
            return ContextCompat.getDrawable(context, resId);
        } else {
            throw new IllegalArgumentException("传入的资源 " + res.getResourceName(resId) + " 不是或不含可绘制对象");
        }
    }

    // 获取图标（带染色）
    // 先 mutate 再染色，避免改到 Resources 里缓存的共享实例
    @Nullable
    public static Drawable getDrawable(@NonNull Context context, @AnyRes int resId, @ColorInt int tint) {
        Drawable drawable = getDrawable(context, resId);
        if (drawable == null) {
            return null;
        }
        drawable = drawable.mutate();
        drawable.setTint(tint);
        return drawable;
    }

    // 获取颜色值
    @ColorInt
    public static int getColor(@NonNull Context context, @AnyRes int resId) {
        Resources res = context.getResources();
        String type = res.getResourceTypeName(resId);
        if ("attr".equals(type)) {
            // 解析资源
            TypedValue value = resolve(context.getTheme(), resId);
            if (value.resourceId != 0) {
                return ContextCompat.getColor(context, value.resourceId);
            } else {
                if (value.type >= TypedValue.TYPE_FIRST_COLOR_INT &&
                    value.type <= TypedValue.TYPE_LAST_COLOR_INT) {
                    return value.data;
                } else {
                    throw new IllegalArgumentException(res.getResourceName(resId) + " 不是颜色值");
                }
            }
        } else if ("color".equals(type)) {
            return ContextCompat.getColor(context, resId);
        } else {
            throw new IllegalArgumentException("传入的资源 " + res.getResourceName(resId) + " 不是或不含颜色值");
        }
    }

    // 获取颜色状态表
    // 支持 R.color（含 selector）和 R.attr
    @Nullable
    public static ColorStateList getColorStateList(@NonNull Context context, @AnyRes int resId) {
        Resources res = context.getResources();
        String type = res.getResourceTypeName(resId);
        if ("attr".equals(type)) {
            // 解析资源
            TypedValue value = resolve(context.getTheme(), resId);
            if (value.resourceId != 0) {
                return ContextCompat.getColorStateList(context, value.resourceId);
            } else {
                if (value.type >= TypedValue.TYPE_FIRST_COLOR_INT &&
                    value.type <= TypedValue.TYPE_LAST_COLOR_INT) {
                    return ColorStateList.valueOf(value.data);
                } else {
                    throw new IllegalArgumentException(res.getResourceName(resId) + " 不是颜色或颜色状态表");
                }
            }
        } else if ("color".equals(type)) {
            return ContextCompat.getColorStateList(context, resId);
        } else {
            throw new IllegalArgumentException("传入的资源 " + res.getResourceName(resId) + " 不是颜色或颜色状态表");
        }
    }

    // 获取字符串
    @NonNull
    public static String getString(@NonNull Context context, @AnyRes int resId) {
        return resolveString(context, resId, null);
    }

    // 获取字符串（带格式化参数）
    @NonNull
    public static String getString(@NonNull Context context, @AnyRes int resId, @NonNull Object... args) {
        return resolveString(context, resId, args);
    }

    // 解析字符串资源
    // args 为 null 表示不做格式化
    @NonNull
    private static String resolveString(@NonNull Context context, @AnyRes int resId, @Nullable Object[] args) {
        Resources res = context.getResources();
        String type = res.getResourceTypeName(resId);
        if ("attr".equals(type)) {
            // 解析资源
            TypedValue value = resolve(context.getTheme(), resId);
            if (value.resourceId != 0) {
                return args == null
                    ? res.getString(value.resourceId)
                    : res.getString(value.resourceId, args);
            } else {
                if (value.string != null) {
                    String raw = value.string.toString();
                    return args == null ? raw : String.format(Locale.getDefault(), raw, args);
                } else {
                    throw new IllegalArgumentException(res.getResourceName(resId) + " 不是字符串");
                }
            }
        } else if ("string".equals(type)) {
            return args == null ? res.getString(resId) : res.getString(resId, args);
        } else {
            throw new IllegalArgumentException("传入的资源 " + res.getResourceName(resId) + " 不是字符串");
        }
    }

    // 解析 attr 资源
    public static TypedValue resolve(@NonNull Resources.Theme theme, @AttrRes int resId) {
        TypedValue value = new TypedValue();
        if (theme.resolveAttribute(resId, value, true)) {
            return value;
        } else {
            throw new IllegalArgumentException("我没找到 " + theme.getResources().getResourceName(resId) + "，你自己检查主题继承链吧");
        }
    }

}
