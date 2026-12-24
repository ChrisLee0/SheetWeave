package io.github.chrislee0.sheetweave;

import java.util.*;
import java.util.function.*;

/** View settings are applied before width resolution and source iteration. */
public final class SheetSpec {
    private final BiConsumer<WorkbookWriter,Consumer<Sheet>> render;
    private Consumer<Sheet> setup = s -> {};
    SheetSpec(String name, BiConsumer<WorkbookWriter,Consumer<Sheet>> render) {
        WorkbookWriter.validateSheetName(name);
        this.render = render;
    }
    void render(WorkbookWriter book) { render.accept(book, setup); }
    public SheetSpec configure(Consumer<Sheet> action) { setup = setup.andThen(action); return this; }
    /** Repeat before each physical sheet's content. Reserve room for these rows in the page size. */
    public SheetSpec pageHeader(RowBlock... rows) {
        RowBlock block = RowBlock.stack(rows);
        return configure(s -> s.pageHeader=block);
    }
    /** Repeat after each physical sheet's content. */
    public SheetSpec pageFooter(RowBlock... rows) {
        RowBlock block = RowBlock.stack(rows);
        return configure(s -> s.pageFooter=block);
    }
    public SheetSpec freeze(int cols, int rows) { return configure(s -> s.freeze(cols,rows)); }
    public SheetSpec filter(int row) { return configure(s -> s.autoFilter(row)); }
    public SheetSpec active() { return configure(Sheet::active); }
    public SheetSpec visibility(Sheet.Visibility value) { return configure(s -> s.visibility(value)); }
    public SheetSpec defaultHeight(int points) { return configure(s -> s.defaultHeight(points)); }
    public SheetSpec theme(Theme overrides) {
        Objects.requireNonNull(overrides);
        return configure(s -> s.theme = s.theme.derive(overrides));
    }
    public SheetSpec bodyStyle(Style... layers) {
        Style overlay = Style.compose(layers);
        return configure(s -> s.bodyStyle = s.bodyStyle.derive(overlay));
    }
    public SheetSpec headerStyle(Style... layers) {
        Style overlay = Style.compose(layers);
        return configure(s -> s.headerStyle = s.headerStyle.derive(overlay));
    }
    /** One-based physical range, inclusive. Applies to functional rows and detail body cells. */
    public SheetSpec columnStyle(int first, int last, Style... layers) {
        if (first < 1 || first > last || last > TableLayout.MAX_COLUMNS)
            throw new IllegalArgumentException("Invalid column range");
        Style overlay = Style.compose(layers);
        return configure(s -> {
            for (int i = first; i <= last; i++) s.columnStyles.merge(i,overlay,Style::derive);
        });
    }
    public SheetSpec columnStyle(String id, Style... layers) {
        return columnStyle(new String[]{id}, layers);
    }
    public SheetSpec columnStyle(String[] ids, Style... layers) {
        String[] keys = ids.clone();
        if (keys.length == 0) throw new IllegalArgumentException("Missing field ID");
        for (String key : keys) if (key.trim().isEmpty()) throw new IllegalArgumentException("Empty field ID");
        Style overlay = Style.compose(layers);
        return configure(s -> {
            for (String key : keys) s.idStyles.merge(key,overlay,Style::derive);
        });
    }
    public SheetSpec hideColumns(int first, int last) { return columnHidden(first,last,true); }
    public SheetSpec columnHidden(int first, int last, boolean hidden) {
        return configure(s -> s.hideColumns(first,last,hidden));
    }
    public SheetSpec columnHidden(String id, boolean hidden) {
        if (id.trim().isEmpty()) throw new IllegalArgumentException("Empty field ID");
        return configure(s -> s.visibilityById.put(id,hidden));
    }
    public SheetSpec width(String id, double chars) {
        return rawWidth(id, ColumnWidths.rawForCharacters(chars));
    }
    public SheetSpec width(String id, String value) {
        return rawWidth(id, ColumnWidths.parse(value));
    }
    private SheetSpec rawWidth(String id, double raw) {
        return configure(s -> s.byId.put(Objects.requireNonNull(id), raw));
    }
    public SheetSpec widths(int first, int last, double chars) {
        return rawWidth(first,last, ColumnWidths.rawForCharacters(chars));
    }
    public SheetSpec widths(int first, int last, String value) {
        return rawWidth(first,last, ColumnWidths.parse(value));
    }
    private SheetSpec rawWidth(int first, int last, double raw) {
        if (first < 1 || first > last || last > TableLayout.MAX_COLUMNS)
            throw new IllegalArgumentException("Invalid column range");
        return configure(s -> {
            for (int i = first; i <= last; i++) s.explicitWidth(i,raw);
        });
    }
}
