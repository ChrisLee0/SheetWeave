package io.github.chrislee0.sheetweave;

import java.util.*;
import io.github.chrislee0.sheetweave.SheetData.Prepared;

/** Sheet-local cache. Only immutable style references and resolved column plans are keys. */
final class StyleCache {
    private static final int LIMIT = 2048;
    private final IdentityHashMap<Prepared,IdentityHashMap<Style,Prepared>> layers = new IdentityHashMap<>();
    private int size;
    private final ExportMetrics metrics;

    StyleCache(ExportMetrics metrics) { this.metrics=metrics; }

    Prepared overlay(Prepared base, Style layer) {
        if (layer == null || layer.values.isEmpty()) return base;
        IdentityHashMap<Style,Prepared> choices = layers.get(base);
        Prepared result = choices == null ? null : choices.get(layer);
        if (result != null) {
            if (metrics!=null) metrics.hits++;
            return result;
        }
        if (metrics!=null) metrics.misses++;
        Map<String,String> values = layer.values;
        if (!base.base.isEmpty()) {
            values = new HashMap<>(base.base);
            values.putAll(layer.values);
        }
        result = new Prepared(values);
        if (size == LIMIT) {
            layers.clear();
            choices = null;
            size = 0;
        }
        if (choices == null) {
            choices = new IdentityHashMap<>(4);
            layers.put(base,choices);
        }
        choices.put(layer,result);
        size++;
        return result;
    }
}
