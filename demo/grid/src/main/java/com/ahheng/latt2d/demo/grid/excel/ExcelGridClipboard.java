package com.ahheng.latt2d.demo.grid.excel;

import java.util.ArrayList;
import java.util.List;

// 表格内部剪贴板
final class ExcelGridClipboard {

    record Cell(int row, int col, ExcelCell.Type type, String text,
                double number, boolean bool, int styleId) {
    }

    record Merge(int rowStart, int colStart, int rowEnd, int colEnd) {
    }

    record Data(int rows, int cols, List<Cell> cells, List<Merge> merges) {
    }

    private Data data;

    void clear() {
        data = null;
    }

    Data data() {
        return data;
    }

    boolean capture(ExcelSheet sheet, int[] range) {
        var rowStart = range[1] - 1;
        var colStart = range[0] - 1;
        var rowEnd = range[3] - 1;
        var colEnd = range[2] - 1;
        var cells = snapshotCells(sheet, rowStart, colStart, rowEnd, colEnd, rowStart, colStart);
        var merges = new ArrayList<Merge>();
        for (var merge : sheet.getContainedMerges(rowStart, colStart, rowEnd, colEnd)) {
            merges.add(new Merge(
                merge.rowStart() - rowStart, merge.colStart() - colStart,
                merge.rowEnd() - rowStart, merge.colEnd() - colStart
            ));
        }
        data = new Data(rowEnd - rowStart + 1, colEnd - colStart + 1, cells, merges);
        return true;
    }

    List<Cell> snapshotCells(ExcelSheet sheet, int rowStart, int colStart, int rowEnd, int colEnd,
                             int originRow, int originCol) {
        var cells = new ArrayList<Cell>();
        for (var row = rowStart; row <= rowEnd; row++) {
            for (var col = colStart; col <= colEnd; col++) {
                var cell = sheet.getCell(row, col);
                if (cell == null) {
                    continue;
                }
                cells.add(new Cell(
                    row - originRow, col - originCol, cell.getType(), cell.getText(),
                    cell.getNumber(), cell.getBoolean(), cell.getStyleId()
                ));
            }
        }
        return cells;
    }

    void applyCell(ExcelSheet sheet, int row, int col, Cell source) {
        var styleId = source.styleId();
        switch (source.type()) {
            case BLANK -> {
                if (styleId >= 0) {
                    sheet.setCellStyle(row, col, styleId);
                }
            }
            case TEXT -> sheet.setText(row, col, source.text()).setStyleId(styleId);
            case NUMBER -> sheet.setNumber(row, col, source.number()).setStyleId(styleId);
            case BOOLEAN -> sheet.setBoolean(row, col, source.bool()).setStyleId(styleId);
            case FORMULA -> sheet.setFormula(row, col, source.text()).setStyleId(styleId);
            case ERROR -> sheet.setError(row, col, source.text()).setStyleId(styleId);
        }
    }

}
