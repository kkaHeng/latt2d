package com.ahheng.latt2d.demo.text;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;

import java.util.Arrays;

// 模拟 TextView 的绘制单元(不继承 View，供 LattView 测试用)
// 测量语义对齐 TextView:固定维度采用给定值，探测维度测量文本内容；px 为绝对像素(无密度换算)
public class FakeTextView implements Drawable.Callback {

    private final TextPaint textPaint; // 文本画笔
    private CharSequence text = ""; // 原始文本
    private char[] chars = new char[0]; // 源文本字符数组(breakText 用)
    private final float[] measured = new float[1]; // breakText 测量输出(复用)
    private int[] segmentStart = new int[16]; // 换行段起点(容量翻倍复用)
    private int[] segmentLen = new int[16]; // 换行段长度
    private float[] segmentWidth = new float[16]; // 换行段像素宽(居中换算用)
    private int segmentCount; // 换行段数
    private boolean centered; // 是否水平居中
    private float paddingH; // 水平内边距
    private float paddingV; // 垂直内边距
    private int measuredWidth; // 测量宽
    private int measuredHeight; // 测量高
    private Drawable background; // 背景 Drawable(与 View 一致由自身代理)
    private Runnable invalidator; // 重绘请求(宿主提供)
    private boolean pressed; // 是否处于按下状态
    private int[] drawableState = {android.R.attr.state_enabled}; // 当前 Drawable 状态集

    public FakeTextView() {
        textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        textPaint.setColor(0xff0084ff);
        textPaint.setTextSize(45);
    }

    // 设置文本(下次测量重新换行)
    public void setText(CharSequence text) {
        this.text = text;
        chars = this.text.toString().toCharArray();
    }

    // 设置内边距(px，允许小数，与 HDSL 的 dp 换算保持一致)
    public void setPadding(float h, float v) {
        paddingH = h;
        paddingV = v;
    }

    // 设置文字颜色
    public void setTextColor(int color) {
        textPaint.setColor(color);
    }

    // 设置文字大小(px)
    public void setTextSize(float px) {
        textPaint.setTextSize(px);
    }

    // 设置文本水平居中
    public void setCentered(boolean centered) {
        this.centered = centered;
    }

    // 设置背景(模仿 View.setBackground:状态、回调、边界一并接管，尺寸变化后由测量刷新)
    public void setBackground(Drawable drawable) {
        if (background == drawable) return;
        if (background != null) background.setCallback(null);
        background = drawable;
        if (drawable != null) {
            if (drawable.isStateful()) drawable.setState(drawableState);
            drawable.setCallback(this);
            drawable.setBounds(0, 0, measuredWidth, measuredHeight);
        }
    }

    // 按下/抬起(模仿 View.setPressed(pressed, x, y):先设热点再改状态，状态含 enabled)
    public void setPressed(boolean pressed, float x, float y) {
        if (this.pressed == pressed) return;
        this.pressed = pressed;
        if (pressed) {
            drawableState = new int[]{android.R.attr.state_enabled, android.R.attr.state_pressed};
            if (background != null) {
                background.setHotspot(x, y);
                if (background.isStateful()) background.setState(drawableState);
            }
        } else {
            drawableState = new int[]{android.R.attr.state_enabled};
            if (background != null && background.isStateful()) background.setState(drawableState);
        }
        if (invalidator != null) invalidator.run();
    }

    // 当前是否按下
    public boolean isPressed() {
        return pressed;
    }

    // 脱离宿主(模仿 View 分离窗口:复位按下态并让背景立即停止动画)
    public void setDetached() {
        if (pressed) {
            pressed = false;
            drawableState = new int[]{android.R.attr.state_enabled};
        }
        if (background != null) {
            if (background.isStateful()) background.setState(drawableState);
            background.setVisible(false, false); // 结束涟漪等动画
        }
    }

    // 重新挂载(复用单元格时恢复背景可见性)
    public void setAttached() {
        if (background != null) background.setVisible(true, false);
    }

    // 设置重绘回调(宿主视图的 invalidate)
    public void setInvalidator(Runnable invalidator) {
        this.invalidator = invalidator;
    }

