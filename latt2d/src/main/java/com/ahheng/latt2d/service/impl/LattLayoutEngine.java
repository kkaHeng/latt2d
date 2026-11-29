package com.ahheng.latt2d.service.impl;

import com.ahheng.latt2d.LayoutModel;
import com.ahheng.latt2d.service.LayoutEngine;

// 《天方》布局引擎
// 远眺万里，天地无垠。屹立如山，移步轻盈。
// offset 的取值范围：(-起始锚点尺寸, 0]
public class LattLayoutEngine implements LayoutEngine {

    // 原始布局模型，不准在外部修改哈！
    private final LayoutModel original = new LayoutModel();

    // 输出布局模型，使用这个就行了，爱怎么改就怎么改，反正不会影响视窗内部的状态
    private final LayoutModel output = new LayoutModel();

    // 数据边界接口
    // 只要你的整数类型支持，设置什么值都行，呃……NaN除外
    // 就算你有数学真无限的整数类型，布局引擎的流程控制也完全不需要改动
    private final BoundaryInterface boundaryInterface;

    // 平台交互接口
    // 通过实现这个接口，你可以以任何你想要的方式渲染
    private final PlatformInterface platformInterface;

    // 视窗尺寸
    private int windowWidth;
    private int windowHeight;

    public LattLayoutEngine(BoundaryInterface b, PlatformInterface p) {
        boundaryInterface = b;
        platformInterface = p;
    }

    // 同步视窗(帧间高频滚动)
    @Override
    public boolean sync(float dx, float dy) {
        // dx/dy 单次短位移距离。为正时，内容向右/下移动，反之向左/上移动
        int colStart = original.colStart;
        int rowStart = original.rowStart;
        int colEnd = original.colEnd;
        int rowEnd = original.rowEnd;

        int leftBound = boundaryInterface.getLeftBound();
        int topBound = boundaryInterface.getTopBound();
        int rightBound = boundaryInterface.getRightBound();
        int bottomBound = boundaryInterface.getBottomBound();
        if (colStart < leftBound ||
            rowStart < topBound ||
            colEnd > rightBound ||
            rowEnd > bottomBound) {
            // 视窗超出数据范围，拒了
            return false;
        }
        if (!hasWindow()) {
            // 视窗不存在，拒了
            return false;
        }
        if (original.isEmpty()) {
            // 视窗不合法或没走 seek 冷启动，拒了
            return false;
        }
        original.offsetX += dx;
        original.offsetY += dy;

        // 你一次，我一次，再来一次又一次~
        boolean nextLoop = true;
        boolean nextHol = true;
        boolean nextVel = true;
        while (nextLoop) {
            if (nextHol) {
                nextLoop = nextHol = horizontal(leftBound, rightBound);
            } else {
                nextLoop = false;
            }
            if (nextVel) {
                nextLoop |= nextVel = vertical(topBound, bottomBound);
            }
        }
        original.copyTo(output);
        return true;
    }

    // 定义原点(距离无关跳转)
    @Override
    public boolean seek(int col, int row, float dx, float dy) {
        int leftBound = boundaryInterface.getLeftBound();
        int topBound = boundaryInterface.getTopBound();
        int rightBound = boundaryInterface.getRightBound();
        int bottomBound = boundaryInterface.getBottomBound();
        if (col > rightBound ||
            row > bottomBound ||
            col < leftBound ||
            row < topBound) {
            // 视窗超出数据范围，拒了
            return false;
        }
        if (!hasWindow()) {
            // 视窗不存在，拒了
            return false;
        }
        // 卸载旧视窗
        if (original.colStart <= original.colEnd &&
            original.rowStart <= original.rowEnd) {
            int hol = original.colStart;
            while (hol <= original.colEnd) {
                int vel = original.rowStart;
                while (vel <= original.rowEnd) {
                    // 离职
                    platformInterface.exit(hol, vel);
                    if (vel == original.rowEnd) break;
                    vel++;
                }
                if (hol == original.colEnd) break;
                hol++;
            }
        }

        // 加载起始锚点
        original.colStart = col;
        original.rowStart = row;
        original.colEnd = col;
        original.rowEnd = row;
        original.offsetX = 0;
        original.offsetY = 0;
        platformInterface.enter(col, row);
        original.contentWidth = platformInterface.getColWidth(col);
        original.contentHeight = platformInterface.getRowHeight(row);
        return sync(dx, dy);
    }

