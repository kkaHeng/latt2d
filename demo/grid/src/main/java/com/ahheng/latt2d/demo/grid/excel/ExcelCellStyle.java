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
    boolean wrapText,
    String fontFamily,
    boolean border,
    String numberFormat
) {

    public ExcelCellStyle {
        if (fontFamily == null || fontFamily.trim().isEmpty()) {
            fontFamily = "sans-serif";
        }
        if (numberFormat == null || numberFormat.trim().isEmpty()) {
            numberFormat = "General";
        }
    }

    public ExcelCellStyle(int fillColor, int textColor, float textSizeSp, boolean bold,
                          boolean italic, boolean underline, Horizontal horizontal,
                          Vertical vertical, boolean wrapText) {
        this(fillColor, textColor, textSizeSp, bold, italic, underline, horizontal, vertical,
            wrapText, "sans-serif", false, "General");
    }

    public ExcelCellStyle withFillColor(int fillColor) {
        return new ExcelCellStyle(fillColor, textColor, textSizeSp, bold, italic, underline,
            horizontal, vertical, wrapText, fontFamily, border, numberFormat);
    }

    public ExcelCellStyle withTextColor(int textColor) {
        return new ExcelCellStyle(fillColor, textColor, textSizeSp, bold, italic, underline,
            horizontal, vertical, wrapText, fontFamily, border, numberFormat);
    }

    public ExcelCellStyle withTextSizeSp(float textSizeSp) {
        return new ExcelCellStyle(fillColor, textColor, textSizeSp, bold, italic, underline,
            horizontal, vertical, wrapText, fontFamily, border, numberFormat);
    }

    public ExcelCellStyle withBold(boolean bold) {
        return new ExcelCellStyle(fillColor, textColor, textSizeSp, bold, italic, underline,
            horizontal, vertical, wrapText, fontFamily, border, numberFormat);
    }

    public ExcelCellStyle withItalic(boolean italic) {
        return new ExcelCellStyle(fillColor, textColor, textSizeSp, bold, italic, underline,
            horizontal, vertical, wrapText, fontFamily, border, numberFormat);
    }

    public ExcelCellStyle withUnderline(boolean underline) {
        return new ExcelCellStyle(fillColor, textColor, textSizeSp, bold, italic, underline,
            horizontal, vertical, wrapText, fontFamily, border, numberFormat);
    }

    public ExcelCellStyle withHorizontal(Horizontal horizontal) {
        return new ExcelCellStyle(fillColor, textColor, textSizeSp, bold, italic, underline,
            horizontal, vertical, wrapText, fontFamily, border, numberFormat);
    }

    public ExcelCellStyle withVertical(Vertical vertical) {
        return new ExcelCellStyle(fillColor, textColor, textSizeSp, bold, italic, underline,
            horizontal, vertical, wrapText, fontFamily, border, numberFormat);
    }

    public ExcelCellStyle withWrapText(boolean wrapText) {
        return new ExcelCellStyle(fillColor, textColor, textSizeSp, bold, italic, underline,
            horizontal, vertical, wrapText, fontFamily, border, numberFormat);
    }

    public ExcelCellStyle withFontFamily(String fontFamily) {
        return new ExcelCellStyle(fillColor, textColor, textSizeSp, bold, italic, underline,
            horizontal, vertical, wrapText, fontFamily, border, numberFormat);
    }

    public ExcelCellStyle withBorder(boolean border) {
        return new ExcelCellStyle(fillColor, textColor, textSizeSp, bold, italic, underline,
            horizontal, vertical, wrapText, fontFamily, border, numberFormat);
    }

    public ExcelCellStyle withNumberFormat(String numberFormat) {
        return new ExcelCellStyle(fillColor, textColor, textSizeSp, bold, italic, underline,
            horizontal, vertical, wrapText, fontFamily, border, numberFormat);
    }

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
