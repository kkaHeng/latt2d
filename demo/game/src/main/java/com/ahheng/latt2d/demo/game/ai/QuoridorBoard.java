package com.ahheng.latt2d.demo.game.ai;

// 棋盘状态(纯数据,用位图承载挡板,便于搜索时快速复制)
// 逻辑坐标从 1 起算,与界面一致
public final class QuoridorBoard {

    public static final int W = 9; // 列数
    public static final int H = 9; // 行数

    // 方向
    public static final int UP = 0;
    public static final int RIGHT = 1;
    public static final int DOWN = 2;
    public static final int LEFT = 3;

    public int aCol, aRow, aWalls; // 玩家 A
    public int bCol, bRow, bWalls; // 玩家 B

    private long hMask; // 横挡位图:bit((col-1)*8+(row-1)),col/row ∈ 1..8
    private long vMask; // 竖挡位图

    // 空棋盘
    public static QuoridorBoard initial() {
        var board = new QuoridorBoard();
        board.aCol = 5;
        board.aRow = H;
        board.bCol = 5;
        board.bRow = 1;
        board.aWalls = 10;
        board.bWalls = 10;
        return board;
    }

    // 复制
    public QuoridorBoard copy() {
        var board = new QuoridorBoard();
        board.aCol = aCol;
        board.aRow = aRow;
        board.aWalls = aWalls;
        board.bCol = bCol;
        board.bRow = bRow;
        board.bWalls = bWalls;
        board.hMask = hMask;
        board.vMask = vMask;
        return board;
    }

    // 挡板位

    private static int bit(int col, int row) {
        return (col - 1) * 8 + (row - 1);
    }

    public boolean hasH(int col, int row) {
        if (col < 1 || col > 8 || row < 1 || row > 8) return false;
        return (hMask & (1L << bit(col, row))) != 0;
    }

    public boolean hasV(int col, int row) {
        if (col < 1 || col > 8 || row < 1 || row > 8) return false;
        return (vMask & (1L << bit(col, row))) != 0;
    }

    public void setWall(boolean horizontal, int col, int row) {
        if (horizontal) {
            hMask |= 1L << bit(col, row);
        } else {
            vMask |= 1L << bit(col, row);
        }
    }

    // 方向辅助

    public static int dx(int dir) {
        return dir == RIGHT ? 1 : dir == LEFT ? -1 : 0;
    }

    public static int dy(int dir) {
        return dir == DOWN ? 1 : dir == UP ? -1 : 0;
    }

    public static int opposite(int dir) {
        return (dir + 2) % 4;
    }

    public static boolean onBoard(int col, int row) {
        return col >= 1 && col <= W && row >= 1 && row <= H;
    }

    // 从 (col,row) 朝 dir 的相邻边是否被挡板封住
    public boolean blocked(int col, int row, int dir) {
        return switch (dir) {
            case UP -> hasH(col, row - 1) || hasH(col - 1, row - 1);
            case DOWN -> hasH(col, row) || hasH(col - 1, row);
            case LEFT -> hasV(col - 1, row) || hasV(col - 1, row - 1);
            default -> hasV(col, row) || hasV(col, row - 1);
        };
    }

    // 挡板几何规则:界内、任意半边不重叠、中心不重合
    public boolean wallLegal(boolean horizontal, int col, int row) {
        if (horizontal) {
            if (col < 1 || col + 1 > W) return false;
            if (row < 1 || row >= H) return false;
            // 同方向半边重叠
            for (var other : new int[]{col - 1, col, col + 1}) {
                if (hasH(other, row)) return false;
            }
            // 中心重合(异向)
            if (hasV(col, row)) return false;
            return true;
        }
        if (row < 1 || row + 1 > H) return false;
        if (col < 1 || col >= W) return false;
        for (var other : new int[]{row - 1, row, row + 1}) {
            if (hasV(col, other)) return false;
        }
        if (hasH(col, row)) return false;
        return true;
    }

    // 到目标行的最短路径长度(不可达返回 999)
    // 热点函数:搜索里每个候选挡板都要问 2 次,所以用定长缓冲复用(ThreadLocal),
    // 避免每次分配 boolean[11][11] + 两个 int[162]
    private static final int VIS_SIZE = (W + 2) * (H + 2); // 访问标记区大小
    private static final int BFS_STRIDE = W + 2; // 访问标记的行跨度

    private static final int STAMP_INDEX = (W + 2) * (H + 2); // 缓冲区里存当前代号的格子

    private static final ThreadLocal<int[]> BFS_BUFFER = new ThreadLocal<int[]>() {
        @Override
        protected int[] initialValue() {
            return new int[STAMP_INDEX + 1 + W * H * 5];
        }
    };

    public int distance(int col, int row, int goalRow) {
        if (row == goalRow) return 0;
        var buf = BFS_BUFFER.get();
        // 用代号代替清零:访问标记里存"第几代访问过",代号变一代就等于整片清空,
        // 省掉每次都 fill 121 个格子的开销
        var stamp = buf[STAMP_INDEX] + 1;
        buf[STAMP_INDEX] = stamp;
        var visOffset = 0; // 访问标记(存代号)
        var queueOffset = STAMP_INDEX + 1; // 队列:col,row,dist 三元组
        var stride = BFS_STRIDE;
        var head = 0;
        var tail = 0;
        buf[queueOffset] = col;
        buf[queueOffset + 1] = row;
        buf[queueOffset + 2] = 0;
        tail += 3;
        buf[visOffset + col * stride + row] = stamp;
        while (head < tail) {
            var c = buf[queueOffset + head];
            var r = buf[queueOffset + head + 1];
            var d = buf[queueOffset + head + 2];
            head += 3;
            for (var dir = 0; dir < 4; dir++) {
                if (blocked(c, r, dir)) continue;
                var nc = c + dx(dir);
                var nr = r + dy(dir);
                if (!onBoard(nc, nr) || buf[visOffset + nc * stride + nr] == stamp) continue;
                if (nr == goalRow) return d + 1;
                buf[visOffset + nc * stride + nr] = stamp;
                buf[queueOffset + tail] = nc;
                buf[queueOffset + tail + 1] = nr;
                buf[queueOffset + tail + 2] = d + 1;
                tail += 3;
            }
        }
        return 999;
    }

