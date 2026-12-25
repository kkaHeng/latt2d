package com.ahheng.latt2d.demo.grid.excel;

// 单元格样式(对应 xlsx 的字体、填充与对齐)
public record ExcelCellStyle(
    int fillColor,
    int textColor,
    float textSizeSp,
    boolean bold,
    boolean italic,
    boolean underline,
    Horizontal horizontal,
    Vertical vertical,
    boolean wrapText
) {

    // 水平对齐
    public enum Horizontal {
        LEFT,
        CENTER,
        RIGHT
    }

    // 垂直对齐
    public enum Vertical {
        TOP,
        MIDDLE,
        BOTTOM
    }

}
