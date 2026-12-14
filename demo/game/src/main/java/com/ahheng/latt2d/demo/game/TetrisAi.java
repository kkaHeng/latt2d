package com.ahheng.latt2d.demo.game;

import java.util.Arrays;

// 俄罗斯方块 AI:El-Tetris 六特征启发式(权重与特征定义取自 imake.ninja/el-tetris 的公开资料)
// 对当前件枚举全部(旋转×列)落点硬降打分取最高;盘面用下标 0 = 顶行的二维数组,行号向下递增,与 Demo 视觉行号同向
public final class TetrisAi {

    // 六特征权重(El-Tetris 原版精确值,分越大越好)
    private static final double W_LANDING = -4.500158825082766; // 落点高度
    private static final double W_ROWS = 3.4181268101392694; // 消行数
    private static final double W_ROW_TRANS = -3.2178882868487753; // 行变换
    private static final double W_COL_TRANS = -9.348695305445199; // 列变换
    private static final double W_HOLES = -7.899265427351652; // 洞数
    private static final double W_WELLS = -3.3855972247263626; // 井深累计

    private TetrisAi() {
    }

    // 一个落点:旋转态 + 锚点列
    public static final class Move {

        public final int rot;
        public final int x;

        Move(int rot, int x) {
            this.rot = rot;
            this.x = x;
        }
    }

    // 选落点:board[v][c](下标 0 = 顶行,1 起);rots = 当前件各旋转态格子{dx,dy},nextRots 同构、可空
    // nextRots 非空时做一层 lookahead:落点分 = 落定后预告件能拿到的最优分;全部落点都出顶时返回 null
    public static Move choose(int[][] board, int[][][] rots, int[][][] nextRots) {
        Move best = null;
        double bestScore = 0;
        boolean first = true;
        for (int rot = 0; rot < rots.length; rot++) {
            if (dupRotation(rots, rot)) {
                continue; // 同形旋转态只枚举一次,免得选到等价态平白多转几圈
            }
            for (int x = minX(board, rots[rot]); x <= maxX(board, rots[rot]); x++) {
                int y = rest(board, rots[rot], x);
                if (y < 0) {
                    continue; // 落点堆出顶,不要
                }
                double score = scorePlacement(board, rots[rot], x, y, nextRots);
                if (first || score > bestScore) {
                    bestScore = score;
                    best = new Move(rot, x);
                    first = false;
                }
            }
        }
        return best;
    }

    // 落点分:落定消行后的六特征加权和;有预告件时换成下一层落点能拿到的最优分(无处可放则维持本层分)
    private static double scorePlacement(int[][] board, int[][] cells, int x, int y, int[][][] nextRots) {
        double landing = landingHeight(board, cells, x, y);
        int[] out = {0};
        int[][] after = lockAndClear(board, cells, x, y, out);
        double score = features(after, out[0], landing);
        if (nextRots != null) {
            double child = bestOwn(after, nextRots);
            if (!Double.isNaN(child)) {
                score = child;
            }
        }
        return score;
    }

    // 一层落点枚举的本层最高分(只看特征不做更深 lookahead);无处可放返回 NaN
    private static double bestOwn(int[][] board, int[][][] rots) {
        double best = Double.NaN;
        for (int rot = 0; rot < rots.length; rot++) {
            if (dupRotation(rots, rot)) {
                continue;
            }
            for (int x = minX(board, rots[rot]); x <= maxX(board, rots[rot]); x++) {
                int y = rest(board, rots[rot], x);
                if (y < 0) {
                    continue;
                }
                double score = features(lockAndClear(board, rots[rot], x, y, new int[1]),
                    0, landingHeight(board, rots[rot], x, y));
                if (Double.isNaN(best) || score > best) {
                    best = score;
                }
            }
        }
        return best;
    }

    // ===== 落点模拟 =====

    // 锚点列下限(最左格不越左墙)
    private static int minX(int[][] board, int[][] cells) {
        int min = Integer.MAX_VALUE;
        for (var cell : cells) {
            min = Math.min(min, cell[0]);
        }
        return 1 - min;
    }

    // 锚点列上限(最右格不越右墙)
    private static int maxX(int[][] board, int[][] cells) {
        int max = Integer.MIN_VALUE;
        for (var cell : cells) {
            max = Math.max(max, cell[0]);
        }
        return board[0].length - max;
    }

    // 停靠锚点行:从全悬空一路降到下一个落点;任一格堆出顶(行号 <1)返回 -1
    private static int rest(int[][] board, int[][] cells, int x) {
        int y = -3; // 各旋转态 dy 最大 3,锚点 -3 时整件悬在场上方
        while (canPlace(board, cells, x, y + 1)) {
            y++;
        }
        for (var cell : cells) {
            if (y + cell[1] < 1) {
                return -1;
            }
        }
        return y;
    }

