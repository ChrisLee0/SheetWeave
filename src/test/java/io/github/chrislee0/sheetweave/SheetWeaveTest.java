package io.github.chrislee0.sheetweave;

import org.junit.Test;
import static org.junit.Assert.*;
import java.io.*;
import java.nio.file.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

public class SheetWeaveTest {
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

    @Test public void directWriter() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (XlsxWriter book = new XlsxWriter(out)) {
            book.sheet("One").freeze(1,2).title("A&B",2).row(true,1);
            book.sheet("Two").row("=1+1");
        }
        assertTrue(part(out.toByteArray(),"worksheets/sheet1.xml").contains("topLeftCell='B3'"));
        assertTrue(part(out.toByteArray(),"worksheets/sheet2.xml").contains("=1+1"));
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

    public static final class Probe {
        int calls;
        public String getName() { calls++; return "getter-" + calls; }
        public String getUnused() { throw new AssertionError("unselected branch"); }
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

}
