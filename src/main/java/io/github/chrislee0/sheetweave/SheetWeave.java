package io.github.chrislee0.sheetweave;

import java.util.*;
import java.util.function.*;

/** Java component factories. Only the sheet definitions are retained for a write. */
public final class SheetWeave {
    public enum Mode { MEMORY, STREAMING, TEMP_FILE }
    private SheetWeave() {}

    public static WorkbookExport workbook(WorkbookExport.Report report) { return new WorkbookExport(report); }

    public static WorkbookExport workbook(SheetSpec... sheets) {
        SheetSpec[] copy = sheets.clone();
        return workbook(book -> {
            for (SheetSpec s : copy) s.render(book);
        });
    }

    public static SheetSpec sheet(String name, RowBlock... children) {
        RowBlock body = fragment(children);
        return new SheetSpec(name, (book, setup) -> {
            Sheet sheet = book.sheet(name);
            setup.accept(sheet);
            sheet.blocks(body);
        });
    }

    @SafeVarargs public static <T> SheetSpec pagedSheet(String name, int limit, Iterable<T> rows, Field<T>... fields) {
        Details<T> layout = layout(fields);
        return new SheetSpec(name, (book, setup) -> book.details(name, layout, rows, limit, setup));
    }

    public static Cell cell(Object value) { return Cell.of(value); }
    public static Style style() { return new Style(Collections.emptyMap()); }
    public static RowBlock row(Object... cells) { return RowBlock.row(cells); }
    public static RowBlock fragment(RowBlock... blocks) { return RowBlock.stack(blocks); }
    public static RowBlock table(RowBlock... rows) {
        return RowBlock.table(rows);
    }
    public static RowBlock when(boolean show, Supplier<RowBlock> body) {
        return show ? Objects.requireNonNull(body.get()) : fragment();
    }
    public static <T> RowBlock each(Iterable<T> source, Function<? super T,RowBlock> map) {
        return RowBlock.each(source, map);
    }
    public static <T> Field<T> field(String title, Function<T,?> getter) {
        return new Field<>(title, getter);
    }
    private static <T> Details<T> layout(Field<T>[] fields) {
        Details<T> layout = Details.create();
        for (Field<T> f : fields) layout.add(f);
        return layout;
    }
    @SafeVarargs public static <T> RowBlock dataTable(Iterable<T> source, Field<T>... fields) {
        return layout(fields).rows(source);
    }
    @SafeVarargs public static <T> RowBlock dataTable(Iterator<T> source, Field<T>... fields) {
        Iterable<T> once = new Iterable<T>() {
            boolean opened;
            public synchronized Iterator<T> iterator() {
                if (opened) throw new IllegalStateException("Iterator already consumed");
                opened = true;
                return source;
            }
        };
        return dataTable(once, fields);
    }
}
