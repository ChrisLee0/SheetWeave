package io.github.chrislee0.sheetweave;

import java.io.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;
import static io.github.chrislee0.sheetweave.WorkbookParts.*;

public class ExportTest {
    @Rule public TemporaryFolder folder = new TemporaryFolder();

    private static final String XML = "<sw:workbook xmlns:sw='urn:sheetweave'><sw:sheet name='Summary'>"
        + "<sw:text sw:value='title'/></sw:sheet></sw:workbook>";
    private static final String FIRST = "xl/worksheets/sheet1.xml";
    private static final String SECOND = "xl/worksheets/sheet2.xml";

    private static Details<Integer> ids() {
        return Details.<Integer>create().column("Id", 11, i -> i).center();
    }

    @Test public void detailBordersAreOptionalAndSharedAcrossHeadersAndBands() throws IOException {
        List<Integer> data = Arrays.asList(1, 2);
        Details<Integer> layout = ids().striped();
        String plain = xml(unzip(layout.export("Plain", data).build()), "xl/styles.xml");
        assertTrue(plain.contains("<borders count='1'>"));
        layout.borders("#94A8BC").column("Amount", i -> i).decimal();
        Map<String,byte[]> parts = unzip(layout.export("Data", data).build());
        String styles = xml(parts, "xl/styles.xml");
        assertTrue(styles.contains("<borders count='2'>"));
        assertEquals(4, styles.split("FF94A8BC").length-1);
        assertTrue(styles.contains("#,##0.00"));
        assertTrue(styles.contains("FFE6F3FF"));
        String xfs = styles.substring(styles.indexOf("<cellXfs"),styles.indexOf("</cellXfs>"));
        assertEquals(1, xfs.split("borderId='0'").length-1);
        byte[] bin = unzip(layout.export("Data",data).format(ExcelFormat.XLSB).build()).get("xl/styles.bin");
        assertEquals(2, records(bin,0x2e).size());
        java.nio.ByteBuffer grid = records(bin,0x2e).get(1);
        for (int edge=0; edge<4; edge++) assertEquals(1,grid.getShort(1+edge*10));
        List<java.nio.ByteBuffer> binaryStyles = records(bin,0x2f);
        for (int i=2; i<binaryStyles.size(); i++) assertEquals(1,binaryStyles.get(i).getShort(8));
        assertThrows(SheetWeaveException.class, () -> ids().borders("invalid"));
    }

    private Path temp() { return folder.getRoot().toPath(); }
    private long files() throws IOException {
        try (Stream<Path> children = Files.list(temp())) { return children.count(); }
    }

    @Test public void oneShotSourceAndNoEmptyTrailingPageInEveryMode() throws Exception {
        for (ExcelFormat format : ExcelFormat.values()) for (SheetWeave.Mode mode : SheetWeave.Mode.values()) {
            AtomicInteger opened = new AtomicInteger();
            Iterable<Integer> once = () -> {
                assertEquals(1, opened.incrementAndGet());
                return IntStream.range(1, 5).iterator();
            };
            ByteArrayOutputStream out = new ByteArrayOutputStream() {
                public void close() { fail("Caller owns the stream"); }
            };
            WorkbookExport job = ids().export("Orders", once, 2).format(format).mode(mode).tempDirectory(temp());
            assertEquals(0, opened.get());
            job.writeTo(out);
            assertEquals(1, opened.get());
            assertEquals(0, files());
            Map<String,byte[]> parts = unzip(out.toByteArray());
            if (format == ExcelFormat.XLSX) {
                assertFalse(parts.containsKey("xl/worksheets/sheet3.xml"));
                assertTrue(xml(parts, "xl/workbook.xml").contains("name='Orders 2'"));
                assertTrue(xml(parts, FIRST).contains("ySplit='1'"));
                assertTrue(xml(parts, SECOND).contains("autoFilter ref='A1:A3'"));
                assertTrue(xml(parts, SECOND).contains("<v>3</v>"));
            } else {
                assertEquals(2, records(parts.get("xl/workbook.bin"), 0x9c).size());
                byte[] sheet = parts.get("xl/worksheets/sheet2.bin");
                assertEquals(3, records(sheet, 0).size());
                assertEquals(1, one(sheet, 0x97).getDouble(8), 0.0);
                assertEquals(2, one(sheet, 161).getInt(4));
                assertEquals(3, records(sheet, 2).get(0).getInt(8) >> 2);
            }
        }
    }

    @Test public void emptySourceWritesJustAHeader() throws Exception {
        Map<String,byte[]> parts = unzip(ids().export("Data", Collections.emptyList()).build());
        assertFalse(parts.containsKey(SECOND));
        assertTrue(xml(parts, FIRST).contains(">Id<"));
        assertTrue(xml(parts, FIRST).contains("autoFilter ref='A1:A1'"));
    }

