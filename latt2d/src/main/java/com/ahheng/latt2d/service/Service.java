/*
 * Copyright (c) 2026 阿恒
 * Licensed under the MIT + NO CLAUDE License (MITNC-1.0).
 * See the LICENSE file in the project root for full license text.
 * SPDX-License-Identifier: LicenseRef-MITNC-1.0
 */

package com.ahheng.latt2d.service;

// 服务
public interface Service {

    // 被注册
    default void onRegisted(ServiceManager manager) {}

    // 被取消注册
    default void onUnregisted(ServiceManager manager) {}

}
