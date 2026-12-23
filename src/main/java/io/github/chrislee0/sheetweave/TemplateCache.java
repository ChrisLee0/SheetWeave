package io.github.chrislee0.sheetweave;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

/**
 * One reusable layout per application-owned handle. Keep the handle in a service field.
 * The loader must create a fresh builder and must not capture request data or cursors.
 * Each get or render is a new load in debug mode. Existing renders keep their plan.
 */
public final class TemplateCache {
    @FunctionalInterface
    public interface Loader {
        CompiledTemplate load() throws IOException;
    }

    private final Loader loader;
    private volatile CompiledTemplate plan;
    private boolean debug;

    public TemplateCache(Loader loader) {
        this.loader = Objects.requireNonNull(loader, "loader");
    }

    public static TemplateCache resources(String xml, String scss) {
        return new TemplateCache(() -> SheetWeave.create()
            .templateResource(xml).stylesheetResource(scss).compile());
    }

    public static TemplateCache files(Path xml, Path scss) {
        return new TemplateCache(() -> SheetWeave.create()
            .template(read(xml)).stylesheet(read(scss)).compile());
    }

    private static String read(Path path) throws IOException {
        return new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
    }

    /** A failed load leaves the cache empty. Concurrent cold starts share one successful load. */
    public CompiledTemplate get() throws IOException {
        CompiledTemplate current = plan;
        if (current != null) return current;
        synchronized (this) {
            if (plan != null) return plan;
            if (!debug) {
                plan = Objects.requireNonNull(loader.load(), "compiled template");
                return plan;
            }
        }
        return Objects.requireNonNull(loader.load(), "compiled template");
    }

    /** Returns a new request-local builder, never a previously bound model. */
    public SheetWeave render() throws IOException {
        return get().render();
    }

    /** Release this handle's reference without affecting work already in progress. */
    public synchronized void clear() {
        plan = null;
    }

    /** Changing mode discards the previous plan, including when returning to production. */
    public synchronized TemplateCache debug(boolean enabled) {
        if (debug != enabled) {
            debug = enabled;
            clear();
        }
        return this;
    }
}
