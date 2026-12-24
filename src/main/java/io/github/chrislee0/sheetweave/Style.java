package io.github.chrislee0.sheetweave;

import java.util.*;

/** Immutable, composable cell defaults. */
public final class Style {
    final Map<String,String> values;
    Style(Map<String,String> values) { this.values = Collections.unmodifiableMap(values); }
    static final Style EMPTY = new Style(Collections.emptyMap());

    public static Style compose(Style... styles) {
        if (styles.length == 0) return EMPTY;
        if (styles.length == 1) return Objects.requireNonNull(styles[0]);
        Map<String,String> copy = new HashMap<>();
        for (Style style : styles) copy.putAll(style.values);
        return new Style(copy);
    }
    public Style derive(Style overlay) {
        if (overlay.values.isEmpty() || overlay == this) return this;
        if (values.isEmpty()) return overlay;
        Map<String,String> copy = new HashMap<>(values);
        copy.putAll(overlay.values);
        return new Style(copy);
    }
    public Style derive(Style... overlays) { return derive(compose(overlays)); }
    public Style set(String key, String value) {
        Map<String,String> copy = new HashMap<>(values);
        copy.put(Styles.canonicalKey(Objects.requireNonNull(key)), Objects.requireNonNull(value));
        return new Style(copy);
    }
    /** Immutable starting point for a named variant. Chaining never mutates this style. */
    public Style derive() { return this; }
    public Style bold() { return bold(true); }
    public Style italic() { return italic(true); }
    public Style italic(boolean value) { return set("font-style", value ? "italic" : "normal"); }
    public Style wrap() { return wrap(true); }
    public Style noWrap() { return wrap(false); }
    public Style left() { return align("left"); }
    public Style center() { return align("center"); }
    public Style right() { return align("right"); }
    public Style bold(boolean value) { return set("font-weight", value ? "bold" : "normal"); }
    public Style wrap(boolean value) { return set("-excel-wrap-text", Boolean.toString(value)); }
    public Style font(String family) { return set("font-family", Styles.family(family)); }
    public Style fontSize(double points) { return fontSize(Double.toString(points)); }
    public Style fontSize(String length) { return set("font-size", Styles.fontSize(length) + "pt"); }
    public Style align(String value) {
        if (!Arrays.asList("left","center","right").contains(value))
            throw new IllegalArgumentException("Invalid horizontal alignment");
        return set("text-align", value);
    }
    public Style color(String value) { return set("color", Colors.hex(value)); }
    public Style background(String value) { return set("background-color", Colors.hex(value)); }
    public Style border(String value) { return set("border-color", Colors.hex(value)); }
    public Style borderBottom(String color) { return set("border-bottom-color", Colors.hex(color)); }
    public Style borderTop(String color) { return set("border-top-color", Colors.hex(color)); }
    public Style borderLeft(String color) { return set("border-left-color", Colors.hex(color)); }
    public Style borderRight(String color) { return set("border-right-color", Colors.hex(color)); }
    public Style verticalCenter() { return set("vertical-align","middle"); }
    public Style top() { return set("vertical-align","top"); }
    public Style bottom() { return set("vertical-align","bottom"); }
    public Style indent(int count) {
        if (count < 0 || count > 250) throw new IllegalArgumentException("Invalid indent");
        return set("indent",Integer.toString(count));
    }
    public Style date() { return format("yyyy-mm-dd"); }
    public Style dateTime() { return format("yyyy-mm-dd hh:mm:ss"); }
    public Style percent() { return percent(2); }
    public Style percent(int places) { return format("0"+fraction(places)+"%"); }
    public Style decimal() { return decimal(2); }
    public Style decimal(int places) { return format("#,##0"+fraction(places)); }
    private static String fraction(int places) {
        if (places < 0 || places > 30) throw new IllegalArgumentException("Invalid decimal places");
        return places == 0 ? "" : "." + String.join("",Collections.nCopies(places,"0"));
    }
    public Style format(String value) { return set(Styles.FORMAT, value); }
}