    // 同步过程

    // 单次水平迭代
    private boolean horizontal(int leftBound, int rightBound) {
        boolean nextLoop = false; // 是否需要下次循环？正常迭代或补刀

        // # 起始锚点
        if (isRightBlank()) {
            // # 右侧空气墙
            // 右侧有空白，尝试右对齐，伪造用户向右拖事件
            // 在日常滚动中，通过这种方式避免右边出现空白，继续往左边拖动不会发生变化
            // 在 seek 中，如果距离数据右边界太近，会触发下面的左侧扩展分支补充左边。或者被左侧空气墙重置
            original.offsetX = windowWidth - original.contentWidth;
        }
        // 左侧扩展
        if (original.offsetX > 0 && original.colStart > leftBound) {
            // 用户向右拖，内容向右边滚动，锚点左移
            // 左侧单元格进入
            original.colStart--;
            platformInterface.enterCol(original.colStart, original.rowStart, original.rowEnd);
            int width = platformInterface.getColWidth(original.colStart);
            original.offsetX -= width;
            original.contentWidth += width;
            nextLoop = true;
        }
        // 左侧收缩
        int startWidth = platformInterface.getColWidth(original.colStart);
        if (original.offsetX <= -startWidth && original.colStart < rightBound) {
            // 用户向左拖，内容向左边滚动，锚点右移
            // 左侧单元格离开
            original.offsetX += startWidth;
            original.contentWidth -= startWidth;
            platformInterface.exitCol(original.colStart, original.rowStart, original.rowEnd);
            original.colStart++;
            if (original.colStart > original.colEnd) {
                // 视窗内的列自然无需重复加载，越过了旧结尾锚点意味着离开了当前视窗
                // 是新列，需要加载
                platformInterface.enterCol(original.colStart, original.rowStart, original.rowEnd);
            }
            startWidth = platformInterface.getColWidth(original.colStart);
            nextLoop = true;
        }
        // # 左侧空气墙
        if (original.offsetX > 0 && original.colStart == leftBound) {
            // 左边存在空白，内容无法填满窗口，强制对齐左边缘
            // 继续往右边拖动不会发生变化
            original.offsetX = 0;
        }

        // # 结尾锚点
        if (original.colStart > original.colEnd) {
            // 起点锚点越过结尾锚点了
            // 让结尾锚点跳过前面的循环直接跟上，然后扩展直至填满视窗或抵达数据边界
            original.colEnd = original.colStart;
            original.contentWidth = startWidth;
        }
        // # 右侧扩展
        if (original.contentWidth + original.offsetX < windowWidth && original.colEnd < rightBound) {
            // 内容填不满窗口，扩展锚点
            // 右侧单元格进入
            original.colEnd++;
            platformInterface.enterCol(original.colEnd, original.rowStart, original.rowEnd);
            original.contentWidth += platformInterface.getColWidth(original.colEnd);
            nextLoop = true;
        }
        // # 右侧收缩
        int endWidth = platformInterface.getColWidth(original.colEnd);
        if (original.contentWidth + original.offsetX - endWidth >= windowWidth && original.colEnd > original.colStart) {
            // 内容过度超出窗口，收缩锚点
            // 右侧单元格离开
            original.contentWidth -= endWidth;
            platformInterface.exitCol(original.colEnd, original.rowStart, original.rowEnd);
            original.colEnd--;
            endWidth = platformInterface.getColWidth(original.colEnd);
            nextLoop = true;
        }
    	return nextLoop;
    }

