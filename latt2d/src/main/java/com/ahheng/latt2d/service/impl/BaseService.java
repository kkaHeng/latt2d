package com.ahheng.latt2d.service.impl;

import com.ahheng.latt2d.Key;
import com.ahheng.latt2d.service.Service;
import com.ahheng.latt2d.service.ServiceManager;
import com.ahheng.latt2d.util.Action;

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

    // 安全调用服务
    public <T extends Service> void withService(Key<T> key, Action<T> action) {
    	if (serviceManager == null) throw new IllegalStateException("未挂载到服务管理器");
        serviceManager.withService(key, action);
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
