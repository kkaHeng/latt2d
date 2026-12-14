package com.ahheng.latt2d.demo.game.gomoku.ai;

// 一步落子
public final class GomokuMove {

    public final int col; // 列 1..15
    public final int row; // 行 1..15
    public long score; // 候选排序用的临时分值,非对局数据

    public GomokuMove(int col, int row) {
        this.col = col;
        this.row = row;
    }

}
