package com.ahheng.latt2d.demo.ai;

// AI 配置项:由游戏按自身支持的能力声明,没有预设档位与数量
public record AiOption(String key, String label, String[] choices, int defaultIndex, int modeMask) {

    // 在所有模式下都显示
    public static AiOption choice(String key, String label, int defaultIndex, String... choices) {
        return new AiOption(key, label, choices, defaultIndex,
            AiMatchMode.HUMAN_VS_AI.bit() | AiMatchMode.AI_VS_AI.bit());
    }

    // 只在指定模式下显示
    public static AiOption choiceIn(AiMatchMode mode, String key, String label,
                                    int defaultIndex, String... choices) {
        return new AiOption(key, label, choices, defaultIndex, mode.bit());
    }

    // 默认选项文本
    public String defaultChoice() {
        if (choices == null || choices.length == 0) return "";
        var index = Math.max(0, Math.min(choices.length - 1, defaultIndex));
        return choices[index];
    }

    // 是否在指定模式下显示
    public boolean visibleIn(AiMatchMode mode) {
        return (modeMask & mode.bit()) != 0;
    }

}
