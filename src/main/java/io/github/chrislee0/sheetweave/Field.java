package io.github.chrislee0.sheetweave;

import java.util.*;
import java.util.function.Function;

public final class Field<T> {
    final String title;
    final Function<T,?> getter;
    String id;
    double width, min, max;
    int sample;
    Style headerStyle = SheetWeave.style();
    Style style = SheetWeave.style();
    Dropdown dropdown;

    Field(String title, Function<T,?> getter) {
        this.title = Objects.requireNonNull(title);
        this.getter = Objects.requireNonNull(getter);
    }
    public Field<T> id(String id) {
        if (id.trim().isEmpty()) throw new IllegalArgumentException("Empty field ID");
        this.id = id;
        return this;
    }
    public Field<T> width(double chars) {
        return rawWidth(ColumnWidths.rawForCharacters(chars));
    }
    public Field<T> width(String value) { return rawWidth(ColumnWidths.parse(value)); }
    private Field<T> rawWidth(double value) {
        width = value;
        sample = 0;
        return this;
    }
    public Field<T> autoWidth(int rows, double min, double max) {
        ColumnWidths.rawForCharacters(max);
        if (rows < 1 || rows > 10000 || !(min > 0 && min <= max))
            throw new IllegalArgumentException("Invalid width sample or bounds");
        this.sample = rows;
        this.min = min;
        this.max = max;
        width = 0;
        return this;
    }
    public Field<T> headerStyle(Style overrides) {
        headerStyle = headerStyle.derive(overrides);
        return this;
    }
    public Field<T> style(Style overrides) { style = style.derive(overrides); return this; }
    public Field<T> align(String alignment) { style = style.align(alignment); return this; }
    public Field<T> right() { return align("right"); }
    public Field<T> center() { return align("center"); }
    public Field<T> format(String format) { style = style.format(format); return this; }
    public Field<T> wrap(boolean wrap) { style = style.wrap(wrap); return this; }
    public Field<T> bold(boolean bold) { style = style.bold(bold); return this; }
    public Field<T> dropdown(Dropdown rule) { dropdown = Objects.requireNonNull(rule); return this; }
}