    // 单次垂直迭代
    private boolean vertical(int topBound, int bottomBound) {
        boolean nextLoop = false; // 是否需要下次循环？正常迭代或补刀

        // # 起始锚点
        if (isBottomBlank()) {
            // # 底部空气墙
            // 底部有空白，尝试下对齐，伪造用户向下拖事件
            // 在日常滚动中，通过这种方式避免下边出现空白，继续往上边拖动不会发生变化
            // 在 seek 中，如果距离数据下边界太近，会触发下面的上侧扩展分支补充上边。或者被上侧空气墙重置
            original.offsetY = windowHeight - original.contentHeight;
        }
        // 上侧扩展
        if (original.offsetY > 0 && original.rowStart > topBound) {
            // 用户向下拖，内容向下滚动，锚点上移
            // 上侧单元格进入
            original.rowStart--;
            platformInterface.enterRow(original.rowStart, original.colStart, original.colEnd);
            int height = platformInterface.getRowHeight(original.rowStart);
            original.offsetY -= height;
            original.contentHeight += height;
            nextLoop = true;
        }
        // 上侧收缩
        int startHeight = platformInterface.getRowHeight(original.rowStart);
        if (original.offsetY <= -startHeight && original.rowStart < bottomBound) {
            // 用户向上拖，内容向上滚动，锚点下移
            // 上侧单元格离开
            original.offsetY += startHeight;
            original.contentHeight -= startHeight;
            platformInterface.exitRow(original.rowStart, original.colStart, original.colEnd);
            original.rowStart++;
            if (original.rowStart > original.rowEnd) {
                // 视窗内的行自然无需重复加载，越过了旧结尾锚点意味着离开了当前视窗
                // 是新行，需要加载
                platformInterface.enterRow(original.rowStart, original.colStart, original.colEnd);
            }
            startHeight = platformInterface.getRowHeight(original.rowStart);
            nextLoop = true;
        }
        // # 上侧空气墙
        if (original.offsetY > 0 && original.rowStart == topBound) {
            // 上边存在空白，内容无法填满窗口，强制对齐上边缘
            // 继续往下边拖动不会发生变化
            original.offsetY = 0;
        }

        // # 结尾锚点
        if (original.rowStart > original.rowEnd) {
            // 起点锚点越过结尾锚点了
            // 让结尾锚点跳过前面的循环直接跟上，然后扩展直至填满视窗或抵达数据边界
            original.rowEnd = original.rowStart;
            original.contentHeight = startHeight;
        }
        // # 下侧扩展
        if (original.contentHeight + original.offsetY < windowHeight && original.rowEnd < bottomBound) {
            // 内容填不满窗口，扩展锚点
            // 下侧单元格进入
            original.rowEnd++;
            platformInterface.enterRow(original.rowEnd, original.colStart, original.colEnd);
            original.contentHeight += platformInterface.getRowHeight(original.rowEnd);
            nextLoop = true;
        }
        // # 下侧收缩
        int endHeight = platformInterface.getRowHeight(original.rowEnd);
        if (original.contentHeight + original.offsetY - endHeight >= windowHeight && original.rowEnd > original.rowStart) {
            // 内容过度超出窗口，收缩锚点
            // 下侧单元格离开
            original.contentHeight -= endHeight;
            platformInterface.exitRow(original.rowEnd, original.colStart, original.colEnd);
            original.rowEnd--;
            endHeight = platformInterface.getRowHeight(original.rowEnd);
            nextLoop = true;
        }
        return nextLoop;
    }

    // 检查右侧是否有空白
    private boolean isRightBlank() {
        // 如果右侧有空白，需要再跑一次 horizontal，触发右对齐补偿，补充左列填充窗口
    	return original.contentWidth + original.offsetX < windowWidth && original.colEnd == boundaryInterface.getRightBound();
    }

    // 检查底部是否有空白
    private boolean isBottomBlank() {
        // 如果底部有空白，需要再跑一次 vertical，触发下对齐补偿，补充上行填充窗口
    	return original.contentHeight + original.offsetY < windowHeight && original.rowEnd == boundaryInterface.getBottomBound();
    }

    // 对视窗内的尺寸变更事件进行位移补充

