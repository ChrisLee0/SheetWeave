package io.github.chrislee0.sheetweave;

/** Physical rows and logical cells, including headers. */
public final class ExportStats {
    public final long rows, cells, elapsedMillis, bytes;
    public final int sheets, styles;
    /** Workbook registry counts, including built-ins. Formats count custom formats only. */
    public final int fonts, fills, borders, numberFormats;
    public final String phase;

    ExportStats(WorkbookWriter book, String phase) {
        this.phase = phase;
        rows = book.rowCount;
        cells = book.cellCount;
        sheets = book.names.size();
        styles = book.styles.records.size();
        fonts = book.styles.fonts.size();
        fills = book.styles.fills.size();
        borders = book.styles.borders.size();
        numberFormats = book.styles.formats.size();
        bytes = book.bytes;
        elapsedMillis = (System.nanoTime()-book.startedAt)/1000000;
    }
}
