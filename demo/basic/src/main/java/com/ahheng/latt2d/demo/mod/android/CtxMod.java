package com.ahheng.latt2d.demo.mod.android;

import android.content.Context;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Objects;

// 上下文工具
// 提供快捷的类级上下文获取方法
// 支持自动感知 Context 的子类
public interface CtxMod {

    // 感知上下文
    // 可能返回 null，在无法感知的场景需要自己实现 getContext()
    default @Nullable Context getContext() {
        if (this instanceof Context) {
            // 自己就是上下文
            return (Context) this;
        }
        // View、Dialog 等类自带 getContext，不需要依靠此方法
        return null;
    }

    // 感知上下文
    // 不是 Context 子类、未实现 getContext、getContext 返回 null 时抛出异常
    default @NonNull Context myContext() {
        return Objects.requireNonNull(getContext(), "当前对象没有实现 getContext() 方法");
    }

}