package com.ahheng.latt2d.demo.grid.excel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

// 工作表:坐标、默认样式与稀疏单元格
public class ExcelSheet {

    public final static int MAX_ROWS = 1_048_576;
    public final static int MAX_COLUMNS = 16_384;

    private final ExcelWorkbook workbook;
    private final String name;
    private final Map<Long, ExcelCell> cells = new HashMap<>();
    private final List<ExcelMerge> merges = new ArrayList<>(); // 合并单元格
    private final Map<Integer, Float> columnWidthsDp = new HashMap<>(); // 列宽
    private final Map<Integer, Float> rowHeightsDp = new HashMap<>(); // 行高
    private final int defaultStyleId;
    private float defaultColumnWidthDp = 80f; // 默认列宽
    private float defaultRowHeightDp = 30f; // 默认行高
    private int frozenRows; // 冻结行数
    private int frozenColumns; // 冻结列数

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

    public interface CellVisitor {
        void visit(int row, int col, ExcelCell cell);
    }

    public void visitColumn(int col, CellVisitor visitor) {
        if (col < 0 || col >= MAX_COLUMNS) {
            throw new IllegalArgumentException("列号超出工作表范围: " + col);
        }
        for (var entry : cells.entrySet()) {
            if ((int) (entry.getKey() & 0xFFFFFFFFL) == col) {
                visitor.visit((int) (entry.getKey() >>> 32), col, entry.getValue());
            }
        }
    }

