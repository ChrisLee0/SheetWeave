package io.github.chrislee0.sheetweave;

import java.util.*;
import java.util.function.*;
import java.util.stream.Stream;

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
            sheet.pageBlocks(body);
        });
    }

    @SafeVarargs public static <T> SheetSpec pagedSheet(String name, int limit, Iterable<T> rows, Field<T>... fields) {
        return pagedSheet(name,limit,rows,(FieldSpec<T>[]) fields);
    }
    @SafeVarargs public static <T> SheetSpec pagedSheet(String name, int limit, Iterator<T> rows, FieldSpec<T>... fields) {
        Objects.requireNonNull(rows);
        return pagedSheet(name,limit,once(() -> rows),fields);
    }
    /** The caller closes the stream after write, including on failure. */
    @SafeVarargs public static <T> SheetSpec pagedSheet(String name, int limit, Stream<T> rows, FieldSpec<T>... fields) {
        return pagedSheet(name,limit,once(rows::iterator),fields);
    }
    @SafeVarargs public static <T> SheetSpec pagedSheet(String name, int limit, Iterable<T> rows, FieldSpec<T>... fields) {
        Details<T> layout = layout(fields);
        return new SheetSpec(name, (book, setup) -> book.details(name, layout, rows, limit, setup));
    }

    public static Cell cell(Object value) { return Cell.of(value); }
    public static Theme theme() { return Theme.theme(); }
    public static RowBlock component(String name, Component component) {
        Objects.requireNonNull(component);
        return new RowBlock(lane -> {
            RowBlock block = Objects.requireNonNull(component.render(new RenderContext(lane)),"Missing component result");
            return block.open(lane);
        }).named(name);
    }

    /** Omit a column without evaluating its factory or fetching any data. */
    public static <T> FieldGroup<T> whenField(boolean show, Supplier<Field<T>> factory) {
        return show ? fields(factory.get()) : fields();
    }
    public static Style style() { return Style.EMPTY; }
    public static Style compose(Style... styles) { return Style.compose(styles); }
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
    @SafeVarargs public static <T> FieldGroup<T> fields(Field<T>... columns) {
        FieldGroup<T> group = new FieldGroup<>();
        for (Field<T> column : columns) group.add(column);
        return group;
    }

    /** Expands column metadata once. No data rows are read. */
    public static <K,T> FieldGroup<T> fields(Iterable<K> keys, Function<? super K,Field<T>> factory) {
        FieldGroup<T> group = new FieldGroup<>();
        for (K key : keys) group.add(factory.apply(key));
        return group;
    }

    public static String[] ids(String... names) { return names.clone(); }

    private static <T> Details<T> layout(FieldSpec<T>[] fields) {
        Details<T> layout = Details.create();
        for (FieldSpec<T> f : fields) f.addTo(layout);
        return layout;
    }
    @SafeVarargs public static <T> RowBlock dataTable(Iterable<T> source, Field<T>... fields) {
        return layout(fields).rows(source);
    }
    @SafeVarargs public static <T> RowBlock dataTable(Iterator<T> source, Field<T>... fields) {
        return dataTable(source,(FieldSpec<T>[]) fields);
    }
    @SafeVarargs public static <T> RowBlock dataTable(Iterable<T> source, FieldSpec<T>... fields) {
        return layout(fields).rows(source);
    }
    @SafeVarargs public static <T> RowBlock dataTable(Iterator<T> source, FieldSpec<T>... fields) {
        Objects.requireNonNull(source);
        return dataTable(once(() -> source),fields);
    }
    @SafeVarargs public static <T> RowBlock dataTable(Stream<T> source, FieldSpec<T>... fields) {
        return dataTable(once(source::iterator),fields);
    }

    private static <T> Iterable<T> once(Supplier<Iterator<T>> open) {
        return new Iterable<T>() {
            boolean opened;
            public synchronized Iterator<T> iterator() {
                if (opened) throw new IllegalStateException("Iterator already consumed");
                opened = true;
                return open.get();
            }
        };
    }
}
