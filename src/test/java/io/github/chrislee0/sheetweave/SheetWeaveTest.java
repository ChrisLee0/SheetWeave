package io.github.chrislee0.sheetweave;

import org.junit.Test;
import static org.junit.Assert.*;
import java.io.*;
import java.nio.file.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

public class SheetWeaveTest {
    private static String wrap(String body) {
        return "<sw:workbook xmlns:sw='urn:sheetweave'><sw:sheet name='Report'>" + body + "</sw:sheet></sw:workbook>";
    }
    private static Map<String, Object> order(String name, String amount, boolean visible) {
        Map<String, Object> row = new HashMap<String, Object>();
        row.put("customer", name); row.put("amount", new BigDecimal(amount)); row.put("visible", visible); return row;
    }
    private void fails(String template, String message) {
        try { SheetWeave.create().template(template).build(); fail("Expected failure"); }
        catch (SheetWeaveException ex) { assertTrue(ex.getMessage(), ex.getMessage().contains(message)); }
    }
    @Test public void roundTripNestedStylesLoopsMergesAndBranches() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        SheetWeave.create().templateResource("sales.sw.xml").stylesheetResource("sales.scss")
            .bind("orders", Arrays.asList(order("A", "12345.67", true), order("hidden", "9", false), order("B", "100", true)))
            .bind("showNote", true).bind("note", "已复核").writeTo(out);
        String sheet = part(out.toByteArray(), "worksheets/sheet1.xml");
        String styles = part(out.toByteArray(), "styles.xml");
        for (String value : Arrays.asList("count='4'", "A3:A4", "B3:C3", "A7:C7", ">A<", ">12345.67<", "大额", "普通",
                "备注：已复核", "width='22.7109375'", "ySplit='4'")) assertTrue(value, sheet.contains(value));
        assertFalse(sheet.contains("hidden"));
        assertTrue(styles.contains("#,##0.00"));
        assertTrue(styles.contains("FF305496"));
    }

    private String part(byte[] bytes, String path) throws Exception {
        try (java.util.zip.ZipInputStream zip = new java.util.zip.ZipInputStream(new ByteArrayInputStream(bytes))) {
            java.util.zip.ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (!entry.getName().equals("xl/"+path)) continue;
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buffer = new byte[4096];
                int n;
                while ((n=zip.read(buffer))!=-1) out.write(buffer,0,n);
                javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder()
                    .parse(new ByteArrayInputStream(out.toByteArray()));
                return out.toString("UTF-8");
            }
            throw new AssertionError(path);
        }
    }

    @Test public void singlePassWithFooter() throws Exception {
        for (SheetWeave.Mode mode : SheetWeave.Mode.values()) {
            Iterable<Integer> data = new Iterable<Integer>() {
                boolean used;
                public Iterator<Integer> iterator() {
                    assertFalse(used);
                    used=true;
                    return Arrays.asList(1,2,3).iterator();
                }
            };
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            SheetWeave.create().mode(mode).template(wrap("<table><tr sw:each='n : data'><td sw:value='n'/></tr></table><sw:text>End</sw:text>"))
                .bind("data",data).writeTo(out);
            String xml=part(out.toByteArray(),"worksheets/sheet1.xml");
            assertTrue(xml.contains("r='A4'") && xml.contains(">End<"));
        }
    }

    @Test public void directWriter() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (XlsxWriter book = new XlsxWriter(out)) {
            book.sheet("One").freeze(1,2).title("A&B",2).row(true,1);
            book.sheet("Two").row("=1+1");
        }
        assertTrue(part(out.toByteArray(),"worksheets/sheet1.xml").contains("topLeftCell='B3'"));
        assertTrue(part(out.toByteArray(),"worksheets/sheet2.xml").contains("=1+1"));
    }
    @Test public void preservesTypesAndDoesNotInterpretFormulaStrings() throws Exception {
        String template = wrap("<table><tr><td sw:value='number'/><td sw:value='date' class='date'/><td sw:value='flag'/><td sw:value='empty'/><td sw:value='text'/></tr></table>");
        byte[] bytes = SheetWeave.create().template(template)
            .stylesheet(".date { -excel-number-format: 'yyyy-mm-dd'; }")
            .bind("number", new BigDecimal("12.50")).bind("date", LocalDate.of(2026, 11, 3))
            .bind("flag", true).bind("empty", null).bind("text", "=1+1").build();
        String xml=part(bytes,"worksheets/sheet1.xml");
        for (String token : Arrays.asList(">12.50<", ">46329<", "t='b'><v>1", "r='D1' s='0'/>", "t='inlineStr'", ">=1+1<"))
            assertTrue(token,xml.contains(token));
    }
    @Test public void reusesStylesAcrossThousandsOfCells() throws Exception {
        List<Integer> rows = new ArrayList<Integer>(); for (int i = 0; i < 2000; i++) rows.add(i);
        byte[] bytes = SheetWeave.create().template(wrap("<table><tr sw:each='item : items'><td sw:value='item' class='number'/></tr></table>"))
            .stylesheet(".number { -excel-number-format: '0'; }").bind("items", rows).build();
        String xml=part(bytes,"worksheets/sheet1.xml");
        assertTrue(part(bytes,"styles.xml").contains("<cellXfs count='2'"));
        assertTrue(xml.contains("r='A2000'"));
    }
    @Test public void falseRegionDoesNotReserveRows() throws Exception {
        byte[] bytes = SheetWeave.create().template(wrap("<sw:text sw:if='false'>hidden</sw:text><sw:text>visible</sw:text>")).build();
        String xml=part(bytes,"worksheets/sheet1.xml");
        assertTrue(xml.contains("r='A1'") && xml.contains(">visible<") && !xml.contains(">hidden<"));
    }
    @Test public void rejectsExternalEntities() {
        fails("<!DOCTYPE x [<!ENTITY xxe SYSTEM 'file:///etc/passwd'>]>" + wrap("<sw:text>&xxe;</sw:text>"), "Invalid XML template");
    }
    @Test public void rejectsOverlap() {
        fails(wrap("<table><tr><td>A</td><td rowspan='2'>B</td></tr><tr><td colspan='2'>bad</td></tr></table>"), "Overlapping");
    }
    @Test public void rejectsCellDeletion() {
        fails(wrap("<table><tr><td sw:if='false'>bad</td></tr></table>"), "sw:if");
    }
    @Test public void rejectsUnknownField() {
        fails(wrap("<sw:text sw:value='typo'/>"), "Unknown property");
    }
    @Test public void rejectsUnknownElements() {
        fails(wrap("<script/>"), "script");
    }
    @Test public void rejectsExcessNumericPrecision() {
        fails(wrap("<sw:text sw:value='1234567890123456'/>"), "15 significant digits");
    }
    @Test public void rejectsExcelBounds() {
        fails(wrap("<table><tr><td colspan='16385'>bad</td></tr></table>"), "16385");
    }
    @Test public void doesNotCloseCallerStream() throws Exception {
        final boolean[] closed = {false};
        OutputStream out = new ByteArrayOutputStream() { @Override public void close() { closed[0] = true; } };
        SheetWeave.create().template(wrap("<sw:text>Hello</sw:text>")).writeTo(out);
        assertFalse(closed[0]);
    }
    @Test public void loopStateAndConditions() throws Exception {
        byte[] bytes = SheetWeave.create().template(wrap("<table><tr sw:each='item : items' sw:index='loop' sw:if='item > 1'><td sw:value='loop.number'/></tr></table>"))
            .bind("items", Arrays.asList(1, 2, 3)).build();
        String xml=part(bytes,"worksheets/sheet1.xml");
        assertTrue(xml.contains("r='A1' s='0'><v>2<"));
    }
    @Test public void rejectsInvalidStyleValues() {
        try { SheetWeave.create().template(wrap("<sw:text>Hello</sw:text>"))
            .stylesheet("text { color: notacolor; }").build(); fail(); }
        catch (SheetWeaveException ex) { assertTrue(ex.getMessage().contains("#RRGGBB")); }
    }
    @Test public void rejectsMethodsAndClassAccess() {
        fails(wrap("<sw:text sw:value='Runtime.exec()'/>"), "Unsupported expression");
        fails(wrap("<sw:text sw:value='class'/>"), "Forbidden property");
    }
    @Test public void rowSpanReservesSpaceBeforeNextBlock() throws Exception {
        byte[] bytes = SheetWeave.create().template(wrap("<table><tr><td rowspan='3'>A</td></tr></table><sw:text>After</sw:text>")).build();
        String xml=part(bytes,"worksheets/sheet1.xml");
        assertTrue(xml.contains("r='A4'") && xml.contains(">After<"));
    }

    @Test public void rejectsInvalidStructureBeforeStreaming() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Iterable<Integer> data = () -> { throw new AssertionError("cursor opened"); };
        String body = "<table><tr sw:each='i : items'><td/></tr></table>\n"
            + "<table sw:if='false'><td/></table>";
        try {
            SheetWeave.create().mode(SheetWeave.Mode.STREAMING).bind("items", data)
                .template(wrap(body)).writeTo(out);
            fail();
        } catch (SheetWeaveException e) {
            assertTrue(e.getMessage(), e.getMessage().contains("line 2, column "));
            assertEquals(0, out.size());
        }
    }

    @Test public void schemaChecksConstraintsWithoutData() {
        for (String body : Arrays.asList("<table><tr sw:each='orders'/></table>",
                "<sw:text><sw:out/></sw:text>", "<sw:text span='0'/>",
                "<sw:text><sw:choose><sw:otherwise/></sw:choose></sw:text>",
                "<table><tr><td rowspan='1048577'/></tr></table>")) {
            fails(wrap(body), "Invalid XML template at line");
        }
        SheetWeave.create().template(wrap("<table><tr sw:each='item : orders'><td sw:value='item.id'/></tr></table>"))
            .validateTemplate();
    }

    @Test public void bundledSchemaWorksOfflineWithAlternatePrefix() throws Exception {
        String xml = wrap("<sw:text sw:value='title'/>").replace("sw:", "r:").replace("xmlns:sw=", "xmlns:r=")
            .replace("<r:workbook ", "<r:workbook xmlns:xsi='http://www.w3.org/2001/XMLSchema-instance' "
                + "xsi:schemaLocation='urn:sheetweave file:///nonexistent.xsd' ");
        byte[] result = SheetWeave.create().template(xml).bind("title", "Offline").build();
        assertTrue(part(result, "worksheets/sheet1.xml").contains(">Offline<"));
    }
    @Test public void inlineRunsAndSheetOptionsInBothModes() throws Exception {
        String xml = "<sw:workbook xmlns:sw='urn:sheetweave'><sw:property name='Owner' value='R&amp;D'/>"
            + "<sw:sheet name='Test' show-grid-lines='false'><sw:ignore-error range='A1:A9' type='numberStoredAsText'/>"
            + "<table><tr><td>0001</td><td>Hi <span class='red'><sw:out value='user'/>"
            + "<span class='bold'>!</span></span> end</td></tr></table></sw:sheet></sw:workbook>";
        for (SheetWeave.Mode mode:SheetWeave.Mode.values()) {
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            SheetWeave.create().template(xml).mode(mode).bind("user","A&B")
                .stylesheet(".red {color:#FF0000;} .bold {font-weight:bold;}").writeTo(out);
            String data=part(out.toByteArray(),"worksheets/sheet1.xml");
            assertTrue(data.contains("showGridLines='0'"));
            assertTrue(data.contains("sqref='A1:A9' numberStoredAsText='1'"));
            assertTrue(data.indexOf("<ignoredErrors>")>data.indexOf("</sheetData>"));
            assertEquals(4,data.split("<r>").length-1);
            assertEquals(2,data.split("FFFF0000").length-1);
            assertTrue(data.contains("<b val='1'/>"));
            assertTrue(data.contains(">Hi </t>") && data.contains(">A&amp;B</t>") && data.contains("> end</t>"));
            assertTrue(new String(out.toByteArray(),java.nio.charset.StandardCharsets.ISO_8859_1).contains("docProps/custom.xml"));
        }
    }

    @Test public void ignoreAllChecksIsSheetLocalAndDoesNotExpandData() throws Exception {
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try (XlsxWriter book=new XlsxWriter(out)) {
            book.sheet("First").ignoreErrors("B1",IgnoredError.FORMULA).row("001")
                .ignoreErrors().ignoreErrors().ignoreErrors("C2",IgnoredError.EVAL_ERROR);
            book.sheet("Second").row("002");
        }
        String data=part(out.toByteArray(),"worksheets/sheet1.xml");
        assertEquals(1,data.split("<ignoredError ").length-1);
        assertTrue(data.contains("sqref='A1:XFD1048576'"));
        assertEquals(1,data.split("<c ").length-1);
        assertTrue(data.contains(">001</t>"));
        for (IgnoredError check:IgnoredError.values()) assertTrue(data.contains(" "+check.xml+"='1'"));
        assertFalse(part(out.toByteArray(),"worksheets/sheet2.xml").contains("<ignoredErrors>"));
    }

    @Test public void templateIgnoreAllRequiresBothAttributesOrNeither() throws Exception {
        for (SheetWeave.Mode mode:SheetWeave.Mode.values()) {
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            SheetWeave.create().template(wrap("<sw:ignore-error/><sw:text>001</sw:text>"))
                .mode(mode).writeTo(out);
            assertTrue(part(out.toByteArray(),"worksheets/sheet1.xml").contains("sqref='A1:XFD1048576'"));
        }
        for (String attr:Arrays.asList("range='A1'", "type='formula'")) {
            try { SheetWeave.create().template(wrap("<sw:ignore-error "+attr+"/>")).compile(); fail(attr); }
            catch (SheetWeaveException expected) { assertTrue(expected.getMessage().contains("range and type")); }
        }
    }

    @Test public void directRichRowsAndErrorChecks() throws Exception {
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try (XlsxWriter book=new XlsxWriter(out)) {
            Sheet sheet=book.sheet("Report").hideGridLines().freeze(1,1);
            sheet.row(Cell.of(RichText.create().append("X",f->f.family("Arial").bold().italic().fontSize(16)))
                .attribute("color","#123456"));
            sheet.ignoreErrors("a1",IgnoredError.FORMULA).ignoreErrors("A1",IgnoredError.EVAL_ERROR);
            for (String bad:Arrays.asList("A0","XFE1","B2:A1","A1048577","A1'")) {
                try { sheet.ignoreErrors(bad,IgnoredError.FORMULA); fail(bad); }
                catch (SheetWeaveException expected) { assertTrue(expected.getMessage().contains("range")); }
            }
            try { sheet.showGridLines(true); fail(); }
            catch (SheetWeaveException expected) { assertTrue(expected.getMessage().contains("gridlines")); }
        }
        String xml=part(out.toByteArray(),"worksheets/sheet1.xml");
        assertTrue(xml.contains("topLeftCell='B2'") && xml.contains("showGridLines='0'"));
        assertTrue(xml.contains("<rFont val='Arial'/><b val='1'/><i val='1'/>"));
        assertTrue(xml.contains("FF123456") && xml.contains("<i val='1'/>") && xml.contains("<sz val='16'/>"));
        assertTrue(xml.contains("sqref='A1' evalError='1' formula='1'"));
    }

    @Test public void richTextLengthIsCheckedAcrossRuns() {
        RichText text=RichText.create().append(new String(new char[32767]).replace((char)0,'a'));
        try { text.append("x"); fail(); }
        catch (SheetWeaveException expected) { assertTrue(expected.getMessage().contains("limit")); }
    }

    @org.junit.Rule public org.junit.rules.TemporaryFolder folder = new org.junit.rules.TemporaryFolder();

    @Test public void stagedTransferAndCleanup() throws Exception {
        Path dir = folder.getRoot().toPath().resolve("nested");
        SheetWeave report = SheetWeave.create().mode(SheetWeave.Mode.TEMP_FILE)
            .tempDirectory(dir).template(wrap("<sw:text>Hello</sw:text>"));
        ByteArrayOutputStream out = new ByteArrayOutputStream() {
            @Override public void close() { fail("caller owns destination"); }
        };
        report.writeTo(out);
        assertTrue(part(out.toByteArray(),"worksheets/sheet1.xml").contains("Hello"));
        assertEquals(0, dir.toFile().list().length);
        try (TempWorkbook first = report.stage(); TempWorkbook second = report.stage()) {
            assertTrue(second.size() > 0);
            assertEquals(2, dir.toFile().list().length);
            out.reset();
            first.writeTo(out);
            assertEquals(first.size(),out.size());
        }
        assertEquals(0, dir.toFile().list().length);
    }

    @Test public void stagedFailuresLeaveNoTemporaryFiles() throws Exception {
        Path dir = folder.getRoot().toPath();
        SheetWeave report = SheetWeave.create().mode(SheetWeave.Mode.TEMP_FILE).tempDirectory(dir);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            report.template(wrap("<sw:text>Hello</sw:text><sw:text sw:value='missing'/>")).writeTo(out);
            fail();
        } catch (SheetWeaveException expected) { assertEquals(0, out.size()); }
        assertEquals(0, dir.toFile().list().length);
        try {
            report.template(wrap("<sw:text>Hello</sw:text>")).writeTo(new OutputStream() {
                public void write(int value) throws IOException {
                    assertEquals(1, dir.toFile().list().length);
                    throw new IOException("disconnect");
                }
            });
            fail();
        } catch (IOException expected) { assertEquals("disconnect",expected.getMessage()); }
        assertEquals(0, dir.toFile().list().length);
        try {
            TempWorkbook.generate(dir, stream -> { throw new java.util.concurrent.CancellationException(); });
            fail();
        } catch (java.util.concurrent.CancellationException expected) {
            assertEquals(0, dir.toFile().list().length);
        }
    }

    @Test public void startupRecoveryOnlyRemovesExpiredStagingFiles() throws Exception {
        Path dir = folder.getRoot().toPath();
        Path old = Files.createFile(dir.resolve("sheetweave-123.xlsx.part"));
        Files.setLastModifiedTime(old,java.nio.file.attribute.FileTime.fromMillis(1000));
        Files.createFile(dir.resolve("sheetweave-456.xlsx.part"));
        Files.createFile(dir.resolve("other.xlsx.part"));
        assertEquals(1,TempWorkbook.cleanupBefore(dir,java.time.Instant.ofEpochMilli(2000)));
        assertFalse(Files.exists(old));
        assertEquals(2,dir.toFile().list().length);
    }

    @Test public void customFormatsAcrossOutputModes() throws Exception {
        for (SheetWeave.Mode mode:SheetWeave.Mode.values()) {
            ByteArrayOutputStream output=new ByteArrayOutputStream();
            SheetWeave.create().mode(mode).template(wrap("<table><tr>"
                +"<td class='money' sw:value='price'/><td class='date' sw:value='day'/>"
                +"<td class='date' sw:value='clock' format='hh:mm:ss.000'/>"
                +"<td sw:value='rate' format='0.00%'/><td sw:value='rate' format='0.00%'/></tr></table>"))
                .stylesheet(".money { -excel-number-format: '#,##0.00;[Red](#,##0.00);\"-\"'; }"
                    +".date { -excel-date-format: 'dd/mm/yyyy'; }")
                .bind("price",new BigDecimal("-1234.567")).bind("day",LocalDate.of(1900,3,1))
                .bind("clock",java.time.LocalTime.NOON).bind("rate",0.125).writeTo(output);
            String styles=part(output.toByteArray(),"styles.xml");
            String sheet=part(output.toByteArray(),"worksheets/sheet1.xml");
            assertTrue(styles.contains("<numFmts count='4'>"));
            assertTrue(styles.contains("#,##0.00;[Red](#,##0.00);&quot;-&quot;"));
            assertTrue(styles.contains("dd/mm/yyyy") && styles.contains("hh:mm:ss.000") && styles.contains("0.00%"));
            assertFalse(sheet.contains("inlineStr"));
            for (String v:Arrays.asList("-1234.567","61","0.5","0.125")) assertTrue(sheet.contains("<v>"+v+"</v>"));
            assertTrue(sheet.contains("r='C1' s='3'") && sheet.contains("r='E1' s='4'"));
        }
    }

    @Test public void javaFormatsAndTimeDefaults() throws Exception {
        ByteArrayOutputStream output=new ByteArrayOutputStream();
        try (XlsxWriter book=new XlsxWriter(output)) {
            book.sheet("Data").row(Cell.of(42).numberFormat("000000"),
                Cell.of(LocalDate.of(1900,2,28)).dateFormat("dd-mmm-yyyy"),
                java.time.LocalTime.NOON, Cell.of("001").numberFormat("00000"));
        }
        String styles=part(output.toByteArray(),"styles.xml");
        String xml=part(output.toByteArray(),"worksheets/sheet1.xml");
        assertTrue(styles.contains("000000") && styles.contains("dd-mmm-yyyy") && styles.contains("hh:mm:ss"));
        assertTrue(xml.contains("<v>59</v>") && xml.contains(">001</t>"));
    }
    @Test public void mergedRgbPerimeterInAllModes() throws Exception {
        for (SheetWeave.Mode mode:SheetWeave.Mode.values()) {
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            SheetWeave.create().mode(mode).template(wrap("<table><tr><td class='box' rowspan='3' colspan='3'>X</td><td>A</td></tr>"
                +"<tr><td>B</td></tr></table><sw:text>End</sw:text>"))
                .stylesheet(".box { border-color: rgb(30, 144, 255); border-style: medium; color: WHITE; background-color: Navy; }")
                .writeTo(out);
            String data=part(out.toByteArray(),"worksheets/sheet1.xml");
            String styles=part(out.toByteArray(),"styles.xml");
            assertTrue(styles.contains("FFFFFFFF") && styles.contains("FF000080"));
            assertEquals(12,styles.split("FF1E90FF").length-1);
            for (String cell:Arrays.asList("A1","B1","C1","A2","C2","D2","A3","B3","C3","A4"))
                assertTrue(cell,data.contains("r='"+cell+"'"));
            assertFalse(data.contains("r='B2'"));
            assertTrue(data.indexOf("r='C2'")<data.indexOf("r='D2'"));
        }
    }
    @Test public void namedBordersAndRichText() throws Exception {
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try (XlsxWriter book=new XlsxWriter(out)) {
            book.sheet("Data").title(Cell.of("Title").attribute("border-color","DodgerBlue"),3)
                .row(Cell.of("test").attribute("border-color","#1E90FF"),
                    RichText.create().append("OK",f->f.color("green")));
        }
        assertTrue(part(out.toByteArray(),"styles.xml").contains("FF1E90FF"));
        assertTrue(part(out.toByteArray(),"worksheets/sheet1.xml").contains("FF008000"));
    }

    @Test public void freezeTopRowPreservesColumnsAndValidatesTiming() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (XlsxWriter book = new XlsxWriter(out)) {
            book.sheet("First").width(12).freezeTopRow().row("Title");
            book.sheet("Three").freeze(2, 1).freezeTopRow(3).row("Title");
            Sheet sheet = book.sheet("Clear").freeze(1, 2).freezeTopRow(0);
            for (int invalid : new int[]{-1, 1048576}) {
                try { sheet.freezeTopRow(invalid); fail(); }
                catch (SheetWeaveException expected) { assertTrue(expected.getMessage().contains("freeze")); }
            }
            sheet.row("Title");
            try { sheet.freezeTopRow(); fail(); }
            catch (SheetWeaveException expected) { assertTrue(expected.getMessage().contains("freeze")); }
        }
        String first = part(out.toByteArray(),"worksheets/sheet1.xml");
        assertTrue(first.contains("topLeftCell='A2'") && first.contains("width='12.7109375'"));
        assertTrue(part(out.toByteArray(),"worksheets/sheet2.xml").contains("topLeftCell='C4'"));
        assertTrue(part(out.toByteArray(),"worksheets/sheet3.xml").contains("topLeftCell='B1'"));
    }
    @Test public void widthRoundTripNeverRoundsDown() {
        for (int p=1;p<=1785;p++) {
            double raw=ColumnWidths.rawForPixels(p);
            assertEquals(p,(int)((256*raw+128/7)*7/256));
        }
        for (int i=1;i<=25429;i++) {
            int p=ColumnWidths.pixelsForCharacters(i/100.0);
            assertTrue(ColumnWidths.displayedHundredths(p)>=i);
            assertTrue(ColumnWidths.displayedHundredths(p-1)<i);
        }
        assertEquals(89,ColumnWidths.pixelsForCharacters(12));
        assertEquals(90,ColumnWidths.pixelsForCharacters(12.01));
        assertEquals(91,ColumnWidths.pixelsForCharacters(12.285));
        assertEquals(6,ColumnWidths.pixelsForCharacters(0.5));
    }

    @Test public void widthUnitsAndBounds() throws Exception {
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try (XlsxWriter book=new XlsxWriter(out)) {
            Sheet s=book.sheet("Data");
            for (double value:new double[]{0,-1,254.30,255,Double.NaN,Double.POSITIVE_INFINITY}) {
                try { s.width(12,value); fail(); } catch(SheetWeaveException expected) { }
            }
            s.width(12).widthPixels(100).widthRaw(12);
        }
        String data=part(out.toByteArray(),"worksheets/sheet1.xml");
        assertTrue(data.contains("min='1' max='1' width='12.7109375'"));
        assertTrue(data.contains("min='2' max='2' width='14.28515625'"));
        assertTrue(data.contains("min='3' max='3' width='12.0'"));
        String prefix="<sw:workbook xmlns:sw='urn:sheetweave'><sw:sheet name='A' ";
        String suffix="/></sw:workbook>";
        fails(prefix+"widths='12' widths-raw='12'"+suffix,"only one");
        fails(prefix+"widths-pixels='1786'"+suffix,"Pixel width");
        for (String attr:Arrays.asList("widths-raw='12'","widths-pixels='84'")) {
            byte[] bytes=SheetWeave.create().template(prefix+attr+suffix).build();
            assertTrue(part(bytes,"worksheets/sheet1.xml").contains("width='12.0'"));
        }
    }

    @Test public void headerWidthsFollowLabelsAfterTitle() throws Exception {
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        Header[] columns={Header.of("ID",12),Header.of("Note"),Header.pixels("Owner",84),Header.raw("Due",15)};
        try (XlsxWriter book=new XlsxWriter(out)) {
            book.sheet("Data").freezeTopRow(2).title("Report",columns.length)
                .header(columns).row("001","ok","A","today");
            book.sheet("Second").header(Collections.singletonMap("color","navy"),columns);
        }
        String xml=part(out.toByteArray(),"worksheets/sheet1.xml");
        assertTrue(xml.indexOf("<cols>")<xml.indexOf("<sheetData>"));
        assertTrue(xml.contains("min='1' max='1' width='12.7109375'"));
        assertFalse(xml.contains("<col min='2'"));
        assertTrue(xml.contains("min='3' max='3' width='12.0'"));
        assertTrue(xml.contains("min='4' max='4' width='15.0'"));
        assertTrue(xml.contains("r='C2'") && xml.contains(">Owner</t>"));
    }

    @Test public void templateHeaderWidthsAccountForSpans() throws Exception {
        String body="<sw:text>Title</sw:text><table><thead><tr><th width='12' rowspan='2'>ID</th>"
            +"<th colspan='2'>Details</th></tr><tr><th width-pixels='84'>Name</th>"
            +"<th width-raw='15'>Date</th></tr></thead><tr sw:each='x : data'><td sw:value='x'/></tr></table>";
        for (SheetWeave.Mode mode:SheetWeave.Mode.values()) {
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            SheetWeave.create().mode(mode).template(wrap(body)).bind("data",Arrays.asList("value")).writeTo(out);
            String xml=part(out.toByteArray(),"worksheets/sheet1.xml");
            assertTrue(xml.contains("min='1' max='1' width='12.7109375'"));
            assertTrue(xml.contains("min='2' max='2' width='12.0'"));
            assertTrue(xml.contains("min='3' max='3' width='15.0'"));
            assertTrue(xml.contains(">value</t>"));
        }
        fails(wrap("<table><tr><th width='10' width-raw='11'/></tr></table>"),"only one");
        fails(wrap("<table><tr><th width='10'/></tr><tr><th width='11'/></tr></table>"),"Conflicting widths");
    }

    public static final class Probe {
        int calls;
        public String getName() { calls++; return "getter-" + calls; }
        public String getUnused() { throw new AssertionError("unselected branch"); }
    }

    @Test public void compiledReadersFetchCurrentValuesAndSkipInactiveBranches() throws Exception {
        String template = wrap("<table><tr sw:each='o : data'><td sw:value='o.name'/>"
                + "<td><sw:choose><sw:when test='true'>ok</sw:when>"
                + "<sw:otherwise><sw:out value='o.unused'/></sw:otherwise></sw:choose></td></tr></table>");
        Probe bean = new Probe();
        Object[] data = {bean, Collections.singletonMap("name", "mapped"), bean};
        byte[] bytes = SheetWeave.create().template(template).bind("data", data).build();
        String xml = part(bytes, "worksheets/sheet1.xml");
        assertEquals(2, bean.calls);
        assertTrue(xml.contains(">getter-1<") && xml.contains(">mapped<") && xml.contains(">getter-2<"));
    }

    @Test public void primitiveArrayLoopsKeepAliasesLocal() throws Exception {
        String template = wrap("<table><tr sw:each='x : numbers' sw:index='p' sw:if='p.even'>"
                + "<td sw:value='p.number'/><td sw:value='x'/></tr></table>"
                + "<sw:text sw:value='x'/><sw:text sw:value='p'/>");
        byte[] bytes = SheetWeave.create().template(template).bind("numbers", new int[]{11,22,33,44})
                .bind("x", "outer-item").bind("p", "outer-index").build();
        String xml = part(bytes, "worksheets/sheet1.xml");
        assertTrue(xml.contains("<v>2</v>") && xml.contains("<v>22</v>"));
        assertTrue(xml.contains("<v>4</v>") && xml.contains("<v>44</v>"));
        assertFalse(xml.contains("<v>33</v>"));
        assertTrue(xml.contains(">outer-item<") && xml.contains(">outer-index<"));
    }

    @Test public void hiddenHeadersDoNotReserveGridSpace() throws Exception {
        String template = wrap("<table><thead sw:if='false'><tr><th rowspan='4' width='30'>skip</th></tr></thead>"
                + "<tr><th width='12' rowspan='2'>ID</th><th width='20'>Name</th></tr>"
                + "<tr><td>second</td></tr></table><sw:text>End</sw:text>");
        String xml = part(SheetWeave.create().template(template).build(), "worksheets/sheet1.xml");
        assertTrue(xml.contains("min='1' max='1' width='12.7109375'"));
        assertTrue(xml.contains("r='B2'") && xml.contains("r='A3'"));
        assertFalse(xml.contains(">skip<"));
    }

    @Test public void xmlEscapingHandlesLiteralExcelEscapesAndSurrogatePairs() throws Exception {
        String source = "a&b\r<>'\"_x000D_\ud83d\ude80";
        String xml = part(SheetWeave.create().template(wrap("<sw:text sw:value='s'/>"))
                .bind("s", source).build(), "worksheets/sheet1.xml");
        assertTrue(xml.contains("a&amp;b&#13;&lt;&gt;&apos;&quot;_x005F_x000D_\ud83d\ude80"));
        for (String invalid : Arrays.asList("\ud800", "\udc00", "\u0001", "\uffff")) {
            try {
                SheetWeave.create().template(wrap("<sw:text sw:value='s'/>")).bind("s", invalid).build();
                fail("Invalid XML accepted");
            } catch (SheetWeaveException expected) {
                assertEquals("Invalid XML character", expected.getMessage());
            }
        }
    }

    @Test public void rejectedValueDoesNotLeavePartialXmlWhenCallerContinues() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (XlsxWriter book = new XlsxWriter(out)) {
            Sheet sheet = book.sheet("Data");
            try { sheet.row(Double.NaN); fail(); }
            catch (SheetWeaveException expected) { assertTrue(expected.getMessage().contains("finite")); }
            sheet.row("next");
        }
        assertTrue(part(out.toByteArray(), "worksheets/sheet1.xml").contains(">next<"));
    }

    @Test public void protectedFilterTracksFinalRowsAndExcludesTitles() throws Exception {
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try (WorkbookWriter book=ExcelFormat.XLSX.writer(out)) {
            book.sheet("Orders").protect("edit-secret").autoFilter(2)
                .title("Orders",2).row("ID","Name").row(1,"Lamp").row(2,"Desk");
            book.sheet("Fixed").autoFilter("A1:B2").protect().row("Item","Price").row("Desk",2).row("Total",2);
            book.sheet("Blank").autoFilter();
        }
        String xml=part(out.toByteArray(),"worksheets/sheet1.xml");
        assertTrue(xml.contains("algorithmName='SHA-512'") && !xml.contains("edit-secret"));
        assertTrue(xml.contains("autoFilter='0'"));
        assertTrue(xml.indexOf("</sheetData>") < xml.indexOf("<sheetProtection "));
        assertTrue(xml.indexOf("<sheetProtection ") < xml.indexOf("<autoFilter ref='A2:B4'/>"));
        assertTrue(xml.indexOf("<autoFilter ") < xml.indexOf("<mergeCells "));
        String fixed=part(out.toByteArray(),"worksheets/sheet2.xml");
        assertTrue(fixed.contains("autoFilter='0'") && fixed.contains("<autoFilter ref='A1:B2'/>"));
        assertFalse(fixed.contains("hashValue"));
        assertFalse(part(out.toByteArray(),"worksheets/sheet3.xml").contains("<autoFilter "));
    }

    @Test public void templateProtectionUsesRuntimePassword() throws Exception {
        String template=wrap("<sw:text>Header</sw:text>").replace("name='Report'",
            "name='Report' auto-filter='true' protect-with='editKey'");
        fails(template,"password binding");
        fails(template.replace("auto-filter", "filter-header='1' auto-filter"),"filter header");
        CompiledTemplate plan=SheetWeave.create().template(template).compile();
        for (SheetWeave.Mode mode:SheetWeave.Mode.values()) {
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            plan.render().bind("editKey","example").mode(mode).writeTo(out);
            String xml=part(out.toByteArray(),"worksheets/sheet1.xml");
            assertTrue(xml.contains("hashValue=") && xml.contains("<autoFilter ref='A1:A1'/>"));
        }
    }

    @Test public void wholeColumnsUseOneInlineRuleAndNoBlankCells() throws Exception {
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try (WorkbookWriter book=new XlsxWriter(out)) {
            Dropdown choices=Dropdown.of("North","South").error("A&B","Choose <one>").allowBlank(false);
            book.sheet("Orders").row("ID","Source","Destination").dropdownColumn("B",2,choices)
                .dropdownColumn("C",2,choices).ignoreErrors();
        }
        String xml=part(out.toByteArray(),"worksheets/sheet1.xml");
        assertEquals(1,xml.split("<row ").length-1);
        assertTrue(xml.contains("sqref='B2:B1048576 C2:C1048576'"));
        assertTrue(xml.contains("allowBlank='0'") && xml.contains("errorTitle='A&amp;B'"));
        assertTrue(xml.contains("error='Choose &lt;one&gt;'") && xml.contains("showErrorMessage='1'"));
        assertTrue(xml.contains("&quot;North,South&quot;"));
        assertTrue(xml.indexOf("<dataValidations ")<xml.indexOf("<ignoredErrors>"));
        assertFalse(part(out.toByteArray(),"workbook.xml").contains("definedNames"));
    }

    @Test public void sharedSourcesUseOneHiddenSheetAndAvoidNameCollisions() throws Exception {
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        List<String> values=new ArrayList<>(Arrays.asList("East, West","A&B"));
        Dropdown first=Dropdown.of(values);
        values.clear();
        try (WorkbookWriter book=new XlsxWriter(out)) {
            book.sheet("_SW_LISTS").dropdown("A1:A3",first)
                .dropdown("B1:B4",Dropdown.of(String.join("",Collections.nCopies(256,"x"))));
            book.sheet("Other").dropdown("C1",Dropdown.of("East, West","A&B").error("Title","Message"));
        }
        String book=part(out.toByteArray(),"workbook.xml");
        assertTrue(book.contains("name='_sw_lists_2' state='veryHidden'"));
        assertEquals(2,book.split("<definedName ").length-1);
        assertTrue(book.contains("!$A$1:$A$2") && book.contains("!$A$3:$A$3"));
        assertTrue(part(out.toByteArray(),"worksheets/sheet2.xml").contains("<formula1>_sw_list_1</formula1>"));
        String source=part(out.toByteArray(),"worksheets/sheet3.xml");
        assertEquals(1,source.split("East, West").length-1);
        assertTrue(source.contains("A&amp;B"));
    }

    @Test public void namedSourceCanUseAnExistingSheetWrittenLater() throws Exception {
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try (WorkbookWriter book=new XlsxWriter(out)) {
            book.sheet("Orders").dropdown("C2:C50",Dropdown.fromRange("Team's list","B2:B3"));
            book.sheet("Team's list").row("","Item").row("","A").row("","B");
        }
        String xml=part(out.toByteArray(),"workbook.xml");
        assertTrue(xml.contains("Team&apos;&apos;s list&apos;!$B$2:$B$3"));
        assertFalse(xml.contains("state='hidden'"));
        assertFalse(xml.contains("state='veryHidden'"));
        assertThrows(SheetWeaveException.class,()->Dropdown.fromRange("Source","A1:B2"));
        assertThrows(SheetWeaveException.class,()->Dropdown.of());
        assertThrows(SheetWeaveException.class,()->Dropdown.of("A").error("",""));
    }

    @Test public void detailDropdownUsesOnlyItsOwnBodyRows() throws Exception {
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        Details<String> layout=Details.<String>create().column("State",18,x->x)
            .dropdown(Dropdown.of("A","B")).unlocked();
        try (WorkbookWriter book=new XlsxWriter(out)) {
            book.sheet("Test").protect().title("Title",3).blocks(RowBlock.horizontal(1,
                RowBlock.lane(1,RowBlock.rows(Arrays.asList(new Object[]{1},new Object[]{2},new Object[]{3}))),
                RowBlock.lane(1,layout.rows(Collections.singletonList("A"))))).row("Total");
        }
        assertTrue(part(out.toByteArray(),"worksheets/sheet1.xml").contains("sqref='C3:C3'"));
        assertTrue(part(out.toByteArray(),"styles.xml").contains("<protection locked='0'/>"));
    }

    @Test public void templateDropdownBindingsAreIsolatedBetweenRenders() throws Exception {
        CompiledTemplate plan=SheetWeave.create().template(wrap(
            "<sw:dropdown range='D2:D9' options='options'/><sw:details data='rows'>"
            +"<sw:column header='Status' field='state' dropdown='options'/></sw:details>")).compile();
        for (String option:Arrays.asList("One","Two")) {
            byte[] bytes=plan.render().bind("options",Dropdown.of(option))
                .bind("rows",Collections.singletonList(Collections.singletonMap("state",option))).build();
            String xml=part(bytes,"worksheets/sheet1.xml");
            assertTrue(xml.contains("D2:D9 A2:A2"));
            assertTrue(xml.contains("&quot;"+option+"&quot;"));
        }
        String empty=part(plan.render().bind("options",Arrays.asList("A","B"))
            .bind("rows",Collections.emptyList()).build(),"worksheets/sheet1.xml");
        assertTrue(empty.contains("sqref='D2:D9'"));
    }

    @Test public void formulasAreExplicitAndPreserveCacheTypes() throws Exception {
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try (WorkbookWriter book=new XlsxWriter(out)) {
            book.sheet("Calc").row("=1+2",Cell.formula("=1+2",3),Cell.formula("1<2",true),
                Cell.formula("\"A&B\"","A&B"),Cell.formula("SUM(B1:B1)"));
        }
        String xml=part(out.toByteArray(),"worksheets/sheet1.xml");
        assertTrue(xml.contains(">=1+2</t>"));
        assertTrue(xml.contains("<f>1+2</f><v>3</v>"));
        assertTrue(xml.contains("t='b'><f>1&lt;2</f><v>1</v>"));
        assertTrue(xml.contains("t='str'><f>&quot;A&amp;B&quot;</f><v>A&amp;B</v>"));
        assertTrue(xml.contains("<f>SUM(B1:B1)</f></c>"));
        assertThrows(SheetWeaveException.class,()->Cell.formula("="));
        assertThrows(SheetWeaveException.class,()->Cell.formula("1/2",Double.NaN));
    }

    @Test public void nativeLinksSeparateTargetAndFragmentWithRichLabels() throws Exception {
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try (WorkbookWriter book=new XlsxWriter(out)) {
            book.sheet("Start").row(Cell.nativeLink("https://example.org/?a=1&b=2#info",
                RichText.create().append("Read ").append("more",f->f.bold())),
                Cell.nativeLink("#Bob's list!A2","Jump")).ignoreErrors();
            book.sheet("Bob's list").row(Cell.nativeLink("mailto:test@example.org","Email"));
        }
        String xml=part(out.toByteArray(),"worksheets/sheet1.xml");
        assertEquals(2,xml.split("<r>").length-1);
        assertTrue(xml.contains("ref='A1' r:id='rId1' location='info'"));
        assertTrue(xml.contains("ref='B1' location='&apos;Bob&apos;&apos;s list&apos;!A2'"));
        assertTrue(xml.indexOf("</hyperlinks>")<xml.indexOf("<ignoredErrors>"));
        String rel=part(out.toByteArray(),"worksheets/_rels/sheet1.xml.rels");
        assertTrue(rel.contains("Target='https://example.org/?a=1&amp;b=2' TargetMode='External'"));
        assertFalse(rel.contains("#info"));
        assertTrue(part(out.toByteArray(),"worksheets/_rels/sheet2.xml.rels").contains("mailto:test@example.org"));
    }

    @Test public void formulaLinkEscapesQuotesWithoutCreatingRelationships() throws Exception {
        String template=wrap("<table><tr><td sw:value='url'/><td sw:value='total'/></tr></table>");
        for (SheetWeave.Mode mode:SheetWeave.Mode.values()) {
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            SheetWeave.create().template(template).mode(mode)
                .bind("url",Cell.link("https://example.org","A\"B"))
                .bind("total",Cell.formula("SUM(2,3)",5)).writeTo(out);
            String xml=part(out.toByteArray(),"worksheets/sheet1.xml");
            assertTrue(xml.contains("HYPERLINK(&quot;https://example.org&quot;,&quot;A&quot;&quot;B&quot;)"));
            assertTrue(xml.contains("<v>A&quot;B</v>"));
            assertTrue(xml.contains("<f>SUM(2,3)</f>"));
            assertFalse(xml.contains("<hyperlinks>"));
        }
        for (String invalid:Arrays.asList("file:///tmp/doc","javascript:alert(1)","#A0","https://","")) {
            assertThrows(SheetWeaveException.class,()->Cell.nativeLink(invalid));
            assertThrows(SheetWeaveException.class,()->Cell.link(invalid));
        }
        assertThrows(SheetWeaveException.class,()->Cell.link("https://example.org",
            String.join("",Collections.nCopies(256,"a"))));
    }

    @Test public void defaultLinksDoNotConsumeTheNativeLinkBudget() throws Exception {
        for (ExcelFormat fmt:ExcelFormat.values()) {
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            try (WorkbookWriter book=fmt.writer(out)) {
                Sheet sheet=book.sheet("Links");
                Cell link=Cell.link("https://example.org");
                for (int i=0;i<=65530;i++) sheet.row(link);
                sheet.row(Cell.nativeLink("https://example.org"));
            }
            assertTrue(out.size()>0);
        }
    }

    @Test public void anchorsSupportStaticDynamicAndRichLabels() throws Exception {
        String xml=wrap("<table><tr><th><a href='#Report!A1'>Home</a></th></tr>"
            +"<tr sw:each='r : rows'><td><a sw:href='r.url'>View</a></td>"
            +"<td><a sw:href='r.url' sw:value='r.name'/></td>"
            +"<td><a type='native' sw:href='r.url'>Go <span>now</span></a></td>"
            +"<td><a href-template='https://example.org/{r.id}'><sw:out value='r.name'/></a></td>"
            +"</tr></table>");
        Map<String,String> row=new HashMap<>();
        row.put("url","https://example.org/?a=1&b=2");
        row.put("name","A\"B");
        row.put("id","A/中 &+");
        CompiledTemplate plan=SheetWeave.create().template(xml).compile();
        for (SheetWeave.Mode mode:SheetWeave.Mode.values()) {
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            plan.render().mode(mode).bind("rows",Collections.singletonList(row)).writeTo(out);
            String sheet=part(out.toByteArray(),"worksheets/sheet1.xml");
            assertEquals(4,sheet.split("<f>HYPERLINK").length-1);
            assertTrue(sheet.contains("#&apos;Report&apos;!A1"));
            assertTrue(sheet.contains("A&quot;&quot;B"));
            assertTrue(sheet.contains("A%2F%E4%B8%AD%20%26%2B"));
            assertTrue(sheet.contains("<hyperlink ref='C2' r:id='rId1'"));
            assertEquals(2,sheet.split("<r>").length-1);
            assertTrue(part(out.toByteArray(),"worksheets/_rels/sheet1.xml.rels")
                .contains("https://example.org/?a=1&amp;b=2"));
        }
    }

    @Test public void detailLinksUseCurrentRecordAndNeverReadTwice() throws Exception {
        CompiledTemplate plan=SheetWeave.create().template(wrap("<sw:details data='rows'>"
            +"<sw:column header='Direct' href='meta.url' field='name'/>"
            +"<sw:column header='Track' href-template='https://example.org/{meta.id}?k={name}' field='name'/>"
            +"<sw:column header='Object' href='meta.url' type='native' field='name'/>"
            +"</sw:details>")).compile();
        for (String name:Arrays.asList("One","Two")) {
            Map<String,Object> row=new HashMap<>();
            Map<String,Object> meta=new HashMap<>();
            meta.put("url","https://example.org/"+name);
            meta.put("id",42);
            row.put("name",name);
            row.put("meta",meta);
            Iterable<Map<String,Object>> rows=new Iterable<Map<String,Object>>() {
                boolean consumed;
                public Iterator<Map<String,Object>> iterator() {
                    assertFalse(consumed);
                    consumed=true;
                    return Collections.singletonList(row).iterator();
                }
            };
            String data=part(plan.render().bind("rows",rows).build(),"worksheets/sheet1.xml");
            assertTrue(data.contains("https://example.org/42?k="+name));
            assertTrue(data.contains("https://example.org/"+name));
            assertTrue(data.contains("<hyperlink ref='C2'"));
            assertEquals(2,data.split("<f>HYPERLINK").length-1);
        }
    }

    @Test public void invalidLinkMarkupFailsAtCompileTime() {
        for (String c:Arrays.asList("<a/>","<a href='https://example.org' sw:href='url'/>",
                "<a href='https://example.org' type='other'/>","<a href='file:///a'/>",
                "<a sw:href='url' sw:value='name'>Text</a>","prefix<a sw:href='url'/>",
                "<a sw:href='url'/><a sw:href='url'/>","<a sw:href='url'><span>Text</span></a>",
                "<a href-template='https://example.org/{bad'/>","<a sw:href='obj.class'/>")) {
            String template=wrap("<table><tr><td>"+c+"</td></tr></table>");
            assertThrows(c,SheetWeaveException.class,()->SheetWeave.create().template(template).compile());
        }
        for (String attrs:Arrays.asList("href='url' href-template='https://example.org/{id}'",
                "href-template='https://example.org/{class}'","type='native'","href='a..b'")) {
            String xml=wrap("<sw:details data='rows'><sw:column header='Link' field='name' "+attrs+"/></sw:details>");
            assertThrows(attrs,SheetWeaveException.class,()->SheetWeave.create().template(xml).compile());
        }
    }

    @Test public void emptyAddressLeavesPlainLabelAndNoLinks() throws Exception {
        String xml=wrap("<sw:text><a sw:href='url'>No destination</a></sw:text>");
        String sheet=part(SheetWeave.create().template(xml).bind("url",null).build(),"worksheets/sheet1.xml");
        assertTrue(sheet.contains("No destination") && !sheet.contains("<f>") && !sheet.contains("<hyperlink"));
        assertThrows(SheetWeaveException.class,()->SheetWeave.create().template(xml).bind("url","javascript:x").build());
    }
}
