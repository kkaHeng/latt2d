package com.ahheng.latt2d.demo.game.minesweeper;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.concurrent.ThreadLocalRandom;

// 有限盘扫雷求解:约束传播(直接定值/子集消元) → 连通块穷举 → 全局概率(各块与自由格组合)
// 只看已翻开的数字和总雷数,不偷看雷区;旗也不当真(可能插错)
public final class MineAi {

    public static final int REVEAL = 0;
    public static final int FLAG = 1;

    public static final class Move {
        public final int action;
        public final int col; // REVEAL 用,1 基
        public final int row;
        public final int[] flagCells; // FLAG 用:待切换旗子的线性下标(0 基),可同时含插旗与拔旗

        private Move(int action, int col, int row, int[] flagCells) {
            this.action = action;
            this.col = col;
            this.row = row;
            this.flagCells = flagCells;
        }

        static Move reveal(int col, int row) {
            return new Move(REVEAL, col, row, null);
        }

        static Move toggleFlags(int[] cells) {
            return new Move(FLAG, 0, 0, cells);
        }
    }

    private static final int[] DX = {-1, 0, 1, -1, 1, -1, 0, 1};
    private static final int[] DY = {-1, -1, -1, 0, 0, 1, 1, 1};
    private static final long NODE_BUDGET = 300000; // 单次求解穷举节点上限
    private static final double EPS = 1e-9;

    private final int cols;
    private final int rows;
    private final int mineTotal;
    private final byte[][] cells;

    private int[] varOfCell; // 格子线性下标 -> 未知变量号(-1 已翻开)
    private int[] cellOfVar; // 变量号 -> 格子线性下标
    private int varCount;
    private int[] fixed; // -1 未知 0 安全 1 雷
    private boolean[] inAnyConstraint; // 未知变量是否出现在任一约束里
    private final ArrayList<int[]> consVars = new ArrayList<>();
    private final ArrayList<Integer> consNeed = new ArrayList<>();
    private Comp[] comps;
    private int freeCount;

    // 穷举现场
    private long nodeBudget;
    private int localVars;
    private int[] assign;
    private int[] localNeed;
    private int[][] varCons;
    private int[] cAssigned;
    private int[] cUnassigned;
    private long[] waysByK;
    private long[][] cellMineByK;
    private long totalSolutions;
    private boolean aborted;

    private static final class Comp {
        int[] vars; // 全局变量号
        boolean ok;
        long totalSolutions;
        long[] waysByK;
        long[][] cellMineByK;
    }

    private MineAi(int cols, int rows, int mineTotal, byte[][] cells) {
        this.cols = cols;
        this.rows = rows;
        this.mineTotal = mineTotal;
        this.cells = cells;
    }

    public static Move choose(int cols, int rows, int mineTotal, byte[][] cells) {
        return new MineAi(cols, rows, mineTotal, cells).solve();
    }

