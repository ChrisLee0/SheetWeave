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
    public Style bold(boolean value) { return set("font-weight", value ? "bold" : "normal"); }
    public Style wrap(boolean value) { return set("-excel-wrap-text", Boolean.toString(value)); }
    public Style align(String value) { return set("text-align", value); }
    public Style color(String value) { return set("color", Colors.hex(value)); }
    public Style background(String value) { return set("background-color", Colors.hex(value)); }
    public Style border(String value) { return set("border-color", Colors.hex(value)); }
    public Style format(String value) { return set(Styles.FORMAT, value); }
}
