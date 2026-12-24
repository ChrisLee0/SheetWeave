package io.github.chrislee0.sheetweave;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import org.junit.Test;
import static org.junit.Assert.*;
import static io.github.chrislee0.sheetweave.SheetWeave.*;
import static io.github.chrislee0.sheetweave.WorkbookParts.*;

public class OfficeReportTest {
    private static String sheetXml(Map<String,byte[]> parts,int number) {
        return xml(parts,"xl/worksheets/sheet"+number+".xml");
    }

    @Test public void headersFollowActualRowsAndFiltersExcludeSurroundingContent() throws Exception {
        for (ExcelFormat fmt:ExcelFormat.values()) {
            AtomicInteger reads=new AtomicInteger();
            RowBlock intro=component("intro",ctx -> fragment(row("A"),row("B"),
                when(ctx.page==1,() -> row(cell("Wide").span(4)))));
            byte[] file=workbook(pagedSheet("Data",2,IntStream.range(0,4).iterator(),
                field("Number",(Integer i) -> { reads.incrementAndGet(); return i; }),
                field("Name",(Integer i) -> "N"+i)).pageHeader(intro).pageFooter(row("Total"))
                .freezeHeader(1).autoFilter().zoom(85)).format(fmt).build();
            Map<String,byte[]> parts=unzip(file);
            assertEquals(4,reads.get());
            for (int page=1;page<=2;page++) {
                int header=5-page;
                if (fmt==ExcelFormat.XLSX) {
                    String text=sheetXml(parts,page);
                    assertTrue(text.contains("ySplit='"+header+"'"));
                    assertTrue(text.contains("autoFilter ref='A"+header+":B"+(header+2)+"'"));
                    assertTrue(text.indexOf(">A</t>")<text.indexOf(">B</t>"));
                    assertTrue(text.contains("zoomScale='85'"));
                    assertTrue(text.contains("Total"));
                } else {
                    byte[] bin=parts.get("xl/worksheets/sheet"+page+".bin");
                    assertEquals(header,one(bin,0x97).getDouble(8),0);
                    assertEquals(85,one(bin,0x89).getShort(18));
                    assertEquals(header+3,records(bin,0).size());
                    assertEquals(header-1,one(bin,161).getInt(0));
                    assertEquals(header+1,one(bin,161).getInt(4));
                    assertEquals(0,records(bin,0).get(0).getInt(0));
                }
            }
        }
    }

    @Test public void firstTableCanBeEmptyAndOffset() throws Exception {
        RowBlock table=dataTable(Collections.<Integer>emptyList(),field("ID",Integer::intValue));
        SheetSpec report=sheet("Empty",row("Title"),RowBlock.horizontal(1,
            RowBlock.lane(1,row("Left")),RowBlock.lane(1,table)),row("End"))
            .autoFilter().freezeHeader();
        String xml=sheetXml(unzip(workbook(report).build()),1);
        assertTrue(xml.contains("ref='C2:C2'"));
        assertTrue(xml.contains("ySplit='2'"));
        assertThrows(SheetWeaveException.class,() -> workbook(sheet("Manual",row("a")).freezeHeader()).build());
    }

    @Test public void physicalAndIdSelectionsOverrideSamplingWithoutOpeningTheSourceEarly() throws Exception {
        AtomicInteger reads=new AtomicInteger();
        List<Diagnostic> events=new ArrayList<>();
        String[] keys=ids("a","b");
        SheetSpec report=pagedSheet("X",2,Arrays.asList(1,2,3),
            field("A",(Integer n) -> { reads.incrementAndGet(); return n; }).id("a").autoWidth(5,5,20),
            field("B",Integer::intValue).id("b").width(7))
            .columns(keys).width("18ch").style(style().bold()).right().format("0.00").hidden()
            .columns(2,2).width(25).visible().end().freezeHeader();
        keys[0]="ignored";
        byte[] bytes=workbook(report).sampleMemoryLimitMB(0).debug(e -> {
            if (e.kind==Diagnostic.Kind.COLUMN) {
                assertEquals(e.sheet.equals("X") ? 0 : 2,reads.get());
                events.add(e);
            }
        }).build();
        assertEquals(3,reads.get());
        assertEquals(4,events.size());
        for (Diagnostic e:events) {
            assertEquals(ColumnWidths.rawForCharacters(e.column==1 ? 18 : 25),e.rawWidth,0);
            assertEquals(e.column==1,e.hidden);
        }
        String styles=xml(unzip(bytes),"xl/styles.xml");
        assertTrue(styles.contains("horizontal='right'") && styles.contains("formatCode='0.00'"));
        assertThrows(IllegalArgumentException.class,() -> report.columns(3,2));
        assertThrows(IllegalArgumentException.class,() -> report.columns());
    }

