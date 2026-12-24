package io.github.chrislee0.sheetweave;

/** Physical rows and logical cells, including headers. */
public final class ExportStats {
    public final long rows, cells, elapsedMillis, bytes;
    public final int sheets, styles;
    public final String phase;

    ExportStats(WorkbookWriter book, String phase) {
        this.phase = phase;
        rows = book.rowCount;
        cells = book.cellCount;
        sheets = book.names.size();
        styles = book.styleCount();
        bytes = book.bytes;
        elapsedMillis = (System.nanoTime()-book.startedAt)/1000000;
    }
}
