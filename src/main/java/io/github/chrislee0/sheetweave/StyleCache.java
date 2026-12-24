package io.github.chrislee0.sheetweave;

import java.util.*;
import io.github.chrislee0.sheetweave.SheetData.Prepared;

/** Identity lookups, bounded by a second-chance queue. No key allocation on a hit. */
final class StyleCache {
    private static final int LIMIT = 2048;
    private static final class Entry {
        final Prepared base, result;
        final Style layer;
        boolean used;
        Entry(Prepared base, Style layer, Prepared result) {
            this.base=base;
            this.layer=layer;
            this.result=result;
        }
    }
    private final IdentityHashMap<Prepared,IdentityHashMap<Style,Entry>> layers = new IdentityHashMap<>();
    private final ArrayDeque<Entry> clock=new ArrayDeque<>();
    private final ExportMetrics metrics;

    StyleCache(ExportMetrics metrics) { this.metrics=metrics; }

    private void evict() {
        Entry entry=clock.removeFirst();
        while (entry.used) {
            entry.used=false;
            clock.addLast(entry);
            entry=clock.removeFirst();
        }
        IdentityHashMap<Style,Entry> group=layers.get(entry.base);
        group.remove(entry.layer);
        if (group.isEmpty()) layers.remove(entry.base);
    }

    Prepared overlay(Prepared base, Style layer) {
        if (layer==null || layer.values.isEmpty()) return base;
        IdentityHashMap<Style,Entry> group=layers.get(base);
        Entry entry=group==null ? null : group.get(layer);
        if (entry!=null) {
            if (metrics!=null) metrics.hits++;
            entry.used=true;
            return entry.result;
        }
        if (metrics!=null) metrics.misses++;
        Map<String,String> values=layer.values;
        if (!base.base.isEmpty()) {
            values=new HashMap<>(base.base);
            values.putAll(layer.values);
        }
        if (clock.size()==LIMIT) evict();
        entry=new Entry(base,layer,new Prepared(values));
        layers.computeIfAbsent(base,k -> new IdentityHashMap<>(4)).put(layer,entry);
        clock.addLast(entry);
        return entry.result;
    }
}
