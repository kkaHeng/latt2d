package com.ahheng.latt2d.service;

// 服务
public interface Service {

    // 被注册
    default void onRegisted(ServiceManager manager) {}

    // 被取消注册
    default void onUnregisted(ServiceManager manager) {}

}
