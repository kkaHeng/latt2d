package com.ahheng.latt2d.demo.game;

import java.util.HashMap;

// 游戏配置:主页每个"开始"按钮对应一份,键值对承载档位参数(键名由各游戏自行约定)
public class GameConfig {

    private final String label; // 档位名(开始按钮文案的后缀)
    private final HashMap<String, String> values = new HashMap<>();

    public GameConfig(String label) {
        this.label = label;
    }

    public GameConfig put(String key, String value) {
        values.put(key, value);
        return this;
    }

    public GameConfig put(String key, int value) {
        return put(key, String.valueOf(value));
    }

    // 档位名
    public String label() {
        return label;
    }

    public String get(String key) {
        return values.get(key);
    }

    public int getInt(String key, int fallback) {
        var value = values.get(key);
        return value == null ? fallback : Integer.parseInt(value);
    }

    public boolean has(String key) {
        return values.containsKey(key);
    }

}
