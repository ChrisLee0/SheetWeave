package io.github.chrislee0.sheetweave;

import java.util.*;
import java.util.function.Consumer;
import static io.github.chrislee0.sheetweave.SheetWeaveException.check;

/** Expose a bounded view of a single iterator to the regular detail cursor. */
final class DetailPages<T> implements Iterator<T> {
    private final Iterable<? extends T> rows;
    private final int limit;
    private Iterator<? extends T> source;
    private int count;

    DetailPages(Iterable<? extends T> rows, int limit) {
        check(limit > 0 && limit < TableLayout.MAX_ROWS, "Reserve one row per sheet for the header");
        this.rows = Objects.requireNonNull(rows);
        this.limit = limit;
    }

    long write(WorkbookWriter book, String name, Details<T> layout, Consumer<Sheet> setup) {
        Objects.requireNonNull(setup);
        RowBlock block = layout.rows(() -> this);
        long total = 0;
        int page = 1;
        do {
            Sheet sheet = book.sheet(pageName(name, page++));
            sheet.logicalName = name;
            sheet.page = page-1;
            setup.accept(sheet);
            sheet.requireEmpty();
            count = 0;
            sheet.pageBlocks(block);
            total += count;
        } while (count == limit && source.hasNext());
        return total;
    }

    @Override public boolean hasNext() {
        if (source == null) source = Objects.requireNonNull(rows.iterator());
        return count < limit && source.hasNext();
    }

    @Override public T next() {
        if (count == limit) throw new NoSuchElementException();
        T item = source.next();
        count++;
        return item;
    }

    private static String pageName(String name, int page) {
        if (page == 1) return name;
        String suffix = " " + page;
        int end = Math.min(name.length(), 31 - suffix.length());
        if (Character.isHighSurrogate(name.charAt(end-1))) end--;
        return name.substring(0, end) + suffix;
    }
}
