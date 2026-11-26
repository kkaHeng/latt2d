package com.ahheng.latt2d.demo.ai;

import java.util.List;
import java.util.Random;

// 入门级 AI:在所有合法动作里随机挑一个
public final class RandomAi<S, A> implements GameAi<S> {

    // 动作提供者:由游戏给出当前全部合法动作
    public interface MoveProvider<S, A> {

        List<A> legalMoves(S state);

    }

    private final Random random = new Random();
    private final MoveProvider<S, A> provider;

    public RandomAi(MoveProvider<S, A> provider) {
        this.provider = provider;
    }

    @Override
    public String getName() {
        return "随机";
    }

    @Override
    public String getLevel() {
        return "随机";
    }

    @Override
    public long getBudgetMillis() {
        return 100;
    }

    @Override
    public Object chooseMove(S state) {
        var moves = provider.legalMoves(state);
        if (moves == null || moves.isEmpty()) return null;
        return moves.get(random.nextInt(moves.size()));
    }

}
