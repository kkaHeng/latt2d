package com.ahheng.latt2d.service.impl.event;

import com.ahheng.latt2d.Key;
import com.ahheng.latt2d.service.EventListenerManager;
import com.ahheng.latt2d.service.impl.holder.BaseLattHolder;

// 单元格事件监听器
public interface LattHolderEventListener extends EventListenerManager.EventListener {

    Key<LattHolderEventListener> KEY = Key.of("event.lattholder", LattHolderEventListener.class);

    // 单元格被添加到窗口
    void onEnter(BaseLattHolder holder);

    // 单元格被从窗口移除
    void onExit(BaseLattHolder holder);

    // 单元格被回收
    void onRecycled(BaseLattHolder holder);

}
