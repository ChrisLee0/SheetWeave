package io.github.chrislee0.sheetweave;

import java.util.*;

/** Immutable, composable cell defaults. */
public final class Style {
    final Map<String,String> values;
    Style(Map<String,String> values) { this.values = Collections.unmodifiableMap(values); }
    public Style derive(Style overlay) {
        Map<String,String> copy = new HashMap<>(values);
        copy.putAll(overlay.values);
        return new Style(copy);
    }
    public Style set(String key, String value) {
        return derive(new Style(Collections.singletonMap(Styles.canonicalKey(Objects.requireNonNull(key)),
            Objects.requireNonNull(value))));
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
    public Style format(String value) { return set(Styles.FORMAT, value); }
}