    @Test public void typedRowRulesAreOncePerRecordAndInlineStyleWins() throws Exception {
        Style orange=style().background("#FFAA00").bold();
        Style quiet=style().bold(false);
        Style blue=style().color("#0011FF");
        AtomicInteger tested=new AtomicInteger(),selected=new AtomicInteger();
        for (ExcelFormat format:ExcelFormat.values()) {
            tested.set(0);
            selected.set(0);
            DataTable<Integer> base=dataTable(Arrays.asList(1,2,3),
                field("First",Integer::intValue).autoWidth(2,8,20),
                field("Second",(Integer i) -> cell(i).style(quiet)).styleBy(i -> blue));
            DataTable<Integer> styled=base.striped("white","white")
                .rowStyleWhen(n -> { tested.incrementAndGet(); return true; },orange)
                .rowStyleBy(n -> { selected.incrementAndGet(); return null; });
            Map<String,byte[]> actual=unzip(workbook(sheet("X",styled)).format(format).build());
            Map<String,byte[]> expected=unzip(workbook(sheet("X",dataTable(Arrays.asList(1,2,3),
                field("First",Integer::intValue).autoWidth(2,8,20).style(orange),
                field("Second",Integer::intValue).style(orange,blue,quiet)))).format(format).build());
            for (String entry:expected.keySet()) if (entry.startsWith("xl/"))
                assertArrayEquals(entry,expected.get(entry),actual.get(entry));
            workbook(sheet("Plain",base)).format(format).build();
            assertEquals(3,tested.get());
            assertEquals(3,selected.get());
        }
    }

    @Test public void rowPredicateFailuresPreserveTargetsAndIdentities() throws Exception {
        Path dir=Files.createTempDirectory("rowFailure");
        Path dest=dir.resolve("data.xlsx");
        try {
            Files.write(dest,new byte[]{42});
            CancellationException cancel=new CancellationException();
            WorkbookExport report=workbook(pagedSheet("Report",2,Arrays.asList(1,2,3),
                field("Number",Integer::intValue)).striped().rowStyleWhen(n -> {
                    if (n==3) throw cancel;
                    return true;
                },style().bold()).freezeHeader()).contentsSheet();
            assertSame(cancel,assertThrows(CancellationException.class,() -> report.write(dest)));
            assertArrayEquals(new byte[]{42},Files.readAllBytes(dest));
            assertEquals(1,dir.toFile().list().length);
        } finally { Files.deleteIfExists(dest); Files.delete(dir); }
    }

    @Test public void outlinesSelectionAndHeightAreExplicit() throws Exception {
        SheetSpec report=sheet("View",row("Title"),row("abcd\nefgh").style(style().wrap()),
            row("abcdefghijk").style(style().wrap()),row("x\ny").style(style().wrap()).height(24))
            .widths(1,1,5).autoHeight().zoom(115).focus("c3").tabColor("#123456")
            .groupRows(2,4,true).groupRows(3,3).groupColumns(2,3,true).hideColumns(2,2);
        String xml=sheetXml(unzip(workbook(report).build()),1);
        assertTrue(xml.contains("tabColor rgb='FF123456'") && xml.contains("activeCell='C3'"));
        assertTrue(xml.contains("zoomScale='115'") && xml.contains("outlineLevelRow='2'"));
        assertTrue(xml.contains("r='2' ht='31' customHeight='1' outlineLevel='1' hidden='1'"));
        assertTrue(xml.contains("r='3' ht='47' customHeight='1' outlineLevel='2' hidden='1'"));
        assertTrue(xml.contains("r='4' ht='24'"));
        assertTrue(xml.contains("r='5' collapsed='1'"));
        assertTrue(xml.contains("min='4' max='4' collapsed='1'"));
        assertFalse(xml.contains("hidden='1' hidden='1'"));
        assertFalse(sheetXml(unzip(workbook(sheet("Default",row("A\nB").style(style().wrap()))).build()),1)
            .contains("customHeight"));
    }

