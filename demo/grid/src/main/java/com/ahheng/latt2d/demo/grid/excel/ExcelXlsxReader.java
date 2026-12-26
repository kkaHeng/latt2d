package com.ahheng.latt2d.demo.grid.excel;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import javax.xml.parsers.DocumentBuilderFactory;

// xlsx 读取
final class ExcelXlsxReader {

    private final static Map<Integer, String> BUILTIN_FORMATS = new HashMap<>();

    static {
        BUILTIN_FORMATS.put(0, "General");
        BUILTIN_FORMATS.put(1, "0");
        BUILTIN_FORMATS.put(2, "0.00");
        BUILTIN_FORMATS.put(3, "#,##0");
        BUILTIN_FORMATS.put(4, "#,##0.00");
        BUILTIN_FORMATS.put(9, "0%");
        BUILTIN_FORMATS.put(10, "0.00%");
        BUILTIN_FORMATS.put(49, "@");
    }

    // Office 默认主题: lt1, dk1, lt2, dk2, accent1..6, hlink, folHlink
    private final static int[] DEFAULT_THEME_COLORS = {
        0xFFFFFFFF, 0xFF000000, 0xFFE7E6E6, 0xFF44546A,
        0xFF4472C4, 0xFFED7D31, 0xFFA5A5A5, 0xFFFFC000,
        0xFF5B9BD5, 0xFF70AD47, 0xFF0563C1, 0xFF954F72
    };

    private final static int[] DEFAULT_INDEXED_COLORS = {
        0xFF000000, 0xFFFFFFFF, 0xFFFF0000, 0xFF00FF00, 0xFF0000FF, 0xFFFFFF00, 0xFFFF00FF, 0xFF00FFFF,
        0xFF000000, 0xFFFFFFFF, 0xFFFF0000, 0xFF00FF00, 0xFF0000FF, 0xFFFFFF00, 0xFFFF00FF, 0xFF00FFFF,
        0xFF800000, 0xFF008000, 0xFF000080, 0xFF808000, 0xFF800080, 0xFF008080, 0xFFC0C0C0, 0xFF808080,
        0xFF9999FF, 0xFF993366, 0xFFFFFFCC, 0xFFCCFFFF, 0xFF660066, 0xFFFF8080, 0xFF0066CC, 0xFFCCCCFF,
        0xFF000080, 0xFFFF00FF, 0xFFFFFF00, 0xFF00FFFF, 0xFF800080, 0xFF800000, 0xFF008080, 0xFF0000FF,
        0xFF00CCFF, 0xFFCCFFFF, 0xFFCCFFCC, 0xFFFFFF99, 0xFF99CCFF, 0xFFFF99CC, 0xFFCC99FF, 0xFFFFCC99,
        0xFF3366FF, 0xFF33CCCC, 0xFF99CC00, 0xFFFFCC00, 0xFFFF9900, 0xFFFF6600, 0xFF666699, 0xFF969696,
        0xFF003366, 0xFF339966, 0xFF003300, 0xFF333300, 0xFF993300, 0xFF993366, 0xFF333399, 0xFF333333
    };

    private static class FontInfo {
        String name;
        float size;
        int color;
        boolean bold;
        boolean italic;
        boolean underline;
    }

    private static class FillInfo {
        int color;
    }

    private static class BorderInfo {
        boolean any;
    }

    private static class Relation {
        String target;
        String type;

        Relation(String target, String type) {
            this.target = target;
            this.type = type;
        }
    }

    private static class SheetRef {
        String name;
        String relationId;

        SheetRef(String name, String relationId) {
            this.name = name;
            this.relationId = relationId;
        }
    }

