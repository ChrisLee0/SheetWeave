package io.github.chrislee0.sheetweave;

import java.io.*;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import static io.github.chrislee0.sheetweave.SheetWeaveException.check;
import static io.github.chrislee0.sheetweave.CellXml.escape;
import static io.github.chrislee0.sheetweave.TableLayout.*;

/** Forward-only XLSX output. Close to finish the package. The destination stays open. */
public final class XlsxWriter implements Closeable {
    private static final Map<String, String> BOLD = Collections.singletonMap("font-weight", "bold");
    private static final String MAIN = "http://schemas.openxmlformats.org/spreadsheetml/2006/main";
    private static final String REL = "http://schemas.openxmlformats.org/officeDocument/2006/relationships";
    private static final String RELS = "<Relationships xmlns='http://schemas.openxmlformats.org/package/2006/relationships'>";
    private final ZipOutputStream zip;
    private final Writer out;
    private final List<String> names = new ArrayList<>();
    private final Styles styles = new Styles();
    private boolean closed;
    private Sheet current;
    private final Map<String,String> properties=new LinkedHashMap<>();

    public XlsxWriter property(String name,String value) {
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

    public XlsxWriter(OutputStream output) {
        zip = new ZipOutputStream(new FilterOutputStream(Objects.requireNonNull(output)) {
            public void write(byte[] b, int off, int len) throws IOException { out.write(b, off, len); }
            public void close() throws IOException { flush(); }
        });
        out = new BufferedWriter(new OutputStreamWriter(zip, java.nio.charset.StandardCharsets.UTF_8));
    }

    private void emit(String xml) {
        try { out.write(xml); } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    private void part(String name, String xml) {
        try {
            out.flush();
            zip.putNextEntry(new ZipEntry(name));
            emit(xml);
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    public Sheet sheet(String name) {
        check(!closed, "Writer closed");
        check(!name.isEmpty() && name.length() <= 31 && !name.startsWith("'") && !name.endsWith("'")
            && name.chars().noneMatch(c -> "[]:*?/\\\r\n\t".indexOf(c)>=0), "Invalid sheet name");
        for (String old : names) check(!old.equalsIgnoreCase(name), "Duplicate sheet name");
        escape(name);
        if (current != null) current.finish();
        names.add(name);
        part("xl/worksheets/sheet"+names.size()+".xml", "<worksheet xmlns='"+MAIN+"'>");
        return current = new Sheet();
    }

    private static String link(int id, String type, String target) {
        return "<Relationship Id='rId"+id+"' Type='"+REL+"/"+type+"' Target='"+target+"'/>";
    }

    private static String override(String path, String type) {
        return "<Override PartName='/xl/"+path+"' ContentType='application/vnd.openxmlformats-officedocument.spreadsheetml."+type+"+xml'/>";
    }

    @Override @SuppressWarnings("try") // Java 8 requires a local resource declaration.
    public void close() throws IOException {
        if (closed) return;
        try (Writer sink = out) {
            check(current != null, "At least one sheet is required");
            current.finish();
            part("_rels/.rels", RELS+link(1,"officeDocument","xl/workbook.xml")
                +(properties.isEmpty()?"":link(2,"custom-properties","docProps/custom.xml"))+"</Relationships>");
            StringBuilder types = new StringBuilder("<Types xmlns='http://schemas.openxmlformats.org/package/2006/content-types'>"
                +"<Default Extension='rels' ContentType='application/vnd.openxmlformats-package.relationships+xml'/>"
                +"<Default Extension='xml' ContentType='application/xml'/>")
                .append(override("workbook.xml","sheet.main")).append(override("styles.xml","styles"));
            if (!properties.isEmpty()) {
                types.append("<Override PartName='/docProps/custom.xml' ContentType='application/vnd.openxmlformats-officedocument.custom-properties+xml'/>");
                writeProperties();
            }
            StringBuilder links = new StringBuilder(RELS).append(link(0,"styles","styles.xml"));
            part("xl/workbook.xml","<workbook xmlns='"+MAIN+"' xmlns:r='"+REL+"'><sheets>");
            for (int i=1; i<=names.size(); i++) {
                String path = "worksheets/sheet"+i+".xml";
                emit("<sheet name='"+escape(names.get(i-1))+"' sheetId='"+i+"' r:id='rId"+i+"'/>");
                links.append(link(i,"worksheet",path));
                types.append(override(path,"worksheet"));
            }
            emit("</sheets></workbook>");
            part("xl/_rels/workbook.xml.rels",links+"</Relationships>");
            part("[Content_Types].xml",types+"</Types>");
            part("xl/styles.xml","<styleSheet xmlns='"+MAIN+"'>"+styles.xml()+"</styleSheet>");
        } catch (UncheckedIOException e) { throw e.getCause(); }
        finally { closed = true; }
    }

    private static String ref(int row, int col) {
        String letters = "";
        for (int n=col+1; n>0; n=(n-1)/26) letters = (char)('A'+(n-1)%26)+letters;
        return letters+(row+1);
    }

    public final class Sheet {
        private final NavigableMap<Integer,Double> columns = new TreeMap<>();
        private final StringBuilder merges = new StringBuilder();
        private final StringBuilder cells = new StringBuilder();
        private int widths, x, y, index=-1, height, mergeCount;
        private boolean started;
        private boolean gridlines=true;
        private final Map<String,EnumSet<IgnoredError>> ignored=new LinkedHashMap<>();

        public Sheet showGridLines(boolean show) {
            active();
            check(index<0,"Set gridlines before writing rows");
            gridlines=show;
            return this;
        }
        public Sheet hideGridLines() { return showGridLines(false); }

        /** A single A1 reference or inclusive rectangle. May be called after the rows. */
        public Sheet ignoreErrors(String range, IgnoredError... checks) {
            active();
            String key=range.toUpperCase(Locale.ROOT);
            check(key.matches("[A-Z]{1,3}[1-9][0-9]{0,6}(:[A-Z]{1,3}[1-9][0-9]{0,6})?"),"Invalid A1 range");
            int left=1, top=1;
            for (String address:key.split(":")) {
                int i=0, col=0;
                while (address.charAt(i)>='A') col=col*26+address.charAt(i++)-'A'+1;
                int row=Integer.parseInt(address.substring(i));
                check(col>=left && col<=MAX_COLUMNS && row>=top && row<=MAX_ROWS,"Invalid Excel range");
                left=col; top=row;
            }
            check(checks.length>0,"Specify an error check");
            ignored.computeIfAbsent(key,k->EnumSet.noneOf(IgnoredError.class)).addAll(Arrays.asList(checks));
            return this;
        }
        private Sheet() {}
        private void active() { check(!closed && current==this, "Sheet closed"); }

        /** Freeze the first row without changing frozen columns. */
        public Sheet freezeTopRow() { return freezeTopRow(1); }

        /** Freeze the first n rows. Zero clears the row freeze. Call before writing rows. */
        public Sheet freezeTopRow(int rows) { return freeze(x, rows); }

        public Sheet freeze(int cols, int rows) {
            active();
            check(index<0 && cols>=0 && cols<MAX_COLUMNS && rows>=0 && rows<MAX_ROWS,"Invalid or late freeze");
            x=cols; y=rows;
            return this;
        }

        /** Target Excel character count, rounded up to a representable display width. */
        public Sheet width(double... values) {
            double[] raw=new double[values.length];
            for (int i=0;i<values.length;i++) raw[i]=ColumnWidths.rawForCharacters(values[i]);
            return widthRaw(raw);
        }

        /** Total integer pixels including padding, at the reference font and DPI. */
        public Sheet widthPixels(int... values) {
            double[] raw=new double[values.length];
            for (int i=0;i<values.length;i++) raw[i]=ColumnWidths.rawForPixels(values[i]);
            return widthRaw(raw);
        }

        /** Write unmodified SpreadsheetML column widths. */
        public Sheet widthRaw(double... values) {
            active();
            check(!started && values.length<=MAX_COLUMNS-widths,"Too many columns or late width");
            for (double w:values) ColumnWidths.raw(w);
            for (double w : values) {
                headerWidth(widths + 1, w);
                widths++;
            }
            return this;
        }

        void headerWidth(int column,double raw) {
            check(!started && column>=1 && column<=MAX_COLUMNS,"Invalid or late header width");
            Double old=columns.putIfAbsent(column,raw);
            check(old==null || old==raw,"Conflicting widths for column "+column);
        }

        public Sheet header(Header... headers) {
            return header(BOLD,headers);
        }

        /** Write a header as the first row or after a single title row. */
        public Sheet header(Map<String,String> style, Header... headers) {
            active();
            check(!started && headers.length>0 && headers.length<=MAX_COLUMNS,"Invalid or late header");
            Object[] labels=new Object[headers.length];
            for (int i=0;i<headers.length;i++) {
                Header h=headers[i];
                if (h.raw!=0) headerWidth(i+1,h.raw);
                labels[i]=h.label;
            }
            return styledRow(style,labels);
        }

        private void start() {
            if (started) return;
            started=true;
            if (!gridlines || x+y>0) {
                emit("<sheetViews><sheetView workbookViewId='0' showGridLines='"+(gridlines?1:0)+"'>");
                if (x+y>0) {
                    String pane = x==0 ? "bottomLeft" : y==0 ? "topRight" : "bottomRight";
                    emit("<pane xSplit='"+x+"' ySplit='"+y
                        +"' topLeftCell='"+ref(y,x)+"' activePane='"+pane+"' state='frozen'/>");
                }
                emit("</sheetView></sheetViews>");
            }
            if (!columns.isEmpty()) {
                emit("<cols>");
                columns.forEach((i,w)->emit("<col min='"+i+"' max='"+i+"' width='"+w+"' customWidth='1'/>"));
                emit("</cols>");
                columns.clear();
            }
            emit("<sheetData>");
        }

        // Only retain spans that still need perimeter cells in later rows.
        private final NavigableMap<Integer,Frame> frames=new TreeMap<>();
        private int nextFrame;
        private final class Frame {
            final int first,last,left,right;
            final Map<String,String> base;
            Frame(int r,int c,int rows,int cols,Map<String,String> style) {
                first=r; last=r+rows-1; left=c; right=c+cols-1;
                base=new HashMap<>(style);
            }
            Map<String,String> at(int col) {
                Map<String,String> result=new HashMap<>(base);
                result.put("@edges",(col==left?"L":"")+(col==right?"R":"")
                    +(index==first?"T":"")+(index==last?"B":""));
                return result;
            }
            void blanks(int start) {
                for (int col=start;col<=right;col++) {
                    if (index!=first && index!=last && col!=left && col!=right) col=right;
                    cells.append("<c r='").append(ref(index,col)).append("' s='")
                        .append(styles.id(at(col))).append("'/>");
                }
            }
        }

        private void framesBefore(int column) {
            while (!frames.isEmpty()) {
                Map.Entry<Integer,Frame> entry=frames.ceilingEntry(nextFrame);
                if (entry==null || entry.getKey()>=column) break;
                Frame frame=entry.getValue();
                frame.blanks(frame.left);
                nextFrame=frame.right+1;
                if (index==frame.last) frames.remove(frame.left);
            }
        }

        private void flushRow() {
            if (index<0) return;
            start();
            framesBefore(MAX_COLUMNS);
            nextFrame=0;
            emit("<row r='"+(index+1)+"'"+(height==0?"":" ht='"+height+"' customHeight='1'")+">");
            emit(cells.toString());
            emit("</row>");
            cells.setLength(0);
            height=0;
        }

        private void advance(int r) {
            active();
            check(r>=0 && r>=index && r<MAX_ROWS,"Excel row limit exceeded or out of order");
            if (index!=r) {
                flushRow();
                while (!frames.isEmpty() && index+1<r) { index++; flushRow(); }
                index=r;
            }
        }

        void height(int r,int points) { advance(r); height=points; }

        public Sheet row(Object... values) { return styledRow(Collections.emptyMap(),values); }

        public Sheet styledRow(Map<String,String> style,Object... values) {
            check(values.length<=MAX_COLUMNS,"Excel column limit exceeded");
            advance(index+1);
            if (style.containsKey("-excel-date-format")) {
                check(!style.containsKey(Styles.FORMAT), "Specify only one Excel format per style");
                style = new HashMap<>(style);
                style.put(Styles.FORMAT, style.remove("-excel-date-format"));
            }
            for (int i=0;i<values.length;i++) appendCell(i, values[i], style, 1, 1);
            return this;
        }

        public Sheet title(Cell text,int span) {
            check(span>0 && span<=MAX_COLUMNS,"Invalid span");
            cell(index+1,0,text,BOLD,1,span);
            return this;
        }

        public Sheet title(String text,int span) {
            return title(Cell.of(text), span);
        }

        void cell(int r,int c,Object v,Map<String,String> style,int rows,int cols) {
            advance(r);
            appendCell(c, v, style, rows, cols);
        }

        private void appendCell(int c, Object v, Map<String,String> style, int rows, int cols) {
            int r = index;
            if (v instanceof Cell) {
                Cell cell = (Cell) v;
                if (style.isEmpty()) style = cell.attributes;
                else if (!cell.attributes.isEmpty()) {
                    style = new HashMap<>(style);
                    style.putAll(cell.attributes);
                }
                v = cell.value;
            }
            framesBefore(c);
            String address = ref(r, c);
            if (rows == 1 && cols == 1) {
                CellXml.append(cells, address, v, style, styles);
                return;
            }
            check(mergeCount < 100000, "Too many merged ranges");
            boolean bordered = style.containsKey("border-color") || style.containsKey("border-style");
            Frame frame = bordered ? new Frame(r, c, rows, cols, style) : null;
            CellXml.append(cells, address, v, frame == null ? style : frame.at(c), styles);
            merges.append("<mergeCell ref='").append(address).append(':')
                    .append(ref(r + rows - 1, c + cols - 1)).append("'/>");
            mergeCount++;
            if (frame != null) {
                frame.blanks(c + 1);
                if (rows > 1) frames.put(c, frame);
                nextFrame = frame.right + 1;
            }
        }

        private void finish() {
            if (index < 0) start();
            else flushRow();
            while (!frames.isEmpty()) { index++; flushRow(); }
            emit("</sheetData>");
            if (mergeCount>0) emit("<mergeCells count='"+mergeCount+"'>"+merges+"</mergeCells>");
            if (!ignored.isEmpty()) {
                emit("<ignoredErrors>");
                ignored.forEach((range,checks)->{
                    emit("<ignoredError sqref='"+range+"'");
                    for (IgnoredError e:checks) emit(" "+e.xml+"='1'");
                    emit("/>");
                });
                emit("</ignoredErrors>");
            }
            emit("</worksheet>");
        }
    }
}