    @Override
    public void updateWidth(int col, int oldWidth, int newWidth, int gravity) {
        if (oldWidth == newWidth) return;
        if (!hasWindow()) return;
        if (col >= original.colStart && col <= original.colEnd) {
            original.contentWidth += (newWidth - oldWidth);
            output.contentWidth = original.contentWidth;
            if (gravity == DIMEN_NO_SYNC) {
                return;
            }
            float newOffsetX;
            if (gravity == DIMEN_GRAVITY_START) {
                // 左对齐，右扩展或收缩
                newOffsetX = original.offsetX;
            } else if (gravity == DIMEN_GRAVITY_END) {
                // 右对齐，左扩展或收缩
                newOffsetX = original.offsetX + oldWidth - newWidth;
            } else {
                // 居中对齐，左右扩展或收缩
                newOffsetX = original.offsetX + (oldWidth - newWidth) / 2f;
            }
            float dx = newOffsetX - original.offsetX;
            sync(dx, 0);
        }
    }

    @Override
    public void updateHeight(int row, int oldHeight, int newHeight, int gravity) {
        if (oldHeight == newHeight) return;
        if (!hasWindow()) return;
        if (row >= original.rowStart && row <= original.rowEnd) {
            original.contentHeight += (newHeight - oldHeight);
            output.contentHeight = original.contentHeight;
            if (gravity == DIMEN_NO_SYNC) {
                return;
            }
            float newOffsetY;
            if (gravity == DIMEN_GRAVITY_START) {
                // 上对齐，下扩展或收缩
                newOffsetY = original.offsetY;
            } else if (gravity == DIMEN_GRAVITY_END) {
                // 下对齐，上扩展或收缩
                newOffsetY = original.offsetY + oldHeight - newHeight;
            } else {
                // 居中对齐，上下扩展或收缩
                newOffsetY = original.offsetY + (oldHeight - newHeight) / 2f;
            }
            float dy = newOffsetY - original.offsetY;
            sync(0, dy);
        }
    }

    @Override
    public void updateSize(int col, int oldWidth, int newWidth, int hGravity,
                           int row, int oldHeight, int newHeight, int vGravity) {
        if (!hasWindow()) return;
        float dx = 0;
        float dy = 0;
        if (col >= original.colStart && col <= original.colEnd && oldWidth != newWidth) {
            original.contentWidth += (newWidth - oldWidth);
            output.contentWidth = original.contentWidth;
            if (hGravity != DIMEN_NO_SYNC) {
                float newOffsetX;
                if (hGravity == DIMEN_GRAVITY_START) {
                    // 左对齐，右扩展或收缩
                    newOffsetX = original.offsetX;
                } else if (hGravity == DIMEN_GRAVITY_END) {
                    // 右对齐，左扩展或收缩
                    newOffsetX = original.offsetX + oldWidth - newWidth;
                } else {
                    // 居中对齐，左右扩展或收缩
                    newOffsetX = original.offsetX + (oldWidth - newWidth) / 2f;
                }
                dx = newOffsetX - original.offsetX;
            }
        }
        if (row >= original.rowStart && row <= original.rowEnd && oldHeight != newHeight) {
            original.contentHeight += (newHeight - oldHeight);
            output.contentHeight = original.contentHeight;
            if (vGravity != DIMEN_NO_SYNC) {
                float newOffsetY;
                if (vGravity == DIMEN_GRAVITY_START) {
                    // 上对齐，下扩展或收缩
                    newOffsetY = original.offsetY;
                } else if (vGravity == DIMEN_GRAVITY_END) {
                    // 下对齐，上扩展或收缩
                    newOffsetY = original.offsetY + oldHeight - newHeight;
                } else {
                    // 居中对齐，上下扩展或收缩
                    newOffsetY = original.offsetY + (oldHeight - newHeight) / 2f;
                }
                dy = newOffsetY - original.offsetY;
            }
        }
        if (hGravity != DIMEN_NO_SYNC || vGravity != DIMEN_NO_SYNC) sync(dx, dy);
    }

    // 检查视窗是否存在(？！滚木！？)
    private boolean hasWindow() {
        return windowWidth > 0 && windowHeight > 0;
    }

    @Override
    public LayoutModel getLayoutModel() {
        return output;
    }