    @Test public void contentsIncludesEachVisiblePhysicalPageAndEscapesNames() throws Exception {
        Map<String,byte[]> parts=unzip(workbook(
            pagedSheet("O'Brien",1,Arrays.asList(1,2),field("ID",Integer::intValue)),
            sheet("Hidden",row(3)).visibility(Sheet.Visibility.HIDDEN))
            .contentsSheet("Index").build());
        String index=sheetXml(parts,4);
        assertTrue(index.contains("location='&apos;O&apos;&apos;Brien 2&apos;!A1'"));
        assertFalse(index.contains("Hidden"));
        assertTrue(xml(parts,"xl/workbook.xml").contains("activeTab='3'"));
        parts=unzip(workbook(sheet("Go",row(1)).active()).contentsSheet().build());
        assertTrue(xml(parts,"xl/workbook.xml").contains("activeTab='0'"));
        assertThrows(SheetWeaveException.class,() -> workbook(sheet("Contents",row(1))).contentsSheet().build());
        assertTrue(unzip(workbook(sheet("Go",row(1))).contentsSheet().format(ExcelFormat.XLSB)
            .build()).containsKey("xl/worksheets/sheet2.bin"));
    }

    @Test public void badSettingsFailBeforeDataIteration() {
        Iterable<Integer> never=() -> { throw new AssertionError(); };
        SheetSpec bad=pagedSheet("S",2,never,field("Num",Integer::intValue)).zoom(500);
        assertThrows(SheetWeaveException.class,() -> workbook(bad).build());
        assertThrows(SheetWeaveException.class,() -> workbook(sheet("X").focus("A1:C2")).build());
        assertThrows(SheetWeaveException.class,() -> workbook(sheet("X").groupColumns(1,16384,true)).build());
        assertThrows(SheetWeaveException.class,() -> workbook(sheet("X").groupRows(0,1)).build());
        assertThrows(SheetWeaveException.class,() -> workbook().compressionLevel(10));
        assertThrows(SheetWeaveException.class,() -> workbook().sampleMemoryLimitMB(-1));
    }

    @Test public void sampleBudgetIsSharedAndReleasedBetweenPages() throws Exception {
        String text=String.join("",Collections.nCopies(30000,"A"));
        Field<String> column=field("Value",String::toString).autoWidth(20,8,30);
        List<String> data=Collections.nCopies(20,text);
        assertThrows(SheetWeaveException.class,() -> workbook(sheet("X",dataTable(data,column)))
            .sampleMemoryLimitMB(1).build());
        ExportStats stats=workbook(pagedSheet("X",10,data,column)).sampleMemoryLimitMB(1)
            .compressionLevel(1).write(new ByteArrayOutputStream());
        assertEquals(22,stats.rows);
        Iterable<String> never=() -> { throw new AssertionError(); };
        assertThrows(SheetWeaveException.class,() -> workbook(sheet("X",dataTable(never,column)))
            .sampleMemoryLimitMB(0).build());
    }

    @Test public void cacheEvictsColdKeysWithoutFlushingTheHotEntry() {
        ExportMetrics metrics=new ExportMetrics();
        StyleCache cache=new StyleCache(metrics);
        SheetData.Prepared base=new SheetData.Prepared(Collections.emptyMap());
        Style hot=style().bold();
        SheetData.Prepared result=cache.overlay(base,hot);
        for (int i=0;i<6000;i++) {
            assertSame(result,cache.overlay(base,hot));
            cache.overlay(base,style().italic());
        }
        assertEquals(6000,metrics.hits);
        assertEquals(6001,metrics.misses);
    }
}
