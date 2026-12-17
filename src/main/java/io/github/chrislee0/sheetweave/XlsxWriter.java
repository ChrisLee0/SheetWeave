package io.github.chrislee0.sheetweave;

import java.io.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.zip.*;

/** Forward-only XLSX output. Close to finish the package. The destination stays open. */
public final class XlsxWriter implements Closeable {
    private static final String MAIN = "http://schemas.openxmlformats.org/spreadsheetml/2006/main";
    private static final String REL = "http://schemas.openxmlformats.org/officeDocument/2006/relationships";
    private static final String RELS = "<Relationships xmlns='http://schemas.openxmlformats.org/package/2006/relationships'>";
    private final ZipOutputStream zip;
    private final Writer out;
    private final List<String> names = new ArrayList<>();
    private final Styles styles = new Styles();
    private Sheet current;
    private boolean closed;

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

    static void check(boolean ok, String message) {
        if (!ok) throw new SheetWeaveException(message);
    }

    static String escape(String s) {
        check(s.codePoints().allMatch(c -> (c >= 32 || c == 9 || c == 10 || c == 13)
            && (c < 0xd800 || c > 0xdfff) && c != 65534 && c != 65535), "Invalid XML character");
        if (s.contains("_x")) s = s.replaceAll("_(?=x[0-9a-fA-F]{4}_)", "_x005F_");
        return s.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;")
            .replace("'","&apos;").replace("\"","&quot;").replace("\r","&#13;");
    }

    int getNumberOfSheets() { return names.size(); }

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

    public void close() throws IOException {
        if (closed) return;
        try (Writer sink = out) {
            check(current != null, "At least one sheet is required");
            current.finish();
            part("_rels/.rels", RELS+link(1,"officeDocument","xl/workbook.xml")+"</Relationships>");
            StringBuilder types = new StringBuilder("<Types xmlns='http://schemas.openxmlformats.org/package/2006/content-types'>"
                +"<Default Extension='rels' ContentType='application/vnd.openxmlformats-package.relationships+xml'/>"
                +"<Default Extension='xml' ContentType='application/xml'/>")
                .append(override("workbook.xml","sheet.main")).append(override("styles.xml","styles"));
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
        private final StringBuilder columns = new StringBuilder(), merges = new StringBuilder();
        private final StringBuilder cells = new StringBuilder();
        private int widths, x, y, index=-1, height, mergeCount;
        private boolean started;
        private Sheet() {}
        private void active() { check(!closed && current==this, "Sheet closed"); }

        public Sheet freeze(int cols, int rows) {
            active();
            check(!started && cols>=0 && cols<16384 && rows>=0 && rows<1048576,"Invalid or late freeze");
            x=cols; y=rows;
            return this;
        }

        public Sheet width(double... values) {
            active();
            for (double w : values) {
                check(!started && widths<16384 && w>0 && w<=255,"Invalid or late width");
                widths++;
                columns.append("<col min='"+widths+"' max='"+widths+"' width='"+w+"' customWidth='1'/>");
            }
            return this;
        }

        private void start() {
            if (started) return;
            started=true;
            if (x+y>0) {
                String pane = x==0 ? "bottomLeft" : y==0 ? "topRight" : "bottomRight";
                emit("<sheetViews><sheetView workbookViewId='0'><pane xSplit='"+x+"' ySplit='"+y
                    +"' topLeftCell='"+ref(y,x)+"' activePane='"+pane+"' state='frozen'/></sheetView></sheetViews>");
            }
            if (widths>0) emit("<cols>"+columns+"</cols>");
            emit("<sheetData>");
        }

        private void flushRow() {
            if (index<0) return;
            emit("<row r='"+(index+1)+"'"+(height==0?"":" ht='"+height+"' customHeight='1'")+">"+cells+"</row>");
            cells.setLength(0);
            height=0;
        }

        private void advance(int r) {
            active();
            check(r>=0 && r>=index && r<1048576,"Excel row limit exceeded or out of order");
            start();
            if (index!=r) { flushRow(); index=r; }
        }

        void height(int r,int points) { advance(r); height=points; }

        public Sheet row(Object... values) { return styledRow(Collections.emptyMap(),values); }

        public Sheet styledRow(Map<String,String> style,Object... values) {
            check(values.length<=16384,"Excel column limit exceeded");
            advance(index+1);
            for (int i=0;i<values.length;i++) cell(index,i,values[i],style,1,1);
            return this;
        }

        public Sheet title(String text,int span) {
            check(span>0 && span<=16384,"Invalid span");
            cell(index+1,0,text,Collections.singletonMap("font-weight","bold"),1,span);
            return this;
        }

        void cell(int r,int c,Object v,Map<String,String> style,int rows,int cols) {
            advance(r);
            String address=ref(r,c);
            if (rows>1 || cols>1) {
                check(++mergeCount<=100000,"Too many merged ranges");
                merges.append("<mergeCell ref='"+address+":"+ref(r+rows-1,c+cols-1)+"'/>");
            }
            if (v instanceof Date) v=LocalDateTime.ofInstant(Instant.ofEpochMilli(((Date)v).getTime()),ZoneId.systemDefault());
            if (v instanceof LocalDate || v instanceof LocalDateTime) {
                boolean dateOnly=v instanceof LocalDate;
                LocalDateTime dt=dateOnly?((LocalDate)v).atStartOfDay():(LocalDateTime)v;
                LocalDate day=dt.toLocalDate();
                check(day.getYear()>=1900 && day.getYear()<=9999,"Invalid Excel date");
                long serial=day.toEpochDay()-LocalDate.of(1899,12,31).toEpochDay();
                if (serial>=60) serial++;
                v=BigDecimal.valueOf(serial+dt.toLocalTime().toNanoOfDay()/86400000000000d)
                    .round(new java.math.MathContext(15)).stripTrailingZeros();
                style=new HashMap<>(style);
                style.putIfAbsent("-excel-number-format",dateOnly?"yyyy-mm-dd":"yyyy-mm-dd hh:mm:ss");
            }
            String body;
            if (v==null) body="/>";
            else if (v instanceof Boolean) body=" t='b'><v>"+((Boolean)v?1:0)+"</v></c>";
            else if (v instanceof Number) {
                BigDecimal n;
                try { n=new BigDecimal(v.toString()); }
                catch (NumberFormatException e) { throw new SheetWeaveException("Number is not finite"); }
                check(n.stripTrailingZeros().precision()<=15,"Excel numeric precision exceeds 15 significant digits; bind a String instead");
                check(Double.isFinite(n.doubleValue()) && (n.doubleValue()!=0 || n.signum()==0),"Number outside Excel numeric range");
                body="><v>"+n+"</v></c>";
            } else {
                check(v instanceof CharSequence || v instanceof Character || v instanceof Enum,"Unsupported cell value type");
                String text=v.toString();
                check(text.length()<=32767,"Excel text limit exceeded");
                body=" t='inlineStr'><is><t xml:space='preserve'>"+escape(text)+"</t></is></c>";
            }
            cells.append("<c r='").append(address).append("' s='").append(styles.id(style)).append("'").append(body);
        }

        private void finish() {
            start();
            flushRow();
            emit("</sheetData>");
            if (mergeCount>0) emit("<mergeCells count='"+mergeCount+"'>"+merges+"</mergeCells>");
            emit("</worksheet>");
        }
    }
}