    // 检查是否触及数据边界
    // 数据填不满窗口时，对应轴两个方向的检查都为 true。

    @Override
    public boolean isAtLeftBound() {
        return original.colStart == boundaryInterface.getLeftBound() && original.offsetX == 0;
    }

    @Override
    public boolean isAtTopBound() {
        return original.rowStart == boundaryInterface.getTopBound() && original.offsetY == 0;
    }

    @Override
    public boolean isAtRightBound() {
        return original.colEnd == boundaryInterface.getRightBound() && original.contentWidth + original.offsetX <= windowWidth;
    }

    @Override
    public boolean isAtBottomBound() {
        return original.rowEnd == boundaryInterface.getBottomBound() && original.contentHeight + original.offsetY <= windowHeight;
    }

    // 一些简单的状态操作

    @Override
    public void reset() {
        original.reset();
        original.copyTo(output);
    }

    @Override
    public int getWindowWidth() {
        return windowWidth;
    }

    @Override
    public int getWindowHeight() {
        return windowHeight;
    }

    @Override
    public void setWindowWidth(int width) {
        windowWidth = width;
    }

    @Override
    public void setWindowHeight(int height) {
        windowHeight = height;
    }

    // # 同步逻辑
    // 1. offset 不能大于 0，不能小等于 -起始锚点尺寸。
    // 2. offset 大于 0 时，起始锚点 自减。
    // 3. offset 小等于 -起始锚点尺寸 时，起始锚点 自增。
    // 4. content 尺寸扣掉 offset 的绝对值后，小于 视窗尺寸 时，结尾锚点 自增。
    // 5. content 尺寸扣掉 offset 的绝对值、结尾锚点 尺寸后，大于 视窗尺寸 时，结尾锚点 自减。
    // 6. 起始锚点 已经在 数据左边界、offset 大于 0 时，将 offset 重置为 0。
    // 7. 结尾锚点 已经在 数据右边界、content 尺寸扣掉 offset 的绝对值后，仍然小于 视窗尺寸 时，将内容贴边至视窗右边，由 规则2、规则6 消化。

    // # 迭代过程-入职
    // ╔═════╦┄┄┄┄┄┐
    // ║  1  ║  2  ┆ → 水平扩展
    // ╚═════╩┄┄┄┄┄┘
    // ╔═════╦═════╗
    // ║  1  ║  2  ║ ↓ 垂直扩展
    // ╠═════╬═════╣
    // ┆  3  ┆  4  ┆
    // └┄┄┄┄┄┴┄┄┄┄┄┘
    // ╔═════╦═════╗
    // ║  1  ║  2  ║ → ... 循环迭代
    // ╠═════╬═════╣
    // ║  3  ║  4  ║
    // ╚═════╩═════╝
    // # 迭代过程-离职
    // ┌┄┄┄┄┄╦═════╗
    // ┆  1  ║  2  ║ ← 水平收缩
    // ├┄┄┄┄┄╬═════╣
    // ┆  3  ║  4  ║
    // └┄┄┄┄┄╩═════╝
    // ┌┄┄┄┄┄┐
    // ┆  2  ┆ ↑ 垂直收缩
    // ╠═════╣
    // ║  4  ║
    // ╚═════╝
    // ╔═════╗
    // ║  4  ║ ← ... 循环迭代
    // ╚═════╝

    // # AI Code Review 狗叫答疑
    // 1. 没有单元测试？
    // 浪费时间精力，收益如同空气，不如全链路测试。算错了，视窗不会自己生成正确结果来骗你。
    // 2. 四个边界检查没有留容差？
    // 有俩分支强制赋值，不可能有浮点误差。除非你要说：offset = 0，但实际值却是 0.0000001。
    // 3. 大范围滚动时性能不好？
    // sync() 走 帧间高频 小滚动。seek() 走 距离无关 大跳转。付的是物理税 O(视窗)，基本贴下界。
    // 4. 命名与注释不规范
    // 我故意的，爱看不看，反正我不爱写。那些又臭又长又浪费时间的规范，我直接视若无物。

}
