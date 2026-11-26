package com.ahheng.latt2d.demo.game.ai;

// 一步动作:移动棋子 或 放置挡板
public final class QuoridorMove {

    public static final int TYPE_PAWN = 0; // 移动
    public static final int TYPE_WALL = 1; // 放板

    public final int type; // 类型
    public final int col; // 目标列 / 挡板起点列
    public final int row; // 目标行 / 挡板起点行
    public final boolean horizontal; // 挡板方向(仅放板有效)

    private QuoridorMove(int type, int col, int row, boolean horizontal) {
        this.type = type;
        this.col = col;
        this.row = row;
        this.horizontal = horizontal;
    }

    // 移动
    public static QuoridorMove pawn(int col, int row) {
        return new QuoridorMove(TYPE_PAWN, col, row, false);
    }

    // 放板
    public static QuoridorMove wall(boolean horizontal, int col, int row) {
        return new QuoridorMove(TYPE_WALL, col, row, horizontal);
    }

    // 是否放板
    public boolean isWall() {
        return type == TYPE_WALL;
    }

    @Override
    public String toString() {
        return isWall()
            ? "wall(" + (horizontal ? "H" : "V") + "," + col + "," + row + ")"
            : "pawn(" + col + "," + row + ")";
    }

}
