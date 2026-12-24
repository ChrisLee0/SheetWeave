package io.github.chrislee0.sheetweave;

/** A column label (optionally styled with Cell) and its optional width. */
public final class Header {
    final Object label;
    final double raw;
    private Header(Object label, double raw) {
        this.label = label;
        this.raw = raw;
    }
    public static Header of(Object label) { return new Header(label, 0); }
    public static Header of(Object label, double characters) {
        return new Header(label, ColumnWidths.rawForCharacters(characters));
    }
    public static Header of(Object label, String width) {
        return new Header(label, ColumnWidths.parse(width));
    }
    public static Header pixels(Object label, int pixels) {
        return new Header(label, ColumnWidths.rawForPixels(pixels));
    }
    public static Header raw(Object label, double width) {
        return new Header(label, ColumnWidths.raw(width));
    }
}
