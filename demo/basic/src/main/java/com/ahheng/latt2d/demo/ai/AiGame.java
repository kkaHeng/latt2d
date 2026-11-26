package com.ahheng.latt2d.demo.ai;

// 通用对战游戏接口:把具体游戏适配成 AI 可以驱动的形式
public interface AiGame<S, A> {

    // 当前局面快照(每次调用返回新对象,AI 不得修改)
    S snapshot();

    // 当前是否轮到 AI
    boolean isAiTurn();

    // 当前回合的玩家索引(0 或 1)
    int currentPlayer();

    // 该玩家使用的 AI(null 表示人类)
    GameAi<S> aiOf(int player);

    // 应用一个动作(由 AI 产生)
    void apply(A action);

    // 游戏是否结束
    boolean isFinished();

    // 是否处于"等待玩家操作"的状态(例如摆放中),此时 AI 不应出手
    boolean isBusy();
}
