/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d.service.impl;

import com.ahheng.latt2d.service.EventListenerManager;
import com.ahheng.latt2d.service.LayoutScope;
import com.ahheng.latt2d.service.ServiceManager;

import java.util.ArrayDeque;

// 布局作用域
public class LattScope extends BaseService implements LayoutScope {

    private int depth;
    private ArrayDeque<String> tags = new ArrayDeque<>();

    @Override
    public void enter(String tag) {
        depth++;
        tags.addLast(tag);
        EventListenerManager em = getService(EventListenerManager.KEY);
        if (em != null) em.fire(LayoutEventListener.KEY, l -> l.onEnterScope(this));
    }

    @Override
    public void exit() {
        if (depth == 0) throw new IllegalStateException("遇到不成对的 enter() / exit() 调用，试图退出未进入的作用域");
        depth--;
        tags.removeLast();
        EventListenerManager em = getService(EventListenerManager.KEY);
        if (em != null) em.fire(LayoutEventListener.KEY, l -> l.onExitScope(this));
    }

    @Override
    public boolean isIdle() {
        return depth == 0;
    }

    @Override
    public int getDepth() {
        return depth;
    }

    @Override
    public String getCurrentTag() {
        if (tags.size() == 0) {
            return null;
        }
        return tags.peekLast();
    }

    @Override
    public void onRegisted(ServiceManager manager) {
        super.onRegisted(manager);
        depth = 0;
        tags.clear();
    }

}
