package com.ahheng.latt2d.demo.game.gomoku.ai;

// 五子棋棋盘(纯数据,稠密 15×15,坐标 1..15 与界面一致)
// 评估用"五连窗口"增量计分:过任意格的五连窗口共 4 方向 × 5 个,
// 窗口内只含一色棋子才有价值,分值按窗口内棋子数取;落子/提子只重算过该点的窗口,
// 全盘总分 O(40) 增量维护——活四天然比冲四多一个满窗(两倍分),眠三/活三同理,无需棋型命名
public final class GomokuBoard {

    public static final int SIZE = 15;
    public static final int EMPTY = 0;
    public static final int BLACK = 1;
    public static final int WHITE = 2;

    // 窗口分:窗口内同色棋子数 -> 分值(五连 = 必胜分)
    public static final long[] WINDOW_SCORE = {0, 1, 100, 1000, 10000, 10_000_000L};
    public static final long WIN_SCORE = WINDOW_SCORE[5];

    private static final int[][] DIRS = {{1, 0}, {0, 1}, {1, 1}, {1, -1}};

    private final int[] cells = new int[SIZE * SIZE]; // (col-1) + (row-1) * SIZE
    private long blackScore; // 黑方窗口总分
    private long whiteScore; // 白方窗口总分

    public int lastCol; // 最后一手(0 表示还没落过子)
    public int lastRow;
    public int stoneCount;
    public boolean fiveMade; // 最近一次 place 是否形成五连(搜索热路径用)

    public int get(int col, int row) {
        if (col < 1 || col > SIZE || row < 1 || row > SIZE) {
            return EMPTY;
        }
        return cells[(row - 1) * SIZE + (col - 1)];
    }

    // 落子,返回是否成功
    public boolean place(int col, int row, int color) {
        if (col < 1 || col > SIZE || row < 1 || row > SIZE) {
            return false;
        }
        int idx = (row - 1) * SIZE + (col - 1);
        if (cells[idx] != EMPTY) {
            return false;
        }
        adjustWindows(col, row, -1); // 先扣掉空点参与窗口的旧贡献
        cells[idx] = color;
        stoneCount++;
        adjustWindows(col, row, 1);
        lastCol = col;
        lastRow = row;
        fiveMade = hasFiveAt(col, row);
        return true;
    }

    // 撤销落子(AI 搜索用),增量分数同步回退
    public void remove(int col, int row) {
        int idx = (row - 1) * SIZE + (col - 1);
        if (cells[idx] == EMPTY) {
            return;
        }
        adjustWindows(col, row, -1);
        cells[idx] = EMPTY;
        stoneCount--;
        adjustWindows(col, row, 1);
        fiveMade = false;
    }

    // 深拷贝(AI 搜索在副本上做)
    public GomokuBoard copy() {
        var b = new GomokuBoard();
        System.arraycopy(cells, 0, b.cells, 0, cells.length);
        b.blackScore = blackScore;
        b.whiteScore = whiteScore;
        b.lastCol = lastCol;
        b.lastRow = lastRow;
        b.stoneCount = stoneCount;
        return b;
    }

    // 全盘评估:以 color 视角的窗口分差(O(1))
    public long evalFor(int color) {
        return color == BLACK ? blackScore - whiteScore : whiteScore - blackScore;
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
            while (get(c, r) == color) {
                count++;
                c += d[0];
                r += d[1];
            }
            c = col - d[0];
            r = row - d[1];
            while (get(c, r) == color) {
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

    // 重算过 (col,row) 的全部五连窗口,按 sign 累加进总分
    private void adjustWindows(int col, int row, int sign) {
        for (int[] d : DIRS) {
            for (int k = -4; k <= 0; k++) {
                int sc = col + d[0] * k;
                int sr = row + d[1] * k;
                int ec = sc + d[0] * 4;
                int er = sr + d[1] * 4;
                if (sc < 1 || sc > SIZE || sr < 1 || sr > SIZE
                    || ec < 1 || ec > SIZE || er < 1 || er > SIZE) {
                    continue;
                }
                int black = 0;
                int white = 0;
                for (int i = 0; i < 5; i++) {
                    int v = cells[(sr - 1 + d[1] * i) * SIZE + (sc - 1 + d[0] * i)];
                    if (v == BLACK) {
                        black++;
                    } else if (v == WHITE) {
                        white++;
                    }
                }
                if (black > 0 && white > 0) {
                    continue; // 混色窗口两头堵死,无价值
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
