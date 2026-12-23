package io.github.chrislee0.sheetweave;

import java.io.*;
import java.nio.file.Path;
import java.util.*;
import io.github.chrislee0.sheetweave.SheetWeave.Mode;
import static io.github.chrislee0.sheetweave.SheetWeaveException.check;

/** Per-export configuration shared by Java reports and compiled templates. */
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
        if (mode == Mode.MEMORY) buffer(format()).writeTo(output);
        else if (mode == Mode.STREAMING) render(output, format(), mode);
        else try (TempWorkbook file = stage()) { file.writeTo(output); }
    }

    /** Infer the encoding from the suffix. Publish only after rendering succeeds. */
    public void writeTo(Path destination) throws IOException {
        Path target = destination.toAbsolutePath();
        check(target.getFileName() != null, "Expected an .xlsx or .xlsb file");
        String name = target.getFileName().toString().toLowerCase(Locale.ROOT);
        check(name.endsWith(".xlsx") || name.endsWith(".xlsb"), "Expected an .xlsx or .xlsb file");
        ExcelFormat format = name.endsWith(".xlsb") ? ExcelFormat.XLSB : ExcelFormat.XLSX;
        check(explicitFormat == null || explicitFormat == format, "Format conflicts with file extension");
        // The sibling is itself the staged result. Do not spool the entire package twice.
        try (TempWorkbook file = TempWorkbook.generate(target.getParent(), format, out -> {
            if (mode == Mode.MEMORY) buffer(format).writeTo(out);
            else render(out, format, mode);
        })) {
            file.publish(target);
        }
    }

    private void render(OutputStream output, ExcelFormat format, Mode delivery) throws IOException {
        try {
            if (password == null) writePackage(output, format, delivery);
            else AgileEncryption.write(output, password, format, directory, delivery == Mode.MEMORY,
                sink -> writePackage(sink, format, delivery == Mode.MEMORY ? Mode.MEMORY : Mode.STREAMING));
        } catch (UncheckedIOException e) { throw e.getCause(); }
    }

    private void writePackage(OutputStream output, ExcelFormat format, Mode delivery) throws IOException {
        try (WorkbookWriter book = format.writer(output, delivery, directory)) {
            properties.forEach(book::property);
            report.write(book);
        }
    }
}
