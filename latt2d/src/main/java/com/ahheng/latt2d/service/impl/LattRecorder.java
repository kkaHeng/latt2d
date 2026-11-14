package com.ahheng.latt2d.service.impl;

import com.ahheng.latt2d.service.EventListenerManager;
import com.ahheng.latt2d.service.Recorder;
import com.ahheng.latt2d.service.ServiceManager;

// 布局流程事件记录
public class LattRecorder extends BaseService implements Recorder {

    private int depth;

    @Override
    public void startLayout() {
        depth++;
        withService(EventListenerManager.KEY, em -> em.publish(LayoutEventListener.KEY, l -> l.onStartLayout(this)));
    }

    @Override
    public void endLayout() {
        if (depth == 0) throw new IllegalStateException("遇到不成对的 startLayout() / endLayout() 调用，试图结束未开始的记录");
        depth--;
        withService(EventListenerManager.KEY, em -> em.publish(LayoutEventListener.KEY, l -> l.onEndLayout(this)));
    }

    @Override
    public boolean isFullyClosed() {
        return depth == 0;
    }

    @Override
    public int getCurrentDepth() {
        return depth;
    }

    @Override
    public void onRegisted(ServiceManager manager) {
        super.onRegisted(manager);
        depth = 0;
    }

}
