package com.ahheng.latt2d.demo.game;

import com.ahheng.latt2d.service.LayoutEngine;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

// 贪吃蛇 AI:扰动哈密顿环(John Tapsell 的 Nokia 6110 算法,johnflux.com/2015/05/02/nokia-6110-part-3-algorithms)
// 预生成一条覆盖全盘的环序跑道,蛇沿环走永远撞不死;安全预算内允许抄近路直奔苹果,盘面过半就老实沿环磨到满盘
// 环的构造要求边长为偶数(全格哈密顿环的存在条件),场地档位已全部取偶
public final class SnakeAi {

    private static final int[] DX = {1, 0, -1, 0}; // 方向与 Demo 同款:0右 1下 2左 3上
    private static final int[] DY = {0, 1, 0, -1};

    private static final Map<Integer, Tour> TOURS = new HashMap<>(); // 盘边长 -> 环序缓存

    // 环序缓存:order = 环序第 i 格;tour = 格子 -> 环序号(扁平按 列*(边长+1)+行,-1 = 环外格)
    private static final class Tour {
        final long[] order;
        final int[] tour;

        Tour(long[] order, int[] tour) {
            this.order = order;
            this.tour = tour;
        }
    }

    // 决策种类(气泡文案用)
    public static final int MOOD_CHASE = 0; // 抄近路冲苹果
    public static final int MOOD_FAR = 1; // 苹果刷远了,沿环绕大圈
    public static final int MOOD_PATROL = 2; // 沿环巡逻(盘挤/没近路)
    public static final int MOOD_LAST = 3; // 尾盘收官
    public static final int MOOD_SQUEEZE = 4; // 兜底见缝插针
    public static final int MOOD_STUCK = 5; // 无路可走

    // 决策结果:方向 + 决策种类(冒泡文案用)
    public static final class Decision {

        public final int dir;
        public final int mood;

        Decision(int dir, int mood) {
            this.dir = dir;
            this.mood = mood;
        }
    }

    private SnakeAi() {
    }

    // 选下一步方向(0右 1下 2左 3上,-1 无路可走)并带出决策种类
    public static Decision choose(int grid, boolean wallDeath, int dir, long[] body, long[] foods) {
        Tour cache = tourOf(grid);
        int[] tour = cache.tour;
        int n = cache.order.length;
        int len = body.length;
        long head = body[0];
        long tail = body[len - 1];
        var occ = new boolean[grid + 1][grid + 1];
        for (long id : body) {
            occ[LayoutEngine.row(id)][LayoutEngine.col(id)] = true;
        }
        int headTour = tourAt(tour, grid, head);

        // 前向距离:沿环从头向前数到目标格(中间隔几格算几格,后继格为 0)
        int distanceToFood = Integer.MAX_VALUE;
        for (long f : foods) {
            distanceToFood = Math.min(distanceToFood, pathDistance(headTour, tourAt(tour, grid, f), n));
        }
        int distanceToTail = pathDistance(headTour, tourAt(tour, grid, tail), n);

        // 抄近路安全预算(Tapsell 原式):别追上尾巴,留出生长余量;苹果在半路要把长出来的一节算进去
        int cuttingAvailable = distanceToTail - 3;
        int empties = n - len;
        if (empties < n / 2) {
            cuttingAvailable = 0; // 盘面过半,不抄近路,纯沿环走
        } else if (distanceToFood < distanceToTail) {
            cuttingAvailable -= 1; // 半路吃到一个果,长一节
            if ((distanceToTail - distanceToFood) * 4 > empties) {
                cuttingAvailable -= 10; // 吃完大概率又有新果刷在前头,再留余量
            }
        }
        int cuttingDesired = distanceToFood < Integer.MAX_VALUE ? distanceToFood : 0;
        cuttingAvailable = Math.min(cuttingAvailable, cuttingDesired);
        if (cuttingAvailable < 0) {
            cuttingAvailable = 0;
        }

        // 四邻里选"沿环前进最远且不超预算"的(= 最贴近苹果方向的近路);无近路时后继格(距离 0)自然胜出
        int best = -1;
        int bestDist = -1;
        for (int d = 0; d < 4; d++) {
            long nCell = neighbor(grid, wallDeath, head, d);
            if (nCell == 0) {
                continue;
            }
            if (occ[LayoutEngine.row(nCell)][LayoutEngine.col(nCell)] && nCell != tail) {
                continue; // 撞身;尾格这步会让位
            }
            int dist = pathDistance(headTour, tourAt(tour, grid, nCell), n);
            if (dist <= cuttingAvailable && dist > bestDist) {
                bestDist = dist;
                best = d;
            }
        }
        if (best >= 0) {
            int mood;
            if (empties <= 2) {
                mood = MOOD_LAST; // 就差两三格,收官语气
            } else if (bestDist > 0) {
                mood = MOOD_CHASE; // 真抄了近路(后继格是 0 距离,只算沿环走)
            } else {
                mood = distanceToFood > n / 2 ? MOOD_FAR : MOOD_PATROL;
            }
            return new Decision(best, mood);
        }

        // 兜底:沿环的后继走,再不行随便找个不撞的邻格
        long successor = cache.order[(headTour + 1) % n];
        if (!occ[LayoutEngine.row(successor)][LayoutEngine.col(successor)] || successor == tail) {
            return new Decision(dirOf(grid, head, successor), MOOD_PATROL);
        }
        for (int d = 0; d < 4; d++) {
            long nCell = neighbor(grid, wallDeath, head, d);
            if (nCell != 0
                && (!occ[LayoutEngine.row(nCell)][LayoutEngine.col(nCell)] || nCell == tail)) {
                return new Decision(d, MOOD_SQUEEZE);
            }
        }
        return new Decision(-1, MOOD_STUCK);
    }

