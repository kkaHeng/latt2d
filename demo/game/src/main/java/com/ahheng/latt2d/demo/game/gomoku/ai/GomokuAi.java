package com.ahheng.latt2d.demo.game.gomoku.ai;

import com.ahheng.latt2d.demo.ai.AiCancel;
import com.ahheng.latt2d.demo.ai.GameAi;
import com.ahheng.latt2d.map.longmap.LongHashSet;
import com.ahheng.latt2d.map.longmap.LongSet;
import com.ahheng.latt2d.service.LayoutEngine;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

// 五子棋 AI:负极大值 + Alpha-Beta 剪枝 + 迭代加深
// 算法骨架取自开源五子棋 AI lihongxun945/gobang(github.com/lihongxun945/gobang)的公开思路:
// 点级棋型打分排序候选、极小化极大搜索、启发式缩宽;评估用棋盘的"五连窗口"增量分差
public final class GomokuAi implements GameAi<GomokuBoard> {

    // 档位:深度/思考预算/评估噪声/先手扰动一起拉开棋力
    // 噪声作用于叶子评估;先手扰动只在根层选着时叠加(机机对决免得每局一模一样)
    public record Profile(String name, int maxDepth, long budget, int noise, int rootJitter) {
    }

    private static final Profile[] PROFILES = {
        new Profile("入门", 1, 200, 60, 40), // 一层贪婪 + 大噪声,常走错防
        new Profile("普通", 2, 400, 8, 30),
        new Profile("困难", 4, 800, 0, 16),
        new Profile("宗师", 6, 2000, 0, 12), // 迭代加深在预算内尽力搜深
    };

    private static final long WIN = GomokuBoard.WIN_SCORE;
    private static final long INF = Integer.MAX_VALUE / 4;

    // 内部节点搜索宽度随层数递减:浅层看得宽,深层看得窄
    private static final int[] WIDTHS = {20, 16, 12, 8, 6, 4};

    private static final int[][] DIRS = {{1, 0}, {0, 1}, {1, 1}, {1, -1}};

    // 超时/取消的终止信号:无栈异常,抛接开销可忽略
    private static final class SearchAbort extends RuntimeException {
        static final SearchAbort INSTANCE = new SearchAbort();

        private SearchAbort() {
            super(null, null, false, false);
        }
    }

    private final int player; // 执哪一方(GomokuBoard.BLACK / WHITE)
    private final Profile profile;
    private final Random random = new Random();

    public GomokuAi(int player, String level) {
        this.player = player;
        profile = find(level);
    }

    public static String[] levelNames() {
        var names = new String[PROFILES.length];
        for (var i = 0; i < PROFILES.length; i++) {
            names[i] = PROFILES[i].name;
        }
        return names;
    }

    private static Profile find(String level) {
        for (var p : PROFILES) {
            if (p.name.equals(level)) {
                return p;
            }
        }
        return PROFILES[1];
    }

    @Override
    public String getName() {
        return "五子棋 AI";
    }

    @Override
    public String getLevel() {
        return profile.name;
    }

    @Override
    public long getBudgetMillis() {
        return profile.budget;
    }

    // 计算一步棋(不修改传入局面)
    @Override
    public Object chooseMove(GomokuBoard state) {
        return chooseMove(state, AiCancel.NONE);
    }

    // 计算一步棋(可取消)
    @Override
    public Object chooseMove(GomokuBoard state, AiCancel cancel) {
        long deadline = System.currentTimeMillis() + Math.max(profile.budget, 50);
        var board = state.copy(); // 搜索在副本上做,临时落子不污染真实局面
        var moves = candidates(board);
        if (moves.isEmpty()) {
            return new GomokuMove(board.centerCol, board.centerRow); // 空盘落参考点
        }
        var me = player;
        // 立即取胜点直接走
        var mine = fivePoints(board, moves, me);
        if (!mine.isEmpty()) {
            return mine.get(0);
        }
        // 对手一步成五:必堵;多个堵点取启发式最高的尽力防守
        var theirs = fivePoints(board, moves, other(me));
        if (!theirs.isEmpty()) {
            rank(board, theirs, me);
            return theirs.get(0);
        }
        // 迭代加深:预算内逐层加深,超时/取消用已完成层的结论
        rank(board, moves, me);
        GomokuMove best = moves.get(0);
        for (int depth = 1; depth <= profile.maxDepth; depth++) {
            GomokuMove layer;
            try {
                layer = searchRoot(board, moves, me, depth, deadline, cancel);
            } catch (SearchAbort e) {
                if (cancel.isCancelled()) {
                    return null; // 对局已变,放弃本次思考
                }
                break; // 超时:用上一层结论
            }
            best = layer;
            if (System.currentTimeMillis() >= deadline) {
                break;
            }
        }
        return best;
    }

    // 根层:全宽 + 精排,记录本层最佳着法;先手叠加扰动选着,后手保持确定性防御
    private GomokuMove searchRoot(GomokuBoard board, List<GomokuMove> moves,
                                  int me, int depth, long deadline, AiCancel cancel) {
        long alpha = -INF; // 搜索窗口:精确分,不被扰动污染
        long pickScore = -INF; // 选着:叠加扰动后的分
        GomokuMove best = null;
        for (var m : moves) {
            if (cancel.isCancelled()) {
                throw SearchAbort.INSTANCE;
            }
            board.place(m.col, m.row, me);
            long v;
            if (board.fiveMade) {
                v = WIN; // 立即获胜
            } else {
                v = -negamax(board, depth - 1, -INF, -alpha, other(me), 1, deadline, cancel);
            }
            board.remove(m.col, m.row);
            if (v > alpha) {
                alpha = v;
            }
            if (me == GomokuBoard.BLACK) {
                v += jitter();
            }
            if (v > pickScore) {
                pickScore = v;
                best = m;
            }
        }
        return best != null ? best : moves.get(0);
    }

