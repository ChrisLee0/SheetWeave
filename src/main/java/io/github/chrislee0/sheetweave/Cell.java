package io.github.chrislee0.sheetweave;

import java.util.*;

/** Per-cell overrides for Sheet.row and Sheet.styledRow. */
public final class Cell {
    final Object value;
    int rows = 1, columns = 1;
    public Cell span(int columns) { return span(columns, 1); }
    public Cell span(int columns, int rows) {
        if (columns < 1 || rows < 1 || columns > TableLayout.MAX_COLUMNS || rows > TableLayout.MAX_ROWS)
            throw new IllegalArgumentException("Invalid span");
        this.columns = columns; this.rows = rows;
        return this;
    }
    public Cell style(Style style) { attributes.putAll(style.values); return this; }
    final Map<String,String> attributes=new LinkedHashMap<>();
    final String target;
    private Cell(Object value) { this(value,null); }
    private Cell(Object value,String target) { this.value=value; this.target=target; }

    /** Only pass trusted Excel expressions. Ordinary strings are always literal. */
    public static Cell formula(String expression) { return formula(expression,null); }
    public static Cell formula(String expression,Object cached) { return of(new Formula(expression,cached)); }

    /** Default link representation, even for internal targets. Never falls back to a native link. */
    public static Cell link(String address,String label) { return formulaLink(address,label); }
    public static Cell link(String address) { return formulaLink(address); }

    /** A native, cell-wide Excel hyperlink, optionally with rich display text. */
    public static Cell nativeLink(String address) { return nativeLink(address,address); }
    public static Cell nativeLink(String address,String label) { return linkedCell(address,label); }
    public static Cell nativeLink(String address,RichText label) { return linkedCell(address,label); }
    private static Cell linkedCell(String address,Object label) {
        return new Cell(Objects.requireNonNull(label),NativeLinks.target(address)).attribute("color","#0563C1");
    }

    /** HYPERLINK with escaped text literals. No worksheet relationship is created. */
    public static Cell formulaLink(String address,String label) {
        String target=NativeLinks.target(address);
        return formula("HYPERLINK("+Formula.literal(target)+","+Formula.literal(label)+")",label)
            .attribute("color","#0563C1");
    }
    public static Cell formulaLink(String address) { return formulaLink(address,address); }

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