    static ExcelWorkbook read(InputStream input, ExcelCellStyle fallbackStyle) throws Exception {
        var files = unzip(input);
        var workbookXml = files.get("xl/workbook.xml");
        if (workbookXml == null) {
            throw new IOException("不是有效的 xlsx 文件");
        }
        var rels = readRelationships(files.get("xl/_rels/workbook.xml.rels"));
        String themePath = null;
        for (var relation : rels.values()) {
            if (relation.type != null && relation.type.endsWith("/theme")) {
                themePath = resolvePath("xl/workbook.xml", relation.target);
                break;
            }
        }
        var theme = readTheme(themePath == null ? null : files.get(themePath));
        var styles = readStyles(files, fallbackStyle, theme);
        var workbook = new ExcelWorkbook();
        int[] styleIds = new int[styles.size()];
        for (var i = 0; i < styles.size(); i++) {
            styleIds[i] = workbook.addStyle(styles.get(i));
        }
        if (styleIds.length == 0) {
            styleIds = new int[]{workbook.addStyle(fallbackStyle)};
        }
        var defaultStyleId = styleIds[0];
        var sharedStrings = readSharedStrings(files.get("xl/sharedStrings.xml"));
        var workbookRoot = parseXml(workbookXml).getDocumentElement();
        var activeTab = 0;
        var workbookView = firstDescendant(workbookRoot, "workbookView");
        if (workbookView != null) {
            activeTab = parseInt(attr(workbookView, "activeTab"), 0);
        }
        var sheetsElement = directChild(workbookRoot, "sheets");
        var sheetRefs = new ArrayList<SheetRef>();
        if (sheetsElement != null) {
            for (var element : directChildren(sheetsElement, "sheet")) {
                sheetRefs.add(new SheetRef(attr(element, "name"),
                    attr(element, "r:id") == null ? attr(element, "id") : attr(element, "r:id")));
            }
        }
        for (var ref : sheetRefs) {
            var relation = rels.get(ref.relationId);
            if (relation == null || relation.type == null || !relation.type.endsWith("/worksheet")) {
                continue;
            }
            var bytes = files.get(resolvePath("xl/workbook.xml", relation.target));
            if (bytes == null) {
                continue;
            }
            var sheet = workbook.addSheet(ref.name, defaultStyleId);
            readSheet(bytes, sheet, styleIds, defaultStyleId, sharedStrings);
        }
        if (workbook.getSheets().isEmpty()) {
            throw new IOException("xlsx 中没有工作表");
        }
        workbook.setActiveSheet(Math.max(0, Math.min(activeTab, workbook.getSheets().size() - 1)));
        return workbook;
    }

