package io.github.chrislee0.sheetweave;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import static org.junit.Assert.*;
import static io.github.chrislee0.sheetweave.SheetWeave.*;
import static io.github.chrislee0.sheetweave.WorkbookParts.*;

public class ThemeAndDiagnosticsTest {
    private static ColumnProfile profile(String value) throws IOException {
        Path p=Files.createTempFile("test-profile",".ini");
        try {
            Files.write(p,value.getBytes("UTF-8"));
            return ColumnProfile.load(p);
        } finally { Files.delete(p); }
    }

    @Test public void localThemeOverlaysRolesWithoutChangingSharedDefaults() throws Exception {
        Style base=style().font("Arial"), highlight=style().color("#FF1100").bold();
        Style muted=style().bold(false), manual=style().italic(), header=style().background("#243456");
        Theme defaults=theme().body(base).row(manual).header(header).role("total",highlight);
        Theme local=theme().role("total",muted);
        List<Integer> data=Arrays.asList(1,2);
        for (ExcelFormat fmt:ExcelFormat.values()) {
            RowBlock table=dataTable(data,fields(field("n",(Integer n) -> cell(n).role("total"))).role("total"));
            byte[] themed=workbook(
                sheet("One",row("A").role("total"),table).theme(local),
                sheet("Two",row("B").style(muted).role("total").height(15),table)
            ).theme(defaults).format(fmt).build();
            byte[] explicit=workbook(
                sheet("One",row("A").style(manual,highlight,muted),
                    dataTable(data,field("n",Integer::intValue).style(base,highlight,muted).headerStyle(header))),
                sheet("Two",row("B").style(manual,highlight,muted).height(15),
                    dataTable(data,field("n",Integer::intValue).style(base,highlight).headerStyle(header)))
            ).format(fmt).build();
            Map<String,byte[]> a=unzip(themed), b=unzip(explicit);
            for (String entry:b.keySet()) if (entry.startsWith("xl/"))
                assertArrayEquals(entry,b.get(entry),a.get(entry));
        }
        assertEquals("bold",defaults.style("total").values.get("font-weight"));
        assertThrows(SheetWeaveException.class,() -> defaults.style("missing"));
    }

    @Test public void nestedLanesReportPhysicalBoundsIncludingMergedCells() {
        List<Diagnostic> events=new ArrayList<>();
        AtomicInteger calls=new AtomicInteger();
        RowBlock block=RowBlock.horizontal(1,RowBlock.lane(2,row("left")),
            RowBlock.lane(3,component("panel",ctx -> {
                assertEquals(4,ctx.measure.firstColumn);
                assertTrue(ctx.measure.fits(3));
                assertFalse(ctx.measure.fits(4));
                assertEquals(3,ctx.measure.displayWidth("中A\nB"));
                assertEquals(ColumnWidths.parse("20mm"),ctx.measure.rawWidth("20mm"),0);
                assertEquals("Report",ctx.logicalSheetName);
                assertEquals(1,ctx.page);
                assertEquals("outer/panel",ctx.path);
                calls.incrementAndGet();
                return row(cell("title").span(3,2));
            }))).named("outer");
        workbook(sheet("Report",block)).debug(events::add).build();
        assertEquals(1,calls.get());
        assertEquals(2,events.size());
        assertEquals("D1:F2",events.get(0).range);
        assertEquals("A1:F2",events.get(1).range);
    }

