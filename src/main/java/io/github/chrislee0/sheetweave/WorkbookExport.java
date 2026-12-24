package io.github.chrislee0.sheetweave;

import java.io.*;
import java.nio.file.Path;
import java.util.*;
import io.github.chrislee0.sheetweave.SheetWeave.Mode;
import static io.github.chrislee0.sheetweave.SheetWeaveException.check;

/** Per-export configuration for Java reports. */
public final class WorkbookExport {
    @FunctionalInterface
    public interface Report {
        void write(WorkbookWriter workbook) throws IOException;
    }

    private final Report report;
    private final Map<String,String> properties = new LinkedHashMap<>();
    private ExcelFormat explicitFormat;
    private Mode mode = Mode.STREAMING;
    private Path directory;
    private String password;
    private ColumnProfile[] profiles = {};
    private Runnable cancellation;
    private Theme theme = Theme.theme();
    private java.util.function.Consumer<ExportStats> progress;
    private java.util.function.Consumer<Diagnostic> debug;
    private ExportStats stats;
    private boolean measured;
    private int compression = -1;
    private long sampleLimit = Long.MAX_VALUE;
    private String contents;

    /** ZIP level from 0 through 9. The default delegates to the JDK. */
    public WorkbookExport compressionLevel(int level) {
        check(level>=0 && level<=9,"Compression level must be 0..9");
        compression=level;
        return this;
    }
    /** Estimated live sample storage across active tables. Zero disallows sampling. */
    public WorkbookExport sampleMemoryLimitMB(int megabytes) {
        check(megabytes>=0,"Negative sample limit");
        sampleLimit=megabytes*1048576L;
        return this;
    }
    public WorkbookExport contentsSheet() { return contentsSheet("Contents"); }
    public WorkbookExport contentsSheet(String name) {
        WorkbookWriter.validateSheetName(name);
        contents=name;
        return this;
    }

    /** Opt in to phase timing, sampled JVM heap usage and style cache counters. */
    public WorkbookExport measure() { measured=true; return this; }

    /** Receive named ranges, resolved columns, unused INI rules and error locations. */
    public WorkbookExport debug(java.util.function.Consumer<Diagnostic> observer) {
        debug = Objects.requireNonNull(observer);
        return this;
    }

    public WorkbookExport columnProfiles(ColumnProfile... profiles) {
        Set<ColumnProfile> unique = new LinkedHashSet<>();
        for (ColumnProfile p : profiles) {
            Objects.requireNonNull(p);
            unique.remove(p);
            unique.add(p);
        }
        this.profiles = unique.toArray(new ColumnProfile[0]);
        return this;
    }
    public WorkbookExport theme(Style... defaults) { return theme(Style.compose(defaults)); }
    public WorkbookExport theme(Style defaults) { return theme(Theme.theme().body(defaults)); }
    public WorkbookExport theme(Theme value) { theme = Objects.requireNonNull(value); return this; }
    public WorkbookExport cancellationCheck(Runnable check) { cancellation = Objects.requireNonNull(check); return this; }
    public WorkbookExport progress(java.util.function.Consumer<ExportStats> listener) {
        progress = Objects.requireNonNull(listener);
        return this;
    }
    private void checkpoint() { if (cancellation != null) cancellation.run(); }

    public ExportStats write(Path file) throws IOException { writeTo(file); return stats; }
    public ExportStats write(OutputStream out) throws IOException { writeTo(out); return stats; }

    private OutputStream checked(OutputStream output) {
        if (cancellation == null) return output;
        return new FilterOutputStream(output) {
            @Override public void write(byte[] b, int off, int len) throws IOException {
                while (len > 0) {
                    checkpoint();
                    int n = Math.min(len,32768);
                    out.write(b,off,n);
                    off += n;
                    len -= n;
                }
            }
        };
    }

    WorkbookExport(Report report) { this.report = Objects.requireNonNull(report, "report"); }

    public WorkbookExport format(ExcelFormat value) { explicitFormat = Objects.requireNonNull(value); return this; }
    public WorkbookExport mode(Mode value) { mode = Objects.requireNonNull(value); return this; }
    public WorkbookExport tempDirectory(Path path) { directory = Objects.requireNonNull(path); return this; }

