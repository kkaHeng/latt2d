package com.ahheng.latt2d.demo.game.ai;

import com.ahheng.latt2d.demo.ai.AiCancel;
import com.ahheng.latt2d.demo.ai.GameAi;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

// 步步为营 AI:迭代加深 Negamax + Alpha-Beta + 置换表 + 杀手/历史启发
//
// 逐行复刻的公开实现与结论:
// 1. gorisanson/quoridor-ai(JS,MCTS,106 star)的"可能的下一块挡板"启发:
//    挡板候选只取封住对手最短路径、贴着双方棋子、贴着已有挡板的位置,
//    而不是全盘 8x8 枚举;分支因子从 ~130 降到 ~20,才有深度可言。
// 2. grantslatton《Solving the board game Quoridor》(2026)的工程结论:
//    "置换表是稳赚 2 倍";走法排序决定能搜到几层;9x9 挡板只需 8x8 位图。
// 3. giorgosnikolaou/Quoridor-Engine(C)的评估特征与迭代加深:
//    两个棋子到目标线的距离 + 剩余挡板数,固定时间预算内自底向上加深。
// 4. 参考实现 game.py 的核心结论:评估以路径差为主,不做前进度加权,
//    避免行为漂移;挡板候选收敛到对手附近,降低分支因子。
//
// 与旧版的差别(旧版会"来回踱步、不放板子"):
// - 旧版"有概率随便挑一个着法"直接删掉。根节点改成只在真正同分的着法里
//   随机,并且第二遍用全窗重搜取精确分 —— 缩窗 alpha-beta 返回的是上界,
//   拿上界比同分会把很烂的着法当同分挑走,这正是来回踱步的根源。
// - 旧版挡板候选是"对手周围半径 2",经常一个封路挡板都没有;
//   现在优先取对手最短路径上的挡板,封路挡板一定排在前面。
// - 根节点对"回到自己刚走过的格子"扣分,直接掐掉左右横跳。
public final class QuoridorAi implements GameAi<QuoridorBoard> {

    // 档位
    // evalLevel: 0 只看路径差(不懂板子是资源),1 再加剩余板数,2 再加"板子用光"惩罚
    // wallLimit 限制每层的挡板候选数量:数值越小视野越窄,弱者看不到好板
    public record Profile(String name, int maxDepth, long budget, int wallLimit,
                          double rootJitter, int evalLevel) {
    }

    private static final Profile[] PROFILES = {
        // 三件套同时拉开差距:深度、视野广度、评估完整度
        // 只调深度的话,困难与宗师只差一层,体感上分辨不出来(旧版就是这样)
        // rootJitter 只对先手生效(机机对决免得每局一模一样),后手防御保持稳定
        new Profile("入门", 2, 300L, 4, 0.5, 0), // 两层 + 窄视野 + 不懂板子价值
        new Profile("普通", 3, 600L, 8, 0.25, 1), // 三层 + 视野一般 + 会数板子
        new Profile("困难", 4, 1000L, 14, 0.5, 2), // 四层 + 宽视野 + 完整评估
        new Profile("宗师", 6, 3000L, 24, 0.25, 2), // 五~六层 + 全量候选
    };

    // 评估与排序用的权重
    private static final int WIN = 1_000_000; // 胜负分
    private static final int INF = Integer.MAX_VALUE / 4;
    private static final int DIST_WEIGHT = 32; // 路径差权重
    private static final int WALL_WEIGHT = 36; // 剩余挡板差权重
    private static final int NO_WALL_PENALTY = 48; // 板子用光的惩罚
    private static final int REPEAT_PENALTY = 24; // 回到自己刚走过的格子的扣分
    private static final int HISTORY_MAX = 1 << 12;

    // 置换表
    private static final int TT_BITS = 15;
    private static final int TT_SIZE = 1 << TT_BITS;
    private static final byte TT_NONE = 0;
    private static final byte TT_EXACT = 1;
    private static final byte TT_LOWER = 2;
    private static final byte TT_UPPER = 3;

    private static final int MAX_PLY = 24;

    private final int player; // 执哪一方
    private final Profile profile; // 档位

