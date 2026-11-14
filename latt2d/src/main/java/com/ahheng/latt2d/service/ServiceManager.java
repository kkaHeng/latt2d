package com.ahheng.latt2d.service;

import com.ahheng.latt2d.Key;
import com.ahheng.latt2d.util.Action;

import java.util.HashMap;
import java.util.Objects;

// 服务管理器
public class ServiceManager {

    private final HashMap<Key, Service> services; // 服务表

    private Key<?> cacheKeyA; // 访问缓存键A
    private Service cacheServiceA; // 访问缓存服务A
    private Key<?> cacheKeyB; // 访问缓存键B
    private Service cacheServiceB; // 访问缓存服务B

    public ServiceManager() {
        services = new HashMap<>();
    }

    // 获取服务
    public <T extends Service> T get(Key<T> key) {
        Objects.requireNonNull(key, "键不能为空");
        if (key == cacheKeyA) {
            return (T) cacheServiceA;
        }
        if (key == cacheKeyB) {
            return (T) cacheServiceB;
        }
        Service service = services.get(key);
        if (service == null) {
            return null;
        }
        if (!key.clazz.isInstance(service)) {
            // 动态一致性验证不通过
            throw new IllegalArgumentException("服务类型错误，期望 " + key.clazz.getName() + "，实际为 " + service.getClass().getName());
        }
        cacheKeyB = cacheKeyA;
        cacheServiceB = cacheServiceA;
        cacheKeyA = key;
        cacheServiceA = service;
        return (T) service;
    }

    // 安全获取服务
    public <T extends Service> T getServiceNotNull(Key<T> key) {
        return Objects.requireNonNull(get(key), "找不到服务：" + key.name);
    }

    // 安全调用服务
    public <T extends Service> void withService(Key<T> key, Action<T> action) {
        T service = get(key);
        if (service != null) {
            action.exec(service);
        }
    }

    // 注册服务
    public <T extends Service> void register(Key<T> key, T service) {
    	Objects.requireNonNull(key, "键不能为空");
        Objects.requireNonNull(service, "服务实例不能为空");
        if (!key.clazz.isInstance(service)) {
            // 动态一致性验证不通过
            throw new IllegalArgumentException("服务类型错误，期望 " + key.clazz.getName() + "，实际为 " + service.getClass().getName());
        }
        invalidateCache(key);
        unregister(key); // 取消注册可能存在的旧实例
        services.put(key, service);
        service.onRegisted(this);
    }

    // 取消注册服务
    public void unregister(Key<? extends Service> key) {
    	Objects.requireNonNull(key, "键不能为空");
        invalidateCache(key);
        Service service = services.get(key);
        if (service == null) {
            return; // 服务不存在
        }
        if (!key.clazz.isInstance(service)) {
            // 动态一致性验证不通过
            throw new IllegalArgumentException("服务类型错误，期望 " + key.clazz.getName() + "，实际为 " + service.getClass().getName());
        }
        service.onUnregisted(this);
        services.remove(key);
    }

    // 取消注册全部
    public void unregisterAll() {
    	for (HashMap.Entry<Key, Service> entry : services.entrySet()) {
            entry.getValue().onUnregisted(this);
        }
        services.clear();
        clearCache();
    }

    // 使指定键的缓存失效
    private void invalidateCache(Key<?> key) {
        if (key == cacheKeyA) {
            cacheKeyA = null;
            cacheServiceA = null;
        }
        if (key == cacheKeyB) {
            cacheKeyB = null;
            cacheServiceB = null;
        }
    }

    // 清空缓存
    private void clearCache() {
        cacheKeyA = null;
        cacheServiceA = null;
        cacheKeyB = null;
        cacheServiceB = null;
    }

}