    public WorkbookExport property(String name, String value) {
        properties.put(Objects.requireNonNull(name), Objects.requireNonNull(value));
        return this;
    }

    /** Supply the file-open password at render time. */
    public WorkbookExport encrypt(String value) {
        OfficePassword.validate(value);
        password = value;
        return this;
    }

    private ExcelFormat format() { return explicitFormat == null ? ExcelFormat.XLSX : explicitFormat; }

    /** Always materialize the complete result. Prefer writeTo for large files. */
    public byte[] build() {
        try { return buffer(format()).toByteArray(); }
        catch (IOException e) { throw new UncheckedIOException(e); }
    }

    private ByteArrayOutputStream buffer(ExcelFormat format) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        render(out, format, Mode.MEMORY);
        return out;
    }

    /** The caller owns the result and must close it. */
    public TempWorkbook stage() throws IOException {
        ExcelFormat format = format();
        return TempWorkbook.generate(directory, format, out -> render(out, format, Mode.TEMP_FILE));
    }

    /** Stream by default. Never closes the caller's stream. */
    public void writeTo(OutputStream output) throws IOException {
        Objects.requireNonNull(output, "output");
        if (mode == Mode.MEMORY) buffer(format()).writeTo(checked(output));
        else if (mode == Mode.STREAMING) render(output, format(), mode);
        else try (TempWorkbook file = stage()) { file.writeTo(checked(output)); }
    }

    /** Infer the encoding from the suffix. Publish only after rendering succeeds. */
    public void writeTo(Path destination) throws IOException {
        Path target = destination.toAbsolutePath();
        check(target.getFileName() != null, "Expected an .xlsx or .xlsb file");
        String name = target.getFileName().toString().toLowerCase(Locale.ROOT);
        check(name.endsWith(".xlsx") || name.endsWith(".xlsb"), "Expected an .xlsx or .xlsb file");
        ExcelFormat format = name.endsWith(".xlsb") ? ExcelFormat.XLSB : ExcelFormat.XLSX;
        check(explicitFormat == null || explicitFormat == format, "Format conflicts with file extension");
        // A staged XLSB sheet can prepend exact dimensions for readers requiring BrtWsDim.
        try (TempWorkbook file = TempWorkbook.generate(target.getParent(), format, out -> {
            if (mode == Mode.MEMORY) buffer(format).writeTo(checked(out));
            else render(out, format, format == ExcelFormat.XLSB ? Mode.TEMP_FILE : mode);
        })) {
            checkpoint();
            file.publish(target);
        }
    }

    private void render(OutputStream output, ExcelFormat format, Mode delivery) throws IOException {
        checkpoint();
        try {
            if (password == null) writePackage(output, format, delivery);
            else AgileEncryption.write(checked(output), password, format, directory, delivery == Mode.MEMORY,
                sink -> writePackage(sink, format, delivery == Mode.MEMORY ? Mode.MEMORY : Mode.STREAMING));
        } catch (WriterFailure e) { throw e.getCause(); }
    }

    private void writePackage(OutputStream output, ExcelFormat format, Mode delivery) throws IOException {
        WorkbookWriter book = format.writer(output, delivery, directory);
        book.profiles = profiles;
        book.contents=contents;
        book.sampleRemaining=sampleLimit;
        if (compression>=0) book.zip.setLevel(compression);
        book.theme = theme;
        book.cancellation = cancellation;
        book.progress = progress;
        if (measured) book.metrics = new ExportMetrics();
        if (debug!=null) book.trace = new RenderTrace(debug);
        try {
            properties.forEach(book::property);
            report.write(book);
            book.close();
            checkpoint();
            stats = new ExportStats(book,"completed");
        } catch (IOException | RuntimeException | Error ex) {
            try { book.abort(); }
            catch (RuntimeException cleanup) { if (cleanup != ex) ex.addSuppressed(cleanup); }
            throw ex;
        }
    }
}
