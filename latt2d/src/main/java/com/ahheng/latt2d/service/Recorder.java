package com.ahheng.latt2d.service;

import com.ahheng.latt2d.Key;

// 《天方》流程事件记录
public interface Recorder extends Service {

    Key<Recorder> KEY = Key.of("recorder", Recorder.class);

    // 开始记录
    void startLayout();

    // 结束记录
    void endLayout();

    // 检查是否真正完成记录
    boolean isFullyClosed();

    // 获取当前嵌套层数
    int getCurrentDepth();

    // 引擎的事件监听器
    interface LayoutEventListener extends EventListenerManager.EventListener {

        Key<LayoutEventListener> KEY = Key.of("event.layout", LayoutEventListener.class);

        // 准备开始布局
        void onStartLayout(Recorder recorder);

        // 布局已经完成
        void onEndLayout(Recorder recorder);

    }

}
