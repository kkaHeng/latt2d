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
    public int distance(int col, int row, int goalRow) {
        if (row == goalRow) return 0;
        var visited = new boolean[W + 2][H + 2];
        var queue = new int[W * H * 2];
        var dist = new int[W * H * 2];
        var head = 0;
        var tail = 0;
        queue[tail] = col;
        queue[tail + 1] = row;
        dist[tail / 2] = 0;
        tail += 2;
        visited[col][row] = true;
        while (head < tail) {
            var c = queue[head];
            var r = queue[head + 1];
            var d = dist[head / 2];
            head += 2;
            for (var dir = 0; dir < 4; dir++) {
                if (blocked(c, r, dir)) continue;
                var nc = c + dx(dir);
                var nr = r + dy(dir);
                if (!onBoard(nc, nr) || visited[nc][nr]) continue;
                if (nr == goalRow) return d + 1;
                visited[nc][nr] = true;
                queue[tail] = nc;
                queue[tail + 1] = nr;
                dist[tail / 2] = d + 1;
                tail += 2;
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

}
