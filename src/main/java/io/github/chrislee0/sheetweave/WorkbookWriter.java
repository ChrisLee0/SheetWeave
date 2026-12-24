package io.github.chrislee0.sheetweave;

import java.io.*;
import java.util.*;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import static io.github.chrislee0.sheetweave.SheetWeaveException.check;
import static io.github.chrislee0.sheetweave.CellXml.escape;

/** Forward-only Excel output. Close to finish the package. The destination stays open. */
public abstract class WorkbookWriter implements Closeable {
    static final String MAIN = "http://schemas.openxmlformats.org/spreadsheetml/2006/main";
    static final String REL = "http://schemas.openxmlformats.org/officeDocument/2006/relationships";
    private static final String RELS = "<Relationships xmlns='http://schemas.openxmlformats.org/package/2006/relationships'>";
    private static final class Archive extends ZipOutputStream {
        Archive(OutputStream sink) { super(sink); }
        void abort() { def.end(); }
    }
    final ZipOutputStream zip;
    ColumnProfile[] profiles = {};
    String contents;
    long sampleRemaining=Long.MAX_VALUE;

    void reserveSample(long bytes) {
        check(bytes<=sampleRemaining,"Sample memory limit exceeded. Use fixed widths or a smaller sample.");
        sampleRemaining-=bytes;
    }
    Theme theme = Theme.theme();
    Runnable cancellation;
    Consumer<ExportStats> progress;
    RenderTrace trace;
    ExportMetrics metrics;
    final long startedAt = System.nanoTime();
    long rowCount, cellCount, bytes, lastProgress;
    final Styles styles = new Styles();

    final void checkpoint() { if (cancellation != null) cancellation.run(); }

    final void rowWritten() {
        rowCount++;
        if (metrics!=null && (rowCount & 1023)==0) metrics.sample();
        checkpoint();
        if (progress != null && (rowCount == 1 || (rowCount & 255) == 0)
                && System.nanoTime()-lastProgress >= 100000000L) {
            lastProgress = System.nanoTime();
            progress.accept(new ExportStats(this,"rows"));
        }
    }

    final void abort() {
        if (closed) return;
        closed = true;
        try { if (current != null) current.abort(); }
        finally { ((Archive)zip).abort(); }
    }
    private final Writer out;
    final DropdownLists lists=new DropdownLists();
    final List<String> names = new ArrayList<>();
    final List<Sheet.Visibility> visibility = new ArrayList<>();
    private int activeTab = -1;

    private final ExcelFormat format;
    private final String extension;
    private final Map<String,Integer> sheetNames = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
    private boolean closed;
    private Sheet current;
    private final Map<String,String> properties=new LinkedHashMap<>();

    public WorkbookWriter property(String name,String value) {
        check(!closed && !name.trim().isEmpty() && name.length()<=255,"Invalid property name or writer closed");
        for (String old:properties.keySet())
            check(old.equals(name) || !old.equalsIgnoreCase(name),"Duplicate property name");
        properties.put(name,Objects.requireNonNull(value));
        return this;
    }

    private void writeProperties() {
        part("docProps/custom.xml","<Properties xmlns='http://schemas.openxmlformats.org/officeDocument/2006/custom-properties'"
            +" xmlns:vt='http://schemas.openxmlformats.org/officeDocument/2006/docPropsVTypes'>");
        int pid=2;
        for (Map.Entry<String,String> e:properties.entrySet()) {
            emit("<property fmtid='{D5CDD505-2E9C-101B-9397-08002B2CF9AE}' pid='"+(pid++)+"' name='"
                +escape(e.getKey())+"'><vt:lpwstr>"+escape(e.getValue())+"</vt:lpwstr></property>");
        }
        emit("</Properties>");
    }