    @Test public void sampledWidthsAndVisibilityFollowPhysicalPages() throws Exception {
        ColumnProfile p=profile("[Orders]\n@id=auto(1,6,16), hidden\n[Orders 2]\n@id=visible\nUnused=auto");
        for (ExcelFormat fmt:ExcelFormat.values()) {
            AtomicInteger gets=new AtomicInteger();
            List<Diagnostic> events=new ArrayList<>();
            byte[] bytes=workbook(pagedSheet("Orders",2,Arrays.asList("tiny","this is longer","12345678"),
                field("x",(String n) -> { gets.incrementAndGet(); return n; }).id("id"),
                whenField(false,() -> { throw new AssertionError(); })
            )).format(fmt).columnProfiles(p).debug(events::add).build();
            Map<String,byte[]> parts=unzip(bytes);
            assertEquals(3,gets.get());
            assertEquals(3,events.size());
            assertEquals(Diagnostic.Kind.UNUSED_RULE,events.get(2).kind);
            assertEquals("unused",events.get(2).key);
            for (int i=1;i<=2;i++) {
                Diagnostic event=events.get(i-1);
                assertEquals(i==1,event.hidden);
                double width=ColumnWidths.rawForCharacters(i==1 ? 6 : 10);
                assertEquals(width,event.rawWidth,0);
                String key="xl/worksheets/sheet"+i;
                if (fmt==ExcelFormat.XLSX) {
                    String xml=xml(parts,key+".xml");
                    assertEquals(i==1,xml.contains("hidden='1'"));
                    assertTrue(xml.contains("width='"+width+"'"));
                } else {
                    ByteBuffer col=records(parts.get(key+".bin"),0x3c).get(0);
                    assertEquals(i==1 ? 3 : 2,col.getShort(16));
                    assertEquals((int)(width*256),col.getInt(8));
                }
            }
        }
        List<Diagnostic> events=new ArrayList<>();
        workbook(sheet("Other",row("x"))).columnProfiles(p).debug(events::add).build();
        assertEquals(3,events.size());
    }

    @Test public void overridesSuppressSamplingAndHonorExplicitVisibility() throws Exception {
        ColumnProfile profile=profile("First=auto,hidden\nSecond=visible=false\nThird=hidden");
        for (ExcelFormat fmt:ExcelFormat.values()) {
            List<Diagnostic> events=new ArrayList<>();
            AtomicInteger gets=new AtomicInteger();
            RowBlock table=dataTable(Arrays.asList(2,3),
                field("First",(Integer n) -> { gets.incrementAndGet(); return n; }).visible(),
                fields(field("Second",Integer::intValue).id("b")).hidden(),
                field("Third",Integer::intValue).visible());
            Map<String,byte[]> parts=unzip(workbook(sheet("S",row("a"),row("b"),table)
                .widths(1,1,20).columnHidden("b",false).hideColumns(3,3))
                .columnProfiles(profile).format(fmt).debug(event -> {
                    assertEquals(0,gets.get());
                    events.add(event);
                }).build());
            assertEquals(2,gets.get());
            assertEquals("A3",events.get(0).range);
            assertEquals(ColumnWidths.rawForCharacters(20),events.get(0).rawWidth,0);
            assertFalse(events.get(0).hidden);
            assertFalse(events.get(1).hidden);
            assertTrue(events.get(2).hidden);
            if (fmt==ExcelFormat.XLSB) {
                List<ByteBuffer> cols=records(parts.get("xl/worksheets/sheet1.bin"),0x3c);
                assertEquals(1,cols.get(1).getShort(16));
            }
        }
    }

    @Test public void invalidProfilesAndLargeSamplesFailBeforeOpeningSource() throws Exception {
        for (String rule:Arrays.asList("auto(0,8,20)","auto(3,9,8)","auto(2,1","hidden,visible","hidden=yes","auto(10001,2,3)"))
            assertThrows(SheetWeaveException.class,() -> profile("n="+rule));
        ColumnProfile p=profile("n=auto(10000,8,20)");
        FieldGroup<Integer> extra=fields(Collections.nCopies(25,"X"),s -> field(s,Integer::intValue));
        Iterable<Integer> noRead=() -> { throw new AssertionError(); };
        assertThrows(SheetWeaveException.class,() -> workbook(sheet("S",
            dataTable(noRead,field("n",Integer::intValue),extra))).columnProfiles(p).build());
    }

    @Test public void failuresPreserveIdentityAndReportOnlyCoordinates() throws Exception {
        RuntimeException original=new RuntimeException("sensitive");
        RowBlock table=dataTable(Arrays.asList(1,2),field("A",Integer::intValue),
            field("B",(Integer n) -> { if (n==2) throw original; return n; }).id("key")).named("body");
        List<Diagnostic> events=new ArrayList<>();
        Path dir=Files.createTempDirectory("location");
        try {
            assertSame(original,assertThrows(RuntimeException.class,() -> workbook(sheet("S",table.named("outer")))
                .debug(events::add).write(dir.resolve("report.xlsb"))));
            assertEquals(0,dir.toFile().list().length);
        } finally { Files.delete(dir); }
        assertEquals(3,events.size());
        Diagnostic failure=events.get(2);
        assertEquals(Diagnostic.Kind.FAILURE,failure.kind);
        assertEquals("B3",failure.range);
        assertEquals("outer/body",failure.path);
        assertEquals("key",failure.fieldId);
        assertFalse(failure.toString().contains("sensitive"));
        SheetWeaveException error=assertThrows(SheetWeaveException.class,() -> workbook(sheet("S",
            dataTable(Arrays.asList(1),field("x",Integer::intValue).id("num").role("bad")).named("body"))).build());
        assertTrue(error.getMessage(),error.getMessage().contains("S/body column=1 id=num"));
    }