    private Move solve() {
        int total = cols * rows;
        varOfCell = new int[total];
        Arrays.fill(varOfCell, -1);
        cellOfVar = new int[total];
        varCount = 0;
        boolean anyRevealed = false;
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                int st = cells[r][c] & 0xFF;
                if (MineStore.revealed(st)) {
                    anyRevealed = true;
                    continue;
                }
                varOfCell[r * cols + c] = varCount;
                cellOfVar[varCount++] = r * cols + c;
            }
        }
        if (!anyRevealed) {
            // 首点:开中心(首点保护只保证这一格安全)
            return Move.reveal(cols / 2 + 1, rows / 2 + 1);
        }
        if (varCount == 0) {
            return null;
        }
        buildConstraints();
        fixed = new int[varCount];
        Arrays.fill(fixed, -1);
        propagate();

        nodeBudget = NODE_BUDGET;
        buildComponents();

        double[] prob = new double[varCount];
        boolean exact = true;
        for (Comp comp : comps) {
            if (!comp.ok) {
                exact = false;
                break;
            }
        }
        if (exact) {
            exact = exactProbabilities(prob);
        }
        if (!exact) {
            fallbackProbabilities(prob);
        }

        // 记号:传播定值 → 穷举定值 → 全盘概率 0/1
        boolean[] forcedSafe = new boolean[varCount];
        boolean[] forcedMine = new boolean[varCount];
        for (int v = 0; v < varCount; v++) {
            if (fixed[v] == 0) {
                forcedSafe[v] = true;
            } else if (fixed[v] == 1) {
                forcedMine[v] = true;
            }
        }
        for (Comp comp : comps) {
            if (!comp.ok) {
                continue;
            }
            for (int j = 0; j < comp.vars.length; j++) {
                long mines = mineSum(comp, j);
                if (mines == 0) {
                    forcedSafe[comp.vars[j]] = true;
                } else if (mines == comp.totalSolutions) {
                    forcedMine[comp.vars[j]] = true;
                }
            }
        }
        if (exact) {
            for (int v = 0; v < varCount; v++) {
                if (fixed[v] != -1) {
                    continue;
                }
                if (prob[v] <= EPS) {
                    forcedSafe[v] = true;
                } else if (prob[v] >= 1 - EPS) {
                    forcedMine[v] = true;
                }
            }
        }
        // 一步要么翻一格,要么批量改旗:确定是雷的插上、确定安全的拔掉,一次换完
        int[] toggles = new int[varCount];
        int toggleCount = 0;
        for (int v = 0; v < varCount; v++) {
            if (forcedMine[v] && !isFlagged(cellOfVar[v])) {
                toggles[toggleCount++] = cellOfVar[v];
            } else if (forcedSafe[v] && isFlagged(cellOfVar[v])) {
                toggles[toggleCount++] = cellOfVar[v];
            }
        }
        if (toggleCount > 0) {
            return Move.toggleFlags(Arrays.copyOf(toggles, toggleCount));
        }
        // 没有要改的旗,就随机翻一个确定安全的格
        int[] safeChoices = new int[varCount];
        int safeCount = 0;
        for (int v = 0; v < varCount; v++) {
            if (forcedSafe[v]) {
                safeChoices[safeCount++] = v;
            }
        }
        if (safeCount > 0) {
            int pick = safeChoices[ThreadLocalRandom.current().nextInt(safeCount)];
            return reveal(cellOfVar[pick]);
        }
        // 没有确定格子,猜风险最小的格;并列(含 50/50)随机选一个,不按扫描顺序固定挑
        double bestP = 2;
        for (int v = 0; v < varCount; v++) {
            if (fixed[v] == -1 && prob[v] < bestP) {
                bestP = prob[v];
            }
        }
        int[] guessChoices = new int[varCount];
        int guessCount = 0;
        for (int v = 0; v < varCount; v++) {
            if (fixed[v] == -1 && Math.abs(prob[v] - bestP) <= EPS) {
                guessChoices[guessCount++] = v;
            }
        }
        if (guessCount == 0) {
            return null;
        }
        int pick = guessChoices[ThreadLocalRandom.current().nextInt(guessCount)];
        return reveal(cellOfVar[pick]);
    }

    // 从已翻开数字生成约束:未翻开邻格之和 = 数字
    private void buildConstraints() {
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                int st = cells[r][c] & 0xFF;
                if (!MineStore.revealed(st)) {
                    continue;
                }
                int need = MineStore.number(st);
                int[] nb = new int[8];
                int n = 0;
                for (int d = 0; d < 8; d++) {
                    int nr = r + DY[d];
                    int nc = c + DX[d];
                    if (nr < 0 || nr >= rows || nc < 0 || nc >= cols) {
                        continue;
                    }
                    if (!MineStore.revealed(cells[nr][nc] & 0xFF)) {
                        nb[n++] = varOfCell[nr * cols + nc];
                    }
                }
                if (n == 0 || need > n) {
                    continue;
                }
                consVars.add(Arrays.copyOf(nb, n));
                consNeed.add(need);
            }
        }
    }

    private void propagate() {
        boolean changed = true;
        while (changed) {
            changed = directPass();
            if (changed) {
                continue;
            }
            changed = subsetPass();
            if (changed) {
                continue;
            }
            changed = globalPass();
        }
    }

    // 直接定值:剩余雷数为 0 全安全,等于未知数全雷
    private boolean directPass() {
        boolean changed = false;
        for (int i = 0; i < consVars.size(); i++) {
            int[] vars = consVars.get(i);
            int need = consNeed.get(i);
            int mines = 0;
            int unknown = 0;
            for (int v : vars) {
                if (fixed[v] == 1) {
                    mines++;
                } else if (fixed[v] == -1) {
                    unknown++;
                }
            }
            if (mines > need || mines + unknown < need) {
                continue;
            }
            int rem = need - mines;
            if (unknown > 0 && (rem == 0 || rem == unknown)) {
                int val = rem == 0 ? 0 : 1;
                for (int v : vars) {
                    if (fixed[v] == -1) {
                        fixed[v] = val;
                        changed = true;
                    }
                }
            }
        }
        return changed;
    }

    // 子集消元:约束 A 的未知格集是 B 的子集,则 B\A 的雷数 = 两约束余数之差
    private boolean subsetPass() {
        int c = consVars.size();
        int[][] red = new int[c][];
        int[] need = new int[c];
        for (int i = 0; i < c; i++) {
            int[] vars = consVars.get(i);
            int[] tmp = new int[vars.length];
            int n = 0;
            int mines = 0;
            for (int v : vars) {
                if (fixed[v] == 1) {
                    mines++;
                } else if (fixed[v] == -1) {
                    tmp[n++] = v;
                }
            }
            red[i] = Arrays.copyOf(tmp, n);
            need[i] = consNeed.get(i) - mines;
            if (need[i] < 0 || need[i] > n) {
                red[i] = new int[0];
            }
        }
        // 变量 -> 所在约束
        int[] cnt = new int[varCount];
        for (int i = 0; i < c; i++) {
            for (int v : red[i]) {
                cnt[v]++;
            }
        }
        int[][] vc = new int[varCount][];
        for (int v = 0; v < varCount; v++) {
            vc[v] = new int[cnt[v]];
        }
        Arrays.fill(cnt, 0);
        for (int i = 0; i < c; i++) {
            for (int v : red[i]) {
                vc[v][cnt[v]++] = i;
            }
        }
        boolean changed = false;
        int[] seen = new int[c];
        int stamp = 0;
        for (int a = 0; a < c; a++) {
            if (red[a].length == 0) {
                continue;
            }
            stamp++;
            for (int v : red[a]) {
                for (int b : vc[v]) {
                    if (b == a || seen[b] == stamp) {
                        continue;
                    }
                    seen[b] = stamp;
                    if (red[b].length < red[a].length || !subset(red[a], red[b])) {
                        continue;
                    }
                    int diff = red[b].length - red[a].length;
                    if (diff == 0) {
                        continue;
                    }
                    int diffNeed = need[b] - need[a];
                    if (diffNeed < 0 || diffNeed > diff) {
                        continue;
                    }
                    if (diffNeed != 0 && diffNeed != diff) {
                        continue;
                    }
                    int val = diffNeed == 0 ? 0 : 1;
                    for (int w : red[b]) {
                        if (!contains(red[a], w) && fixed[w] == -1) {
                            fixed[w] = val;
                            changed = true;
                        }
                    }
                }
            }
        }
        return changed;
    }

    // 全盘雷数收口:剩余雷数等于未知格数(全雷)或为 0(全安全)
    private boolean globalPass() {
        int mines = 0;
        int unknown = 0;
        for (int v = 0; v < varCount; v++) {
            if (fixed[v] == 1) {
                mines++;
            } else if (fixed[v] == -1) {
                unknown++;
            }
        }
        if (unknown == 0) {
            return false;
        }
        int rem = mineTotal - mines;
        if (rem != 0 && rem != unknown) {
            return false;
        }
        int val = rem == 0 ? 0 : 1;
        for (int v = 0; v < varCount; v++) {
            if (fixed[v] == -1) {
                fixed[v] = val;
            }
        }
        return true;
    }

    // 把传播后的约束按共享未知格拆成连通块,逐块穷举(超预算的块标失败留给概率兜底)
    private void buildComponents() {
        comps = new Comp[0];
        ArrayList<Comp> list = new ArrayList<>();
        int c = consVars.size();
        inAnyConstraint = new boolean[varCount];
        ArrayList<int[]> rVars = new ArrayList<>();
        ArrayList<Integer> rNeed = new ArrayList<>();
        for (int i = 0; i < c; i++) {
            int[] vars = consVars.get(i);
            int[] tmp = new int[vars.length];
            int n = 0;
            int mines = 0;
            for (int v : vars) {
                if (fixed[v] == 1) {
                    mines++;
                } else if (fixed[v] == -1) {
                    tmp[n++] = v;
                }
            }
            if (n == 0) {
                continue;
            }
            int need = consNeed.get(i) - mines;
            if (need <= 0 || need >= n) {
                continue; // 传播后不该出现,防御
            }
            int[] arr = Arrays.copyOf(tmp, n);
            rVars.add(arr);
            rNeed.add(need);
            for (int v : arr) {
                inAnyConstraint[v] = true;
            }
        }
        freeCount = 0;
        for (int v = 0; v < varCount; v++) {
            if (fixed[v] == -1 && !inAnyConstraint[v]) {
                freeCount++;
            }
        }
        int rc = rVars.size();
        int[] cnt = new int[varCount];
        for (int i = 0; i < rc; i++) {
            for (int v : rVars.get(i)) {
                cnt[v]++;
            }
        }
        int[][] vc = new int[varCount][];
        for (int v = 0; v < varCount; v++) {
            vc[v] = new int[cnt[v]];
        }
        Arrays.fill(cnt, 0);
        for (int i = 0; i < rc; i++) {
            for (int v : rVars.get(i)) {
                vc[v][cnt[v]++] = i;
            }
        }
        boolean[] consSeen = new boolean[rc];
        boolean[] varSeen = new boolean[varCount];
        for (int start = 0; start < rc; start++) {
            if (consSeen[start]) {
                continue;
            }
            ArrayList<Integer> cList = new ArrayList<>();
            ArrayList<Integer> vList = new ArrayList<>();
            ArrayDeque<Integer> queue = new ArrayDeque<>();
            consSeen[start] = true;
            queue.add(start);
            while (!queue.isEmpty()) {
                int ci = queue.poll();
                cList.add(ci);
                for (int v : rVars.get(ci)) {
                    if (!varSeen[v]) {
                        varSeen[v] = true;
                        vList.add(v);
                    }
                    for (int nxt : vc[v]) {
                        if (!consSeen[nxt]) {
                            consSeen[nxt] = true;
                            queue.add(nxt);
                        }
                    }
                }
            }
            int m = vList.size();
            int[] map = new int[varCount];
            Arrays.fill(map, -1);
            for (int j = 0; j < m; j++) {
                map[vList.get(j)] = j;
            }
            int[][] lc = new int[cList.size()][];
            int[] ln = new int[cList.size()];
            for (int j = 0; j < cList.size(); j++) {
                int ci = cList.get(j);
                int[] vars = rVars.get(ci);
                int[] l = new int[vars.length];
                for (int k = 0; k < vars.length; k++) {
                    l[k] = map[vars[k]];
                }
                lc[j] = l;
                ln[j] = rNeed.get(ci);
            }
            int[] varsArr = new int[m];
            for (int j = 0; j < m; j++) {
                varsArr[j] = vList.get(j);
            }
            list.add(enumerate(varsArr, lc, ln));
        }
        comps = list.toArray(new Comp[0]);
    }

    private Comp enumerate(int[] vars, int[][] lc, int[] ln) {
        Comp comp = new Comp();
        comp.vars = vars;
        if (nodeBudget <= 0) {
            comp.ok = false;
            return comp;
        }
        int m = vars.length;
        localVars = m;
        localNeed = ln;
        int[] cnt = new int[m];
        for (int[] cons : lc) {
            for (int v : cons) {
                cnt[v]++;
            }
        }
        varCons = new int[m][];
        for (int v = 0; v < m; v++) {
            varCons[v] = new int[cnt[v]];
        }
        Arrays.fill(cnt, 0);
        for (int ci = 0; ci < lc.length; ci++) {
            for (int v : lc[ci]) {
                varCons[v][cnt[v]++] = ci;
            }
        }
        cAssigned = new int[lc.length];
        cUnassigned = new int[lc.length];
        for (int ci = 0; ci < lc.length; ci++) {
            cUnassigned[ci] = lc[ci].length;
        }
        assign = new int[m];
        waysByK = new long[m + 1];
        cellMineByK = new long[m][m + 1];
        totalSolutions = 0;
        aborted = false;
        dfs(0);
        if (aborted) {
            comp.ok = false;
            return comp;
        }
        comp.ok = true;
        comp.totalSolutions = totalSolutions;
        comp.waysByK = waysByK;
        comp.cellMineByK = cellMineByK;
        return comp;
    }

    private void dfs(int depth) {
        if (nodeBudget-- <= 0) {
            aborted = true;
            return;
        }
        if (depth == localVars) {
            int k = 0;
            for (int i = 0; i < localVars; i++) {
                k += assign[i];
            }
            totalSolutions++;
            waysByK[k]++;
            for (int i = 0; i < localVars; i++) {
                if (assign[i] == 1) {
                    cellMineByK[i][k]++;
                }
            }
            return;
        }
        int[] cs = varCons[depth];
        for (int val = 0; val <= 1; val++) {
            assign[depth] = val;
            boolean ok = true;
            for (int ci : cs) {
                cUnassigned[ci]--;
                if (val == 1) {
                    cAssigned[ci]++;
                }
                if (cAssigned[ci] > localNeed[ci]
                    || cAssigned[ci] + cUnassigned[ci] < localNeed[ci]) {
                    ok = false;
                }
            }
            if (ok) {
                dfs(depth + 1);
            }
            for (int ci : cs) {
                if (val == 1) {
                    cAssigned[ci]--;
                }
                cUnassigned[ci]++;
            }
            if (aborted) {
                return;
            }
        }
    }

    // 全局概率:各连通块解数分布 + 自由格组合,按总雷数卷积出每格是雷的概率
    private boolean exactProbabilities(double[] prob) {
        int fixedMines = 0;
        int unfixed = 0;
        for (int v = 0; v < varCount; v++) {
            if (fixed[v] == 1) {
                fixedMines++;
            } else if (fixed[v] == -1) {
                unfixed++;
            }
        }
        int target = mineTotal - fixedMines;
        if (target < 0 || target > unfixed) {
            return false;
        }
        int units = comps.length + (freeCount > 0 ? 1 : 0);
        if (units == 0) {
            return false;
        }
        double[][] poly = new double[units][target + 1];
        for (int i = 0; i < comps.length; i++) {
            Comp comp = comps[i];
            if (!comp.ok) {
                return false;
            }
            int maxK = Math.min(comp.waysByK.length - 1, target);
            for (int k = 0; k <= maxK; k++) {
                poly[i][k] = comp.waysByK[k];
            }
        }
        int freeIdx = -1;
        if (freeCount > 0) {
            freeIdx = comps.length;
            double choose = 1;
            poly[freeIdx][0] = 1;
            int maxR = Math.min(freeCount, target);
            for (int r = 1; r <= maxR; r++) {
                choose = choose * (freeCount - r + 1) / r;
                poly[freeIdx][r] = choose;
            }
        }
        double[][] pre = new double[units + 1][];
        pre[0] = new double[target + 1];
        pre[0][0] = 1;
        for (int i = 0; i < units; i++) {
            pre[i + 1] = convolve(pre[i], poly[i], target);
        }
        double[][] suf = new double[units + 1][];
        suf[units] = new double[target + 1];
        suf[units][0] = 1;
        for (int i = units - 1; i >= 0; i--) {
            suf[i] = convolve(poly[i], suf[i + 1], target);
        }
        double totalWays = pre[units][target];
        if (!(totalWays > 0) || Double.isInfinite(totalWays)) {
            return false;
        }
        for (int i = 0; i < comps.length; i++) {
            Comp comp = comps[i];
            double[] other = convolve(pre[i], suf[i + 1], target);
            for (int j = 0; j < comp.vars.length; j++) {
                double num = 0;
                for (int k = 0; k < comp.cellMineByK[j].length && k <= target; k++) {
                    long cnt = comp.cellMineByK[j][k];
                    if (cnt != 0) {
                        num += cnt * other[target - k];
                    }
                }
                prob[comp.vars[j]] = Math.min(1, num / totalWays);
            }
        }
        if (freeIdx >= 0) {
            double[] other = convolve(pre[freeIdx], suf[freeIdx + 1], target);
            double numerator = 0;
            double comb = 1; // C(F-1, k)
            for (int k = 0; k <= freeCount - 1 && k + 1 <= target; k++) {
                if (k > 0) {
                    comb = comb * (freeCount - k) / k;
                }
                numerator += comb * other[target - k - 1];
            }
            double p = Math.min(1, numerator / totalWays);
            for (int v = 0; v < varCount; v++) {
                if (fixed[v] == -1 && !inAnyConstraint[v]) {
                    prob[v] = p;
                }
            }
        }
        return true;
    }

    // 有块穷举失败时的兜底:小块用枚举概率,大块/自由格用周围约束的雷密度均值
    private void fallbackProbabilities(double[] prob) {
        boolean[] done = new boolean[varCount];
        for (Comp comp : comps) {
            if (!comp.ok) {
                continue;
            }
            for (int j = 0; j < comp.vars.length; j++) {
                long mines = 0;
                for (long x : comp.cellMineByK[j]) {
                    mines += x;
                }
                prob[comp.vars[j]] = comp.totalSolutions > 0
                    ? (double) mines / comp.totalSolutions : 0;
                done[comp.vars[j]] = true;
            }
        }
        int fixedMines = 0;
        int unfixed = 0;
        for (int v = 0; v < varCount; v++) {
            if (fixed[v] == 1) {
                fixedMines++;
            } else if (fixed[v] == -1) {
                unfixed++;
            }
        }
        int target = mineTotal - fixedMines;
        double global = unfixed > 0
            ? Math.max(0, Math.min(1, (double) target / unfixed)) : 1;
        double[] sum = new double[varCount];
        int[] cnt = new int[varCount];
        for (int i = 0; i < consVars.size(); i++) {
            int[] vars = consVars.get(i);
            int[] tmp = new int[vars.length];
            int n = 0;
            int mines = 0;
            for (int v : vars) {
                if (fixed[v] == 1) {
                    mines++;
                } else if (fixed[v] == -1) {
                    tmp[n++] = v;
                }
            }
            if (n == 0) {
                continue;
            }
            int need = consNeed.get(i) - mines;
            if (need < 0 || need > n) {
                continue;
            }
            double p = (double) need / n;
            for (int k = 0; k < n; k++) {
                int v = tmp[k];
                if (!done[v]) {
                    sum[v] += p;
                    cnt[v]++;
                }
            }
        }
        for (int v = 0; v < varCount; v++) {
            if (fixed[v] != -1 || done[v]) {
                continue;
            }
            prob[v] = cnt[v] > 0 ? sum[v] / cnt[v] : global;
        }
    }

    private static double[] convolve(double[] a, double[] b, int target) {
        double[] out = new double[target + 1];
        for (int i = 0; i <= target && i < a.length; i++) {
            if (a[i] == 0) {
                continue;
            }
            int lim = Math.min(target - i, b.length - 1);
            for (int j = 0; j <= lim; j++) {
                if (b[j] != 0) {
                    out[i + j] += a[i] * b[j];
                }
            }
        }
        return out;
    }

    private static boolean subset(int[] a, int[] b) {
        for (int v : a) {
            if (!contains(b, v)) {
                return false;
            }
        }
        return true;
    }

    private static boolean contains(int[] arr, int v) {
        for (int x : arr) {
            if (x == v) {
                return true;
            }
        }
        return false;
    }

    private static long mineSum(Comp comp, int j) {
        long mines = 0;
        for (long x : comp.cellMineByK[j]) {
            mines += x;
        }
        return mines;
    }

    private boolean isFlagged(int cellIndex) {
        return MineStore.flagged(cells[cellIndex / cols][cellIndex % cols] & 0xFF);
    }

    private Move reveal(int cellIndex) {
        return Move.reveal(cellIndex % cols + 1, cellIndex / cols + 1);
    }

}
