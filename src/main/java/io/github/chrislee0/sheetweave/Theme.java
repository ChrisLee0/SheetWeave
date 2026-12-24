package io.github.chrislee0.sheetweave;

import java.util.*;

/** Immutable workbook defaults and named styles. Safe to share across exports. */
public final class Theme {
    private static final Theme EMPTY = new Theme(Style.EMPTY, Style.EMPTY, Style.EMPTY, Collections.emptyMap());
    final Style body, header, row;
    private final Map<String,Style> roles;

    private Theme(Style body, Style header, Style row, Map<String,Style> roles) {
        this.body=body;
        this.header=header;
        this.row=row;
        this.roles=roles;
    }

    public static Theme theme() { return EMPTY; }
    public Theme body(Style... styles) { return new Theme(body.derive(styles),header,row,roles); }
    public Theme header(Style... styles) { return new Theme(body,header.derive(styles),row,roles); }
    public Theme row(Style... styles) { return new Theme(body,header,row.derive(styles),roles); }

    static String name(String role) {
        String key = Objects.requireNonNull(role).trim();
        if (key.isEmpty()) throw new IllegalArgumentException("Empty theme role");
        return key;
    }

    public Theme role(String role, Style... layers) {
        Map<String,Style> copy = new HashMap<>(roles);
        copy.merge(name(role),Style.compose(layers),Style::derive);
        return new Theme(body,header,row,copy);
    }

    public Style style(String role) {
        Style style = roles.get(name(role));
        if (style == null) throw new SheetWeaveException("Unknown theme role " + role);
        return style;
    }

    public Theme derive(Theme overrides) {
        if (overrides == EMPTY) return this;
        if (this == EMPTY) return overrides;
        Map<String,Style> copy = new HashMap<>(roles);
        overrides.roles.forEach((key,style) -> copy.merge(key,style,Style::derive));
        return new Theme(body.derive(overrides.body),header.derive(overrides.header),
            row.derive(overrides.row),copy);
    }
}
