package com.ahheng.latt2d.demo.grid.excel;

// 样式面板的可选值循环
final class ExcelStyleOptions {

    private final static float[] TEXT_SIZES = {12f, 14f, 18f, 24f};
    private final static String[] FONT_FAMILIES = {"sans-serif", "serif", "monospace"};
    private final static String[] FONT_LABELS = {"无衬线", "衬线", "等宽"};
    final static String[] NUMBER_FORMATS = {"General", "0", "0.00", "0%"};
    final static String[] NUMBER_LABELS = {"常规", "整数", "两位小数", "百分比"};

    static String sizeLabel(float size) {
        return String.valueOf(Math.round(size));
    }

    static float nextTextSize(float current) {
        for (var size : TEXT_SIZES) {
            if (size > current + 0.01f) {
                return size;
            }
        }
        return TEXT_SIZES[0];
    }

    static String fontLabel(String family) {
        return styleStringLabel(FONT_FAMILIES, FONT_LABELS, family);
    }

    static String nextFont(String family) {
        return FONT_FAMILIES[nextStyleStringIndex(FONT_FAMILIES, family)];
    }

    static String numberLabel(String format) {
        return styleStringLabel(NUMBER_FORMATS, NUMBER_LABELS, format);
    }

    static int nextNumberFormatIndex(String format) {
        return nextStyleStringIndex(NUMBER_FORMATS, format);
    }

    static String horizontalLabel(ExcelCellStyle.Horizontal horizontal) {
        return switch (horizontal) {
            case LEFT -> "左";
            case CENTER -> "中";
            case RIGHT -> "右";
        };
    }

    static ExcelCellStyle.Horizontal nextHorizontal(ExcelCellStyle.Horizontal horizontal) {
        return switch (horizontal) {
            case LEFT -> ExcelCellStyle.Horizontal.CENTER;
            case CENTER -> ExcelCellStyle.Horizontal.RIGHT;
            case RIGHT -> ExcelCellStyle.Horizontal.LEFT;
        };
    }

    static String verticalLabel(ExcelCellStyle.Vertical vertical) {
        return switch (vertical) {
            case TOP -> "上";
            case MIDDLE -> "中";
            case BOTTOM -> "下";
        };
    }

    static ExcelCellStyle.Vertical nextVertical(ExcelCellStyle.Vertical vertical) {
        return switch (vertical) {
            case TOP -> ExcelCellStyle.Vertical.MIDDLE;
            case MIDDLE -> ExcelCellStyle.Vertical.BOTTOM;
            case BOTTOM -> ExcelCellStyle.Vertical.TOP;
        };
    }

    static String colorLabel(int[] colors, String[] labels, int color) {
        for (var i = 0; i < colors.length; i++) {
            if (colors[i] == color) {
                return labels[i];
            }
        }
        return "自定义";
    }

    static int nextColorIndex(int[] colors, int color) {
        for (var i = 0; i < colors.length; i++) {
            if (colors[i] == color) {
                return (i + 1) % colors.length;
            }
        }
        return 0;
    }

    private static String styleStringLabel(String[] values, String[] labels, String value) {
        for (var i = 0; i < values.length; i++) {
            if (values[i].equals(value)) {
                return labels[i];
            }
        }
        return "自定义";
    }

    private static int nextStyleStringIndex(String[] values, String value) {
        for (var i = 0; i < values.length; i++) {
            if (values[i].equals(value)) {
                return (i + 1) % values.length;
            }
        }
        return 0;
    }

}