    private static List<ExcelCellStyle> readStyles(Map<String, byte[]> files, ExcelCellStyle fallback,
                                                    int[] themeColors) throws Exception {
        var bytes = files.get("xl/styles.xml");
        var styles = new ArrayList<ExcelCellStyle>();
        if (bytes == null) {
            styles.add(fallback);
            return styles;
        }
        var root = parseXml(bytes).getDocumentElement();
        var indexedColors = DEFAULT_INDEXED_COLORS.clone();
        var colorsElement = directChild(root, "colors");
        if (colorsElement != null) {
            var indexedElement = directChild(colorsElement, "indexedColors");
            if (indexedElement != null) {
                var entries = directChildren(indexedElement, "rgbColor");
                for (var i = 0; i < entries.size() && i < indexedColors.length; i++) {
                    var rgb = attr(entries.get(i), "rgb");
                    if (rgb != null) {
                        indexedColors[i] = parseHexColor(rgb, indexedColors[i]);
                    }
                }
            }
        }
        var numFormats = new HashMap<Integer, String>();
        var numFmtsElement = directChild(root, "numFmts");
        if (numFmtsElement != null) {
            for (var element : directChildren(numFmtsElement, "numFmt")) {
                numFormats.put(parseInt(attr(element, "numFmtId"), 0), attr(element, "formatCode"));
            }
        }
        var fonts = new ArrayList<FontInfo>();
        var fontsElement = directChild(root, "fonts");
        if (fontsElement != null) {
            for (var element : directChildren(fontsElement, "font")) {
                var font = new FontInfo();
                var nameElement = directChild(element, "name");
                font.name = nameElement == null ? fallback.fontFamily() : attr(nameElement, "val");
                if (font.name == null || font.name.isEmpty()) {
                    font.name = fallback.fontFamily();
                }
                var sizeElement = directChild(element, "sz");
                font.size = sizeElement == null ? fallback.textSizeSp()
                    : parseFloat(attr(sizeElement, "val"), fallback.textSizeSp());
                font.bold = flag(directChild(element, "b"));
                font.italic = flag(directChild(element, "i"));
                var underline = directChild(element, "u");
                font.underline = underline != null && !"none".equals(attr(underline, "val"));
                font.color = readColor(directChild(element, "color"), fallback.textColor(), themeColors, indexedColors);
                fonts.add(font);
            }
        }
        if (fonts.isEmpty()) {
            var font = new FontInfo();
            font.name = fallback.fontFamily();
            font.size = fallback.textSizeSp();
            font.color = fallback.textColor();
            font.bold = fallback.bold();
            font.italic = fallback.italic();
            font.underline = fallback.underline();
            fonts.add(font);
        }
        var fills = new ArrayList<FillInfo>();
        var fillsElement = directChild(root, "fills");
        if (fillsElement != null) {
            for (var element : directChildren(fillsElement, "fill")) {
                var fill = new FillInfo();
                fill.color = fallback.fillColor();
                var pattern = directChild(element, "patternFill");
                if (pattern != null && !"none".equals(attr(pattern, "patternType"))) {
                    var colorElement = directChild(pattern, "fgColor");
                    if (colorElement == null) {
                        colorElement = directChild(pattern, "bgColor");
                    }
                    fill.color = readColor(colorElement, fallback.fillColor(), themeColors, indexedColors);
                }
                fills.add(fill);
            }
        }
        if (fills.isEmpty()) {
            var fill = new FillInfo();
            fill.color = fallback.fillColor();
            fills.add(fill);
        }
        var borders = new ArrayList<BorderInfo>();
        var bordersElement = directChild(root, "borders");
        if (bordersElement != null) {
            for (var element : directChildren(bordersElement, "border")) {
                var border = new BorderInfo();
                for (var side : new String[]{"left", "right", "top", "bottom"}) {
                    var sideElement = directChild(element, side);
                    if (sideElement != null) {
                        var style = attr(sideElement, "style");
                        if (style != null && !style.isEmpty() && !"none".equals(style)) {
                            border.any = true;
                        }
                    }
                }
                borders.add(border);
            }
        }
        if (borders.isEmpty()) {
            borders.add(new BorderInfo());
        }
        var xfsElement = directChild(root, "cellXfs");
        if (xfsElement == null) {
            styles.add(fallback);
            return styles;
        }
        for (var xf : directChildren(xfsElement, "xf")) {
            var font = fonts.get(Math.min(parseInt(attr(xf, "fontId"), 0), fonts.size() - 1));
            var fill = fills.get(Math.min(parseInt(attr(xf, "fillId"), 0), fills.size() - 1));
            var border = borders.get(Math.min(parseInt(attr(xf, "borderId"), 0), borders.size() - 1));
            var alignment = directChild(xf, "alignment");
            var horizontal = ExcelCellStyle.Horizontal.LEFT;
            var vertical = ExcelCellStyle.Vertical.MIDDLE;
            var wrap = false;
            if (alignment != null) {
                var horizontalValue = attr(alignment, "horizontal");
                horizontal = switch (horizontalValue == null ? "" : horizontalValue) {
                    case "center", "centerContinuous" -> ExcelCellStyle.Horizontal.CENTER;
                    case "right" -> ExcelCellStyle.Horizontal.RIGHT;
                    default -> ExcelCellStyle.Horizontal.LEFT;
                };
                var verticalValue = attr(alignment, "vertical");
                vertical = switch (verticalValue == null ? "" : verticalValue) {
                    case "top" -> ExcelCellStyle.Vertical.TOP;
                    case "bottom" -> ExcelCellStyle.Vertical.BOTTOM;
                    default -> ExcelCellStyle.Vertical.MIDDLE;
                };
                wrap = truthy(attr(alignment, "wrapText"));
            }
            var numberFormatId = parseInt(attr(xf, "numFmtId"), 0);
            var numberFormat = numFormats.get(numberFormatId);
            if (numberFormat == null) {
                numberFormat = BUILTIN_FORMATS.getOrDefault(numberFormatId, "General");
            }
            styles.add(new ExcelCellStyle(
                fill.color,
                font.color,
                font.size,
                font.bold,
                font.italic,
                font.underline,
                horizontal,
                vertical,
                wrap,
                font.name,
                border.any,
                numberFormat
            ));
        }
        if (styles.isEmpty()) {
            styles.add(fallback);
        }
        return styles;
    }

