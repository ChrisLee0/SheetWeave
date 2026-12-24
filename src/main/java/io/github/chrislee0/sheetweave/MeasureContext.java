package io.github.chrislee0.sheetweave;

/** Immutable grid information. Columns are one-based. Text widths are estimates. */
public final class MeasureContext {
    public final int firstColumn, availableColumns;

    MeasureContext(int firstColumn, int availableColumns) {
        this.firstColumn=firstColumn;
        this.availableColumns=availableColumns;
    }

    public double rawWidth(String length) { return ColumnWidths.parse(length); }
    public int displayWidth(CharSequence text) { return Details.display(text); }
    public boolean fits(int columns) { return columns > 0 && columns <= availableColumns; }
}
