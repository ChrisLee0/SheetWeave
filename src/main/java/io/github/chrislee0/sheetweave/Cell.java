package io.github.chrislee0.sheetweave;

import java.util.*;

/** Per-cell overrides for Sheet.row and Sheet.styledRow. */
public final class Cell {
    final Object value;
    final Map<String,String> attributes=new LinkedHashMap<>();
    private Cell(Object value) { this.value=value; }
    public static Cell of(Object value) { return new Cell(value); }
    public Cell attribute(String name,String value) {
        attributes.put(Objects.requireNonNull(name),Objects.requireNonNull(value));
        return this;
    }
}
