package com.ahheng.latt2d.demo.menu.impl;

import android.animation.ValueAnimator;

import com.ahheng.latt2d.LayoutModel;
import com.ahheng.latt2d.render.AndroidViewRenderer;
import com.ahheng.latt2d.service.SizeManager;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

// 随机尺寸菜单(尺寸动画共用:随机数量 + 视窗中间目标，各渲染端共享目标集合)
public class RandomSizeMenu extends BaseMenuItem {

    private static final int DURATION = 400; // 单次尺寸动画时长
    private static final int[] DEFAULT_WIDTH_SIZES = {90, 120, 150, 180, 210, 240, 280, 320}; // 宽度档位(dp)
    private static final int[] DEFAULT_HEIGHT_SIZES = {60, 80, 100, 120, 150, 180, 220}; // 高度档位(dp)

    private final int[] sizes; // 候选尺寸(dp)
    private final boolean width; // true=列宽 false=行高
    private final List<Target> targets = new ArrayList<>(); // 目标提供者(每个渲染端一个)
    private ValueAnimator anim; // 当前尺寸动画(新触发时旧动画立即完成)

    public RandomSizeMenu(boolean isWidth) {
        this(isWidth ? DEFAULT_WIDTH_SIZES : DEFAULT_HEIGHT_SIZES, isWidth);
    }

    public RandomSizeMenu(int[] sizes, boolean isWidth) {
        super(isWidth ? "随机修改宽度" : "随机修改高度", false, null);
        this.sizes = sizes;
        this.width = isWidth;
        setAction(this::animate);
    }

    // 添加目标提供者(每个渲染端一个)
    public void addTarget(Target target) {
        if (target != null && !targets.contains(target)) {
            targets.add(target);
        }
    }

    // 获取一个随机尺寸
    public int random() {
        return sizes[ThreadLocalRandom.current().nextInt(sizes.length)];
    }

    // 取消当前动画(页面销毁时)
    public void cancelAnimator() {
        if (anim != null) {
            anim.cancel();
            anim = null;
        }
    }

    // 执行尺寸动画
    public void animate() {
        // 选中一个有效目标作为锚点(优先在显示中的渲染端)
        Target anchor = null;
        for (Target t : targets) {
            LayoutModel m = model(t);
            if (m != null && (width ? m.colStart <= m.colEnd : m.rowStart <= m.rowEnd)) {
                anchor = t;
                break;
            }
        }
        if (anchor == null) {
            return;
        }
        LayoutModel anchorModel = model(anchor);
        int lo = anchor.getStartBound(width);
        int hi = anchor.getEndBound(width);
        if (hi < lo) {
            return;
        }
        // 目标集合:中间列/行 + 随机列/行，总数取偶数且不超适配器范围
        int count = randomCount(lo, hi);
        int middle = center(anchor);
        if (middle == Integer.MIN_VALUE) {
            middle = width
                    ? anchorModel.colStart + (anchorModel.colEnd - anchorModel.colStart) / 2
                    : anchorModel.rowStart + (anchorModel.rowEnd - anchorModel.rowStart) / 2;
        }
        int[] indexes = new int[count];
        indexes[0] = middle;
        int n = 1;
        while (n < count) {
            int index = randomIndex(lo, hi);
            boolean dup = false;
            for (int i = 0; i < n; i++) {
                if (indexes[i] == index) {
                    dup = true;
                    break;
                }
            }
            if (!dup) {
                indexes[n++] = index;
            }
        }
        // 每个目标各自记录(索引, 起始值, 结束值)，动画 0→1 各自插值
        int dp = random();
        int size = anchor.dp2px(dp) & ~1; // 偶数尺寸，居中扩展两侧对称
        int[][][] plans = new int[targets.size()][][];
        for (int i = 0; i < targets.size(); i++) {
            Target t = targets.get(i);
            int[][] plan = new int[count][];
            for (int j = 0; j < count; j++) {
                plan[j] = new int[]{indexes[j], sizeOf(t, indexes[j]), size};
            }
            plans[i] = plan;
        }
        // 旧动画立即跳到终点完成，再播放新动画(新动画起始值即旧终点)
        if (anim != null) {
            anim.end();
        }
        ValueAnimator animation = ValueAnimator.ofFloat(0f, 1f);
        animation.setDuration(DURATION);
        animation.addUpdateListener(a -> {
            float f = a.getAnimatedFraction();
            for (int i = 0; i < targets.size(); i++) {
                Target t = targets.get(i);
                int currentLo = t.getStartBound(width);
                int currentHi = t.getEndBound(width);
                for (int[] p : plans[i]) {
                    if (p[0] < currentLo || p[0] > currentHi) {
                        continue; // 适配器范围已变化，跳过过期目标
                    }
                    applySize(t, p[0], (int) (p[1] + (p[2] - p[1]) * f));
                }
            }
        });
        anim = animation; // 覆盖引用，旧动画已在上面立即完成
        animation.start();
        anchor.postText(count + " " + (width ? "列" : "行") + "的尺寸变更为 " + dp + "dp");
    }

