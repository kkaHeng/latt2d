package com.ahheng.latt2d.demo.menu.impl;

import com.ahheng.latt2d.render.AndroidViewRenderer;
import com.ahheng.latt2d.service.LayoutEngine;

import java.util.ArrayList;
import java.util.List;

// 测量模式菜单(多渲染端共享:子项单选互斥，切换时对全部目标下发)
public class MeasureModeMenu extends OptionMenu {

    // 目标提供者(每个渲染端一个)
    public interface Target {

        // 渲染端(通过接口默认方法下发)
        AndroidViewRenderer getRenderer();

    }

    private final List<Target> targets = new ArrayList<>(); // 目标提供者

    public MeasureModeMenu() {
        super("测量模式");
        addOption(LayoutEngine.MEASURE_MODE_NONE, "不测量");
        addOption(LayoutEngine.MEASURE_MODE_WIDTH, "测量宽度");
        addOption(LayoutEngine.MEASURE_MODE_HEIGHT, "测量高度");
        selectDefault(LayoutEngine.MEASURE_MODE_WIDTH); // 引擎出厂档
    }

    // 添加目标提供者(每个渲染端一个)
    public void addTarget(Target target) {
        if (target != null && !targets.contains(target)) {
            targets.add(target);
        }
    }

    // 下发测量模式
    @Override
    protected void onSelect(int value) {
        for (int i = 0; i < targets.size(); i++) {
            AndroidViewRenderer r = targets.get(i).getRenderer();
            if (r != null) r.setMeasureMode(value);
        }
    }

}
