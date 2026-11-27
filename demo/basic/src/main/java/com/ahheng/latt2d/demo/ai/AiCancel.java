package com.ahheng.latt2d.demo.ai;

// 思考取消信号:对局被重置/停止时,让后台的 AI 尽快收手
// 故意不用 java.util.function.BooleanSupplier(API 24 才有),这里 minSdk 是 23
public interface AiCancel {

    // 是否已请求取消
    boolean isCancelled();

    // 永不取消
    AiCancel NONE = () -> false;

}