    // ===== 环序 =====

    private static Tour tourOf(int grid) {
        var cache = TOURS.get(grid);
        if (cache == null) {
            cache = buildTour(grid);
            TOURS.put(grid, cache);
        }
        return cache;
    }

    // 构造环序(要求边长为偶数):列 1 自上而下 → 列 2..边长 竖向蛇形(行 2..末行,偶列上行/奇列下行) → 第 1 行向左兜回
    private static Tour buildTour(int grid) {
        int n = grid * grid;
        var order = new long[n];
        int i = 0;
        for (int r = 1; r <= grid; r++) {
            order[i++] = LayoutEngine.toId(1, r);
        }
        for (int c = 2; c <= grid; c++) {
            if (c % 2 == 0) {
                for (int r = grid; r >= 2; r--) {
                    order[i++] = LayoutEngine.toId(c, r);
                }
            } else {
                for (int r = 2; r <= grid; r++) {
                    order[i++] = LayoutEngine.toId(c, r);
                }
            }
        }
        for (int c = grid; c >= 2; c--) {
            order[i++] = LayoutEngine.toId(c, 1);
        }
        var tour = new int[(grid + 1) * (grid + 1)];
        Arrays.fill(tour, -1);
        for (int k = 0; k < n; k++) {
            tour[flat(grid, order[k])] = k;
        }
        return new Tour(order, tour);
    }

    private static int tourAt(int[] tour, int grid, long cell) {
        return tour[flat(grid, cell)];
    }

    private static int flat(int grid, long cell) {
        return LayoutEngine.col(cell) * (grid + 1) + LayoutEngine.row(cell);
    }

    // 沿环从头到目标的前向距离(后继格为 0,隔几格算几格)
    private static int pathDistance(int from, int to, int n) {
        return (to - from - 1 + n) % n;
    }

    // ===== 小件 =====

    // 邻格 id:撞墙规则越界返回 0,穿墙规则取模绕行
    private static long neighbor(int grid, boolean wallDeath, long id, int d) {
        int nc = LayoutEngine.col(id) + DX[d];
        int nr = LayoutEngine.row(id) + DY[d];
        if (wallDeath) {
            if (nc < 1 || nc > grid || nr < 1 || nr > grid) {
                return 0;
            }
            return LayoutEngine.toId(nc, nr);
        }
        return LayoutEngine.toId((nc - 1 + grid) % grid + 1, (nr - 1 + grid) % grid + 1);
    }

    // 从头格指向邻格的方向(穿墙绕行时坐标差是 ±(grid-1),先规范成 ±1)
    private static int dirOf(int grid, long from, long to) {
        int dc = LayoutEngine.col(to) - LayoutEngine.col(from);
        int dr = LayoutEngine.row(to) - LayoutEngine.row(from);
        if (dc > 1) {
            dc -= grid;
        } else if (dc < -1) {
            dc += grid;
        }
        if (dr > 1) {
            dr -= grid;
        } else if (dr < -1) {
            dr += grid;
        }
        if (dc == 1) {
            return 0; // 右
        }
        if (dc == -1) {
            return 2; // 左
        }
        return dr == 1 ? 1 : 3; // 下 / 上
    }

    private static boolean isFood(long[] foods, long id) {
        for (long f : foods) {
            if (f == id) {
                return true;
            }
        }
        return false;
    }

}
