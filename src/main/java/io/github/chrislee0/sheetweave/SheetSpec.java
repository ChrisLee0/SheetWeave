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
    public SheetSpec freeze(int cols, int rows) { return configure(s -> s.freeze(cols,rows)); }
    public SheetSpec filter(int row) { return configure(s -> s.autoFilter(row)); }
    public SheetSpec active() { return configure(Sheet::active); }
    public SheetSpec visibility(Sheet.Visibility value) { return configure(s -> s.visibility(value)); }
    public SheetSpec defaultHeight(int points) { return configure(s -> s.defaultHeight(points)); }
    public SheetSpec width(String id, double chars) {
        double raw = ColumnWidths.rawForCharacters(chars);
        return configure(s -> s.byId.put(Objects.requireNonNull(id), raw));
    }
    public SheetSpec widths(int first, int last, double chars) {
        double raw = ColumnWidths.rawForCharacters(chars);
        if (first < 1 || first > last || last > TableLayout.MAX_COLUMNS)
            throw new IllegalArgumentException("Invalid column range");
        return configure(s -> {
            for (int i = first; i <= last; i++) s.explicitWidth(i,raw);
        });
    }
}
