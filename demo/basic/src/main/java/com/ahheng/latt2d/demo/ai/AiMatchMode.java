package com.ahheng.latt2d.demo.ai;

// 对决模式(由 AI 控制面板切换)
public enum AiMatchMode {

    NONE("停止"), // 未开启
    HUMAN_VS_AI("人机"), // 人机
    AI_VS_AI("机机"); // 机机

    private final String label; // 按钮文案

    AiMatchMode(String label) {
        this.label = label;
    }

    // 获取按钮文案
    public String getLabel() {
        return label;
    }

    // 是否处于对战中
    public boolean isRunning() {
        return this != NONE;
    }

    // 用于配置项可见性判断的位
    public int bit() {
        return 1 << ordinal();
    }

}
