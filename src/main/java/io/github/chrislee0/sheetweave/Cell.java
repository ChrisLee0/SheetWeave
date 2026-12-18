package io.github.chrislee0.sheetweave;

import java.util.*;

/** Per-cell overrides for Sheet.row and Sheet.styledRow. */
public final class Cell {
    final Object value;
    final Map<String,String> attributes=new LinkedHashMap<>();
    private Cell(Object value) { this.value=value; }
    public static Cell of(Object value) { return new Cell(value); }
    /** Apply a native Excel display code without converting the value to text. */
    public Cell numberFormat(String code) {
        return attribute("-excel-number-format", code);
    }
    /** Excel date/time code, e.g. yyyy-mm-dd hh:mm:ss.000. */
    public Cell dateFormat(String code) {
        return numberFormat(code);
    }
    public Cell attribute(String name,String value) {
        if ("-excel-date-format".equals(name)) name = "-excel-number-format";
        attributes.put(Objects.requireNonNull(name),Objects.requireNonNull(value));
        return this;
    }
}
