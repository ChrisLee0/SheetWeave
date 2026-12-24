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
    // Keep infrequently used metadata off ordinary inline cells.
    private static final class Metadata { String role, target; }
    private Metadata metadata;
    String target() { return metadata==null ? null : metadata.target; }
    public Cell role(String name) {
        if (metadata==null) metadata=new Metadata();
        metadata.role=Theme.name(name);
        return this;
    }
    private Style first;
    private Style[] more;
    private int count;
    public Cell style(Style style) {
        Objects.requireNonNull(style);
        if (first == null) first = style;
        else {
            if (more == null) more = new Style[2];
            if (count == more.length) more = Arrays.copyOf(more,count * 2);
            more[count++] = style;
        }
        return this;
    }
    public Cell style(Style... layers) {
        for (Style layer : layers) style(layer);
        return this;
    }

    SheetData.Prepared apply(SheetData.Prepared base, StyleCache cache, Theme theme) {
        if (metadata!=null && metadata.role!=null) base = cache.overlay(base,theme.style(metadata.role));
        if (first != null) base = cache.overlay(base,first);
        for (int i=0;i<count;i++) base = cache.overlay(base,more[i]);
        return base;
    }
    Map<String,String> merge(Map<String,String> base, Theme theme) {
        if (metadata!=null && metadata.role!=null) base = new Style(base).derive(theme.style(metadata.role)).values;
        if (first == null) return base;
        if (base.isEmpty() && count == 0) return first.values;
        Map<String,String> result = new HashMap<>(base);
        result.putAll(first.values);
        for (int i=0;i<count;i++) result.putAll(more[i].values);
        return result;
    }
    private Cell(Object value) { this.value=value; }
    private Cell(Object value,String target) {
        this(value);
        metadata=new Metadata();
        metadata.target=target;
    }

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
        return style(Style.EMPTY.set(name,value));
    }
}
