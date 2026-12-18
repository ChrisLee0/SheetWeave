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
        return pixels(label, ColumnWidths.pixelsForCharacters(characters));
    }
    public static Header pixels(Object label, int pixels) {
        return new Header(label, ColumnWidths.rawForPixels(pixels));
    }
    public static Header raw(Object label, double width) {
        XlsxWriter.check(width > 0 && width <= 255, "Invalid raw header width");
        return new Header(label, width);
    }
}