    public void visitRow(int row, CellVisitor visitor) {
        if (row < 0 || row >= MAX_ROWS) {
            throw new IllegalArgumentException("行号超出工作表范围: " + row);
        }
        for (var entry : cells.entrySet()) {
            if ((int) (entry.getKey() >>> 32) == row) {
                visitor.visit(row, (int) (entry.getKey() & 0xFFFFFFFFL), entry.getValue());
            }
        }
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

    // 清空区域内的值和格式
    public void clearRange(int rowStart, int colStart, int rowEnd, int colEnd) {
        validateRange(rowStart, colStart, rowEnd, colEnd);
        for (Iterator<Map.Entry<Long, ExcelCell>> it = cells.entrySet().iterator(); it.hasNext();) {
            var entry = it.next();
            var row = (int) (entry.getKey() >>> 32);
            var col = (int) (entry.getKey() & 0xFFFFFFFFL);
            if (row >= rowStart && row <= rowEnd && col >= colStart && col <= colEnd) {
                it.remove();
            }
        }
    }

    // 清空区域内的值,保留单元格样式
    public void clearContents(int rowStart, int colStart, int rowEnd, int colEnd) {
        validateRange(rowStart, colStart, rowEnd, colEnd);
        for (Iterator<Map.Entry<Long, ExcelCell>> it = cells.entrySet().iterator(); it.hasNext();) {
            var entry = it.next();
            var row = (int) (entry.getKey() >>> 32);
            var col = (int) (entry.getKey() & 0xFFFFFFFFL);
            if (row >= rowStart && row <= rowEnd && col >= colStart && col <= colEnd) {
                if (entry.getValue().getStyleId() < 0) {
                    it.remove();
                } else {
                    entry.getValue().setBlank();
                }
            }
        }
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

    public float getDefaultColumnWidthDp() {
        return defaultColumnWidthDp;
    }

    public void setDefaultColumnWidthDp(float widthDp) {
        if (widthDp <= 0) {
            throw new IllegalArgumentException("默认列宽必须大于 0");
        }
        defaultColumnWidthDp = widthDp;
    }

    public float getDefaultRowHeightDp() {
        return defaultRowHeightDp;
    }

    public void setDefaultRowHeightDp(float heightDp) {
        if (heightDp <= 0) {
            throw new IllegalArgumentException("默认行高必须大于 0");
        }
        defaultRowHeightDp = heightDp;
    }

    public float getColumnWidthDp(int col) {
        checkColumn(col);
        return columnWidthsDp.getOrDefault(col, defaultColumnWidthDp);
    }

    public void setColumnWidthDp(int col, float widthDp) {
        checkColumn(col);
        if (widthDp <= 0) {
            throw new IllegalArgumentException("列宽必须大于 0");
        }
        columnWidthsDp.put(col, widthDp);
    }

    public float getRowHeightDp(int row) {
        checkRow(row);
        return rowHeightsDp.getOrDefault(row, defaultRowHeightDp);
    }

    public void setRowHeightDp(int row, float heightDp) {
        checkRow(row);
        if (heightDp <= 0) {
            throw new IllegalArgumentException("行高必须大于 0");
        }
        rowHeightsDp.put(row, heightDp);
    }

    public Map<Integer, Float> getColumnWidthsDp() {
        return columnWidthsDp;
    }

    public Map<Integer, Float> getRowHeightsDp() {
        return rowHeightsDp;
    }

    public int getFrozenRows() {
        return frozenRows;
    }

    public void setFrozenRows(int rows) {
        if (rows < 0 || rows >= MAX_ROWS) {
            throw new IllegalArgumentException("冻结行数超出范围: " + rows);
        }
        if (hasMergeCrossingFreeze(frozenColumns, rows)) {
            throw new IllegalArgumentException("冻结窗格不能切开合并单元格");
        }
        frozenRows = rows;
    }

    public int getFrozenColumns() {
        return frozenColumns;
    }

    public void setFrozenColumns(int columns) {
        if (columns < 0 || columns >= MAX_COLUMNS) {
            throw new IllegalArgumentException("冻结列数超出范围: " + columns);
        }
        if (hasMergeCrossingFreeze(columns, frozenRows)) {
            throw new IllegalArgumentException("冻结窗格不能切开合并单元格");
        }
        frozenColumns = columns;
    }

    public boolean hasMergeCrossingFreeze(int frozenColumns, int frozenRows) {
        for (var merge : merges) {
            if (frozenColumns > 0 && merge.colStart() < frozenColumns && merge.colEnd() >= frozenColumns) {
                return true;
            }
            if (frozenRows > 0 && merge.rowStart() < frozenRows && merge.rowEnd() >= frozenRows) {
                return true;
            }
        }
        return false;
    }

    public List<ExcelMerge> getMerges() {
        return Collections.unmodifiableList(merges);
    }

    public ExcelMerge getMergeAt(int row, int col) {
        checkRange(row, col);
        for (var merge : merges) {
            if (merge.contains(row, col)) {
                return merge;
            }
        }
        return null;
    }

    public void validateMerge(int rowStart, int colStart, int rowEnd, int colEnd) {
        checkRange(rowStart, colStart);
        checkRange(rowEnd, colEnd);
        if (rowStart > rowEnd || colStart > colEnd) {
            throw new IllegalArgumentException("合并范围起止坐标反了");
        }
        if (rowStart == rowEnd && colStart == colEnd) {
            throw new IllegalArgumentException("至少需要两个单元格");
        }
        if (frozenColumns > 0 && colStart < frozenColumns && colEnd >= frozenColumns) {
            throw new IllegalArgumentException("合并范围不能跨越冻结窗格");
        }
        if (frozenRows > 0 && rowStart < frozenRows && rowEnd >= frozenRows) {
            throw new IllegalArgumentException("合并范围不能跨越冻结窗格");
        }
        for (var merge : merges) {
            if (!merge.intersects(rowStart, colStart, rowEnd, colEnd)) {
                continue;
            }
            if (merge.rowStart() == rowStart && merge.rowEnd() == rowEnd
                    && merge.colStart() == colStart && merge.colEnd() == colEnd) {
                throw new IllegalArgumentException("该区域已经合并");
            }
            if (!merge.isInside(rowStart, colStart, rowEnd, colEnd)) {
                throw new IllegalArgumentException("合并范围与已有合并单元格重叠");
            }
        }
    }

    public List<ExcelMerge> getContainedMerges(int rowStart, int colStart, int rowEnd, int colEnd) {
        var contained = new ArrayList<ExcelMerge>();
        for (var merge : merges) {
            if (merge.isInside(rowStart, colStart, rowEnd, colEnd)) {
                contained.add(merge);
            }
        }
        return contained;
    }

    public ExcelMerge merge(int rowStart, int colStart, int rowEnd, int colEnd) {
        validateMerge(rowStart, colStart, rowEnd, colEnd);
        for (Iterator<ExcelMerge> it = merges.iterator(); it.hasNext();) {
            if (it.next().intersects(rowStart, colStart, rowEnd, colEnd)) {
                it.remove();
            }
        }
        clearVirtualCells(rowStart, colStart, rowEnd, colEnd);
        var merge = new ExcelMerge(rowStart, colStart, rowEnd, colEnd);
        merges.add(merge);
        return merge;
    }

    public ExcelMerge unmerge(int row, int col) {
        checkRange(row, col);
        var merge = getMergeAt(row, col);
        if (merge == null) {
            return null;
        }
        merges.remove(merge);
        clearVirtualCells(merge.rowStart(), merge.colStart(), merge.rowEnd(), merge.colEnd());
        return merge;
    }

    private void clearVirtualCells(int rowStart, int colStart, int rowEnd, int colEnd) {
        for (Iterator<Map.Entry<Long, ExcelCell>> it = cells.entrySet().iterator(); it.hasNext();) {
            var entry = it.next();
            var row = (int) (entry.getKey() >>> 32);
            var col = (int) (entry.getKey() & 0xFFFFFFFFL);
            if (row >= rowStart && row <= rowEnd && col >= colStart && col <= colEnd
                    && !(row == rowStart && col == colStart)) {
                it.remove();
            }
        }
    }

    private void validateRange(int rowStart, int colStart, int rowEnd, int colEnd) {
        checkRange(rowStart, colStart);
        checkRange(rowEnd, colEnd);
        if (rowStart > rowEnd || colStart > colEnd) {
            throw new IllegalArgumentException("区域起止坐标反了");
        }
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

    private void checkRow(int row) {
        if (row < 0 || row >= MAX_ROWS) {
            throw new IllegalArgumentException("行号超出工作表范围: " + row);
        }
    }

    private void checkColumn(int col) {
        if (col < 0 || col >= MAX_COLUMNS) {
            throw new IllegalArgumentException("列号超出工作表范围: " + col);
        }
    }

    private static long key(int row, int col) {
        return ((long) row << 32) | (col & 0xFFFFFFFFL);
    }

}
