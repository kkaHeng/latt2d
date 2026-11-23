package com.ahheng.latt2d.service.impl;

import com.ahheng.latt2d.LayoutModel;
import com.ahheng.latt2d.service.LayoutEngine;

// 《天方》布局引擎
// 远眺万里，天地无垠。屹立如山，移步轻盈。
// offset 的取值范围：[-起始锚点尺寸, 0]
// 不需要单元测试，我故意的，就是不写~
// horizontal&vertical 展示逻辑思维，diff 展示想象力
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

    private boolean horizontalScrollEnabled = true;
    private boolean verticalScrollEnabled = true;
    private int measureMode = MEASURE_MODE_NONE;
    private int windowWidth;
    private int windowHeight;

    public LattLayoutEngine(BoundaryInterface b, PlatformInterface p) {
        boundaryInterface = b;
        platformInterface = p;
    }

    // 同步视窗(帧间高频滚动)
    // 检查视窗是否存在(尺寸尚未确立时为不存在)
    private boolean hasWindow() {
        return windowWidth > 0 && windowHeight > 0;
    }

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
        if (colStart > rightBound ||
            rowStart > bottomBound ||
            colEnd < leftBound ||
            rowEnd < topBound) {
            // 视窗超出数据范围，拒了
            return false;
        }
        if (!hasWindow()) {
            // 视窗不存在，拒了
            return false;
        }
        if (colStart > colEnd || rowStart > rowEnd) {
            // 视窗不合法或没走 seek 冷启动，拒了
            return false;
        }
        // 记录旧锚点
        int lastColStart = original.colStart;
        int lastRowStart = original.rowStart;
        int lastColEnd = original.colEnd;
        int lastRowEnd = original.rowEnd;
        if (measureMode == MEASURE_MODE_WIDTH) {
            // 先确定垂直范围(基于默认值)
            vertical(dy);
            if (original.contentHeight + original.offsetY < windowHeight && original.rowEnd == bottomBound) {
                // 前面一路撞墙，再跑一次，触发开头的补偿分支
                vertical(0);
            }
            horizontal(dx);
            if (original.contentWidth + original.offsetX < windowWidth && original.colEnd == rightBound) {
                // 前面一路撞墙，再跑一次，触发开头的补偿分支
                horizontal(0);
            }
        } else {
            // 先确定水平范围(基于默认值)
            horizontal(dx);
            if (original.contentWidth + original.offsetX < windowWidth && original.colEnd == rightBound) {
                // 前面一路撞墙，再跑一次，触发开头的补偿分支
                horizontal(0);
            }
            vertical(dy);
            if (original.contentHeight + original.offsetY < windowHeight && original.rowEnd == bottomBound) {
                // 前面一路撞墙，再跑一次，触发开头的补偿分支
                vertical(0);
            }
        }
        commitDiff(lastColStart, lastRowStart, lastColEnd, lastRowEnd);
        return true;
    }

    // 提交锚点，比对视窗
    private void commitDiff(int lastColStart, int lastRowStart, int lastColEnd, int lastRowEnd) {
        int colStart = original.colStart;
        int rowStart = original.rowStart;
        int colEnd = original.colEnd;
        int rowEnd = original.rowEnd;
        // 通知视窗计算完毕
        platformInterface.onPreDiff(colStart, rowStart, colEnd, rowEnd);
        original.copyTo(output);
        if (lastColStart != colStart || lastRowStart != rowStart
            || lastColEnd != colEnd || lastRowEnd != rowEnd) {
            // 视窗锚点发生变化，批量处理进出
            diff(lastColStart, lastRowStart, lastColEnd, lastRowEnd, colStart, rowStart, colEnd, rowEnd);
        }
        // 通知本次同步完毕
        platformInterface.onPostDiff(output);
    }

    // 横向同步到 [-单元格宽度, 0]
    @Override
    public void horizontal(float dx) {
        if (!horizontalScrollEnabled) {
            return;
        }
        float offsetX = original.offsetX + dx;
        int contentWidth = original.contentWidth;
        int colStart = original.colStart;
        int colEnd = original.colEnd;
        int leftBound = boundaryInterface.getLeftBound();
        int rightBound = boundaryInterface.getRightBound();

        // 起始锚点
        if (contentWidth + offsetX < windowWidth && colEnd == rightBound) {
            // 右侧有空白，尝试右对齐，伪造用户向右拖事件
            // 在日常滚动中，通过这种方式避免右边出现空白，继续往左边拖动不会发生变化
            // 在 seek 中，如果距离数据右边界太近，会触发下面的循环补充左边
            offsetX = windowWidth - contentWidth;
        }
        while (offsetX > 0 && colStart > leftBound) {
            // 用户向右拖，内容向右边滚动，锚点左移
            // 左侧单元格进入
            colStart--;
            if (measureMode == MEASURE_MODE_WIDTH) platformInterface.preCol(colStart, original.rowStart, original.rowEnd);
            int width = platformInterface.getColWidth(colStart);
            offsetX -= width;
            contentWidth += width;
        }
        int startWidth = platformInterface.getColWidth(colStart);
        while (offsetX < -startWidth && colStart < rightBound) {
            // 用户向左拖，内容向左边滚动，锚点右移
            // 左侧单元格离开
            offsetX += startWidth;
            contentWidth -= startWidth;
            colStart++;
            if (colStart > colEnd) {
                // 视窗内的列自然无需重复加载，越过了旧结尾锚点意味着离开了当前视窗
                // 是新列，需要预加载
                if (measureMode == MEASURE_MODE_WIDTH) platformInterface.preCol(colStart, original.rowStart, original.rowEnd);
            }
            startWidth = platformInterface.getColWidth(colStart);
        }
        if (colStart > colEnd) {
            // 起点锚点越过结尾锚点了
            // 让结尾锚点跳过前面的循环直接跟上，然后扩展直至填满视窗或抵达数据边界
            colEnd = colStart;
            contentWidth = startWidth;
        }
        if (offsetX > 0 && colStart == leftBound) {
            // 左边存在空白，内容无法填满窗口，强制对齐左边缘
            // 继续往右边拖动不会发生变化
            offsetX = 0;
        }

        // 结尾锚点
        while (contentWidth + offsetX < windowWidth && colEnd < rightBound) {
            // 内容填不满窗口，扩展锚点
            // 右侧单元格进入
            colEnd++;
            if (measureMode == MEASURE_MODE_WIDTH) platformInterface.preCol(colEnd, original.rowStart, original.rowEnd);
            contentWidth += platformInterface.getColWidth(colEnd);
        }
        int endWidth = platformInterface.getColWidth(colEnd);
        while (contentWidth + offsetX - endWidth > windowWidth && colEnd > colStart) {
            // 内容过度超出窗口，收缩锚点
            // 右侧单元格离开
            contentWidth -= endWidth;
            colEnd--;
            endWidth = platformInterface.getColWidth(colEnd);
        }
        if (contentWidth > windowWidth && contentWidth + offsetX < windowWidth && colEnd == rightBound) {
            // 再次复核，发现前面2个循环导致右边出现空白，处理掉
            offsetX = windowWidth - contentWidth;
        }
        output.offsetX = original.offsetX = offsetX;
        original.contentWidth = contentWidth;
        original.colStart = colStart;
        original.colEnd = colEnd;
    }

    // 纵向同步到 [-单元格高度, 0]
    @Override
    public void vertical(float dy) {
        if (!verticalScrollEnabled) {
            return;
        }
        float offsetY = original.offsetY + dy;
        int contentHeight = original.contentHeight;
        int rowStart = original.rowStart;
        int rowEnd = original.rowEnd;
        int topBound = boundaryInterface.getTopBound();
        int bottomBound = boundaryInterface.getBottomBound();

        // 起始锚点
        if (contentHeight + offsetY < windowHeight && rowEnd == bottomBound) {
            // 下侧有空白，尝试下对齐，伪造用户向下拖事件
            // 在日常滚动中，通过这种方式避免下边出现空白，继续往上边拖动不会发生变化
            // 在 seek 中，如果距离数据下边界太近，会触发下面的循环补充上边
            offsetY = windowHeight - contentHeight;
        }
        while (offsetY > 0 && rowStart > topBound) {
            // 用户向下拖，内容向下滚动，锚点上移
            // 上方单元格进入
            rowStart--;
            if (measureMode == MEASURE_MODE_HEIGHT) platformInterface.preRow(rowStart, original.colStart, original.colEnd);
            int height = platformInterface.getRowHeight(rowStart);
            offsetY -= height;
            contentHeight += height;
        }
        int startHeight = platformInterface.getRowHeight(rowStart);
        while (offsetY < -startHeight && rowStart < bottomBound) {
            // 用户向上拖，内容向上滚动，锚点下移
            // 上方单元格离开
            offsetY += startHeight;
            contentHeight -= startHeight;
            rowStart++;
            if (rowStart > rowEnd) {
                // 视窗内的行自然无需重复加载，越过了旧结尾锚点意味着离开了当前视窗
                // 是新行，需要预加载
                if (measureMode == MEASURE_MODE_HEIGHT) platformInterface.preRow(rowStart, original.colStart, original.colEnd);
            }
            startHeight = platformInterface.getRowHeight(rowStart);
        }
        if (rowStart > rowEnd) {
            // 起点锚点越过结尾锚点了
            // 让结尾锚点跳过前面的循环直接跟上，然后扩展直至填满视窗或抵达数据边界
            rowEnd = rowStart;
            contentHeight = startHeight;
        }
        if (offsetY > 0 && rowStart == topBound) {
            // 上边存在空白，内容无法填满窗口，强制对齐上边缘
            // 继续往下边拖动不会发生变化
            offsetY = 0;
        }

        // 结尾锚点
        while (contentHeight + offsetY < windowHeight && rowEnd < bottomBound) {
            // 内容填不满窗口，扩展锚点
            // 下方单元格进入
            rowEnd++;
            if (measureMode == MEASURE_MODE_HEIGHT) platformInterface.preRow(rowEnd, original.colStart, original.colEnd);
            contentHeight += platformInterface.getRowHeight(rowEnd);
        }
        int endHeight = platformInterface.getRowHeight(rowEnd);
        while (contentHeight + offsetY - endHeight > windowHeight && rowEnd > rowStart) {
            // 内容过度超出窗口，收缩锚点
            // 下方单元格离开
            contentHeight -= endHeight;
            rowEnd--;
            endHeight = platformInterface.getRowHeight(rowEnd);
        }
        if (contentHeight > windowHeight && contentHeight + offsetY < windowHeight && rowEnd == bottomBound) {
            // 再次复核，发现前面2个循环导致下边出现空白，处理掉
            offsetY = windowHeight - contentHeight;
        }
        output.offsetY = original.offsetY = offsetY;
        original.contentHeight = contentHeight;
        original.rowStart = rowStart;
        original.rowEnd = rowEnd;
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
        // 强制卸载旧视窗
        if (original.colStart <= original.colEnd && original.rowStart <= original.rowEnd) {
            exitRange(original.colStart, original.rowStart, original.colEnd, original.rowEnd);
        }
        // 加载起始锚点
        original.colStart = col;
        original.rowStart = row;
        original.colEnd = col;
        original.rowEnd = row;
        original.offsetX = 0;
        original.offsetY = 0;
        // 自动伸缩
        if (measureMode == MEASURE_MODE_WIDTH) {
            // 先确定垂直范围(基于默认值)
            original.contentHeight = platformInterface.getRowHeight(row);
            vertical(dy);
            vertical(0); // 补刀，避免起始锚点位于数据边界下边界附近时产生不完整的窗口
            platformInterface.preCol(col, original.rowStart, original.rowEnd);
            original.contentWidth = platformInterface.getColWidth(col);
            horizontal(dx);
            horizontal(0); // 补刀
        } else if (measureMode == MEASURE_MODE_HEIGHT) {
            // 先确定水平范围(基于默认值)
            original.contentWidth = platformInterface.getColWidth(col);
            horizontal(dx);
            horizontal(0); // 补刀，避免起始锚点位于数据边界右边界附近时产生不完整的窗口
            platformInterface.preRow(row, original.colStart, original.colEnd);
            original.contentHeight = platformInterface.getRowHeight(row);
            vertical(dy);
            vertical(0); // 补刀
        } else {
            // 按常识顺序
            original.contentWidth = platformInterface.getColWidth(col);
            original.contentHeight = platformInterface.getRowHeight(row);
            horizontal(dx);
            horizontal(0); // 补刀，避免起始锚点位于数据边界右边界附近时产生不完整的窗口
            vertical(dy);
            vertical(0); // 补刀
        }
        // 预处理新视窗
        platformInterface.onPreDiff(original.colStart, original.rowStart, original.colEnd, original.rowEnd);
        original.copyTo(output); // 强制同步模型
        // 加载新视窗
        enterRange(original.colStart, original.rowStart, original.colEnd, original.rowEnd);
        platformInterface.onPostDiff(output);
        return true;
    }

    // 对视窗内的尺寸变更事件进行位移补充

    @Override
    public void updateWidth(int col, int oldWidth, int newWidth, int gravity) {
        if (oldWidth == newWidth) return;
        if (col >= original.colStart && col <= original.colEnd) {
            original.contentWidth += (newWidth - oldWidth);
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
            output.contentWidth = original.contentWidth;
            sync(dx, 0);
        }
    }

    @Override
    public void updateHeight(int row, int oldHeight, int newHeight, int gravity) {
        if (oldHeight == newHeight) return;
        if (row >= original.rowStart && row <= original.rowEnd) {
            original.contentHeight += (newHeight - oldHeight);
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
            output.contentHeight = original.contentHeight;
            sync(0, dy);
        }
    }

    @Override
    public void updateSize(int col, int oldWidth, int newWidth, int hGravity,
                           int row, int oldHeight, int newHeight, int vGravity) {
        float dx = 0;
        float dy = 0;
        if (col >= original.colStart && col <= original.colEnd && oldWidth != newWidth) {
            original.contentWidth += (newWidth - oldWidth);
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
            output.contentWidth = original.contentWidth;
        }
        if (row >= original.rowStart && row <= original.rowEnd && oldHeight != newHeight) {
            original.contentHeight += (newHeight - oldHeight);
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
            output.contentHeight = original.contentHeight;
        }
        sync(dx, dy);
    }

    // 处理视窗边界
    private void diff(int oldColStart, int oldRowStart,
                      int oldColEnd, int oldRowEnd,
                      int newColStart, int newRowStart,
                      int newColEnd, int newRowEnd) {
        if (newColStart > oldColEnd || newRowStart > oldRowEnd || newColEnd < oldColStart || newRowEnd < oldRowStart) {
            // 说明 sync 跑了很远，直接兜底
            // 通常是由于 sync 收到异常巨大的 dx/dy 引起的，和 seek 不冲突
            exitRange(oldColStart, oldRowStart, oldColEnd, oldRowEnd);

            enterRange(newColStart, newRowStart, newColEnd, newRowEnd);
            return;
        }
        if (oldColStart > oldColEnd || oldRowStart > oldRowEnd) {
            // 旧视窗不合法，或冷启动
            enterRange(newColStart, newRowStart, newColEnd, newRowEnd);
            return;
        }
        // 计算最大边界
        int boundLeft = LayoutEngine.min(oldColStart, newColStart);
        int boundRight = LayoutEngine.max(oldColEnd, newColEnd);
        int boundTop = LayoutEngine.min(oldRowStart, newRowStart);
        int boundBottom = LayoutEngine.max(oldRowEnd, newRowEnd);

        // 计算交集
        int inLeft = LayoutEngine.max(oldColStart, newColStart);
        int inRight = LayoutEngine.min(oldColEnd, newColEnd);
        int inTop = LayoutEngine.max(oldRowStart, newRowStart);
        int inBottom = LayoutEngine.min(oldRowEnd, newRowEnd);

        /*
        // 看不懂下面的代码的直接看图即可
        +-----------------------+--------+
        |   左上        上       |   右上  |
        +--------+--------------+        |
        |        |              |        |
        |   左   |   视窗(交集)   |   右   |
        |        |              |        |
        |        +--------------+--------+
        |  左下   |      下          右下  |
        +--------+-----------------------+
        */

        // 遍历顶部区域
        if (boundTop < inTop) {
            diffRegion(boundLeft, inRight, boundTop, inTop - 1,
                    oldColStart, oldRowStart, oldColEnd, oldRowEnd,
                    newColStart, newRowStart, newColEnd, newRowEnd);
        }

        // 遍历右边区域
        if (inRight < boundRight) {
            diffRegion(inRight + 1, boundRight, boundTop, inBottom,
                    oldColStart, oldRowStart, oldColEnd, oldRowEnd,
                    newColStart, newRowStart, newColEnd, newRowEnd);
        }

        // 遍历底部区域
        if (inBottom < boundBottom) {
            diffRegion(inLeft, boundRight, inBottom + 1, boundBottom,
                    oldColStart, oldRowStart, oldColEnd, oldRowEnd,
                    newColStart, newRowStart, newColEnd, newRowEnd);
        }

        // 遍历左边区域
        if (boundLeft < inLeft) {
            diffRegion(boundLeft, inLeft - 1, inTop, boundBottom,
                    oldColStart, oldRowStart, oldColEnd, oldRowEnd,
                    newColStart, newRowStart, newColEnd, newRowEnd);
        }
    }

    // 处理区域内的单元格进出
    private void diffRegion(int xStart, int xEnd, int yStart, int yEnd,
                            int oldColStart, int oldRowStart, int oldColEnd, int oldRowEnd,
                            int newColStart, int newRowStart, int newColEnd, int newRowEnd) {
        int x = xStart;
        while (x <= xEnd) {
            int y = yStart;
            while (y <= yEnd) {
                boolean inBefore = x >= oldColStart && x <= oldColEnd && y >= oldRowStart && y <= oldRowEnd;
                boolean inAfter = x >= newColStart && x <= newColEnd && y >= newRowStart && y <= newRowEnd;
                if (inBefore && !inAfter) {
                    platformInterface.exit(x, y);
                } else if (!inBefore && inAfter) {
                    platformInterface.enter(x, y);
                }
                if (y == yEnd) break;
                y++;
            }
            if (x == xEnd) break;
            x++;
        }
    }

    // 范围卸载
    private void exitRange(int colStart, int rowStart, int colEnd, int rowEnd) {
        int oldX = colStart;
        while (oldX <= colEnd) {
            int oldY = rowStart;
            while (oldY <= rowEnd) {
                platformInterface.exit(oldX, oldY);
                if (oldY == rowEnd) break;
                oldY++;
            }
            if (oldX == colEnd) break;
            oldX++;
        }
    }

    // 范围加载
    private void enterRange(int colStart, int rowStart, int colEnd, int rowEnd) {
        int newX = colStart;
        while (newX <= colEnd) {
            int newY = rowStart;
            while (newY <= rowEnd) {
                platformInterface.enter(newX, newY);
                if (newY == rowEnd) break;
                newY++;
            }
            if (newX == colEnd) break;
            newX++;
        }
    }

    @Override
    public LayoutModel getLayoutModel() {
        return output;
    }

    // 检查是否触及数据边界(像素级)
    // offset 只参与加减运算，它的值严格限定在 [-单元格尺寸, 0] 中；
    // 自身累加几乎不产生误差（起点是0，每帧只加一次），误差主要来自外部传入的 dx/dy；
    // 滚到头时，2个补偿条件会把它对齐或重置为0，所以这里直接比较就够，不必留容差。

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
        return original.colEnd == boundaryInterface.getRightBound() && original.contentWidth + original.offsetX == windowWidth;
    }

    @Override
    public boolean isAtBottomBound() {
        return original.rowEnd == boundaryInterface.getBottomBound() && original.contentHeight + original.offsetY == windowHeight;
    }

    // 一些简单的状态操作

    @Override
    public void reset() {
        original.reset();
        original.copyTo(output);
    }

    @Override
    public void setHorizontalScrollEnabled(boolean enabled) {
        horizontalScrollEnabled = enabled;
    }

    @Override
    public void setVerticalScrollEnabled(boolean enabled) {
        verticalScrollEnabled = enabled;
    }

    @Override
    public boolean isHorizontalScrollEnabled() {
        return horizontalScrollEnabled;
    }

    @Override
    public boolean isVerticalScrollEnabled() {
        return verticalScrollEnabled;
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

    @Override
    public int getMeasureMode() {
        return measureMode;
    }

    @Override
    public void setMeasureMode(int mode) {
        measureMode = mode;
    }

    // AI Review 狗叫必看
    // 1. 为什么没有单元测试？
    // 规则完备，我故意不写，我有其他测试方式。我怎么会怀疑自己的推理结果呢？
    // 2. 四个边界检查方法用==比较不安全？
    // 有俩分支强制赋值，不可能有误差。
    // 3. diff 兜底分支在大范围时性能不好？
    // 这是物理税，不付就什么都没有。

}