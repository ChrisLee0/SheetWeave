package io.github.chrislee0.sheetweave;

import java.util.function.*;

/** Typed settings for the detail rows repeated across physical sheets. */
public final class PagedSheet<T> extends SheetSpec {
    private final Details<T> layout;

    PagedSheet(String name, Details<T> layout, Iterable<T> rows, int limit) {
        super(name,(book,setup) -> book.details(name,layout,rows,limit,setup));
        this.layout=layout;
    }
    public PagedSheet<T> rowStyleWhen(Predicate<? super T> condition, Style... styles) {
        layout.rowStyleWhen(condition,styles);
        return this;
    }
    public PagedSheet<T> rowStyleBy(Function<? super T,Style> select) {
        layout.rowStyleBy(select);
        return this;
    }
    public PagedSheet<T> striped() { return striped("#E6F3FF","white"); }
    public PagedSheet<T> striped(String odd,String even) {
        layout.backgrounds(odd,even);
        return this;
    }
}
