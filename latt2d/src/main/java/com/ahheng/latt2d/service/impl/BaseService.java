/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d.service.impl;

import com.ahheng.latt2d.Key;
import com.ahheng.latt2d.service.Service;
import com.ahheng.latt2d.service.ServiceManager;

import java.util.Objects;

// 基础服务
public abstract class BaseService implements Service {

    private ServiceManager serviceManager; // 服务管理器

    // 获取服务管理器
    public ServiceManager getServiceManager() {
    	return serviceManager;
    }

    // 获取服务
    public <T extends Service> T getService(Key<T> key) {
    	if (serviceManager == null) throw new IllegalStateException("未挂载到服务管理器");
        return serviceManager.get(key);
    }

    // 安全获取服务
    public <T extends Service> T getServiceNotNull(Key<T> key) {
    	if (serviceManager == null) throw new IllegalStateException("未挂载到服务管理器");
        return serviceManager.getServiceNotNull(key);
    }

    @Override
    public void onRegisted(ServiceManager manager) {
        serviceManager = manager;
    }

    @Override
    public void onUnregisted(ServiceManager manager) {
        serviceManager = null;
    }

}
