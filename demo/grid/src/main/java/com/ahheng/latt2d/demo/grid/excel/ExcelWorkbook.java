package com.ahheng.latt2d.demo.grid.excel;

import java.util.ArrayList;
import java.util.List;

// 工作簿:工作表与共享样式表
public class ExcelWorkbook {

    private final List<ExcelSheet> sheets = new ArrayList<>(); // 工作表
    private final List<ExcelCellStyle> styles = new ArrayList<>(); // 共享样式
    private int activeSheetIndex = -1; // 当前工作表

    public int addStyle(ExcelCellStyle style) {
        var index = styles.indexOf(style);
        if (index >= 0) {
            return index;
        }
        styles.add(style);
        return styles.size() - 1;
    }

    public ExcelCellStyle getStyle(int styleId) {
        return styles.get(styleId);
    }

    public ExcelSheet addSheet(String name, int defaultStyleId) {
        var sheet = new ExcelSheet(this, name, defaultStyleId);
        sheets.add(sheet);
        if (activeSheetIndex < 0) {
            activeSheetIndex = 0;
        }
        return sheet;
    }

    public ExcelSheet getActiveSheet() {
        return sheets.get(activeSheetIndex);
    }

    public int getActiveSheetIndex() {
        return activeSheetIndex;
    }

    public void setActiveSheet(int index) {
        if (index < 0 || index >= sheets.size()) {
            throw new IllegalArgumentException("工作表索引超出范围: " + index);
        }
        activeSheetIndex = index;
    }

    public List<ExcelSheet> getSheets() {
        return sheets;
    }

}