    @Test public void pageSuffixPreservesUnicodeAndRejectsNameConflicts() throws Exception {
        String prefix = "1234567890123456789012345678";
        String name = prefix + "📦Z";
        Map<String,byte[]> parts = unzip(ids().export(name, Arrays.asList(1,2), 1).build());
        assertTrue(xml(parts,"xl/workbook.xml").contains("name='" + prefix + " 2'"));
        assertThrows(SheetWeaveException.class, () -> SheetWeave.workbook(book -> {
            book.sheet("DATA 2");
            book.details("Data", ids(), Arrays.asList(1,2), 1);
        }).build());
    }

    @Test public void customSetupAndDropdownCoverRealBodyOnly() throws Exception {
        Details<Integer> layout = ids().column("State", i -> "New").dropdown(Dropdown.of("New","Sent")).unlocked();
        Map<String,byte[]> parts = unzip(SheetWeave.workbook(book -> {
            long count = book.details("Data", layout, Arrays.asList(1,2,3), 2, s -> s.hideGridLines().protect());
            book.sheet("Summary").header("Name","Value").row("Rows", count);
        }).build());
        assertTrue(xml(parts, FIRST).contains("sqref='B2:B3'"));
        String page = xml(parts, SECOND);
        assertTrue(page.contains("sqref='B2:B2'"));
        assertTrue(page.contains("showGridLines='0'"));
        assertTrue(page.contains("<sheetProtection"));
        assertFalse(page.contains("<autoFilter"));
        assertFalse(page.contains("<pane"));
        assertTrue(xml(parts, "xl/worksheets/sheet3.xml").contains("<v>3</v>"));
    }

    @Test public void invalidOptionsNeverOpenCursor() {
        Iterable<Integer> never = () -> { throw new AssertionError("unexpected iterator"); };
        for (int limit : new int[]{-1,0,1048576}) {
            assertThrows(SheetWeaveException.class, () -> ids().export("Data", never, limit).build());
        }
        assertThrows(SheetWeaveException.class, () -> ids().heights(1,410));
        assertThrows(SheetWeaveException.class, () -> SheetWeave.workbook(book ->
            book.details("Data", ids(), never, 8, s -> s.row("Bad"))).build());
    }

    @Test public void headerHeightDoesNotLeakAndColumnOverridesRemainLocal() throws Exception {
        Details<Integer> columns = ids().column("Amount", i -> i).decimal().right()
            .column("Rate", i -> 0.1).percent().headerColors("navy","white").striped().heights(28,16);
        Map<String,byte[]> parts = unzip(SheetWeave.workbook(book -> book.sheet("Data")
            .details(columns, Arrays.asList(1,2)).rows(Collections.singletonList(new Object[]{"End"}))).build());
        String xml = xml(parts, FIRST);
        assertTrue(xml.contains("<row r='1' ht='28'"));
        assertTrue(xml.contains("<row r='2' ht='16'"));
        assertTrue(xml.contains("<row r='4'>"));
        String styles = xml(parts, "xl/styles.xml");
        for (String style : Arrays.asList("FF000080","FFE6F3FF","FFFFFFFF","#,##0.00","0.00%","horizontal='right'"))
            assertTrue(style, styles.contains(style));
    }

    @Test public void cachedStylesDistinguishMixedValuesAndWorkbooks() throws Exception {
        Details<Object> column = Details.<Object>create().column("Value", v -> v);
        LocalDate day = LocalDate.of(1900,3,1);
        RowBlock block = column.rows(Arrays.asList(day, day, 61, null, LocalTime.NOON, "abc",
            day.atStartOfDay(), Cell.nativeLink("#Data!A1","Top"), day));
        column.dateTime().headerColors("red","white");
        for (int i=0;i<2;i++) {
            final int pass = i;
            Map<String,byte[]> parts = unzip(SheetWeave.workbook(book -> {
                if (pass == 1) book.sheet("Other").row(Cell.of(1).numberFormat("0.0"));
                book.sheet("Data").blocks(block);
            }).build());
            String sheet = xml(parts, i == 0 ? FIRST : SECOND);
            String styles = xml(parts, "xl/styles.xml");
            assertTrue(styles.contains("formatCode='yyyy-mm-dd'"));
            assertTrue(styles.contains("formatCode='yyyy-mm-dd hh:mm:ss'"));
            assertTrue(styles.contains("formatCode='hh:mm:ss'"));
            assertFalse(styles.contains("FFFF0000"));
            assertTrue(sheet.contains("r='A2' s='" + (2+i) + "'><v>61</v>"));
            assertTrue(sheet.contains("r='A4' s='0'><v>61</v>"));
            assertTrue(sheet.contains("r='A10' s='" + (2+i) + "'><v>61</v>"));
            assertTrue(sheet.contains("hyperlink ref='A9'"));
        }
    }

