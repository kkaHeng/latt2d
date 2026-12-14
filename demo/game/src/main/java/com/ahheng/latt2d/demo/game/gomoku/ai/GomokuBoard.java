package com.ahheng.latt2d.demo.game.gomoku.ai;

import com.ahheng.latt2d.service.LayoutEngine;
import com.ahheng.latt2d.map.longmap.LongObjHash;
import com.ahheng.latt2d.map.longmap.LongObjectMap;

// 五子棋棋盘(纯数据,稀疏存储,坐标任意 int32,键用引擎同款 id 合成)
// 评估用"五连窗口"增量计分:过任意格 4 方向 × 5 个窗口,窗口内只含一色才有分,
// 落子/提子只重算过该点的窗口,全盘总分 O(40) 增量维护——活四天然比冲四多一个满窗,无需棋型命名
public final class GomokuBoard {

    public static final int EMPTY = 0;
    public static final int BLACK = 1;
    public static final int WHITE = 2;

    // 窗口分:窗口内同色棋子数 -> 分值(五连 = 必胜分)
    public static final long[] WINDOW_SCORE = {0, 1, 100, 1000, 10000, 10_000_000L};
    public static final long WIN_SCORE = WINDOW_SCORE[5];

    private static final int[][] DIRS = {{1, 0}, {0, 1}, {1, 1}, {1, -1}};

    private final LongObjectMap<Integer> cells = new LongObjHash<>(); // 格子 id -> 颜色
    private long blackScore; // 黑方窗口总分
    private long whiteScore; // 白方窗口总分

    public int stoneCount;
    public boolean fiveMade; // 最近一次 place 是否形成五连(搜索热路径用)

    public int centerCol; // 空盘首手参考点(页面按模式给定:有限盘=天元,Int32=原点)
    public int centerRow;

    // 可选边界(Int32 无界;有限盘由页面给定,候选点不得越界)
    public int boundMin = Integer.MIN_VALUE;
    public int boundMax = Integer.MAX_VALUE;

    // 墙:界外的占位色,对黑白双方都是堵
    public static final int WALL = 3;

    public boolean inBounds(int col, int row) {
        return col >= boundMin && col <= boundMax && row >= boundMin && row <= boundMax;
    }

    // 读取格子;有限盘的界外视为墙(对黑白都算占位,窗口自动作废/连珠自然终止)
    public int getWalled(int col, int row) {
        return inBounds(col, row) ? get(col, row) : WALL;
    }

    public int get(int col, int row) {
        Integer color = cells.get(LayoutEngine.toId(col, row));
        return color == null ? EMPTY : color;
    }

    // 落子,返回是否成功
    public boolean place(int col, int row, int color) {
        long id = LayoutEngine.toId(col, row);
        if (cells.get(id) != null) {
            return false;
        }
        adjustWindows(col, row, -1); // 先扣掉空点参与窗口的旧贡献
        cells.put(id, color);
        stoneCount++;
        adjustWindows(col, row, 1);
        fiveMade = hasFiveAt(col, row);
        return true;
    }

    // 撤销落子(AI 搜索用),增量分数同步回退
    public void remove(int col, int row) {
        long id = LayoutEngine.toId(col, row);
        if (cells.get(id) == null) {
            return;
        }
        adjustWindows(col, row, -1);
        cells.remove(id);
        stoneCount--;
        adjustWindows(col, row, 1);
        fiveMade = false;
    }

    // 深拷贝(AI 搜索在副本上做)
    public GomokuBoard copy() {
        var b = new GomokuBoard();
        for (var it = cells.it(); it.next(); ) {
            b.cells.put(it.key(), it.value());
        }
        b.blackScore = blackScore;
        b.whiteScore = whiteScore;
        b.stoneCount = stoneCount;
        b.centerCol = centerCol;
        b.centerRow = centerRow;
        b.boundMin = boundMin;
        b.boundMax = boundMax;
        return b;
    }

    // 全盘评估:以 color 视角的窗口分差(O(1))
    public long evalFor(int color) {
        return color == BLACK ? blackScore - whiteScore : whiteScore - blackScore;
    }

    // 供 AI 遍历棋子(迭代中不得修改棋盘)
    public LongObjectMap<Integer> getCells() {
        return cells;
    }

    // (col,row) 起向四个方向是否已有五连
    private boolean hasFiveAt(int col, int row) {
        int color = get(col, row);
        if (color == EMPTY) {
            return false;
        }
        for (int[] d : DIRS) {
            int count = 1;
            int c = col + d[0];
            int r = row + d[1];
            while (getWalled(c, r) == color) {
                count++;
                c += d[0];
                r += d[1];
            }
            c = col - d[0];
            r = row - d[1];
            while (getWalled(c, r) == color) {
                count++;
                c -= d[0];
                r -= d[1];
            }
            if (count >= 5) {
                return true;
            }
        }
        return false;
    }

    // 重算过 (col,row) 的全部五连窗口,按 sign 累加进总分(界外按墙算,窗口自动作废)
    private void adjustWindows(int col, int row, int sign) {
        for (int[] d : DIRS) {
            for (int k = -4; k <= 0; k++) {
                int black = 0;
                int white = 0;
                for (int i = 0; i < 5; i++) {
                    int v = getWalled(col + d[0] * (k + i), row + d[1] * (k + i));
                    if (v == BLACK || v == WALL) {
                        black++;
                    }
                    if (v == WHITE || v == WALL) {
                        white++;
                    }
                }
                if (black > 0 && white > 0) {
                    continue; // 混色(含墙)窗口两头堵死,无价值
                }
                if (black > 0) {
                    blackScore += sign * WINDOW_SCORE[black];
                } else if (white > 0) {
                    whiteScore += sign * WINDOW_SCORE[white];
                }
            }
        }
    }

}
