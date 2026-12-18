package io.github.chrislee0.sheetweave;

import java.util.Arrays;
import static io.github.chrislee0.sheetweave.SheetWeaveException.check;

/** One placement algorithm for header width discovery and actual rows. End indices are exclusive. */
final class TableLayout {
    static final int MAX_COLUMNS = 16384;
    static final int MAX_ROWS = 1048576;
    private final int[] reservedUntil = new int[MAX_COLUMNS];
    private int row, column, end;

    void reset(int firstRow) {
        Arrays.fill(reservedUntil, 0);
        end = firstRow;
    }

    void beginRow(int index) {
        check(index < MAX_ROWS, "Excel row limit exceeded");
        row = index;
        column = 0;
    }

    int place(TemplateCell cell) {
        while (column < MAX_COLUMNS && reservedUntil[column] > row) column++;
        int start = column;
        int right = start + cell.columns;
        int bottom = row + cell.rows;
        check(right <= MAX_COLUMNS && bottom <= MAX_ROWS, "Cell exceeds Excel limits");
        check((long) cell.rows * cell.columns <= 1000000, "Merged area exceeds safety limit of 1000000 cells");
        while (column < right) {
            check(reservedUntil[column] <= row, "Overlapping rowspan/colspan");
            reservedUntil[column++] = bottom;
        }
        end = Math.max(end, bottom);
        return start;
    }

    int end() { return end; }
}