    private static void readSheet(byte[] bytes, ExcelSheet sheet, int[] styleIds, int defaultStyleId,
                                  List<String> sharedStrings) throws Exception {
        var root = parseXml(bytes).getDocumentElement();
        var format = directChild(root, "sheetFormatPr");
        if (format != null) {
            var defaultRowHeight = parseFloat(attr(format, "defaultRowHeight"), 0f);
            var defaultColWidth = parseFloat(attr(format, "defaultColWidth"), 0f);
            if (defaultRowHeight > 0) {
                sheet.setDefaultRowHeightDp(ExcelXlsxSupport.pointsToDp(defaultRowHeight));
            }
            if (defaultColWidth > 0) {
                sheet.setDefaultColumnWidthDp(ExcelXlsxSupport.columnWidthToDp(defaultColWidth));
            }
        }
        var cols = directChild(root, "cols");
        if (cols != null) {
            for (var col : directChildren(cols, "col")) {
                var min = parseInt(attr(col, "min"), 0) - 1;
                var max = parseInt(attr(col, "max"), 0) - 1;
                var width = parseFloat(attr(col, "width"), 0f);
                var hidden = truthy(attr(col, "hidden"));
                if (min < 0 || max < min) {
                    continue;
                }
                for (var index = min; index <= max && index < ExcelSheet.MAX_COLUMNS; index++) {
                    if (width > 0) {
                        sheet.setColumnWidthDp(index, ExcelXlsxSupport.columnWidthToDp(width));
                    }
                    if (hidden) {
                        sheet.setColumnHidden(index, true);
                    }
                }
            }
        }
        var sheetData = directChild(root, "sheetData");
        if (sheetData != null) {
            var nextRow = 1;
            for (var row : directChildren(sheetData, "row")) {
                var rowNumber = parseInt(attr(row, "r"), nextRow);
                nextRow = rowNumber + 1;
                if (rowNumber < 1 || rowNumber > ExcelSheet.MAX_ROWS) {
                    continue;
                }
                var height = parseFloat(attr(row, "ht"), 0f);
                if (height > 0) {
                    sheet.setRowHeightDp(rowNumber - 1, ExcelXlsxSupport.pointsToDp(height));
                }
                if (truthy(attr(row, "hidden"))) {
                    sheet.setRowHidden(rowNumber - 1, true);
                }
                var nextCol = 0;
                for (var cellElement : directChildren(row, "c")) {
                    var ref = attr(cellElement, "r");
                    var cellRef = ref == null || ref.isEmpty() ? new int[]{rowNumber - 1, nextCol}
                        : parseCellRef(ref);
                    if (cellRef == null) {
                        continue;
                    }
                    nextCol = cellRef[1] + 1;
                    var styleIndex = parseInt(attr(cellElement, "s"), 0);
                    var styleId = styleIndex >= 0 && styleIndex < styleIds.length
                        ? styleIds[styleIndex] : defaultStyleId;
                    var type = attr(cellElement, "t");
                    var v = directChild(cellElement, "v");
                    var f = directChild(cellElement, "f");
                    var value = v == null ? null : v.getTextContent();
                    var formula = f == null ? "" : f.getTextContent();
                    ExcelCell cell = null;
                    if (!formula.isEmpty()) {
                        cell = sheet.setText(cellRef[0], cellRef[1],
                            formula.startsWith("=") ? formula : "=" + formula);
                    } else {
                        if (type == null) {
                            type = "";
                        }
                        switch (type) {
                        case "s" -> {
                            var index = parseInt(value, -1);
                            if (index >= 0 && index < sharedStrings.size()) {
                                cell = sheet.setText(cellRef[0], cellRef[1], sharedStrings.get(index));
                            }
                        }
                        case "inlineStr" -> {
                            var inline = directChild(cellElement, "is");
                            var text = inline == null ? "" : collectText(inline);
                            cell = sheet.setText(cellRef[0], cellRef[1], text);
                        }
                        case "str" -> {
                            if (value != null) {
                                cell = sheet.setText(cellRef[0], cellRef[1], value);
                            }
                        }
                        case "b" -> {
                            if (value != null) {
                                cell = sheet.setBoolean(cellRef[0], cellRef[1], truthy(value));
                            }
                        }
                        case "e" -> {
                            if (value != null) {
                                cell = sheet.setError(cellRef[0], cellRef[1], value);
                            }
                        }
                        case "d" -> {
                            if (value != null) {
                                cell = sheet.setText(cellRef[0], cellRef[1], value);
                            }
                        }
                        default -> {
                            if (value != null && !value.isEmpty()) {
                                try {
                                    cell = sheet.setNumber(cellRef[0], cellRef[1], Double.parseDouble(value));
                                } catch (NumberFormatException ignored) {
                                    cell = sheet.setText(cellRef[0], cellRef[1], value);
                                }
                            }
                        }
                        }
                    }
                    if (cell != null) {
                        cell.setStyleId(styleId);
                    } else if (styleId != defaultStyleId) {
                        sheet.setCellStyle(cellRef[0], cellRef[1], styleId);
                    }
                }
            }
        }
        var mergeCells = directChild(root, "mergeCells");
        if (mergeCells != null) {
            for (var mergeCell : directChildren(mergeCells, "mergeCell")) {
                var range = parseRange(attr(mergeCell, "ref"));
                if (range == null) {
                    continue;
                }
                try {
                    sheet.merge(range[0], range[1], range[2], range[3]);
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
        var pane = firstDescendant(root, "pane");
        if (pane != null) {
            var xSplit = parseInt(attr(pane, "xSplit"), 0);
            var ySplit = parseInt(attr(pane, "ySplit"), 0);
            if (xSplit > 0 || ySplit > 0) {
                try {
                    sheet.setFrozenColumns(xSplit);
                    sheet.setFrozenRows(ySplit);
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
    }

    private static List<String> readSharedStrings(byte[] bytes) throws Exception {
        var result = new ArrayList<String>();
        if (bytes == null) {
            return result;
        }
        var root = parseXml(bytes).getDocumentElement();
        for (var si : directChildren(root, "si")) {
            result.add(collectText(si));
        }
        return result;
    }

    // 读取主题色并映射为 xlsx 主题索引
    private static int[] readTheme(byte[] bytes) {
        var result = DEFAULT_THEME_COLORS.clone();
        if (bytes == null) {
            return result;
        }
        try {
            var root = parseXml(bytes).getDocumentElement();
            var scheme = firstDescendant(root, "clrScheme");
            if (scheme == null) {
                return result;
            }
            var names = new String[]{"lt1", "dk1", "lt2", "dk2", "accent1", "accent2",
                "accent3", "accent4", "accent5", "accent6", "hlink", "folHlink"};
            for (var i = 0; i < names.length; i++) {
                var entry = directChild(scheme, names[i]);
                if (entry == null) {
                    continue;
                }
                var color = firstDescendant(entry, "srgbClr");
                if (color == null) {
                    color = firstDescendant(entry, "sysClr");
                }
                if (color == null) {
                    continue;
                }
                var value = color.getNodeName().contains("sysClr") ? attr(color, "lastClr") : attr(color, "val");
                if (value != null) {
                    result[i] = parseHexColor(value, result[i]);
                }
            }
        } catch (Exception ignored) {
        }
        return result;
    }

    private static Map<String, Relation> readRelationships(byte[] bytes) throws Exception {
        var result = new HashMap<String, Relation>();
        if (bytes == null) {
            return result;
        }
        var root = parseXml(bytes).getDocumentElement();
        for (var element : directChildren(root, "Relationship")) {
            result.put(attr(element, "Id"), new Relation(attr(element, "Target"), attr(element, "Type")));
        }
        return result;
    }

    private static Map<String, byte[]> unzip(InputStream input) throws Exception {
        var files = new HashMap<String, byte[]>();
        try (var zip = new ZipInputStream(input)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (entry.isDirectory()) {
                    continue;
                }
                var output = new ByteArrayOutputStream();
                var buffer = new byte[8192];
                int length;
                while ((length = zip.read(buffer)) != -1) {
                    output.write(buffer, 0, length);
                }
                files.put(entry.getName(), output.toByteArray());
            }
        }
        return files;
    }

    private static Document parseXml(byte[] bytes) throws Exception {
        var factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        try {
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        } catch (Exception ignored) {
        }
        return factory.newDocumentBuilder().parse(new ByteArrayInputStream(bytes));
    }

    private static Element directChild(Element parent, String name) {
        if (parent == null) {
            return null;
        }
        for (Node node = parent.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node instanceof Element element && nameMatches(element, name)) {
                return element;
            }
        }
        return null;
    }

    private static List<Element> directChildren(Element parent, String name) {
        var result = new ArrayList<Element>();
        if (parent == null) {
            return result;
        }
        for (Node node = parent.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node instanceof Element element && nameMatches(element, name)) {
                result.add(element);
            }
        }
        return result;
    }

    private static boolean nameMatches(Element element, String name) {
        return name.equals(element.getNodeName()) || name.equals(element.getLocalName());
    }

    private static Element firstDescendant(Element root, String name) {
        var list = root.getElementsByTagNameNS("*", name);
        if (list.getLength() > 0) {
            return (Element) list.item(0);
        }
        list = root.getElementsByTagName(name);
        return list.getLength() > 0 ? (Element) list.item(0) : null;
    }

    private static String collectText(Element parent) {
        var list = parent.getElementsByTagNameNS("*", "t");
        if (list.getLength() == 0) {
            list = parent.getElementsByTagName("t");
        }
        var builder = new StringBuilder();
        for (var i = 0; i < list.getLength(); i++) {
            builder.append(list.item(i).getTextContent());
        }
        return builder.toString();
    }

    private static String resolvePath(String baseFile, String target) {
        if (target == null) {
            return null;
        }
        String path;
        if (target.startsWith("/")) {
            path = target.substring(1);
        } else {
            var slash = baseFile.lastIndexOf('/');
            path = (slash >= 0 ? baseFile.substring(0, slash + 1) : "") + target;
        }
        var parts = new ArrayList<String>();
        for (var part : path.split("/")) {
            if (part.isEmpty() || ".".equals(part)) {
                continue;
            }
            if ("..".equals(part)) {
                if (!parts.isEmpty()) {
                    parts.remove(parts.size() - 1);
                }
            } else {
                parts.add(part);
            }
        }
        return String.join("/", parts);
    }

    private static int[] parseCellRef(String ref) {
        var text = ref.replace("$", "").toUpperCase();
        var letters = new StringBuilder();
        var digits = new StringBuilder();
        var i = 0;
        while (i < text.length() && Character.isLetter(text.charAt(i))) {
            letters.append(text.charAt(i++));
        }
        while (i < text.length() && Character.isDigit(text.charAt(i))) {
            digits.append(text.charAt(i++));
        }
        if (letters.length() == 0 || digits.length() == 0) {
            return null;
        }
        var col = 0;
        for (var j = 0; j < letters.length(); j++) {
            col = col * 26 + (letters.charAt(j) - 'A' + 1);
        }
        var row = Integer.parseInt(digits.toString());
        if (row < 1 || col < 1) {
            return null;
        }
        return new int[]{row - 1, col - 1};
    }

    private static int[] parseRange(String ref) {
        if (ref == null) {
            return null;
        }
        var parts = ref.split(":");
        var first = parseCellRef(parts[0]);
        var second = parts.length > 1 ? parseCellRef(parts[1]) : first;
        if (first == null || second == null) {
            return null;
        }
        return new int[]{first[0], first[1], second[0], second[1]};
    }

    private static String attr(Element element, String name) {
        if (element == null) {
            return null;
        }
        var value = element.getAttribute(name);
        return value == null || value.isEmpty() ? null : value;
    }

    private static int parseInt(String value, int fallback) {
        if (value == null) {
            return fallback;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static float parseFloat(String value, float fallback) {
        if (value == null) {
            return fallback;
        }
        try {
            return Float.parseFloat(value);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static boolean flag(Element element) {
        if (element == null) {
            return false;
        }
        var value = attr(element, "val");
        return value == null || truthy(value);
    }

    private static boolean truthy(String value) {
        return value != null && ("1".equals(value) || "true".equalsIgnoreCase(value));
    }

    private static int readColor(Element color, int fallback, int[] themeColors, int[] indexedColors) {
        if (color == null) {
            return fallback;
        }
        var rgb = attr(color, "rgb");
        if (rgb != null) {
            return parseHexColor(rgb, fallback);
        }
        var themeIndex = attr(color, "theme");
        if (themeIndex != null) {
            var index = parseInt(themeIndex, -1);
            if (index >= 0 && index < themeColors.length) {
                var tint = parseFloat(attr(color, "tint"), 0f);
                return applyTint(themeColors[index], tint);
            }
        }
        var indexed = attr(color, "indexed");
        if (indexed != null) {
            var index = parseInt(indexed, -1);
            if (index >= 0 && index < indexedColors.length) {
                return indexedColors[index];
            }
        }
        return fallback;
    }

    private static int parseHexColor(String rgb, int fallback) {
        try {
            var raw = rgb.replace("#", "");
            var value = Long.parseLong(raw, 16);
            if (raw.length() <= 6 || (value & 0xFF000000L) == 0) {
                value |= 0xFF000000L;
            }
            return (int) value;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static int applyTint(int color, float tint) {
        if (tint == 0f) {
            return color;
        }
        var alpha = color & 0xFF000000;
        var red = (color >> 16) & 0xFF;
        var green = (color >> 8) & 0xFF;
        var blue = color & 0xFF;
        if (tint > 0) {
            red = Math.round(red + (255 - red) * tint);
            green = Math.round(green + (255 - green) * tint);
            blue = Math.round(blue + (255 - blue) * tint);
        } else {
            red = Math.round(red * (1f + tint));
            green = Math.round(green * (1f + tint));
            blue = Math.round(blue * (1f + tint));
        }
        return alpha | (red << 16) | (green << 8) | blue;
    }

}