    @Test public void xmlSheetsCanPrecedePagedJavaSheets() throws Exception {
        CompiledTemplate plan = SheetWeave.create().template(XML).compile();
        Map<String,byte[]> parts = unzip(SheetWeave.workbook(book -> {
            plan.appendTo(book, Collections.singletonMap("title","All orders"));
            book.details("Data", ids(), Arrays.asList(1,2,3), 2);
        }).property("Team","Shipping").build());
        assertTrue(xml(parts, FIRST).contains("All orders"));
        assertTrue(xml(parts, "xl/worksheets/sheet3.xml").contains("<v>3</v>"));
        assertTrue(xml(parts, "docProps/custom.xml").contains("Shipping"));
        assertTrue(xml(unzip(plan.render("title","Next").build()), FIRST).contains(">Next<"));
    }

    @Test public void inferPathFormatPerCallAndPublishOnlyCompleteFiles() throws Exception {
        Path xlsb = temp().resolve("sub/data.XLSB");
        Path xlsx = temp().resolve("sub/data.xlsx");
        WorkbookExport job = ids().export("Data", Arrays.asList(1,2));
        job.writeTo(xlsb);
        job.writeTo(xlsx);
        assertTrue(unzip(Files.readAllBytes(xlsb)).containsKey("xl/workbook.bin"));
        assertTrue(unzip(Files.readAllBytes(xlsx)).containsKey("xl/workbook.xml"));
        SheetWeave.create().template(XML).bindAll(Collections.singletonMap("title","Replaced")).writeTo(xlsx);
        assertTrue(xml(unzip(Files.readAllBytes(xlsx)),FIRST).contains("Replaced"));
        assertThrows(SheetWeaveException.class, () -> job.format(ExcelFormat.XLSX).writeTo(xlsb));
        assertThrows(SheetWeaveException.class, () -> job.writeTo(temp().resolve("data.csv")));
    }

    @Test public void failedWritesKeepExistingFilesAndCleanStaging() throws Exception {
        Path dest = temp().resolve("report.xlsb");
        byte[] original = {1,2,3};
        Files.write(dest, original);
        for (SheetWeave.Mode mode : SheetWeave.Mode.values()) {
            WorkbookExport export = SheetWeave.workbook(book -> {
                book.details("Numbers", ids(), () -> IntStream.range(0,4000).iterator());
                throw new IOException("source failed");
            }).mode(mode).format(ExcelFormat.XLSB).tempDirectory(temp());
            assertEquals("source failed", assertThrows(IOException.class, () -> export.writeTo(dest)).getMessage());
            assertArrayEquals(original, Files.readAllBytes(dest));
            assertEquals(1, files());
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            assertThrows(IOException.class, () -> export.writeTo(out));
            if (mode != SheetWeave.Mode.STREAMING) assertEquals(0, out.size());
            assertEquals(1, files());
        }
    }

    @Test public void stageIsReusableAndCallerClosesIt() throws Exception {
        try (TempWorkbook file = ids().export("Data", Arrays.asList(1,2)).tempDirectory(temp()).stage()) {
            assertEquals(1, files());
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            file.writeTo(out);
            assertEquals(file.size(), out.size());
            file.writeTo(out);
            assertEquals(file.size()*2, out.size());
        }
        assertEquals(0, files());
    }

    @Test public void staticTemplateErrorsFailBeforeOutputOrIteration() {
        for (String xml : Arrays.asList(
                XML.replace("sw:value='title'/>", "sw:value='title'>duplicate</sw:text>"),
                XML.replace("</sw:workbook>", "<sw:sheet name='summary'><sw:text>Other</sw:text></sw:sheet></sw:workbook>"),
                XML.replace("name='Summary'", "name='Summary' used-range='B3:A1'"))) {
            assertThrows(SheetWeaveException.class, () -> SheetWeave.create().template(xml).compile());
        }
    }

    @Test public void defaultStreamingStartsBeforeTheEndOfTheSource() throws Exception {
        for (ExcelFormat format : ExcelFormat.values()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            Iterable<Integer> data = () -> IntStream.range(0, 10000).peek(i -> {
                if (i == 9999) assertTrue(out.size() > 1000);
            }).iterator();
            ids().export("Data", data).format(format).writeTo(out);
            assertFalse(unzip(out.toByteArray()).isEmpty());
        }
    }

    @Test public void addressBoundariesAndLargeRows() throws Exception {
        assertEquals("Z1", SheetData.ref(0,25));
        assertEquals("AA10", SheetData.ref(9,26));
        assertEquals("ZZ2", SheetData.ref(1,701));
        assertEquals("AAA2", SheetData.ref(1,702));
        assertEquals("XFD1048576", SheetData.ref(1048575,16383));
        String text = String.join("", Collections.nCopies(10000, "z📦"));
        Map<String,byte[]> parts = unzip(SheetWeave.workbook(book -> book.sheet("Data").row(text)).build());
        assertTrue(xml(parts, FIRST).contains(text));
    }
}
