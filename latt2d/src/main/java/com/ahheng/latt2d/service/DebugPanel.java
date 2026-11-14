package com.ahheng.latt2d.service;

import android.graphics.Canvas;

import com.ahheng.latt2d.Key;

// 调试面板
public interface DebugPanel extends Service {

    Key<DebugPanel> KEY = Key.of("debug.panel", DebugPanel.class);

    // 开始绘制计时
    void onPreDraw();

    // 结束绘制计时并绘制面板
    void onPostDraw(Canvas canvas);

    // 启用调试面板
    void start();

    // 关闭调试面板
    void end();

}
