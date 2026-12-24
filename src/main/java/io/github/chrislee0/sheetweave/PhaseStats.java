package io.github.chrislee0.sheetweave;

/** Cumulative wall time and sampled JVM-wide heap usage for a package generation phase. */
public final class PhaseStats {
    public final long elapsedNanos, sampledPeakHeapBytes, samples;

    PhaseStats(long nanos, long peak, long samples) {
        elapsedNanos=nanos;
        sampledPeakHeapBytes=peak;
        this.samples=samples;
    }
}