    WorkbookWriter(OutputStream output, ExcelFormat format) {
        this.format = format;
        this.extension = format==ExcelFormat.XLSX ? ".xml" : ".bin";
        zip = new Archive(new FilterOutputStream(Objects.requireNonNull(output)) {
            public void write(int b) throws IOException { out.write(b); bytes++; }
            public void write(byte[] b, int off, int len) throws IOException {
                checkpoint();
                out.write(b, off, len);
                bytes += len;
            }
            public void close() throws IOException { flush(); }
        });
        out = new BufferedWriter(new OutputStreamWriter(zip, java.nio.charset.StandardCharsets.UTF_8));
    }

    final void emit(String xml) {
        try { out.write(xml); } catch (IOException e) { throw new WriterFailure(e); }
    }

    private char[] chars;

    /** Copy bounded chunks to the encoder without materializing a second copy of the row. */
    final void emit(StringBuilder text) {
        if (chars == null) chars = new char[8192];
        try {
            for (int start = 0; start < text.length(); ) {
                checkpoint();
                int n = Math.min(chars.length, text.length() - start);
                text.getChars(start, start + n, chars, 0);
                out.write(chars, 0, n);
                start += n;
            }
        } catch (IOException e) { throw new WriterFailure(e); }
    }

    private void part(String name, String xml) {
        try {
            checkpoint();
            out.flush();
            zip.putNextEntry(new ZipEntry(name));
            if (!xml.isEmpty()) emit(xml);
        } catch (IOException e) { throw new WriterFailure(e); }
    }

    static void validateSheetName(String name) {
        check(!name.isEmpty() && name.length() <= 31 && !name.startsWith("'") && !name.endsWith("'")
            && name.chars().noneMatch(c -> "[]:*?/\\\r\n\t".indexOf(c)>=0), "Invalid sheet name");
        escape(name);
    }

    final void activateCurrent() {
        int index = names.size() - 1;
        check(visibility.get(index) == Sheet.Visibility.VISIBLE, "A hidden sheet cannot be active");
        check(activeTab < 0 || activeTab == index, "Only one sheet may be active");
        activeTab = index;
    }

    final void currentVisibility(Sheet.Visibility value) {
        check(!currentSelected() || value == Sheet.Visibility.VISIBLE, "An active sheet cannot be hidden");
        visibility.set(names.size() - 1, value);
    }

    // Selection must be written before row data. Never preselect the first tab:
    // a later streamed sheet may explicitly request activation.
    final boolean currentSelected() { return activeTab == names.size() - 1; }
    final int firstVisible() { return visibility.indexOf(Sheet.Visibility.VISIBLE); }
    final int openingTab() { return activeTab < 0 ? firstVisible() : activeTab; }

    final int sheetIndex(String name) { return sheetNames.getOrDefault(name, -1); }

    public Sheet sheet(String name) {
        check(!closed, "Writer closed");
        validateSheetName(name);
        check(!sheetNames.containsKey(name), "Duplicate sheet name");
        if (current != null) current.finish();
        sheetNames.put(name, names.size());
        names.add(name);
        visibility.add(Sheet.Visibility.VISIBLE);
        part("xl/worksheets/sheet"+names.size()+extension, "");
        return current = new Sheet(this,sheetData());
    }

    /** Lazy export with a frozen, filterable header per sheet. Returns the data row count. */
    public <T> long details(String name, Details<T> layout, Iterable<? extends T> rows) {
        return details(name, layout, rows, Details.DEFAULT_PAGE_SIZE);
    }

    public <T> long details(String name, Details<T> layout, Iterable<? extends T> rows, int rowsPerSheet) {
        return details(name, layout, rows, rowsPerSheet, sheet -> sheet.freezeTopRow().autoFilter());
    }

    /** The setup callback replaces the defaults. Configure the view before any rows are written. */
    public <T> long details(String name, Details<T> layout, Iterable<? extends T> rows,
                            int rowsPerSheet, Consumer<Sheet> setup) {
        return new DetailPages<T>(rows, rowsPerSheet).write(this, name, layout, setup);
    }

