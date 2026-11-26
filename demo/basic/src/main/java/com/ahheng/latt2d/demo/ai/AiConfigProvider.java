package com.ahheng.latt2d.demo.ai;

import java.util.Map;

// AI 控制面板的回调:由具体游戏实现
public interface AiConfigProvider {

    // 该游戏支持的配置项(数量、档位由游戏决定)
    java.util.List<AiOption> options();

    // 点击开始,values:key -> 选中的选项文本
    void onStart(AiMatchMode mode, Map<String, String> values);

    // 点击停止
    void onStop();

}
