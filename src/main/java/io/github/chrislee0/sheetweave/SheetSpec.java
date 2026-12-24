package io.github.chrislee0.sheetweave;

import java.util.*;
import java.util.function.*;

/** View settings are applied before width resolution and source iteration. */
public class SheetSpec {
    private final BiConsumer<WorkbookWriter,Consumer<Sheet>> render;
    private final SheetSpec root;
    private final List<Consumer<Sheet>> setup;
    SheetSpec(SheetSpec owner) {
        root=owner.root;
        setup=root.setup;
        render=root.render;
    }
    SheetSpec(String name, BiConsumer<WorkbookWriter,Consumer<Sheet>> render) {
        WorkbookWriter.validateSheetName(name);
        this.render = render;
        root=this;
        setup=new ArrayList<>();
    }
    void render(WorkbookWriter book) {
        render.accept(book,s -> {
            for (Consumer<Sheet> action:setup) action.accept(s);
        });
    }
    public SheetSpec configure(Consumer<Sheet> action) {
        setup.add(Objects.requireNonNull(action));
        return this;
    }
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
    public ColumnSelection columns(int first,int last) {
        if (first<1 || first>last || last>TableLayout.MAX_COLUMNS)
            throw new IllegalArgumentException("Invalid column range");
        return new ColumnSelection(root,first,last,null);
    }
    public ColumnSelection columns(String... ids) {
        if (ids.length==0) throw new IllegalArgumentException("Missing field ID");
        for (String id:ids) if (id.trim().isEmpty()) throw new IllegalArgumentException("Empty field ID");
        return new ColumnSelection(root,0,0,ids.clone());
    }
    public SheetSpec freezeHeader() { return freezeHeader(0); }
    public SheetSpec freezeHeader(int columns) { return configure(s -> s.freezeHeader(columns)); }
    public SheetSpec autoFilter() { return configure(Sheet::filterDetails); }
    public SheetSpec autoHeight() { return configure(Sheet::autoHeight); }
    public SheetSpec zoom(int percent) { return configure(s -> s.zoom(percent)); }
    public SheetSpec focus(String address) { return configure(s -> s.focus(address)); }
    public SheetSpec tabColor(String color) { return configure(s -> s.tabColor(color)); }
    public SheetSpec groupColumns(int first,int last) { return groupColumns(first,last,false); }
    public SheetSpec groupColumns(int first,int last,boolean collapsed) {
        return configure(s -> s.groupColumns(first,last,collapsed));
    }
    public SheetSpec groupRows(int first,int last) { return groupRows(first,last,false); }
    public SheetSpec groupRows(int first,int last,boolean collapsed) {
        return configure(s -> s.groupRows(first,last,collapsed));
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