    @Test public void metricsAreOptInImmutableAndLocalToEachWrite() throws Exception {
        Style layer=style().bold();
        RowBlock table=dataTable(Collections.nCopies(2048,1),
            field("x",Integer::intValue).styleBy(n -> layer));
        WorkbookExport report=workbook(sheet("X",table));
        assertTrue(report.write(new ByteArrayOutputStream()).phases.isEmpty());
        for (int i=0;i<2;i++) {
            ExportStats stats=report.measure().write(new ByteArrayOutputStream());
            assertEquals(2,stats.styleCacheMisses);
            assertEquals(2046,stats.styleCacheHits);
            assertThrows(UnsupportedOperationException.class,stats.phases::clear);
            for (String phase:Arrays.asList("layout","rows","finalizing")) {
                PhaseStats p=stats.phases.get(phase);
                assertTrue(p.elapsedNanos>=0 && p.sampledPeakHeapBytes>0 && p.samples>=2);
            }
        }
    }

    @Test public void pageComponentsRepeatAtExactBoundariesWithoutReopeningInput() throws Exception {
        for (ExcelFormat format:ExcelFormat.values()) {
            List<String> names=new ArrayList<>();
            RowBlock title=component("title",ctx -> {
                assertEquals("Orders",ctx.logicalSheetName);
                assertEquals(format,ctx.format);
                names.add(ctx.sheetName);
                return row("Page "+ctx.page);
            });
            List<Diagnostic> events=new ArrayList<>();
            ExportStats stats=workbook(pagedSheet("Orders",2,Arrays.asList(1,2,3,4).iterator(),
                field("ID",Integer::intValue).width(12))
                .pageHeader(title).pageFooter(row("End").named("end")).freeze(0,2))
                .debug(events::add).format(format).write(new ByteArrayOutputStream());
            assertEquals(Arrays.asList("Orders","Orders 2"),names);
            assertEquals(10,stats.rows);
            assertEquals(6,events.size());
            assertEquals("A2",events.get(4).range);
            assertEquals("A5",events.get(5).range);
        }
    }

    @Test public void inferredFilterExcludesWidePageTitlesAndTotals() throws IOException {
        byte[] bytes=workbook(pagedSheet("Orders",2,Arrays.asList(1,2,3),
            field("ID",Integer::intValue),field("Code",Integer::intValue))
            .pageHeader(row(cell("Title").span(4))).pageFooter(row("Total").named("summary"))
            .freeze(0,2).filter(2)).build();
        Map<String,byte[]> parts=unzip(bytes);
        assertTrue(xml(parts,"xl/worksheets/sheet1.xml").contains("autoFilter ref='A2:B4'"));
        assertTrue(xml(parts,"xl/worksheets/sheet2.xml").contains("autoFilter ref='A2:B3'"));
    }

    @Test public void multilineHeadingsWrapByDefaultAndRespectOverrides() throws IOException {
        String label="Owner\r\nName";
        RowBlock table=dataTable(Arrays.asList(1),field(label,Integer::intValue));
        Map<String,byte[]> parts=unzip(workbook(sheet("Names",table)).build());
        assertTrue(xml(parts,"xl/styles.xml").contains("wrapText='true'"));
        assertTrue(xml(parts,"xl/worksheets/sheet1.xml").contains("ht='31'"));
        parts=unzip(workbook(sheet("Names",table.headerStyle(style().noWrap()))).build());
        assertTrue(xml(parts,"xl/styles.xml").contains("wrapText='false'"));
        assertFalse(xml(parts,"xl/worksheets/sheet1.xml").contains("customHeight"));
        parts=unzip(Details.<Integer>create().column(label,Integer::intValue).heights(48,16)
            .export("Names",Arrays.asList(1)).build());
        assertTrue(xml(parts,"xl/worksheets/sheet1.xml").contains("ht='48'"));
    }
}
