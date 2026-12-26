package com.ahheng.latt2d.demo.grid.excel;

import java.io.InputStream;
import java.io.OutputStream;

// xlsx 读写入口
public class ExcelXlsx {

    public final static String MIME = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    public static ExcelWorkbook read(InputStream input, ExcelCellStyle fallbackStyle) throws Exception {
        return ExcelXlsxReader.read(input, fallbackStyle);
    }

    public static void write(ExcelWorkbook workbook, OutputStream output) throws Exception {
        ExcelXlsxWriter.write(workbook, output);
    }

}
