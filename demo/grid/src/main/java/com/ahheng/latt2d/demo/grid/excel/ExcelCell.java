package com.ahheng.latt2d.demo.grid.excel;

import java.math.BigDecimal;
import java.text.DecimalFormat;

// 单元格数据(值 + 样式 ID)
public class ExcelCell {

    public enum Type {
        BLANK,
        TEXT,
        NUMBER,
        BOOLEAN,
        FORMULA,
        ERROR
    }

    private Type type;
    private String text = "";
    private double number;
    private boolean bool;
    private int styleId = -1; // -1 使用工作表默认样式

    private ExcelCell(Type type, int styleId) {
        this.type = type;
        this.styleId = styleId;
    }

    public static ExcelCell blank(int styleId) {
        return new ExcelCell(Type.BLANK, styleId);
    }

    public static ExcelCell text(String text, int styleId) {
        var cell = new ExcelCell(Type.TEXT, styleId);
        cell.setText(text);
        return cell;
    }

    public static ExcelCell number(double number, int styleId) {
        var cell = new ExcelCell(Type.NUMBER, styleId);
        cell.setNumber(number);
        return cell;
    }

    public static ExcelCell bool(boolean bool, int styleId) {
        var cell = new ExcelCell(Type.BOOLEAN, styleId);
        cell.setBoolean(bool);
        return cell;
    }

    public static ExcelCell formula(String formula, int styleId) {
        var cell = new ExcelCell(Type.FORMULA, styleId);
        cell.setFormula(formula);
        return cell;
    }

    public static ExcelCell error(String error, int styleId) {
        var cell = new ExcelCell(Type.ERROR, styleId);
        cell.setError(error);
        return cell;
    }

    public void setBlank() {
        type = Type.BLANK;
        text = "";
        number = 0;
        bool = false;
    }

    public void setText(String text) {
        type = Type.TEXT;
        this.text = text == null ? "" : text;
    }

    public void setNumber(double number) {
        type = Type.NUMBER;
        this.number = number;
    }

    public void setBoolean(boolean bool) {
        type = Type.BOOLEAN;
        this.bool = bool;
    }

    public void setFormula(String formula) {
        type = Type.FORMULA;
        this.text = formula == null ? "" : formula;
    }

    public void setError(String error) {
        type = Type.ERROR;
        this.text = error == null ? "" : error;
    }

    // Excel 中的显示文本(数字按常规格式去掉多余小数位)
    public String getDisplayText() {
        return getDisplayText("General");
    }

    public String getDisplayText(String numberFormat) {
        return switch (type) {
            case BLANK -> "";
            case TEXT, FORMULA, ERROR -> text;
            case NUMBER -> formatNumber(numberFormat);
            case BOOLEAN -> bool ? "TRUE" : "FALSE";
        };
    }

    private String formatNumber(String pattern) {
        if (pattern == null || pattern.isEmpty() || "General".equals(pattern) || !Double.isFinite(number)) {
            return formatNumber();
        }
        try {
            return new DecimalFormat(pattern).format(number);
        } catch (IllegalArgumentException ignored) {
            return formatNumber();
        }
    }

    private String formatNumber() {
        if (!Double.isFinite(number)) {
            return Double.toString(number);
        }
        return BigDecimal.valueOf(number).stripTrailingZeros().toPlainString();
    }

    public Type getType() {
        return type;
    }

    public int getStyleId() {
        return styleId;
    }

    public ExcelCell copy() {
        var copy = new ExcelCell(type, styleId);
        copy.text = text;
        copy.number = number;
        copy.bool = bool;
        return copy;
    }

    public void setStyleId(int styleId) {
        this.styleId = styleId;
    }

    public String getText() {
        return text;
    }

    public double getNumber() {
        return number;
    }

    public boolean getBoolean() {
        return bool;
    }

}