    // 玩家最短路径
    public int distanceOf(int player) {
        return player == 0 ? distance(aCol, aRow, 1) : distance(bCol, bRow, H);
    }

    // 合法走子(一步 / 跳子 / 斜跳),结果写入 out(每次三个元素:type, col, row)
    // type:0 普通移动,1 跳子
    public void pawnMoves(int player, int[] out, int[] count) {
        var col = player == 0 ? aCol : bCol;
        var row = player == 0 ? aRow : bRow;
        var oc = player == 0 ? bCol : aCol;
        var or = player == 0 ? bRow : aRow;
        var n = 0;
        for (var dir = 0; dir < 4; dir++) {
            var nc = col + dx(dir);
            var nr = row + dy(dir);
            if (!onBoard(nc, nr) || blocked(col, row, dir)) continue;
            if (oc == nc && or == nr) {
                // 对方占位:直跳或斜跳
                var jc = nc + dx(dir);
                var jr = nr + dy(dir);
                if (onBoard(jc, jr) && !blocked(nc, nr, dir)) {
                    out[n] = 1;
                    out[n + 1] = jc;
                    out[n + 2] = jr;
                    n += 3;
                } else {
                    for (var side = 0; side < 4; side++) {
                        if (side == dir || side == opposite(dir)) continue;
                        var sc = nc + dx(side);
                        var sr = nr + dy(side);
                        if (onBoard(sc, sr) && !blocked(nc, nr, side) && !(oc == sc && or == sr)) {
                            out[n] = 1;
                            out[n + 1] = sc;
                            out[n + 2] = sr;
                            n += 3;
                        }
                    }
                }
            } else {
                out[n] = 0;
                out[n + 1] = nc;
                out[n + 2] = nr;
                n += 3;
            }
        }
        count[0] = n / 3;
    }

    // 一条到目标行的最短路径(广度优先,父指针回溯)
    // 写入 out(每两个元素 col,row),返回路径上的格数(含起点),不可达返回 -1
    public int path(int col, int row, int goalRow, int[] out) {
        if (row == goalRow) {
            out[0] = col;
            out[1] = row;
            return 1;
        }
        var seen = new boolean[W + 2][H + 2];
        var fromCol = new int[W + 2][H + 2];
        var fromRow = new int[W + 2][H + 2];
        var qc = new int[W * H];
        var qr = new int[W * H];
        var head = 0;
        var tail = 0;
        qc[tail] = col;
        qr[tail] = row;
        tail++;
        seen[col][row] = true;
        var endCol = -1;
        var endRow = -1;
        while (head < tail) {
            var c = qc[head];
            var r = qr[head];
            head++;
            for (var dir = 0; dir < 4; dir++) {
                if (blocked(c, r, dir)) continue;
                var nc = c + dx(dir);
                var nr = r + dy(dir);
                if (!onBoard(nc, nr) || seen[nc][nr]) continue;
                seen[nc][nr] = true;
                fromCol[nc][nr] = c;
                fromRow[nc][nr] = r;
                if (nr == goalRow) {
                    endCol = nc;
                    endRow = nr;
                    head = tail;
                    break;
                }
                qc[tail] = nc;
                qr[tail] = nr;
                tail++;
            }
        }
        if (endCol < 0) return -1;
        // 回溯到起点,再反转成起点到终点
        var n = 0;
        var rev = new int[W * H * 2];
        var c = endCol;
        var r = endRow;
        while (true) {
            rev[n * 2] = c;
            rev[n * 2 + 1] = r;
            n++;
            if (c == col && r == row) break;
            var tc = fromCol[c][r];
            var tr = fromRow[c][r];
            c = tc;
            r = tr;
        }
        for (var i = 0; i < n; i++) {
            out[i * 2] = rev[(n - 1 - i) * 2];
            out[i * 2 + 1] = rev[(n - 1 - i) * 2 + 1];
        }
        return n;
    }

    // 已放置的挡板锚点(写入 out,每三个元素:horizontal,col,row),返回挡板数
    public int walls(int[] out) {
        var n = 0;
        for (var col = 1; col <= 8; col++) {
            for (var row = 1; row <= 8; row++) {
                if (hasH(col, row)) {
                    out[n * 3] = 1;
                    out[n * 3 + 1] = col;
                    out[n * 3 + 2] = row;
                    n++;
                }
                if (hasV(col, row)) {
                    out[n * 3] = 0;
                    out[n * 3 + 1] = col;
                    out[n * 3 + 2] = row;
                    n++;
                }
            }
        }
        return n;
    }

    // 局面哈希(置换表用):挡板位图 + 棋子位置 + 剩余板数 + 行棋方
    public long key(int side) {
        var h = hMask * 0x9E3779B97F4A7C15L + vMask;
        h = h * 31 + aCol;
        h = h * 31 + aRow;
        h = h * 31 + bCol;
        h = h * 31 + bRow;
        h = h * 31 + aWalls;
        h = h * 31 + bWalls;
        h = h * 31 + side;
        h ^= h >>> 29;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 32;
        return h;
    }

}
