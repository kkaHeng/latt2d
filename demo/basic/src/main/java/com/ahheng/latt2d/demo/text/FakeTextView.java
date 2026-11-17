package com.ahheng.latt2d.demo.text;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.TextPaint;

import java.util.Arrays;

// 模拟 TextView 的绘制单元(不继承 View，供 LattView 测试用)
// 测量语义对齐 TextView:固定维度采用给定值，探测维度测量文本内容；px 为绝对像素(无密度换算)
public class FakeTextView {

    private final TextPaint textPaint; // 文本画笔
    private final Paint bgPaint; // 背景画笔
    private final Paint borderPaint; // 边框画笔
    private CharSequence text = ""; // 原始文本
    private char[] chars = new char[0]; // 源文本字符数组(breakText 用)
    private final float[] measured = new float[1]; // breakText 测量输出(复用)
    private int[] segmentStart = new int[16]; // 换行段起点(容量翻倍复用)
    private int[] segmentLen = new int[16]; // 换行段长度
    private float[] segmentWidth = new float[16]; // 换行段像素宽(居中换算用)
    private int segmentCount; // 换行段数
    private boolean centered; // 是否水平居中
    private int paddingH; // 水平内边距
    private int paddingV; // 垂直内边距
    private int measuredWidth; // 测量宽
    private int measuredHeight; // 测量高
    private boolean showBorder = true; // 是否绘制边框

    public FakeTextView() {
        textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        textPaint.setColor(0xff0084ff);
        textPaint.setTextSize(45);
        bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        bgPaint.setColor(0xff101010);
        borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(1);
        borderPaint.setColor(0xff808080);
    }

    // 设置文本(下次测量重新换行)
    public void setText(CharSequence text) {
        this.text = text;
        chars = this.text.toString().toCharArray();
    }

    // 设置内边距(px)
    public void setPadding(int h, int v) {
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

    // 设置背景色
    public void setBgColor(int color) {
        bgPaint.setColor(color);
    }

    // 设置边框可见性
    public void setShowBorder(boolean show) {
        showBorder = show;
    }

    // 设置文本水平居中
    public void setCentered(boolean centered) {
        this.centered = centered;
    }

    // 设置边框颜色
    public void setBorderColor(int color) {
        borderPaint.setColor(color);
    }

    // 设置边框宽度(px)
    public void setBorderWidth(float px) {
        borderPaint.setStrokeWidth(px);
    }

    // 模拟 TextView 的测量行为:确定性采用给定值，探测性测量文本内容；全程零分配(段数组容量翻倍除外)
    public void measure(boolean hasFixedWidth, boolean hasFixedHeight, int width, int height) {
        int w = hasFixedWidth ? width : measureNaturalWidth();
        wrapSegments(Math.max(w - paddingH * 2, 0));
        int h = hasFixedHeight ? height : (int) (segmentCount * textPaint.getFontSpacing() + paddingV * 2);
        measuredWidth = w;
        measuredHeight = h;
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
        return (int) Math.ceil(max) + paddingH * 2;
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
        canvas.drawRect(0, 0, width, height, bgPaint);
        if (showBorder) canvas.drawRect(0, 0, width, height, borderPaint);
        canvas.clipRect(0, 0, width, height);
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
