package com.ahheng.latt2d.demo.grid.excel;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

// xlsx 写入
final class ExcelXlsxWriter {

    private final static String NS = "http://schemas.openxmlformats.org/spreadsheetml/2006/main";
    private final static String REL_NS = "http://schemas.openxmlformats.org/officeDocument/2006/relationships";
    private final static String PKG_REL_NS = "http://schemas.openxmlformats.org/package/2006/relationships";
    private final static String CUSTOM_NUM_FMT_START = "164";

    static void write(ExcelWorkbook workbook, OutputStream output) throws Exception {
        if (workbook.getSheets().isEmpty()) {
            throw new IOException("工作簿中没有工作表");
        }
        var stylePositions = new HashMap<Integer, Integer>();
        var styleOrder = new LinkedHashSet<Integer>();
        styleOrder.add(workbook.getSheets().get(0).getDefaultStyleId());
        for (var i = 0; i < workbook.getStyleCount(); i++) {
            styleOrder.add(i);
        }
        var styles = new ArrayList<Integer>(styleOrder);
        for (var i = 0; i < styles.size(); i++) {
            stylePositions.put(styles.get(i), i);
        }
        var files = new LinkedHashMap<String, byte[]>();
        var sheetCount = workbook.getSheets().size();
        var contentTypes = new StringBuilder();
        contentTypes.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>");
        contentTypes.append("<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">");
        contentTypes.append("<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>");
        contentTypes.append("<Default Extension=\"xml\" ContentType=\"application/xml\"/>");
        contentTypes.append("<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>");
        contentTypes.append("<Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>");
        for (var i = 1; i <= sheetCount; i++) {
            contentTypes.append("<Override PartName=\"/xl/worksheets/sheet").append(i)
                .append(".xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>");
        }
        contentTypes.append("</Types>");
        files.put("[Content_Types].xml", contentTypes.toString().getBytes(StandardCharsets.UTF_8));
        files.put("_rels/.rels", ("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
            + "<Relationships xmlns=\"" + PKG_REL_NS + "\">"
            + "<Relationship Id=\"rId1\" Type=\"" + REL_NS + "/officeDocument\" Target=\"xl/workbook.xml\"/>"
            + "</Relationships>").getBytes(StandardCharsets.UTF_8));

        var workbookXml = new StringBuilder();
        workbookXml.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>");
        workbookXml.append("<workbook xmlns=\"").append(NS).append("\" xmlns:r=\"").append(REL_NS).append("\">");
        workbookXml.append("<bookViews><workbookView activeTab=\"")
            .append(Math.max(0, workbook.getActiveSheetIndex())).append("\"/></bookViews>");
        workbookXml.append("<sheets>");
        for (var i = 0; i < sheetCount; i++) {
            workbookXml.append("<sheet name=\"").append(escape(workbook.getSheets().get(i).getName()))
                .append("\" sheetId=\"").append(i + 1).append("\" r:id=\"rId").append(i + 1).append("\"/>");
        }
        workbookXml.append("</sheets></workbook>");
        files.put("xl/workbook.xml", workbookXml.toString().getBytes(StandardCharsets.UTF_8));

        var workbookRels = new StringBuilder();
        workbookRels.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>");
        workbookRels.append("<Relationships xmlns=\"").append(PKG_REL_NS).append("\">");
        for (var i = 1; i <= sheetCount; i++) {
            workbookRels.append("<Relationship Id=\"rId").append(i).append("\" Type=\"")
                .append(REL_NS).append("/worksheet\" Target=\"worksheets/sheet").append(i).append(".xml\"/>");
        }
        workbookRels.append("<Relationship Id=\"rId").append(sheetCount + 1).append("\" Type=\"")
            .append(REL_NS).append("/styles\" Target=\"styles.xml\"/>");
        workbookRels.append("</Relationships>");
        files.put("xl/_rels/workbook.xml.rels", workbookRels.toString().getBytes(StandardCharsets.UTF_8));

        files.put("xl/styles.xml", buildStylesXml(workbook, styles).getBytes(StandardCharsets.UTF_8));
        for (var i = 0; i < sheetCount; i++) {
            files.put("xl/worksheets/sheet" + (i + 1) + ".xml",
                buildSheetXml(workbook.getSheets().get(i), stylePositions).getBytes(StandardCharsets.UTF_8));
        }
        try (var zip = new ZipOutputStream(output)) {
            for (var entry : files.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(entry.getValue());
                zip.closeEntry();
            }
        }
    }

    private static String buildSheetXml(ExcelSheet sheet, Map<Integer, Integer> stylePositions) {
        var xml = new StringBuilder();
        xml.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>");
        xml.append("<worksheet xmlns=\"").append(NS).append("\">");
        var frozenColumns = sheet.getFrozenColumns();
        var frozenRows = sheet.getFrozenRows();
        xml.append("<sheetViews><sheetView workbookViewId=\"0\">");
        if (frozenColumns > 0 || frozenRows > 0) {
            var topLeft = columnName(frozenColumns) + (frozenRows + 1);
            xml.append("<pane xSplit=\"").append(frozenColumns).append("\" ySplit=\"").append(frozenRows)
                .append("\" topLeftCell=\"").append(topLeft).append("\" activePane=\"bottomRight\" state=\"frozen\"/>");
        }
        xml.append("</sheetView></sheetViews>");
        xml.append("<sheetFormatPr defaultRowHeight=\"").append(ExcelXlsxSupport.dpToPoints(sheet.getDefaultRowHeightDp()))
            .append("\" defaultColWidth=\"").append(ExcelXlsxSupport.dpToColumnWidth(sheet.getDefaultColumnWidthDp())).append("\"/>");
        var columns = new TreeSet<Integer>();
        columns.addAll(sheet.getColumnWidthsDp().keySet());
        columns.addAll(sheet.getHiddenColumns());
        if (!columns.isEmpty()) {
            xml.append("<cols>");
            for (var col : columns) {
                var explicit = sheet.getColumnWidthsDp().containsKey(col);
                var width = explicit ? sheet.getColumnWidthsDp().get(col) : sheet.getDefaultColumnWidthDp();
                xml.append("<col min=\"").append(col + 1).append("\" max=\"").append(col + 1)
                    .append("\" width=\"").append(ExcelXlsxSupport.dpToColumnWidth(width)).append("\"");
                if (explicit) {
                    xml.append(" customWidth=\"1\"");
                }
                if (sheet.isColumnHidden(col)) {
                    xml.append(" hidden=\"1\"");
                }
                xml.append("/>");
            }
            xml.append("</cols>");
        }
        var rows = new TreeMap<Integer, TreeMap<Integer, ExcelCell>>();
        sheet.visitCells((row, col, cell) -> {
            rows.computeIfAbsent(row, ignored -> new TreeMap<>()).put(col, cell);
        });
        for (var row : sheet.getRowHeightsDp().keySet()) {
            rows.computeIfAbsent(row, ignored -> new TreeMap<>());
        }
        for (var row : sheet.getHiddenRows()) {
            rows.computeIfAbsent(row, ignored -> new TreeMap<>());
        }
        xml.append("<sheetData>");
        for (var rowEntry : rows.entrySet()) {
            var row = rowEntry.getKey();
            var explicitHeight = sheet.getRowHeightsDp().containsKey(row);
            var hidden = sheet.isRowHidden(row);
            if (rowEntry.getValue().isEmpty() && !explicitHeight && !hidden) {
                continue;
            }
            xml.append("<row r=\"").append(row + 1).append("\"");
            if (explicitHeight) {
                xml.append(" ht=\"").append(ExcelXlsxSupport.dpToPoints(sheet.getRowHeightsDp().get(row)))
                    .append("\" customHeight=\"1\"");
            }
            if (hidden) {
                xml.append(" hidden=\"1\"");
            }
            xml.append(">");
            for (var cellEntry : rowEntry.getValue().entrySet()) {
                appendCell(xml, row, cellEntry.getKey(), cellEntry.getValue(), sheet, stylePositions);
            }
            xml.append("</row>");
        }
        xml.append("</sheetData>");
        if (!sheet.getMerges().isEmpty()) {
            xml.append("<mergeCells count=\"").append(sheet.getMerges().size()).append("\">");
            for (var merge : sheet.getMerges()) {
                xml.append("<mergeCell ref=\"").append(columnName(merge.colStart())).append(merge.rowStart() + 1)
                    .append(":").append(columnName(merge.colEnd())).append(merge.rowEnd() + 1).append("\"/>");
            }
            xml.append("</mergeCells>");
        }
        xml.append("</worksheet>");
        return xml.toString();
    }

    private static void appendCell(StringBuilder xml, int row, int col, ExcelCell cell, ExcelSheet sheet,
                                   Map<Integer, Integer> stylePositions) {
        var styleId = sheet.getStyleId(row, col);
        var styleIndex = stylePositions.getOrDefault(styleId, 0);
        var ref = columnName(col) + (row + 1);
        if (cell.getType() == ExcelCell.Type.BLANK && styleIndex == 0) {
            return;
        }
        xml.append("<c r=\"").append(ref).append("\" s=\"").append(styleIndex).append("\"");
        switch (cell.getType()) {
            case BLANK -> xml.append("/>");
            case TEXT -> xml.append(" t=\"inlineStr\"><is><t xml:space=\"preserve\">")
                .append(escape(cell.getText())).append("</t></is></c>");
            case NUMBER -> xml.append("><v>").append(cell.getNumber()).append("</v></c>");
            case BOOLEAN -> xml.append(" t=\"b\"><v>").append(cell.getBoolean() ? "1" : "0").append("</v></c>");
            case FORMULA -> xml.append("><f>").append(escape(cell.getText())).append("</f></c>");
            case ERROR -> xml.append(" t=\"e\"><v>").append(escape(cell.getText())).append("</v></c>");
        }
    }

    private static String buildStylesXml(ExcelWorkbook workbook, List<Integer> styleOrder) {
        var styles = new ArrayList<ExcelCellStyle>();
        for (var styleId : styleOrder) {
            styles.add(workbook.getStyle(styleId));
        }
        var customFormats = new LinkedHashSet<String>();
        for (var style : styles) {
            if (builtinFormatId(style.numberFormat()) < 0) {
                customFormats.add(style.numberFormat());
            }
        }
        var customFormatIds = new HashMap<String, Integer>();
        var formatIndex = Integer.parseInt(CUSTOM_NUM_FMT_START);
        for (var format : customFormats) {
            customFormatIds.put(format, formatIndex++);
        }
        var xml = new StringBuilder();
        xml.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>");
        xml.append("<styleSheet xmlns=\"").append(NS).append("\">");
        if (!customFormats.isEmpty()) {
            xml.append("<numFmts count=\"").append(customFormats.size()).append("\">");
            for (var format : customFormats) {
                xml.append("<numFmt numFmtId=\"").append(customFormatIds.get(format))
                    .append("\" formatCode=\"").append(escape(format)).append("\"/>");
            }
            xml.append("</numFmts>");
        }
        xml.append("<fonts count=\"").append(styles.size()).append("\">");
        for (var style : styles) {
            xml.append("<font>");
            xml.append("<sz val=\"").append(style.textSizeSp()).append("\"/>");
            xml.append("<color rgb=\"").append(hexColor(style.textColor())).append("\"/>");
            xml.append("<name val=\"").append(escape(style.fontFamily())).append("\"/>");
            if (style.bold()) {
                xml.append("<b/>");
            }
            if (style.italic()) {
                xml.append("<i/>");
            }
            if (style.underline()) {
                xml.append("<u/>");
            }
            xml.append("</font>");
        }
        xml.append("</fonts>");
        xml.append("<fills count=\"").append(styles.size() + 2).append("\">");
        xml.append("<fill><patternFill patternType=\"none\"/></fill>");
        xml.append("<fill><patternFill patternType=\"gray125\"/></fill>");
        for (var style : styles) {
            xml.append("<fill><patternFill patternType=\"solid\"><fgColor rgb=\"")
                .append(hexColor(style.fillColor())).append("\"/></patternFill></fill>");
        }
        xml.append("</fills>");
        xml.append("<borders count=\"").append(styles.size() + 1).append("\">");
        xml.append("<border><left/><right/><top/><bottom/><diagonal/></border>");
        for (var style : styles) {
            xml.append("<border>");
            for (var side : new String[]{"left", "right", "top", "bottom"}) {
                if (style.border()) {
                    xml.append("<").append(side).append(" style=\"thin\"><color rgb=\"FF7A7A7A\"/></")
                        .append(side).append(">");
                } else {
                    xml.append("<").append(side).append("/>");
                }
            }
            xml.append("<diagonal/></border>");
        }
        xml.append("</borders>");
        xml.append("<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>");
        xml.append("<cellXfs count=\"").append(styles.size()).append("\">");
        for (var i = 0; i < styles.size(); i++) {
            var style = styles.get(i);
            var formatId = builtinFormatId(style.numberFormat());
            if (formatId < 0) {
                formatId = customFormatIds.get(style.numberFormat());
            }
            xml.append("<xf numFmtId=\"").append(formatId).append("\" fontId=\"").append(i)
                .append("\" fillId=\"").append(i + 2).append("\" borderId=\"").append(i + 1)
                .append("\" xfId=\"0\" applyNumberFormat=\"1\" applyFont=\"1\" applyFill=\"1\"")
                .append(" applyBorder=\"1\" applyAlignment=\"1\">");
            xml.append("<alignment horizontal=\"");
            switch (style.horizontal()) {
                case LEFT -> xml.append("left");
                case CENTER -> xml.append("center");
                case RIGHT -> xml.append("right");
            }
            xml.append("\" vertical=\"");
            switch (style.vertical()) {
                case TOP -> xml.append("top");
                case MIDDLE -> xml.append("center");
                case BOTTOM -> xml.append("bottom");
            }
            xml.append("\"");
            if (style.wrapText()) {
                xml.append(" wrapText=\"1\"");
            }
            xml.append("/></xf>");
        }
        xml.append("</cellXfs>");
        xml.append("<cellStyles count=\"1\"><cellStyle name=\"Normal\" xfId=\"0\" builtinId=\"0\"/></cellStyles>");
        xml.append("</styleSheet>");
        return xml.toString();
    }

    private static int builtinFormatId(String format) {
        if (format == null) {
            return 0;
        }
        return switch (format) {
            case "General" -> 0;
            case "0" -> 1;
            case "0.00" -> 2;
            case "0%" -> 9;
            default -> -1;
        };
    }

    private static String hexColor(int color) {
        return String.format("%08X", color);
    }

    private static String columnName(int col) {
        var builder = new StringBuilder();
        var value = col + 1;
        while (value > 0) {
            value--;
            builder.insert(0, (char) ('A' + value % 26));
            value /= 26;
        }
        return builder.toString();
    }

    private static String escape(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;");
    }
}
