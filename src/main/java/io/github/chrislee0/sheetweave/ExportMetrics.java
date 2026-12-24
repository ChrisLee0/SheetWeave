package io.github.chrislee0.sheetweave;

import java.util.*;

/** Single-writer measurements. No polling thread or retained row history. */
final class ExportMetrics {
    private static final class Counter {
        long nanos, peak, samples;
    }
    private final Map<String,Counter> phases = new LinkedHashMap<>();
    private Counter current;
    private long since;
    long hits, misses;

    ExportMetrics() { start("rows"); }

    void start(String phase) {
        if (current!=null) sample();
        long now = System.nanoTime();
        if (current!=null) current.nanos += now-since;
        since=now;
        current=phases.computeIfAbsent(phase,k -> new Counter());
        sample();
    }

    void sample() {
        Runtime jvm = Runtime.getRuntime();
        current.peak = Math.max(current.peak,jvm.totalMemory()-jvm.freeMemory());
        current.samples++;
    }

    Map<String,PhaseStats> snapshot() {
        sample();
        long active=System.nanoTime()-since;
        Map<String,PhaseStats> result = new LinkedHashMap<>();
        phases.forEach((name,c) -> result.put(name,new PhaseStats(
            c.nanos+(current==c ? active : 0),c.peak,c.samples)));
        return Collections.unmodifiableMap(result);
    }
}
