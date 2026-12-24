package com.ahheng.latt2d.demo.util;

import com.ahheng.latt2d.render.AndroidViewRenderer;
import com.ahheng.latt2d.service.LayoutEngine;

import java.util.ArrayList;
import java.util.List;

// 测量模式动作(多渲染端共享：切换时对全部目标下发)
public class MeasureModeAction {

    // 目标提供者(每个渲染端一个)
    public interface Target {

        // 渲染端(通过接口默认方法下发)
        AndroidViewRenderer getRenderer();

    }

    private final List<Target> targets = new ArrayList<>(); // 目标提供者
    private int mode = LayoutEngine.MEASURE_MODE_WIDTH; // 当前测量模式(引擎出厂档)

    // 添加目标提供者(每个渲染端一个)
    public void addTarget(Target target) {
        if (target != null && !targets.contains(target)) {
            targets.add(target);
        }
    }

    // 当前测量模式
    public int getMode() {
        return mode;
    }

    // 下发测量模式
    public void setMode(int mode) {
        this.mode = mode;
        for (int i = 0; i < targets.size(); i++) {
            AndroidViewRenderer r = targets.get(i).getRenderer();
            if (r != null) r.setMeasureMode(mode);
        }
    }

}
