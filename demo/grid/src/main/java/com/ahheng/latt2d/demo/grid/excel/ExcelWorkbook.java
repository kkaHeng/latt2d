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

    public int getStyleCount() {
        return styles.size();
    }

    public void mergeStylesFrom(ExcelWorkbook other) {
        for (var style : other.styles) {
            addStyle(style);
        }
    }

    public ExcelWorkbook copy() {
        var copy = new ExcelWorkbook();
        copy.styles.addAll(styles);
        copy.activeSheetIndex = activeSheetIndex;
        for (var sheet : sheets) {
            copy.sheets.add(sheet.copy(copy));
        }
        return copy;
    }

    public ExcelSheet addSheet(String name, int defaultStyleId) {
        validateSheetName(name, null);
        var sheet = new ExcelSheet(this, name.trim(), defaultStyleId);
        sheets.add(sheet);
        if (activeSheetIndex < 0) {
            activeSheetIndex = 0;
        }
        return sheet;
    }

    public void renameSheet(int index, String name) {
        if (index < 0 || index >= sheets.size()) {
            throw new IllegalArgumentException("工作表索引超出范围: " + index);
        }
        var sheet = sheets.get(index);
        validateSheetName(name, sheet);
        sheet.setName(name.trim());
    }

    public void removeSheet(int index) {
        if (index < 0 || index >= sheets.size()) {
            throw new IllegalArgumentException("工作表索引超出范围: " + index);
        }
        if (sheets.size() <= 1) {
            throw new IllegalArgumentException("至少保留一个工作表");
        }
        sheets.remove(index);
        if (activeSheetIndex == index) {
            activeSheetIndex = Math.min(index, sheets.size() - 1);
        } else if (activeSheetIndex > index) {
            activeSheetIndex--;
        }
    }

    private void validateSheetName(String name, ExcelSheet except) {
        if (name == null || name.trim().isEmpty()) {
            throw new IllegalArgumentException("工作表名称不能为空");
        }
        var trimmed = name.trim();
        if (trimmed.length() > 31) {
            throw new IllegalArgumentException("工作表名称不能超过 31 个字符");
        }
        for (var ch : "[]:*?/\\".toCharArray()) {
            if (trimmed.indexOf(ch) >= 0) {
                throw new IllegalArgumentException("工作表名称不能包含 []:*?/\\");
            }
        }
        for (var sheet : sheets) {
            if (sheet != except && sheet.getName().equalsIgnoreCase(trimmed)) {
                throw new IllegalArgumentException("工作表名称已存在");
            }
        }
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