    private void appendContents() {
        int count=names.size();
        Sheet index=sheet(contents);
        if (activeTab<0) index.active();
        index.width(42).freezeTopRow().hideGridLines();
        index.styledRow(SheetWeave.style().bold().background("#17365D").color("white"),contents);
        for (int i=0;i<count;i++) {
            if (visibility.get(i)!=Sheet.Visibility.VISIBLE) continue;
            String name=names.get(i);
            index.row(Cell.nativeLink("#'"+name.replace("'","''")+"'!A1",name));
        }
        index.finish();
    }

    private static String link(int id, String type, String target) {
        return "<Relationship Id='rId"+id+"' Type='"+REL+"/"+type+"' Target='"+target+"'/>";
    }

    abstract SheetData sheetData();
    abstract void writeWorkbook();
    abstract void writeStyles();
    abstract String contentType(String type);
    boolean hasStrings() { return false; }
    void writeStrings() {}

    private String override(String path, String type) {
        return "<Override PartName='/xl/"+path+"' ContentType='"+contentType(type)+"'/>";
    }

    @Override @SuppressWarnings("try") // Java 8 requires a local resource declaration.
    public void close() throws IOException {
        if (closed) return;
        try {
            checkpoint();
            if (metrics!=null) metrics.start("finalizing");
            if (progress != null) progress.accept(new ExportStats(this,"finalizing"));
            check(current != null, "At least one sheet is required");
            current.finish();
            check(firstVisible() >= 0, "At least one visible sheet is required");
            if (contents!=null) appendContents();
            lists.finish(this);
            if (trace!=null) for (ColumnProfile profile : profiles) profile.unused(trace);
            part("_rels/.rels", RELS+link(1,"officeDocument","xl/workbook"+extension)
                +(properties.isEmpty()?"":link(2,"custom-properties","docProps/custom.xml"))+"</Relationships>");
            StringBuilder types = new StringBuilder("<Types xmlns='http://schemas.openxmlformats.org/package/2006/content-types'>"
                +"<Default Extension='rels' ContentType='application/vnd.openxmlformats-package.relationships+xml'/>"
                +"<Default Extension='xml' ContentType='application/xml'/>")
                .append(override("workbook"+extension,"sheet.main")).append(override("styles"+extension,"styles"));
            if (!properties.isEmpty()) {
                types.append("<Override PartName='/docProps/custom.xml' ContentType='application/vnd.openxmlformats-officedocument.custom-properties+xml'/>");
                writeProperties();
            }
            StringBuilder links = new StringBuilder(RELS).append(link(0,"styles","styles"+extension));
            part("xl/workbook"+extension, "");
            writeWorkbook();
            for (int i=1; i<=names.size(); i++) {
                String path = "worksheets/sheet"+i+extension;
                links.append(link(i,"worksheet",path));
                types.append(override(path,"worksheet"));
            }
            if (hasStrings()) {
                String path = "sharedStrings"+extension;
                links.append(link(names.size()+1,"sharedStrings",path));
                types.append(override(path,"sharedStrings"));
                part("xl/"+path,"");
                writeStrings();
            }
            part("xl/_rels/workbook"+extension+".rels",links+"</Relationships>");
            part("[Content_Types].xml",types+"</Types>");
            part("xl/styles"+extension,"");
            writeStyles();
            out.flush();
            checkpoint();
            zip.finish();
            zip.flush();
        } catch (WriterFailure e) { throw e.getCause(); }
        finally { abort(); }
    }

    final boolean isCurrent(Sheet sheet) { return !closed && current==sheet; }
    public final ExcelFormat format() { return format; }

    final void writeHyperlinks(NativeLinks links) {
        if (links!=null && links.external) {
            part("xl/worksheets/_rels/sheet"+names.size()+extension+".rels",RELS);
            links.replay((row,col,id,url,location) -> {
                if (!url.isEmpty()) emit("<Relationship Id='"+id+"' Type='"+REL
                    +"/hyperlink' Target='"+escape(url)+"' TargetMode='External'/>");
            });
            emit("</Relationships>");
        }
    }
}
