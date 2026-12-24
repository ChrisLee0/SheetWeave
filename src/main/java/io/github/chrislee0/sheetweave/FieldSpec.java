package io.github.chrislee0.sheetweave;

/** A single field or a group of fields in a typed table. */
public abstract class FieldSpec<T> {
    FieldSpec() {}
    abstract void addTo(Details<T> layout);
}
