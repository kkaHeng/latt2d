package com.ahheng.latt2d.util;

// 视窗范围
public class WindowRect {

    public int left;
    public int top;
    public int right;
    public int bottom;

    public WindowRect() {}

    public WindowRect(int left, int top, int right, int bottom) {
        this.left = left;
        this.top = top;
        this.right = right;
        this.bottom = bottom;
    }

    // 矩形是否为空(left >= right 或 top >= bottom)
    public final boolean isEmpty() {
        return left >= right || top >= bottom;
    }

    public final int width() {
        return right - left;
    }

    public final int height() {
        return bottom - top;
    }

    public final int centerX() {
        return (left + right) >> 1;
    }

    public final int centerY() {
        return (top + bottom) >> 1;
    }

    // 设置矩形
    public void set(int left, int top, int right, int bottom) {
        this.left = left;
        this.top = top;
        this.right = right;
        this.bottom = bottom;
    }

    // 复制源矩形
    public void set(WindowRect src) {
        this.left = src.left;
        this.top = src.top;
        this.right = src.right;
        this.bottom = src.bottom;
    }

    // 四边同时内缩 dx/dy
    public void inset(int dx, int dy) {
        left += dx;
        top += dy;
        right -= dx;
        bottom -= dy;
    }

    // 四边同时外扩 dx/dy
    public void outset(int dx, int dy) {
        inset(-dx, -dy);
    }

    // 平移
    public void offset(int dx, int dy) {
        left += dx;
        top += dy;
        right += dx;
        bottom += dy;
    }

    // 与 src 求并集(包围盒)
    public void union(WindowRect src) {
        if (src.isEmpty()) return;
        if (isEmpty()) {
            set(src);
            return;
        }
        if (src.left < left) left = src.left;
        if (src.top < top) top = src.top;
        if (src.right > right) right = src.right;
        if (src.bottom > bottom) bottom = src.bottom;
    }

    // 扩展到包含点
    public void union(int x, int y) {
        if (x < left) left = x;
        if (y < top) top = y;
        if (x > right) right = x;
        if (y > bottom) bottom = y;
    }

    // 是否包含点
    public final boolean contains(int x, int y) {
        return x >= left && x < right && y >= top && y < bottom;
    }

    // 是否完整包含矩形
    public final boolean contains(WindowRect r) {
        return left <= r.left && top <= r.top
                && right >= r.right && bottom >= r.bottom;
    }

    // 是否相交(边缘相切不算)
    public final boolean intersects(WindowRect r) {
        return left < r.right && r.left < right
                && top < r.bottom && r.top < bottom;
    }

    // 与 r 求交集，写入自身，返回是否相交
    public final boolean setIntersect(WindowRect r) {
        if (left < r.right && r.left < right
                && top < r.bottom && r.top < bottom) {
            if (r.left > left) left = r.left;
            if (r.top > top) top = r.top;
            if (r.right < right) right = r.right;
            if (r.bottom < bottom) bottom = r.bottom;
            return true;
        }
        return false;
    }

    // 复制到目标矩形
    public void copyTo(WindowRect rect) {
        rect.set(this);
    }

    // 重置为空矩形
    public void reset() {
        left = 0;
        top = 0;
        right = 0;
        bottom = 0;
    }

    @Override
    public String toString() {
        return "WindowRect(" + left + ", " + top
                + " - " + right + ", " + bottom + ")";
    }

}