    // 该锚点能否放置:行出底/列出界/压到实格都不行,悬在顶上(行号 <1)按空处理
    private static boolean canPlace(int[][] board, int[][] cells, int x, int y) {
        for (var cell : cells) {
            int c = x + cell[0];
            int v = y + cell[1];
            if (c < 1 || c > board[0].length || v > board.length) {
                return false;
            }
            if (v >= 1 && board[v - 1][c - 1] != 0) {
                return false;
            }
        }
        return true;
    }

    // 落定并消行,返回新盘面(不污染原盘面);out[0] 带回消行数
    private static int[][] lockAndClear(int[][] board, int[][] cells, int x, int y, int[] out) {
        var g = new int[board.length][board[0].length];
        for (int v = 0; v < board.length; v++) {
            g[v] = board[v].clone();
        }
        for (var cell : cells) {
            g[y + cell[1] - 1][x + cell[0] - 1] = 1;
        }
        int w = g.length - 1; // 从底行往上回填:满行摘掉,余行保持次序整体下挪,顶部空缺补零行
        for (int v = g.length - 1; v >= 0; v--) {
            boolean full = true;
            for (int c = 0; c < g[0].length; c++) {
                if (g[v][c] == 0) {
                    full = false;
                    break;
                }
            }
            if (full) {
                out[0]++;
            } else {
                g[w--] = g[v];
            }
        }
        for (; w >= 0; w--) {
            g[w] = new int[g[0].length];
        }
        return g;
    }

    // ===== 六特征 =====

    // 落点高度:件最上最下两行到池底距离的平均(视觉行号 1 = 顶行,离底 = 行数 - v + 1)
    private static double landingHeight(int[][] board, int[][] cells, int x, int y) {
        int minV = Integer.MAX_VALUE;
        int maxV = Integer.MIN_VALUE;
        for (var cell : cells) {
            int v = y + cell[1];
            minV = Math.min(minV, v);
            maxV = Math.max(maxV, v);
        }
        return board.length + 1 - (minV + maxV) / 2.0;
    }

    // 六特征加权和:行变换、列变换、洞、井共用一趟逐列扫描;堆面以上的纯空行不统计(空盘免罚)
    private static double features(int[][] g, int cleared, double landing) {
        int stackTop = -1; // 堆面 = 序号最小的实格行(堆从底往上长)
        for (int v = 0; v < g.length && stackTop < 0; v++) {
            for (int c = 0; c < g[0].length; c++) {
                if (g[v][c] != 0) {
                    stackTop = v;
                    break;
                }
            }
        }
        if (stackTop < 0) {
            return W_LANDING * landing; // 空盘没有变换/洞/井可算
        }
        double rowTrans = 0;
        for (int v = stackTop; v < g.length; v++) {
            boolean prev = true; // 左墙按已填
            for (int c = 0; c < g[0].length; c++) {
                boolean cur = g[v][c] != 0;
                if (cur != prev) {
                    rowTrans++;
                }
                prev = cur;
            }
            if (!prev) {
                rowTrans++; // 右墙按已填
            }
        }
        double colTrans = 0;
        double holes = 0;
        double wells = 0;
        for (int c = 0; c < g[0].length; c++) {
            boolean prev = false; // 堆面上方按空
            boolean seenFill = false;
            int wellRun = 0;
            for (int v = stackTop; v < g.length; v++) {
                boolean cur = g[v][c] != 0;
                if (cur != prev) {
                    colTrans++;
                }
                if (!cur && seenFill) {
                    holes++; // 头顶压着实格的空格,一格一个洞
                }
                boolean left = c == 0 || g[v][c - 1] != 0;
                boolean right = c == g[0].length - 1 || g[v][c + 1] != 0;
                if (!cur && left && right) {
                    wells += ++wellRun; // 连续井格逐个累加,深度 d 的井自然累计 d(d+1)/2
                } else {
                    wellRun = 0;
                }
                if (cur) {
                    seenFill = true;
                }
                prev = cur;
            }
            if (!prev) {
                colTrans++; // 池底按已填
            }
        }
        return W_LANDING * landing + W_ROWS * cleared
            + W_ROW_TRANS * rowTrans + W_COL_TRANS * colTrans
            + W_HOLES * holes + W_WELLS * wells;
    }

    // 旋转态与前面某个完全同形(O 件四态同形、I/S/Z 两两重复)则算重复
    private static boolean dupRotation(int[][][] rots, int r) {
        for (int i = 0; i < r; i++) {
            if (Arrays.deepEquals(rots[i], rots[r])) {
                return true;
            }
        }
        return false;
    }

}
