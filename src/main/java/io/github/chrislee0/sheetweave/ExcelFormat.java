package io.github.chrislee0.sheetweave;

import java.io.OutputStream;
import java.nio.file.Path;

/** Output encoding is independent of how the finished bytes are delivered. */
public enum ExcelFormat {
    XLSX("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
    XLSB("xlsb", "application/vnd.ms-excel.sheet.binary.macroEnabled.12");

    private final String extension, contentType;

    ExcelFormat(String extension, String contentType) {
        this.extension = extension;
        this.contentType = contentType;
    }

    public String extension() { return extension; }
    public String contentType() { return contentType; }

    public WorkbookWriter writer(OutputStream output) {
        return writer(output, SheetWeave.Mode.STREAMING, null);
    }

    WorkbookWriter writer(OutputStream output, SheetWeave.Mode mode, Path directory) {
        return this == XLSB ? new XlsbWriter(output, mode, directory) : new XlsxWriter(output);
    }
}