    // 取目标的布局模型
    private LayoutModel model(Target t) {
        AndroidViewRenderer r = t.getRenderer();
        return r != null ? r.getLayoutModel() : null;
    }

    // 视窗中心列/行(推算失败返回 Integer.MIN_VALUE)
    private int center(Target t) {
        AndroidViewRenderer r = t.getRenderer();
        if (r == null) {
            return Integer.MIN_VALUE;
        }
        try {
            return width ? r.findColumn(t.getViewWidth() / 2f) : r.findRow(t.getViewHeight() / 2f);
        } catch (RuntimeException ignored) {
            return Integer.MIN_VALUE;
        }
    }

    // 读取当前列宽/行高
    private int sizeOf(Target t, int index) {
        int[] out = new int[1];
        AndroidViewRenderer r = t.getRenderer();
        if (r != null) {
            r.getServiceManager().withService(SizeManager.KEY,
                    sm -> out[0] = width ? sm.getColWidth(index) : sm.getRowHeight(index));
        }
        return out[0];
    }

    // 设置列宽/行高
    private void applySize(Target t, int index, int size) {
        AndroidViewRenderer r = t.getRenderer();
        if (r == null) {
            return;
        }
        if (width) {
            r.setUserWidth(index, size, AndroidViewRenderer.DIMEN_GRAVITY_CENTER);
        } else {
            r.setUserHeight(index, size, AndroidViewRenderer.DIMEN_GRAVITY_CENTER);
        }
    }

    // 随机数量(2 的倍数):上限取范围二进制位宽(超大范围也只有几十的量级)
    private int randomCount(int lo, int hi) {
        long range = (long) hi - lo + 1;
        long bits = 64L - Long.numberOfLeadingZeros(range - 1);
        long max = Math.min(range, bits);
        if (max < 2) {
            return (int) Math.max(max, 1);
        }
        return 2 * (ThreadLocalRandom.current().nextInt((int) (max / 2)) + 1);
    }

    // 以 0 为分界点取随机索引(避免边界相减溢出，覆盖完整适配器范围)
    private int randomIndex(int lo, int hi) {
        if (lo >= 0) {
            return (int) (ThreadLocalRandom.current().nextLong((long) hi - lo + 1) + lo);
        }
        if (hi <= 0) {
            return (int) (ThreadLocalRandom.current().nextLong((long) hi - lo + 1) + lo);
        }
        if (ThreadLocalRandom.current().nextBoolean()) {
            return (int) (ThreadLocalRandom.current().nextLong(1L - lo) + lo); // [lo, 0]
        }
        return (int) ThreadLocalRandom.current().nextLong((long) hi + 1); // [0, hi]
    }

    // 尺寸动画目标:只提供渲染端、视窗尺寸、边界与消息，具体操作走渲染接口默认方法
    public interface Target {

        // 渲染端(通过接口默认方法与服务操作)
        AndroidViewRenderer getRenderer();

        // 视窗宽(View 独有)
        int getViewWidth();

        // 视窗高(View 独有)
        int getViewHeight();

        // 适配器边界起点(列/行)
        int getStartBound(boolean width);

        // 适配器边界终点(列/行)
        int getEndBound(boolean width);

        // 像素换算
        int dp2px(int dp);

        // 输出消息
        void postText(String text);

    }

}
