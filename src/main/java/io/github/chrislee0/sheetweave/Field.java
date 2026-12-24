package io.github.chrislee0.sheetweave;

import java.util.*;
import java.util.function.*;

public final class Field<T> extends FieldSpec<T> {
    private final List<Function<? super T,Style>> rules = new ArrayList<>();

    @Override void addTo(Details<T> layout) { layout.add(this,null); }
    List<Function<? super T,Style>> rules() { return new ArrayList<>(rules); }

    /** A null result leaves the previous layers unchanged. Reuse immutable styles. */
    public Field<T> styleBy(Function<? super T,Style> select) {
        rules.add(Objects.requireNonNull(select));
        return this;
    }
    public Field<T> styleWhen(Predicate<? super T> test, Style... layers) {
        Objects.requireNonNull(test);
        Style overlay = Style.compose(layers);
        return styleBy(record -> test.test(record) ? overlay : null);
    }
    public Field<T> headerStyle(Style... styles) { return headerStyle(Style.compose(styles)); }
    public Field<T> style(Style... styles) { return style(Style.compose(styles)); }
    public Field<T> left() { return align("left"); }
    public Field<T> bold() { return bold(true); }
    public Field<T> wrap() { return wrap(true); }
    public Field<T> noWrap() { return wrap(false); }
    public Field<T> italic() { return italic(true); }
    public Field<T> italic(boolean value) { style = style.italic(value); return this; }
    public Field<T> date() { style = style.date(); return this; }
    public Field<T> dateTime() { style = style.dateTime(); return this; }
    public Field<T> percent() { return percent(2); }
    public Field<T> percent(int places) { style = style.percent(places); return this; }
    public Field<T> decimal() { return decimal(2); }
    public Field<T> decimal(int places) { style = style.decimal(places); return this; }

    final String title;
    final Function<T,?> getter;
    String id;
    String role;
    Boolean hidden;
    public Field<T> role(String name) { role = Theme.name(name); return this; }
    public Field<T> hidden() { return hidden(true); }
    public Field<T> hidden(boolean value) { hidden = value; return this; }
    public Field<T> visible() { return hidden(false); }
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
        new ColumnWidths.Sample(rows,min,max);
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
