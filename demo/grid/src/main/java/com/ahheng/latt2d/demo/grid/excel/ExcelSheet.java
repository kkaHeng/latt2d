package com.ahheng.latt2d.demo.grid.excel;

import java.util.HashMap;
import java.util.Map;

// 工作表:坐标、默认样式与稀疏单元格
public class ExcelSheet {

    public final static int MAX_ROWS = 1_048_576;
    public final static int MAX_COLUMNS = 16_384;

    private final ExcelWorkbook workbook;
    private final String name;
    private final Map<Long, ExcelCell> cells = new HashMap<>();
    private final int defaultStyleId;

    ExcelSheet(ExcelWorkbook workbook, String name, int defaultStyleId) {
        this.workbook = workbook;
        this.name = name;
        this.defaultStyleId = defaultStyleId;
    }

    public String getName() {
        return name;
    }

    public ExcelCell getCell(int row, int col) {
        checkRange(row, col);
        return cells.get(key(row, col));
    }

    // 单元格实际使用的样式 ID(未单独指定时回落到工作表默认样式)
    public int getStyleId(int row, int col) {
        checkRange(row, col);
        var cell = cells.get(key(row, col));
        if (cell != null && cell.getStyleId() >= 0) {
            return cell.getStyleId();
        }
        return defaultStyleId;
    }

    public ExcelCellStyle getStyle(int row, int col) {
        return workbook.getStyle(getStyleId(row, col));
    }

    public ExcelCell setText(int row, int col, String text) {
        var cell = getOrCreateCell(row, col);
        cell.setText(text);
        return cell;
    }

    public ExcelCell setNumber(int row, int col, double number) {
        var cell = getOrCreateCell(row, col);
        cell.setNumber(number);
        return cell;
    }

    public ExcelCell setBoolean(int row, int col, boolean bool) {
        var cell = getOrCreateCell(row, col);
        cell.setBoolean(bool);
        return cell;
    }

    public ExcelCell setFormula(int row, int col, String formula) {
        var cell = getOrCreateCell(row, col);
        cell.setFormula(formula);
        return cell;
    }

    public ExcelCell setError(int row, int col, String error) {
        var cell = getOrCreateCell(row, col);
        cell.setError(error);
        return cell;
    }

    public ExcelCell setCellStyle(int row, int col, int styleId) {
        var cell = getOrCreateCell(row, col);
        cell.setStyleId(styleId);
        return cell;
    }

    // 清空值;非默认样式的空单元格仍保留，方便保持格式
    public void clearCellValue(int row, int col) {
        checkRange(row, col);
        var cell = cells.get(key(row, col));
        if (cell == null) {
            return;
        }
        if (cell.getStyleId() < 0) {
            cells.remove(key(row, col));
        } else {
            cell.setBlank();
        }
    }

    public int getDefaultStyleId() {
        return defaultStyleId;
    }

    private ExcelCell getOrCreateCell(int row, int col) {
        checkRange(row, col);
        return cells.computeIfAbsent(key(row, col), ignored -> ExcelCell.blank(-1));
    }

    private void checkRange(int row, int col) {
        if (row < 0 || row >= MAX_ROWS || col < 0 || col >= MAX_COLUMNS) {
            throw new IllegalArgumentException("单元格超出工作表范围: " + row + ", " + col);
        }
    }

    private static long key(int row, int col) {
        return ((long) row << 32) | (col & 0xFFFFFFFFL);
    }

}
