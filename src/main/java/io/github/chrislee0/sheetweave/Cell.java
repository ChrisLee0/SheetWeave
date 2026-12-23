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
        return attribute(Styles.FORMAT, code);
    }
    /** Excel date/time code, e.g. yyyy-mm-dd hh:mm:ss.000. */
    public Cell dateFormat(String code) {
        return numberFormat(code);
    }
    /** Allow edits to this cell when the sheet is protected. */
    public Cell unlocked() { return attribute("-excel-locked","false"); }

    public Cell attribute(String name,String value) {
        attributes.put(Styles.canonicalKey(Objects.requireNonNull(name)),Objects.requireNonNull(value));
        return this;
    }
}
