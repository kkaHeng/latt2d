package com.ahheng.latt2d.demo.game.ai;

import com.ahheng.latt2d.demo.ai.GameAi;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

// 步步为营 AI:迭代加深 Minimax + Alpha-Beta
// 关键设计(参照成熟实现):
// 1. 挡板候选只取对手周围 5x5 区域,分支因子从 ~130 降到 ~40
// 2. 评估用纯路径差,不做墙数/前进度加权,避免行为漂移
// 3. 上一层的最好着法优先搜索,提高剪枝率
// 4. 时间到立刻返回上一层结果,保证响应
public final class QuoridorAi implements GameAi<QuoridorBoard> {

    // 档位
    public record Profile(String name, int maxDepth, long budget, int wallRadius, double noise) {
    }

    private static final Profile[] PROFILES = {
        new Profile("入门", 2, 250L, 2, 0.25), // 浅层 + 少量随机
        new Profile("普通", 3, 500L, 2, 0.08), // 三层
        new Profile("困难", 5, 1000L, 3, 0.0), // 五层,挡板范围放宽
        new Profile("宗师", 8, 2000L, 3, 0.0), // 八层迭代加深
    };

    private final int player; // 执哪一方
    private final Profile profile; // 档位
    private final Random random = new Random();

    private QuoridorMove lastBest; // 上一层最好着法(用于排序)

    public QuoridorAi(int player, String levelName) {
        this.player = player;
        this.profile = find(levelName);
    }

    private static Profile find(String name) {
        for (var p : PROFILES) {
            if (p.name().equals(name)) return p;
        }
        return PROFILES[1];
    }

    public static String[] levelNames() {
        var names = new String[PROFILES.length];
        for (var i = 0; i < PROFILES.length; i++) names[i] = PROFILES[i].name();
        return names;
    }

    @Override
    public String getName() {
        return "步步为营·" + profile.name();
    }

    @Override
    public String getLevel() {
        return profile.name();
    }

    @Override
    public long getBudgetMillis() {
        return profile.budget();
    }

    @Override
    public Object chooseMove(QuoridorBoard board) {
        var moves = generateMoves(board, player);
        if (moves.isEmpty()) return null;
        // 入门档偶尔随机
        if (profile.noise() > 0 && random.nextDouble() < profile.noise()) {
            return moves.get(random.nextInt(moves.size()));
        }
        return search(board);
    }

    // 迭代加深
    private QuoridorMove search(QuoridorBoard board) {
        var deadline = System.currentTimeMillis() + profile.budget();
        QuoridorMove best = null;
        lastBest = null;
        for (var depth = 1; depth <= profile.maxDepth(); depth++) {
            var result = searchRoot(board, depth, deadline);
            if (result == null) break; // 超时,保留上一层结果
            best = result;
            lastBest = result;
            if (System.currentTimeMillis() >= deadline) break;
        }
        if (best == null) {
            var moves = generateMoves(board, player);
            best = moves.isEmpty() ? null : moves.get(0);
        }
        return best;
    }

    // 根节点:返回 (score, move)
    private QuoridorMove searchRoot(QuoridorBoard board, int depth, long deadline) {
        var moves = orderedMoves(board, player);
        if (moves.isEmpty()) return null;
        var bestMove = moves.get(0);
        var bestScore = Integer.MIN_VALUE + 1;
        var alpha = Integer.MIN_VALUE + 1;
        for (var move : moves) {
            if (System.currentTimeMillis() >= deadline) return null;
            var next = apply(board, move, player);
            var score = -minimax(next, 1 - player, depth - 1,
                Integer.MIN_VALUE + 1, -alpha, deadline);
            if (score > bestScore) {
                bestScore = score;
                bestMove = move;
            }
            if (bestScore > alpha) alpha = bestScore;
        }
        return bestMove;
    }

    // 负极大搜索
    private int minimax(QuoridorBoard board, int side, int depth, int alpha, int beta, long deadline) {
        // 终局判断
        if (board.aRow == 1) return side == 0 ? 100000 : -100000;
        if (board.bRow == QuoridorBoard.H) return side == 1 ? 100000 : -100000;
        if (depth <= 0) return evaluate(board, side);
        if (System.currentTimeMillis() >= deadline) return evaluate(board, side);

        var moves = orderedMoves(board, side);
        if (moves.isEmpty()) return -100000;

        var best = Integer.MIN_VALUE + 1;
        for (var move : moves) {
            var next = apply(board, move, side);
            var score = -minimax(next, 1 - side, depth - 1, -beta, -alpha, deadline);
            if (score > best) best = score;
            if (best > alpha) alpha = best;
            if (alpha >= beta) break;
        }
        return best;
    }