    // 根层扰动:远小于最小战术威胁分(活四窗口 10000),不影响胜负判定
    private long jitter() {
        return random.nextInt(profile.rootJitter() * 2 + 1) - profile.rootJitter();
    }

    // 负极大值:返回值永远从"当前轮到走的一方"视角出发
    private long negamax(GomokuBoard board, int depth, long alpha, long beta,
                         int color, int ply, long deadline, AiCancel cancel) {
        if (cancel.isCancelled() || System.currentTimeMillis() > deadline) {
            throw SearchAbort.INSTANCE;
        }
        if (depth == 0) {
            return evaluate(board, color);
        }
        var moves = candidates(board);
        if (moves.isEmpty()) {
            return 0; // 棋盘已满,平局
        }
        rank(board, moves, color);
        int width = WIDTHS[Math.min(ply, WIDTHS.length - 1)];
        if (moves.size() > width) {
            moves = moves.subList(0, width);
        }
        long best = -INF;
        for (var m : moves) {
            board.place(m.col, m.row, color);
            long v;
            if (board.fiveMade) {
                v = WIN + depth; // 剩余深度越大 = 越早获胜,优先快赢
            } else {
                v = -negamax(board, depth - 1, -beta, -alpha, other(color), ply + 1, deadline, cancel);
            }
            board.remove(m.col, m.row);
            if (v > best) {
                best = v;
            }
            if (best > alpha) {
                alpha = best;
            }
            if (alpha >= beta) {
                break; // 剪枝
            }
        }
        return best;
    }

    // 候选点:每颗棋子 8 邻域内的空格(按棋子聚合,不依赖棋盘边界,Int32 可用)
    private List<GomokuMove> candidates(GomokuBoard board) {
        var result = new ArrayList<GomokuMove>();
        if (board.stoneCount == 0) {
            return result;
        }
        LongSet seen = new LongHashSet();
        for (var it = board.getCells().it(); it.next(); ) {
            int col = LayoutEngine.col(it.key());
            int row = LayoutEngine.row(it.key());
            for (int dr = -1; dr <= 1; dr++) {
                for (int dc = -1; dc <= 1; dc++) {
                    if (dc == 0 && dr == 0) {
                        continue;
                    }
                    int c = col + dc;
                    int r = row + dr;
                    if (!board.inBounds(c, r) || board.get(c, r) != GomokuBoard.EMPTY) {
                        continue;
                    }
                    if (seen.add(LayoutEngine.toId(c, r))) {
                        result.add(new GomokuMove(c, r));
                    }
                }
            }
        }
        return result;
    }

    // color 在哪些点落子即成五连
    private List<GomokuMove> fivePoints(GomokuBoard board, List<GomokuMove> moves, int color) {
        var result = new ArrayList<GomokuMove>();
        for (var m : moves) {
            if (board.place(m.col, m.row, color)) {
                boolean five = board.fiveMade;
                board.remove(m.col, m.row);
                if (five) {
                    result.add(m);
                }
            }
        }
        return result;
    }

    // 启发式排序:该点进攻分 + 防守分(防守权重略高,先堵后攻),降序
    private void rank(GomokuBoard board, List<GomokuMove> moves, int color) {
        for (var m : moves) {
            m.score = pointScore(board, m.col, m.row, color)
                + pointScore(board, m.col, m.row, other(color)) * 10 / 11;
        }
        moves.sort((a, b) -> Long.compare(b.score, a.score));
    }

    // 点级打分:假设 (col,row) 落 color,过该点四个方向所有五连窗口的分值和(不改棋盘)。
    // 窗口含对方子即作废,否则按窗口内己方棋子数(含落点)取分
    private long pointScore(GomokuBoard board, int col, int row, int color) {
        long score = 0;
        for (int[] d : DIRS) {
            // 过该点的 9 格线段,居中是落点:己方记 1,空记 0,对方/墙记 -1(窗口作废)
            int[] line = new int[9];
            for (int i = -4; i <= 4; i++) {
                int v = board.getWalled(col + d[0] * i, row + d[1] * i);
                line[i + 4] = v == color ? 1 : v == GomokuBoard.EMPTY ? 0 : -1;
            }
            for (int start = 0; start < 5; start++) { // 5 个含落点的窗口
                int own = 0;
                boolean dead = false;
                for (int i = start; i < start + 5; i++) {
                    if (line[i] < 0) {
                        dead = true;
                        break;
                    }
                    own += line[i];
                }
                if (!dead) {
                    score += GomokuBoard.WINDOW_SCORE[own + 1]; // 落点自己占一格
                }
            }
        }
        return score;
    }

    // 叶子评估:窗口分差 + 档位噪声
    private long evaluate(GomokuBoard board, int color) {
        long v = board.evalFor(color);
        if (profile.noise > 0) {
            v += random.nextInt(profile.noise * 2 + 1) - profile.noise;
        }
        return v;
    }

    private static int other(int color) {
        return color == GomokuBoard.BLACK ? GomokuBoard.WHITE : GomokuBoard.BLACK;
    }

}
