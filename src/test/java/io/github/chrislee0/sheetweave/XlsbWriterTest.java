package io.github.chrislee0.sheetweave;

import org.junit.Test;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import static org.junit.Assert.*;

public class XlsbWriterTest {
    private static final String SHEET = "xl/worksheets/sheet1.bin";
    private static final String LOOP = "<sw:workbook xmlns:sw='urn:sheetweave'><sw:sheet name='Items'>"
        +"<table><tr sw:each='n : items'><td sw:value='n'/></tr></table></sw:sheet></sw:workbook>";

    private static Map<String,byte[]> unzip(byte[] file) throws IOException {
        Map<String,byte[]> result = new LinkedHashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(file))) {
            ZipEntry entry;
            byte[] buffer = new byte[4096];
            while ((entry = zip.getNextEntry())!=null) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                int n;
                while ((n=zip.read(buffer))!=-1) out.write(buffer,0,n);
                assertNull(result.put(entry.getName(),out.toByteArray()));
            }
        }
        return result;
    }

    // Independent BIFF12 decoder. Traverse every record, including records we don't assert on.
    private static int variable(ByteBuffer input) {
        int n=0;
        for (int shift=0;shift<28;shift+=7) {
            byte b=input.get();
            n|=(b&127)<<shift;
            if (b>=0) return n;
        }
        throw new AssertionError("Invalid record length");
    }

    private static List<ByteBuffer> records(byte[] data, int id) {
        List<ByteBuffer> result=new ArrayList<>();
        ByteBuffer input=ByteBuffer.wrap(data);
        while (input.hasRemaining()) {
            int type=variable(input), length=variable(input);
            if (type==id) {
                ByteBuffer record=input.slice().order(ByteOrder.LITTLE_ENDIAN);
                record.limit(length);
                result.add(record);
            }
            input.position(input.position()+length);
        }
        return result;
    }

    private static ByteBuffer one(byte[] data, int id) {
        List<ByteBuffer> records=records(data,id);
        assertEquals("record "+id,1,records.size());
        return records.get(0);
    }

    private static String text(ByteBuffer b, int offset) {
        b.position(offset);
        byte[] raw=new byte[b.getInt()*2];
        b.get(raw);
        return new String(raw,StandardCharsets.UTF_16LE);
    }

    @Test public void packageTypesViewsMergesAndTypedValues() throws Exception {
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try (XlsbWriter book=new XlsbWriter(out)) {
            book.property("Source","A&B");
            book.sheet("数据").freeze(1,2).hideGridLines().title(Cell.of("Sales")
                .attribute("border-color","DodgerBlue"),3)
                .header(Header.of("ID",12),Header.of("Active"),Header.of("Sum"))
                .row("0001",true,Cell.of(2.75).numberFormat("0.00"))
                .row(-7,null,LocalDate.of(1900,3,1))
                .ignoreErrors("A3:A4",IgnoredError.NUMBER_STORED_AS_TEXT,IgnoredError.EVAL_ERROR);
            book.sheet("Empty");
        }
        Map<String,byte[]> parts=unzip(out.toByteArray());
        assertFalse(parts.containsKey("xl/workbook.xml"));
        assertFalse(parts.containsKey("xl/sharedStrings.bin"));
        assertTrue(new String(parts.get("[Content_Types].xml"),"UTF-8").contains("sheet.binary.macroEnabled.main"));
        assertTrue(new String(parts.get("docProps/custom.xml"),"UTF-8").contains("A&amp;B"));
        assertTrue(new String(parts.get("xl/_rels/workbook.bin.rels"),"UTF-8").contains("worksheets/sheet2.bin"));
        List<ByteBuffer> sheets=records(parts.get("xl/workbook.bin"),0x9c);
        assertEquals(2,sheets.size());
        assertEquals("数据",text(sheets.get(0),20));
        byte[] sheet=parts.get(SHEET);
        assertEquals(3,one(sheet,0x94).getInt(4));
        assertEquals(0,one(sheet,0x89).getShort(0)&4);
        ByteBuffer pane=one(sheet,0x97);
        assertEquals(1,pane.getDouble(),0);
        assertEquals(2,pane.getDouble(),0);
        assertEquals(2,pane.get(28));
        assertEquals(3254,one(sheet,0x3c).getInt(8));
        assertEquals(2,one(sheet,0xb0).getInt(12));
        assertEquals(3,records(sheet,1).size()); // two perimeter cells and an explicit blank
        assertEquals(5,one(sheet,0x289).getInt());
        assertEquals(3,one(sheet,0x289).getInt(12));
        assertEquals("0001",text(records(sheet,6).get(4),8));
        assertEquals(1,one(sheet,4).get(8));
        assertEquals(2.75,one(sheet,5).getDouble(8),0);
        assertEquals(-7,records(sheet,2).get(0).getInt(8)>>2);
        assertEquals(61,records(sheet,2).get(1).getInt(8)>>2);
        byte[] styles=parts.get("xl/styles.bin");
        assertEquals("0.00",text(records(styles,0x2c).get(0),2));
        assertEquals("yyyy-mm-dd",text(records(styles,0x2c).get(1),2));
        assertEquals(4,records(styles,0x2e).size());
        assertEquals(0xffff901e,records(styles,0x2e).get(1).getInt(7));
    }

    @Test public void ignoreAllChecksWritesOneFullSheetRange() throws Exception {
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try (WorkbookWriter book=ExcelFormat.XLSB.writer(out)) {
            book.sheet("All").ignoreErrors().row("001");
        }
        ByteBuffer rule=one(unzip(out.toByteArray()).get(SHEET),0x289);
        assertEquals(0x1ff,rule.getInt());
        assertEquals(1,rule.getInt());
        assertEquals(0,rule.getInt());
        assertEquals(1048575,rule.getInt());
        assertEquals(0,rule.getInt());
        assertEquals(16383,rule.getInt());
    }

    @Test public void richTextUsesUtf16OffsetsAndOnlySharesFormattedValues() throws Exception {
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        RichText value=RichText.create().append("A😀").append("红",f->f.family("Arial").italic().bold().color("red"));
        try (WorkbookWriter book=ExcelFormat.XLSB.writer(out)) {
            book.sheet("One").row("plain",value);
            book.sheet("Two").row(value);
        }
        Map<String,byte[]> parts=unzip(out.toByteArray());
        byte[] strings=parts.get("xl/sharedStrings.bin");
        assertEquals(2,one(strings,0x9f).getInt());
        assertEquals(1,one(strings,0x9f).getInt(4));
        ByteBuffer item=one(strings,0x13);
        assertEquals(1,item.get());
        assertEquals("A😀红",text(item,1));
        assertEquals(2,item.getInt());
        assertEquals(0,item.getInt());
        assertEquals(3,item.getShort());
        assertEquals(1,item.getShort());
        ByteBuffer font=records(parts.get("xl/styles.bin"),0x2b).get(1);
        assertEquals(700,font.getShort(4));
        assertEquals(2,font.getShort(2) & 2);
        assertEquals("Arial",text(font,21));
        assertEquals(0,one(parts.get(SHEET),7).getInt(8));
        assertEquals("plain",text(one(parts.get(SHEET),6),8));
    }

    @Test public void streamingDeliversCompressedPayloadWhileCursorIsOpen() throws Exception {
        Path missing=Files.createTempDirectory("sw-direct").resolve("unused");
        try {
            ByteArrayOutputStream bytes=new ByteArrayOutputStream() {
                @Override public void close() { fail("closed caller's stream"); }
            };
            AtomicInteger iterations=new AtomicInteger();
            Iterable<Integer> items=()->{
                assertEquals(1,iterations.incrementAndGet());
                return IntStream.range(0,30000).peek(i->{
                    if (i==20000) assertTrue("only ZIP header delivered",bytes.size()>4096);
                }).iterator();
            };
            SheetWeave.create().format(ExcelFormat.XLSB).mode(SheetWeave.Mode.STREAMING)
                .tempDirectory(missing).template(LOOP).bind("items",items).writeTo(bytes);
            byte[] sheet=unzip(bytes.toByteArray()).get(SHEET);
            assertEquals(30000,records(sheet,0).size());
            assertTrue(records(sheet,0x94).isEmpty());
            assertFalse(Files.exists(missing));
        } finally { Files.delete(missing.getParent()); }
    }

    @Test public void bufferedModesRecoverExactDimensionsAndCleanUp() throws Exception {
        Path directory=Files.createTempDirectory("sw-dims");
        try {
            for (SheetWeave.Mode mode : SheetWeave.Mode.values()) {
                Iterable<Integer> rows=()->IntStream.range(0,5000).iterator();
                String template=mode==SheetWeave.Mode.STREAMING
                    ? LOOP.replace("name='Items'","name='Items' used-range='A1:A5000'") : LOOP;
                ByteArrayOutputStream out=new ByteArrayOutputStream();
                SheetWeave.create().template(template).mode(mode).tempDirectory(directory)
                    .format(ExcelFormat.XLSB).bind("items",rows).writeTo(out);
                byte[] sheet=unzip(out.toByteArray()).get(SHEET);
                assertEquals(4999,one(sheet,0x94).getInt(4));
                assertEquals(5000,records(sheet,0).size());
                assertEquals(4999,records(sheet,2).get(4999).getInt(8)>>2);
                assertEquals(0,directory.toFile().list().length);
            }
        } finally { Files.delete(directory); }
    }

    @Test public void stagedFailureAfterSpillingLeavesNoFilesOrOutput() throws Exception {
        Path directory=Files.createTempDirectory("sw-failure");
        try {
            Iterable<Integer> rows=()->IntStream.range(0,8000).peek(i->{
                if (i==7000) {
                    assertEquals(2,directory.toFile().list().length);
                    throw new IllegalStateException("cursor failed");
                }
            }).iterator();
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            try {
                SheetWeave.create().format(ExcelFormat.XLSB).mode(SheetWeave.Mode.TEMP_FILE)
                    .template(LOOP).tempDirectory(directory).bind("items",rows).writeTo(out);
                fail();
            } catch (IllegalStateException e) { assertEquals("cursor failed",e.getMessage()); }
            assertEquals(0,out.size());
            assertEquals(0,directory.toFile().list().length);
        } finally { Files.delete(directory); }
    }

    @Test public void sparseRowsAndMultiByteLengths() throws Exception {
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        char[] chars=new char[32767];
        Arrays.fill(chars,'中');
        String longText=new String(chars);
        try (XlsbWriter book=new XlsbWriter(out)) {
            WorkbookWriter.Sheet sheet=book.sheet("Data");
            sheet.cell(1,1,longText,Collections.emptyMap(),1,1);
            sheet.cell(1,16383,536870912,Collections.emptyMap(),1,1);
        }
        byte[] sheet=unzip(out.toByteArray()).get(SHEET);
        ByteBuffer row=one(sheet,0);
        assertEquals(2,row.getInt(13));
        assertEquals(1,row.getInt(17));
        assertEquals(16383,row.getInt(25));
        assertEquals(longText,text(one(sheet,6),8));
        assertEquals(536870912,one(sheet,5).getDouble(8),0);
    }

    @Test public void stageProvidesExactSizeAndRemovesFileAfterFailedTransfer() throws Exception {
        Path dir=Files.createTempDirectory("sw-stage");
        try {
            SheetWeave report=SheetWeave.create().format(ExcelFormat.XLSB).mode(SheetWeave.Mode.STREAMING)
                .tempDirectory(dir).template(LOOP).bind("items",new long[]{1,2,3});
            try (TempWorkbook file=report.stage()) {
                String[] files=dir.toFile().list();
                assertEquals(1,files.length);
                assertTrue(files[0].endsWith(".xlsb.part"));
                ByteArrayOutputStream bytes=new ByteArrayOutputStream();
                file.writeTo(bytes);
                assertEquals(file.size(),bytes.size());
                assertEquals(3,records(unzip(bytes.toByteArray()).get(SHEET),2).size());
            }
            assertEquals(0,dir.toFile().list().length);
            try {
                report.mode(SheetWeave.Mode.TEMP_FILE).writeTo(new OutputStream() {
                    @Override public void write(int b) throws IOException { throw new IOException("disconnected"); }
                });
                fail();
            } catch (IOException e) { assertEquals("disconnected",e.getMessage()); }
            assertEquals(0,dir.toFile().list().length);
        } finally { Files.delete(dir); }
    }

    @Test public void invalidNumbersAndTextDoNotCorruptLaterRows() throws Exception {
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try (XlsbWriter book=new XlsbWriter(out)) {
            WorkbookWriter.Sheet sheet=book.sheet("Check");
            for (Object bad : Arrays.asList(1234567890123456L,Double.NaN,"bad\u0000",new char[0])) {
                try { sheet.row(bad); fail(); } catch (SheetWeaveException expected) { /* rejected */ }
            }
            sheet.row(123456789012345L,"_x0041_ & <");
        }
        byte[] sheet=unzip(out.toByteArray()).get(SHEET);
        assertEquals(123456789012345d,one(sheet,5).getDouble(8),0);
        assertEquals("_x0041_ & <",text(one(sheet,6),8));
    }

    @Test public void templateCombinesRowspansRichRunsAndHeadersAcrossModes() throws Exception {
        String xml="<sw:workbook xmlns:sw='urn:sheetweave'><sw:sheet name='Data'><table>"
            +"<tr height='25'><th width='14' rowspan='2' colspan='2'>Title</th><th>More</th></tr>"
            +"<tr><td><span class='red'>Hi</span> there</td></tr></table></sw:sheet></sw:workbook>";
        for (SheetWeave.Mode mode : SheetWeave.Mode.values()) {
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            SheetWeave.create().template(xml).mode(mode).format(ExcelFormat.XLSB)
                .stylesheet("th { border-color: navy; } .red { color: red; }").writeTo(bytes);
            Map<String,byte[]> parts=unzip(bytes.toByteArray());
            byte[] sheet=parts.get(SHEET);
            assertEquals(2,records(sheet,0x3c).size());
            assertEquals(500,records(sheet,0).get(0).getShort(8));
            assertEquals(3,records(sheet,1).size());
            assertEquals(1,one(sheet,0xb0).getInt(4));
            assertEquals(2,one(sheet,7).getInt());
            assertEquals("Hi there",text(one(parts.get("xl/sharedStrings.bin"),0x13),1));
        }
    }

    @Test public void validatesDeclaredBounds() throws Exception {
        try (XlsbWriter book=new XlsbWriter(new ByteArrayOutputStream())) {
            book.sheet("Data").usedRange("A1:B2").row(1);
        } catch (SheetWeaveException e) {
            assertTrue(e.getMessage().contains("used range"));
            return;
        }
        fail("accepted incorrect bounds");
    }

    @Test public void lockedBinarySheetAllowsFiltering() throws Exception {
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try (WorkbookWriter book=ExcelFormat.XLSB.writer(out)) {
            book.sheet("Data").autoFilter().row("ID","Amount").row(1,2).protect("edit");
        }
        byte[] sheet=unzip(out.toByteArray()).get(SHEET);
        ByteBuffer iso=one(sheet,678), legacy=one(sheet,535);
        assertEquals(100000,iso.getInt());
        assertEquals(0,legacy.getShort());
        for (int i=0;i<16;i++) {
            int allow=(i==0 || i==11 || i==13 || i==15) ? 1 : 0;
            assertEquals(allow,iso.getInt());
            assertEquals(allow,legacy.getInt());
        }
        assertEquals(64,iso.getInt());
        assertEquals(16,iso.getInt(136));
        assertEquals("SHA-512",text(iso,156));
        ByteBuffer filter=one(sheet,161);
        for (int value:new int[]{0,1,0,1}) assertEquals(value,filter.getInt());
        assertEquals(0,one(sheet,162).remaining());
    }

    @Test public void binaryDropdownUsesNameAndOneHiddenSource() throws Exception {
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try (WorkbookWriter book=new XlsbWriter(out)) {
            Dropdown choices=Dropdown.of("North","South").error("Invalid","Pick one");
            book.sheet("Orders").dropdownColumn("B",2,choices).row("Order","Warehouse")
                .row(1,Cell.of("North").unlocked()).protect();
            book.sheet("Second").dropdown("A2:A5",choices);
        }
        Map<String,byte[]> parts=unzip(out.toByteArray());
        byte[] book=parts.get("xl/workbook.bin"), sheet=parts.get(SHEET);
        assertEquals(1,records(book,0x9c).get(2).getInt(0));
        ByteBuffer name=one(book,39);
        assertEquals("_sw_list_1",text(name,9));
        assertEquals(15,name.getInt());
        assertEquals(0x3b,name.get());
        assertEquals(2,name.getShort());
        assertEquals(2,one(book,362).getInt(32));
        assertEquals(1,one(sheet,573).getInt(14));
        ByteBuffer rule=one(sheet,64);
        assertEquals(0x80103,rule.getInt());
        for (int expected:new int[]{1,1,1048575,1,1}) assertEquals(expected,rule.getInt());
        assertEquals("Invalid",text(rule,24));
        assertEquals("Pick one",text(rule,rule.position()));
        assertEquals(-1,rule.getInt());
        assertEquals(-1,rule.getInt());
        assertEquals(5,rule.getInt());
        assertEquals(0x23,rule.get());
        assertEquals(1,rule.getInt());
        assertEquals(2,records(parts.get("xl/worksheets/sheet3.bin"),6).size());
        List<ByteBuffer> styles=records(parts.get("xl/styles.bin"),0x2f);
        assertEquals(0,styles.get(styles.size()-1).get(13)&16);
    }

    @Test public void binaryFormulasAndLinksHaveSeparateRecords() throws Exception {
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try (WorkbookWriter book=new XlsbWriter(out)) {
            book.sheet("Test").row(1,2,Cell.formula("SUM($A$1:B1)",3),
                Cell.link("https://example.org","View"),Cell.nativeLink("#Test!A1","Jump"),
                Cell.nativeLink("https://example.org#item","Item"),Cell.formula("B1>A1",true));
        }
        Map<String,byte[]> parts=unzip(out.toByteArray());
        byte[] data=parts.get(SHEET);
        ByteBuffer num=one(data,9);
        assertEquals(3,num.getDouble(8),0);
        assertEquals(2,num.getShort(16));
        assertEquals(17,num.getInt(18));
        assertEquals(0x25,num.get(22));
        assertEquals(0,num.getShort(31));
        assertEquals(0xc001,num.getShort(33)&0xffff);
        assertEquals(4,num.getShort(37));
        assertEquals(1,one(data,10).get(8));
        ByteBuffer formula=one(data,8);
        assertEquals("View",text(formula,8));
        assertEquals(359,formula.getShort(formula.limit()-6));
        List<ByteBuffer> links=records(data,494);
        assertEquals(2,links.size());
        assertEquals("",text(links.get(0),16));
        assertEquals("'Test'!A1",text(links.get(0),20));
        assertEquals("rId2",text(links.get(1),16));
        assertEquals("item",text(links.get(1),28));
        assertTrue(new String(parts.get("xl/worksheets/_rels/sheet1.bin.rels"),StandardCharsets.UTF_8)
            .contains("Target='https://example.org'"));
    }

    @Test public void binaryCompilerRejectsUnsupportedSyntaxBeforeWritingCells() {
        for (String expression:Arrays.asList("A1+","Unknown(1)","XFE1","A1048577","SUM(A1:)",
                "SUM()","ROUND(3)","1 2","1e999","'Other'!A1"))
            assertThrows(SheetWeaveException.class,()->BinaryFormula.encode(new Formula(expression,null)));
        for (String expression:Arrays.asList("ROUND(A1*B1,2)","SUM(B2:B12)","IF(A2>=1,\"Y\",\"N\")",
                "HYPERLINK(\"https://example.org/\"&A1,\"Open\")","(3+4)*-2.5%","TRUE"))
            assertTrue(BinaryFormula.encode(new Formula(expression,null)).size()>0);
    }

    @Test public void xmlLinksCompileToBinaryFormulasAndNativeRelationships() throws Exception {
        String xml="<sw:workbook xmlns:sw='urn:sheetweave'><sw:sheet name='Test'>"
            +"<table><tr><td><a sw:href='url'>Open</a></td></tr></table>"
            +"<sw:details data='items'><sw:column header='Name' field='id' type='native' "
            +"href-template='https://example.org/{id}'/></sw:details></sw:sheet></sw:workbook>";
        byte[] file=SheetWeave.create().template(xml).format(ExcelFormat.XLSB)
            .bind("url","https://example.org").bind("items",Collections.singletonList(
                Collections.singletonMap("id","A/B"))).build();
        Map<String,byte[]> parts=unzip(file);
        ByteBuffer formula=one(parts.get(SHEET),8);
        assertEquals("Open",text(formula,8));
        assertEquals(359,formula.getShort(formula.limit()-6));
        assertEquals(2,one(parts.get(SHEET),494).getInt());
        assertTrue(new String(parts.get("xl/worksheets/_rels/sheet1.bin.rels"),StandardCharsets.UTF_8)
            .contains("https://example.org/A%2FB"));
    }
}