    // 背景请求重绘
    @Override
    public void invalidateDrawable(Drawable who) {
        if (invalidator != null) invalidator.run();
    }

    @Override
    public void scheduleDrawable(Drawable who, Runnable what, long when) {
    }

    @Override
    public void unscheduleDrawable(Drawable who, Runnable what) {
    }

    // 模拟 TextView 的测量行为:确定性采用给定值，探测性测量文本内容；全程零分配(段数组容量翻倍除外)
    public void measure(boolean hasFixedWidth, boolean hasFixedHeight, int width, int height) {
        int w = hasFixedWidth ? width : measureNaturalWidth();
        wrapSegments(Math.max(w - (int) (paddingH * 2), 0));
        int h = hasFixedHeight ? height : (int) (segmentCount * textPaint.getFontSpacing() + paddingV * 2);
        measuredWidth = w;
        measuredHeight = h;
        if (background != null) background.setBounds(0, 0, w, h);
    }

    // 自然宽度:按 \n 分行取最大行宽，含内边距
    private int measureNaturalWidth() {
        float max = 0;
        int start = 0;
        for (int i = 0; i <= chars.length; i++) {
            if (i == chars.length || chars[i] == '\n') {
                float w = textPaint.measureText(chars, start, i - start);
                if (w > max) max = w;
                start = i + 1;
            }
        }
        // 自然宽度按 ceil 取整后再加内边距，与 TextView 的测量结果对齐
        return (int) Math.ceil(max + paddingH * 2);
    }

    // 贪心换行:逐源行 breakText，段以(起点，长度)写入复用数组，空行保留
    private void wrapSegments(int contentWidth) {
        segmentCount = 0;
        int lineStart = 0;
        for (int i = 0; i <= chars.length; i++) {
            if (i == chars.length || chars[i] == '\n') {
                int segStart = lineStart;
                while (segStart <= i) {
                    if (segmentCount == segmentStart.length) {
                        segmentStart = Arrays.copyOf(segmentStart, segmentCount * 2);
                        segmentLen = Arrays.copyOf(segmentLen, segmentCount * 2);
                        segmentWidth = Arrays.copyOf(segmentWidth, segmentCount * 2);
                    }
                    int avail = textPaint.breakText(chars, segStart, i - segStart, contentWidth, measured);
                    int end = segStart + avail;
                    if (end == segStart) end = i; // 至少推进一个字符(防死循环)
                    segmentStart[segmentCount] = segStart;
                    segmentLen[segmentCount] = end - segStart;
                    segmentWidth[segmentCount] = textPaint.measureText(chars, segStart, end - segStart);
                    segmentCount++;
                    segStart = end;
                    if (segStart >= i) break;
                }
                lineStart = i + 1;
            }
        }
    }

    // 绘制(画布原点为单元格左上角):背景 + 边框 + 垂直居中的换行文本
    public void draw(Canvas canvas, int width, int height) {
        if (width <= 0 || height <= 0) return;
        if (background != null) background.draw(canvas);
        float lineHeight = textPaint.getFontSpacing();
        float base = paddingV + (height - paddingV * 2 - segmentCount * lineHeight) / 2f - textPaint.ascent();
        for (int i = 0; i < segmentCount; i++) {
            float tx = centered ? (width - segmentWidth[i]) / 2f : paddingH;
            canvas.drawText(chars, segmentStart[i], segmentLen[i], tx, base, textPaint);
            base += lineHeight;
        }
    }

    // 获取测量宽
    public int getMeasuredWidth() {
        return measuredWidth;
    }

    // 获取测量高
    public int getMeasuredHeight() {
        return measuredHeight;
    }

    // 获取换行后的行数
    public int getLineCount() {
        return segmentCount;
    }

    // 获取指定换行行(按需物化，仅供断言)
    public String getWrappedLine(int index) {
        return new String(chars, segmentStart[index], segmentLen[index]);
    }

    // 获取全部换行行(按需物化，仅供断言)
    public String[] getWrappedLines() {
        String[] out = new String[segmentCount];
        for (int i = 0; i < segmentCount; i++) {
            out[i] = new String(chars, segmentStart[i], segmentLen[i]);
        }
        return out;
    }

}
