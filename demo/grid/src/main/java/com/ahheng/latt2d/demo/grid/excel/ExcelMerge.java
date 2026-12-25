package com.ahheng.latt2d.demo.grid.excel;

// 合并单元格:行、列闭区间
public record ExcelMerge(int rowStart, int colStart, int rowEnd, int colEnd) {

    public ExcelMerge {
        if (rowStart < 0 || rowEnd >= ExcelSheet.MAX_ROWS || rowStart > rowEnd) {
            throw new IllegalArgumentException("合并行范围非法: " + rowStart + " ~ " + rowEnd);
        }
        if (colStart < 0 || colEnd >= ExcelSheet.MAX_COLUMNS || colStart > colEnd) {
            throw new IllegalArgumentException("合并列范围非法: " + colStart + " ~ " + colEnd);
        }
        if (rowStart == rowEnd && colStart == colEnd) {
            throw new IllegalArgumentException("至少需要两个单元格");
        }
    }

    public boolean contains(int row, int col) {
        return row >= rowStart && row <= rowEnd && col >= colStart && col <= colEnd;
    }

    public boolean intersects(int rowStart, int colStart, int rowEnd, int colEnd) {
        return this.rowStart <= rowEnd && this.rowEnd >= rowStart
            && this.colStart <= colEnd && this.colEnd >= colStart;
    }

    public boolean isInside(int rowStart, int colStart, int rowEnd, int colEnd) {
        return this.rowStart >= rowStart && this.rowEnd <= rowEnd
            && this.colStart >= colStart && this.colEnd <= colEnd;
    }

}