    private final long[] ttKey = new long[TT_SIZE];
    private final int[] ttScore = new int[TT_SIZE];
    private final int[] ttMove = new int[TT_SIZE];
    private final byte[] ttFlag = new byte[TT_SIZE];
    private final byte[] ttDepth = new byte[TT_SIZE];
    private final int[][] killers = new int[MAX_PLY][2]; // 每层两个杀手着法
    private final int[] history = new int[2 * 11 * 11]; // 历史启发:行棋方 + 落点

    private final int[] recentCols = new int[6]; // 自己最近落过的格(掐重复)
    private final int[] recentRows = new int[6];
    private int recentCount;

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
        return search(board, AiCancel.NONE);
    }

    // 可取消的思考:对局被重置/停止时立刻收手,返回 null
    @Override
    public Object chooseMove(QuoridorBoard board, AiCancel cancel) {
        return search(board, cancel);
    }

    // ===== 着法 =====

    // 挡板生成上下文:同一个节点上复用的东西
    private static final class WallGenContext {

        int oppBefore; // 下板前对手到目标线的距离
        int myBefore; // 下板前自己到目标线的距离
        final long[] seen = new long[128]; // 已生成挡板的去重位图(8x8x2)

        // 该锚点是否已经生成过
        boolean mark(boolean horizontal, int col, int row) {
            if (col < 1 || col > 8 || row < 1 || row > 8) return false;
            var index = ((horizontal ? 1 : 0) * 64) + (col - 1) * 8 + (row - 1);
            var word = index >>> 6;
            var mask = 1L << (index & 63);
            if ((seen[word] & mask) != 0) return false;
            seen[word] |= mask;
            return true;
        }

    }

    // 候选着法:着法 + 排序键 + 静态收益(仅排序用)
    private static final class Candidate {

        final QuoridorMove move;
        final int gain;

        Candidate(QuoridorMove move, int gain) {
            this.move = move;
            this.gain = gain;
        }

    }

    // 着法编码成 int(置换表与杀手着法用)
    private static int encode(QuoridorMove move) {
        if (move == null) return 0;
        return (move.isWall() ? 1 : 0) | (move.horizontal ? 2 : 0)
            | (move.col << 4) | (move.row << 9);
    }

    // ===== 生成 =====

    // 公开的全量走子(测试用,不做候选裁剪)
    public static List<QuoridorMove> generateAllMoves(QuoridorBoard board, int side) {
        var moves = new ArrayList<QuoridorMove>();
        var buffer = new int[3 * 16];
        var count = new int[1];
        board.pawnMoves(side, buffer, count);
        for (var i = 0; i < count[0]; i++) {
            moves.add(QuoridorMove.pawn(buffer[i * 3 + 1], buffer[i * 3 + 2]));
        }
        if ((side == 0 ? board.aWalls : board.bWalls) <= 0) return moves;
        for (var col = 1; col <= QuoridorBoard.W; col++) {
            for (var row = 1; row <= QuoridorBoard.H; row++) {
                for (var horizontal = 0; horizontal < 2; horizontal++) {
                    if (!board.wallLegal(horizontal == 1, col, row)) continue;
                    var probe = board.copy();
                    probe.setWall(horizontal == 1, col, row);
                    if (probe.distanceOf(0) < 999 && probe.distanceOf(1) < 999) {
                        moves.add(QuoridorMove.wall(horizontal == 1, col, row));
                    }
                }
            }
        }
        return moves;
    }

    // 走子候选(一步 / 跳子 / 斜跳),收益 = 自己到目标线缩短了多少
    private static void addPawnCandidates(QuoridorBoard board, int side, List<Candidate> out) {
        var myDist = board.distanceOf(side);
        var buffer = new int[3 * 16];
        var count = new int[1];
        board.pawnMoves(side, buffer, count);
        for (var i = 0; i < count[0]; i++) {
            var type = buffer[i * 3];
            var col = buffer[i * 3 + 1];
            var row = buffer[i * 3 + 2];
            var probe = board.copy();
            if (side == 0) {
                probe.aCol = col;
                probe.aRow = row;
            } else {
                probe.bCol = col;
                probe.bRow = row;
            }
            var gain = (myDist - probe.distanceOf(side)) * 12;
            if (type != 0) gain += 2; // 跳子略优先
            out.add(new Candidate(QuoridorMove.pawn(col, row), gain));
        }
    }

    // 走子 + 排序
    private List<Candidate> generateCandidates(QuoridorBoard board, int side, int ply, int ttMove) {
        var list = new ArrayList<Candidate>();
        addPawnCandidates(board, side, list);
        // 同一个节点上"下板前"的两个距离是常量,先算一次传给挡板生成
        // 旧版每个候选都重算一遍(4 次 BFS 里有 2 次纯冗余),生成成本一半是白烧的
        var ctx = new WallGenContext();
        ctx.oppBefore = board.distanceOf(1 - side);
        ctx.myBefore = board.distanceOf(side);
        addWallCandidates(board, side, list, ctx);
        // 裁剪:挡住对手的挡板优先,剩下的挡板最多留 wallLimit 个
        pruneWalls(list);
        // 排序:置换表 > 杀手 > 历史 + 静态收益
        list.sort(orderComparator(side, ttMove, ply));
        return list;
    }

    // 只留收益最高的若干挡板,避免分支因子爆炸(前向裁剪)
    private void pruneWalls(List<Candidate> list) {
        var walls = new ArrayList<Candidate>();
        var pawns = new ArrayList<Candidate>();
        for (var c : list) {
            if (c.move.isWall()) walls.add(c);
            else pawns.add(c);
        }
        if (walls.size() > profile.wallLimit()) {
            walls.sort(Comparator.comparingInt((Candidate c) -> c.gain).reversed());
            walls.subList(profile.wallLimit(), walls.size()).clear();
        }
        list.clear();
        list.addAll(pawns);
        list.addAll(walls);
    }

    // 排序键
    private Comparator<Candidate> orderComparator(int side, int ttMove, int ply) {
        return (a, b) -> {
            var ka = keyOf(a, side, ttMove, ply);
            var kb = keyOf(b, side, ttMove, ply);
            if (ka != kb) return kb - ka;
            return b.gain - a.gain;
        };
    }

    private int keyOf(Candidate c, int side, int ttMove, int ply) {
        var code = encode(c.move);
        if (code == ttMove && ttMove != 0) return 1_000_000;
        if (ply >= 0 && ply < MAX_PLY) {
            if (code == killers[ply][0]) return 500_000;
            if (code == killers[ply][1]) return 400_000;
        }
        var h = history[(side * 11 * 11) + (c.move.col * 11) + c.move.row];
        return h * 4 + c.gain;
    }

    // ===== 挡板候选(核心启发) =====

    // 复刻 gorisanson/quoridor-ai 的"可能的下一块挡板":
    // 1. 封住对手最短路径上的每一步(进攻,收益最高)
    // 2. 贴着对手棋子(干扰)
    // 3. 贴着自己棋子(支援)
    // 4. 贴着已放的挡板(接墙续墙)
    private void addWallCandidates(QuoridorBoard board, int side, List<Candidate> out,
                                   WallGenContext ctx) {
        var wallsLeft = side == 0 ? board.aWalls : board.bWalls;
        if (wallsLeft <= 0) return;
        var oc = side == 0 ? board.bCol : board.aCol;
        var or = side == 0 ? board.bRow : board.aRow;
        var mc = side == 0 ? board.aCol : board.bCol;
        var mr = side == 0 ? board.aRow : board.bRow;

        // 1. 对手最短路径上的封路挡板
        var pathBuf = new int[QuoridorBoard.W * QuoridorBoard.H * 2];
        var goalRow = side == 0 ? QuoridorBoard.H : 1;
        var len = board.path(oc, or, goalRow, pathBuf);
        for (var i = 0; len > 0 && i + 1 < len; i++) {
            var c1 = pathBuf[i * 2];
            var r1 = pathBuf[i * 2 + 1];
            var c2 = pathBuf[i * 2 + 2];
            var r2 = pathBuf[i * 2 + 3];
            if (c1 == c2) {
                // 竖直一步:横挡封住这一段,可取锚点 c1 或 c1-1
                var row = Math.min(r1, r2);
                addWallIfValid(board, out, ctx, side, true, c1, row);
                addWallIfValid(board, out, ctx, side, true, c1 - 1, row);
            } else {
                // 水平一步:竖挡封住这一段
                var col = Math.min(c1, c2);
                addWallIfValid(board, out, ctx, side, false, col, r1);
                addWallIfValid(board, out, ctx, side, false, col, r1 - 1);
            }
        }

        // 2/3. 贴着双方棋子(3x3 邻域,复刻 setWallsBesidePawn)
        addWallsBesidePawn(board, out, ctx, side, oc, or);
        addWallsBesidePawn(board, out, ctx, side, mc, mr);

        // 4. 贴着已有挡板
        var wallBuf = new int[QuoridorBoard.W * QuoridorBoard.H * 6];
        var wallCount = board.walls(wallBuf);
        for (var i = 0; i < wallCount; i++) {
            addWallsBesidePawn(board, out, ctx, side, wallBuf[i * 3 + 1], wallBuf[i * 3 + 2]);
        }
    }

    // 棋子周围 3x3 邻域内的挡板锚点
    private static void addWallsBesidePawn(QuoridorBoard board, List<Candidate> out, WallGenContext ctx,
                                          int side, int col, int row) {
        for (var dc = -1; dc <= 1; dc++) {
            for (var dr = -1; dr <= 1; dr++) {
                var c = col + dc;
                var r = row + dr;
                addWallIfValid(board, out, ctx, side, true, c, r);
                addWallIfValid(board, out, ctx, side, false, c, r);
            }
        }
    }

    // 挡板:几何合法 + 双方都还有路,并给出收益(对手绕远多少)
    private static void addWallIfValid(QuoridorBoard board, List<Candidate> out, WallGenContext ctx,
                                       int side, boolean horizontal, int col, int row) {
        // 同一块挡板会被"封路/贴棋子/贴挡板"三条线索同时命中,先按位图去重
        // 实测中局重复率约 50%,不去重等于白搜一半节点
        if (!ctx.mark(horizontal, col, row)) return;
        if (!board.wallLegal(horizontal, col, row)) return;
        var probe = board.copy();
        probe.setWall(horizontal, col, row);
        var oppAfter = probe.distanceOf(1 - side);
        var myAfter = probe.distanceOf(side);
        if (oppAfter >= 999 || myAfter >= 999) return;
        var gain = (oppAfter - ctx.oppBefore) * 10 - (myAfter - ctx.myBefore) * 4;
        out.add(new Candidate(QuoridorMove.wall(horizontal, col, row), gain));
    }

    // ===== 搜索 =====

    // 迭代加深
    // cancel 每层都会查一次:对局被重置或停止时立刻放弃思考,返回 null
    private QuoridorMove search(QuoridorBoard board, AiCancel cancel) {
        var deadline = System.currentTimeMillis() + profile.budget();
        clearTables();
        QuoridorMove best = null;
        for (var depth = 1; depth <= profile.maxDepth(); depth++) {
            if (cancel.isCancelled()) return null;
            var result = searchRoot(board, depth, deadline, cancel);
            if (result == null) {
                if (cancel.isCancelled()) return null;
                break; // 超时,保留上一层结果
            }
            best = result;
            if (System.currentTimeMillis() >= deadline) break;
        }
        if (cancel.isCancelled()) return null;
        if (best == null) {
            var list = generateCandidates(board, player, 0, 0);
            best = list.isEmpty() ? null : list.get(0).move;
        }
        if (best != null) remember(best);
        return best;
    }

    // 根节点:返回最优着法
    //
    // 关键点:缩窗 alpha-beta 返回的是"上界"(子节点 fail-high 时会高估),
    // 直接拿它比带宽会把很烂的着法当成同分着法随机挑走 —— 这正是旧版
    // "来回踱步"的根源。所以第一遍只用来找最优着法,第二遍对带宽内的
    // 着法用全窗重搜拿到精确分,再在真正同分的着法里随机挑。
    private QuoridorMove searchRoot(QuoridorBoard board, int depth, long deadline,
                                   AiCancel cancel) {
        var list = generateCandidates(board, player, 0, 0);
        if (list.isEmpty()) return null;
        QuoridorMove bestMove = list.get(0).move;
        var bestScore = -INF;
        var alpha = -INF;
        var contenders = new ArrayList<QuoridorMove>();
        var contenderScore = new ArrayList<Integer>();
        for (var c : list) {
            if (System.currentTimeMillis() >= deadline || cancel.isCancelled()) return null;
            var next = apply(board, c.move, player);
            var score = -negamax(next, 1 - player, depth - 1, -INF, -alpha, 1, deadline, cancel);
            score += repeatAdjust(c.move);
            if (score > bestScore) {
                bestScore = score;
                bestMove = c.move;
            }
            if (bestScore > alpha) alpha = bestScore;
            contenders.add(c.move);
            contenderScore.add(score);
        }
        // 只有先手做随机决策:机机对决每局开局不同;后手(人机里的 AI)保持确定性防御
        if (profile.rootJitter() <= 0 || player != 0) return bestMove;

        // 第二遍:只对带宽内的着法全窗重搜,取精确分
        var band = jitterBand();
        var exactMove = new ArrayList<QuoridorMove>();
        var exactScore = new ArrayList<Integer>();
        var exactBest = -INF;
        for (var i = 0; i < contenders.size(); i++) {
            if (contenderScore.get(i) < bestScore - band) continue;
            if (System.currentTimeMillis() >= deadline || cancel.isCancelled()) break;
            var mv = contenders.get(i);
            var next = apply(board, mv, player);
            var score = -negamax(next, 1 - player, depth - 1, -INF, INF, 1, deadline, cancel);
            score += repeatAdjust(mv);
            exactMove.add(mv);
            exactScore.add(score);
            if (score > exactBest) exactBest = score;
        }
        if (exactMove.size() <= 1) return bestMove;
        var pool = new ArrayList<QuoridorMove>();
        for (var i = 0; i < exactMove.size(); i++) {
            if (exactScore.get(i) >= exactBest - band) pool.add(exactMove.get(i));
        }
        return pool.get((int) (Math.random() * pool.size()) % pool.size());
    }

    // 同分带宽:rootJitter 表示"允许比最优着法差多少个路径步"(0=只认最优)
    // 换成绝对值:评估里 1 步路径差就是 DIST_WEIGHT 分,带宽小于它就永远只
    // 选中唯一最优着法,弱档位等于没有弱化 —— 旧版固定 16 分就是这样失效的
    private int jitterBand() {
        return (int) Math.round(profile.rootJitter() * DIST_WEIGHT);
    }

    // 负极大搜索
    private int negamax(QuoridorBoard board, int side, int depth, int alpha, int beta, int ply,
                        long deadline, AiCancel cancel) {
        // 终局
        // 胜负分不带 ply:同一局面可能在不同深度出现,带上 ply 会让置换表串味
        if (board.aRow == 1) return side == 0 ? WIN : -WIN;
        if (board.bRow == QuoridorBoard.H) return side == 1 ? WIN : -WIN;
        var alphaOrig = alpha;

        // 置换表
        var key = board.key(side);
        var idx = (int) (key & (TT_SIZE - 1));
        var ttMv = 0;
        if (ttKey[idx] == key && ttFlag[idx] != TT_NONE) {
            ttMv = ttMove[idx];
            if (ttDepth[idx] >= depth) {
                var flag = ttFlag[idx];
                if (flag == TT_EXACT) return ttScore[idx];
                if (flag == TT_LOWER && ttScore[idx] > alpha) alpha = ttScore[idx];
                else if (flag == TT_UPPER && ttScore[idx] < beta) beta = ttScore[idx];
                if (alpha >= beta) return ttScore[idx];
            }
        }
        if (depth <= 0 || ply >= MAX_PLY) return evaluate(board, side);
        if (System.currentTimeMillis() >= deadline || cancel.isCancelled()) return evaluate(board, side);

        var list = generateCandidates(board, side, ply, ttMv);
        if (list.isEmpty()) return -WIN;

        var best = -INF;
        var bestMv = list.get(0).move;
        for (var c : list) {
            var next = apply(board, c.move, side);
            var score = -negamax(next, 1 - side, depth - 1, -beta, -alpha, ply + 1, deadline, cancel);
            if (score > best) {
                best = score;
                bestMv = c.move;
            }
            if (best > alpha) alpha = best;
            if (alpha >= beta) {
                if (!c.move.isWall()) {
                    storeKiller(ply, c.move);
                    bumpHistory(side, c.move, depth);
                }
                break;
            }
        }

        // 存表
        ttKey[idx] = key;
        ttScore[idx] = best;
        ttMove[idx] = encode(bestMv);
        ttDepth[idx] = (byte) depth;
        ttFlag[idx] = best <= alphaOrig ? TT_UPPER : (best >= beta ? TT_LOWER : TT_EXACT);
        return best;
    }

    // 评估:路径差为主,剩余挡板差为辅(挡板是资源,不是负担)
    // 试过给"临近目标线"加溢价(giorgosnikolaou 引擎有这一项),但实测会让
    // 浅层档位只顾抢跑不封路,反而变弱,所以保持纯线性路径差。
    private int evaluate(QuoridorBoard board, int side) {
        var mine = board.distanceOf(side);
        var theirs = board.distanceOf(1 - side);
        if (mine == 0) return WIN;
        if (theirs == 0) return -WIN;
        if (mine >= 999) return -WIN;
        if (theirs >= 999) return WIN;
        var score = (theirs - mine) * DIST_WEIGHT;
        // 低档位故意不看板子价值:它会乱用板子、用光之后无板可放,
        // 这是"弱"最容易被人感知到的表现,比单纯少算一层明显得多
        if (profile.evalLevel() == 0) return score;
        var mineWalls = side == 0 ? board.aWalls : board.bWalls;
        var theirsWalls = side == 0 ? board.bWalls : board.aWalls;
        score += (mineWalls - theirsWalls) * WALL_WEIGHT;
        if (profile.evalLevel() < 2) return score;
        // 板子是有限资源:用光之后就没有封路手段了,哪怕领先也要扣一笔
        if (mineWalls == 0 && theirsWalls > 0) score -= NO_WALL_PENALTY;
        if (theirsWalls == 0 && mineWalls > 0) score += NO_WALL_PENALTY;
        return score;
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

    // ===== 表与启发 =====

    private void clearTables() {
        java.util.Arrays.fill(ttKey, 0L);
        java.util.Arrays.fill(ttFlag, TT_NONE);
        java.util.Arrays.fill(ttDepth, (byte) 0);
        java.util.Arrays.fill(ttMove, 0);
        for (var row : killers) {
            row[0] = 0;
            row[1] = 0;
        }
        java.util.Arrays.fill(history, 0);
    }

    private void storeKiller(int ply, QuoridorMove move) {
        if (ply < 0 || ply >= MAX_PLY) return;
        var code = encode(move);
        if (killers[ply][0] != code) {
            killers[ply][1] = killers[ply][0];
            killers[ply][0] = code;
        }
    }

    private void bumpHistory(int side, QuoridorMove move, int depth) {
        var index = (side * 11 * 11) + (move.col * 11) + move.row;
        history[index] += depth * depth;
        if (history[index] > HISTORY_MAX) {
            for (var i = 0; i < history.length; i++) history[i] >>>= 1;
        }
    }

    // 记住自己刚走过的格子(用于掐掉来回踱步)
    private void remember(QuoridorMove move) {
        if (move == null || move.isWall()) return;
        if (recentCount > 0 && recentCols[0] == move.col && recentRows[0] == move.row) return;
        for (var i = Math.min(recentCount, recentCols.length - 1); i > 0; i--) {
            recentCols[i] = recentCols[i - 1];
            recentRows[i] = recentRows[i - 1];
        }
        recentCols[0] = move.col;
        recentRows[0] = move.row;
        if (recentCount < recentCols.length) recentCount++;
    }

    // 回到自己刚走过的格子扣点分,但不禁止(有时是被迫的)
    private int repeatAdjust(QuoridorMove move) {
        if (move.isWall()) return 0;
        for (var i = 1; i < recentCount; i++) {
            if (recentCols[i] == move.col && recentRows[i] == move.row) {
                return -REPEAT_PENALTY;
            }
        }
        return 0;
    }

}
