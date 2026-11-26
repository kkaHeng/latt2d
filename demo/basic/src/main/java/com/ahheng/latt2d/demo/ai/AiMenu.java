package com.ahheng.latt2d.demo.ai;

import com.ahheng.latt2d.demo.menu.impl.BaseMenuItem;

// AI 玩家菜单:只保留根菜单,点击打开 AI 控制中枢
public final class AiMenu extends BaseMenuItem {

    public AiMenu(Runnable openPanel) {
        super("AI 玩家", false, openPanel::run);
    }

}
