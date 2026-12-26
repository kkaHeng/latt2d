package com.ahheng.latt2d.demo.grid.excel;

// xlsx 尺寸单位换算
final class ExcelXlsxSupport {

    static String dpToPoints(float dp) {
        return Float.toString(dp * 72f / 160f);
    }

    static float pointsToDp(float points) {
        return points * 160f / 72f;
    }

    // 7 是 Calibri 11 的最大数字宽度, 5 是 Excel 列宽的固定内边距; 按 96dpi 像素换算
    static String dpToColumnWidth(float dp) {
        var pixels = dp * 96f / 160f;
        return Float.toString(Math.max(1f, (pixels - 5f) / 7f));
    }

    static float columnWidthToDp(float characters) {
        return (characters * 7f + 5f) * 160f / 96f;
    }

}
