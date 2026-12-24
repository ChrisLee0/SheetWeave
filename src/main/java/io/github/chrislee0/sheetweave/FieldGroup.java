package io.github.chrislee0.sheetweave;

import java.util.*;

/** Column defaults. They never mutate the individual field builders. */
public final class FieldGroup<T> extends FieldSpec<T> {
    private final List<Field<T>> fields = new ArrayList<>();
    Style body = Style.EMPTY, header = Style.EMPTY;
    String role;
    Boolean hidden;
    public FieldGroup<T> role(String name) { role = Theme.name(name); return this; }
    public FieldGroup<T> hidden() { return hidden(true); }
    public FieldGroup<T> hidden(boolean value) { hidden = value; return this; }
    public FieldGroup<T> visible() { return hidden(false); }
    double width;

    FieldGroup() {}
    void add(Field<T> field) {
        SheetWeaveException.check(fields.size()<TableLayout.MAX_COLUMNS,"Too many fields");
        fields.add(Objects.requireNonNull(field));
    }
    @Override void addTo(Details<T> layout) {
        for (Field<T> field : fields) layout.add(field,this);
    }
    public FieldGroup<T> width(double chars) { width = ColumnWidths.rawForCharacters(chars); return this; }
    public FieldGroup<T> width(String length) { width = ColumnWidths.parse(length); return this; }
    public FieldGroup<T> style(Style... styles) { body = body.derive(styles); return this; }
    public FieldGroup<T> headerStyle(Style... styles) { header = header.derive(styles); return this; }
}