    // 评估:纯路径差(自己的距离 - 对手的距离),越大越好
    private int evaluate(QuoridorBoard board, int side) {
        var mine = board.distanceOf(side);
        var theirs = board.distanceOf(1 - side);
        if (mine >= 999) return -100000;
        if (theirs >= 999) return 100000;
        return theirs - mine;
    }

    // 应用动作
    public static QuoridorBoard apply(QuoridorBoard board, QuoridorMove move, int side) {
        var next = board.copy();
        if (move.isWall()) {
            next.setWall(move.horizontal, move.col, move.row);
            if (side == 0) next.aWalls--;
            else next.bWalls--;
        } else if (side == 0) {
            next.aCol = move.col;
            next.aRow = move.row;
        } else {
            next.bCol = move.col;
            next.bRow = move.row;
        }
        return next;
    }

    // 生成动作:走子 + 对手周围的挡板候选
    public List<QuoridorMove> generateMoves(QuoridorBoard board, int side) {
        var moves = new ArrayList<QuoridorMove>();
        // 走子
        var buffer = new int[3 * 16];
        var count = new int[1];
        board.pawnMoves(side, buffer, count);
        for (var i = 0; i < count[0]; i++) {
            moves.add(QuoridorMove.pawn(buffer[i * 3 + 1], buffer[i * 3 + 2]));
        }
        // 挡板:只在对手附近生成
        var walls = side == 0 ? board.aWalls : board.bWalls;
        if (walls <= 0) return moves;
        var oc = side == 0 ? board.bCol : board.aCol;
        var or = side == 0 ? board.bRow : board.aRow;
        // 挡板只考虑对手附近,半径由档位决定
        var radius = Math.max(1, profile.wallRadius());
        for (var col = oc - radius; col <= oc + radius; col++) {
            for (var row = or - radius; row <= or + radius; row++) {
                addWallIfValid(board, moves, true, col, row);
                addWallIfValid(board, moves, false, col, row);
            }
        }
        return moves;
    }

    // 挡板:几何合法 + 不封死任何一方
    private static void addWallIfValid(QuoridorBoard board, List<QuoridorMove> moves,
                                       boolean horizontal, int col, int row) {
        if (!board.wallLegal(horizontal, col, row)) return;
        var probe = board.copy();
        probe.setWall(horizontal, col, row);
        if (probe.distanceOf(0) >= 999 || probe.distanceOf(1) >= 999) return;
        moves.add(QuoridorMove.wall(horizontal, col, row));
    }

    // 着法排序:上一层最好着法优先,其余走子在前挡板在后
    private List<QuoridorMove> orderedMoves(QuoridorBoard board, int side) {
        var moves = generateMoves(board, side);
        if (lastBest != null) {
            moves.sort((a, b) -> {
                var am = sameMove(a, lastBest) ? 0 : 1;
                var bm = sameMove(b, lastBest) ? 0 : 1;
                return am - bm;
            });
        }
        return moves;
    }

    private static boolean sameMove(QuoridorMove a, QuoridorMove b) {
        if (a == b) return true;
        if (a == null || b == null) return false;
        if (a.isWall() != b.isWall()) return false;
        if (a.col != b.col || a.row != b.row) return false;
        return !a.isWall() || a.horizontal == b.horizontal;
    }

    // 生成全部动作(不限挡板范围,供测试与兜底用)
    public static List<QuoridorMove> generateAllMoves(QuoridorBoard board, int side) {
        var moves = new ArrayList<QuoridorMove>();
        var buffer = new int[3 * 16];
        var count = new int[1];
        board.pawnMoves(side, buffer, count);
        for (var i = 0; i < count[0]; i++) {
            moves.add(QuoridorMove.pawn(buffer[i * 3 + 1], buffer[i * 3 + 2]));
        }
        var walls = side == 0 ? board.aWalls : board.bWalls;
        if (walls <= 0) return moves;
        for (var col = 1; col <= QuoridorBoard.W; col++) {
            for (var row = 1; row <= QuoridorBoard.H; row++) {
                addWallIfValid(board, moves, true, col, row);
                addWallIfValid(board, moves, false, col, row);
            }
        }
        return moves;
    }

}
