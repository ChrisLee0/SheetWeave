package io.github.chrislee0.sheetweave;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.*;
import java.util.stream.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static io.github.chrislee0.sheetweave.SheetWeave.*;
import static io.github.chrislee0.sheetweave.WorkbookParts.*;

public class StyleStreamingTest {
    private static final Style BASE = style().font("Arial").bold().wrap();
    private static final Style QUIET = style().bold(false).noWrap();
    private static final Style RED = style().color("#AA0000");
    private static final Style MONEY = style().decimal(2).right();

    @Test public void compositionAndCellCacheRespectOrder() throws IOException {
        assertEquals(BASE.derive(QUIET,RED).values,compose(BASE,QUIET,RED).values);
        assertEquals("normal",compose(BASE,QUIET).values.get("font-weight"));
        assertEquals("bold",BASE.values.get("font-weight"));
        assertEquals("0%",style().percent(0).values.get(Styles.FORMAT));
        assertEquals("#,##0",style().decimal(0).values.get(Styles.FORMAT));
        assertThrows(IllegalArgumentException.class,() -> style().decimal(-1));
        assertThrows(IllegalArgumentException.class,() -> style().indent(251));
        for (ExcelFormat format : ExcelFormat.values()) {
            Iterable<Integer> data = Arrays.asList(1,2,3);
            Style combined = compose(BASE,QUIET,RED);
            byte[] expected = workbook(sheet("Test",dataTable(data,
                field("A",Integer::intValue).style(combined)))).format(format).build();
            byte[] actual = workbook(sheet("Test",dataTable(data,
                field("A",(Integer n) -> cell(n).style(RED,BASE).style(QUIET))
                    .styleBy(n -> BASE)))).format(format).build();
            Map<String,byte[]> a=unzip(expected), b=unzip(actual);
            for (String entry : a.keySet()) if (entry.startsWith("xl/"))
                assertArrayEquals(entry,a.get(entry),b.get(entry));
        }
    }

    @Test public void groupDefaultsRangeAndIdDoNotMutateFields() throws Exception {
        Field<Integer> one = field("One",Integer::intValue).id("one").width(12).left();
        Field<Integer> two = field("Two",Integer::intValue).id("two");
        FieldGroup<Integer> group = fields(one,two).style(BASE,style().right()).width(17)
            .headerStyle(QUIET,RED);
        FieldGroup<Integer> extra = fields(Arrays.asList(3,4), n -> field("C"+n,(Integer r) -> n*r))
            .style(MONEY);
        RowBlock table = dataTable(Stream.of(1,2),group,extra)
            .headerStyle(style().background("#17365D")).bodyStyle(style().verticalCenter());
        one.right();
        group.width(20);
        Map<String,byte[]> parts = unzip(workbook(sheet("Test",table)
            .columnStyle(1,2,style().right()).columnStyle(ids("one","two"),style().center())
            .bodyStyle(style().indent(2))).build());
        String cells=xml(parts,"xl/worksheets/sheet1.xml"), styles=xml(parts,"xl/styles.xml");
        assertTrue(cells.contains("width='"+ColumnWidths.rawForCharacters(12)+"'"));
        assertTrue(cells.contains("width='"+ColumnWidths.rawForCharacters(17)+"'"));
        assertTrue(cells.contains("D3") && cells.contains("<v>8</v>"));
        assertTrue(styles.contains("horizontal='left'") && styles.contains("horizontal='center'"));
        assertTrue(styles.contains("vertical='center'") && styles.contains("indent='2'"));
        assertTrue(styles.contains("FF17365D") && styles.contains("FFAA0000"));
        assertEquals(0,two.width,0);
        assertTrue(two.style.values.isEmpty());
        assertThrows(IllegalArgumentException.class,() -> sheet("X").columnStyle(0,1,BASE));
    }

    @Test public void conditionalsAreEvaluatedOnceEvenWithSamplingAndRollover() throws Exception {
        for (ExcelFormat format:ExcelFormat.values()) {
            AtomicInteger gets=new AtomicInteger(), tests=new AtomicInteger(), choices=new AtomicInteger();
            Iterator<Integer> source=IntStream.range(0,7).iterator();
            WorkbookExport job=workbook(pagedSheet("Data",3,source,
                field("A",(Integer n) -> { gets.incrementAndGet(); return n; })
                    .autoWidth(2,8,20).style(BASE)
                    .styleWhen(n -> { tests.incrementAndGet(); return n%2==0; },QUIET)
                    .styleBy(n -> { choices.incrementAndGet(); return n==6 ? RED : null; }))
                .headerStyle(BASE,RED).bodyStyle(MONEY)).format(format);
            assertEquals(0,gets.get());
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ExportStats stats=job.write(out);
            assertEquals(7,gets.get());
            assertEquals(7,tests.get());
            assertEquals(7,choices.get());
            assertEquals(3,stats.sheets);
            assertEquals(10,stats.rows);
            assertEquals(5,stats.styles);
            assertEquals(1,stats.numberFormats);
            assertTrue(stats.fonts>1);
            assertThrows(IllegalStateException.class,job::build);
            if (format==ExcelFormat.XLSB) {
                List<ByteBuffer> first=records(unzip(out.toByteArray()).get("xl/worksheets/sheet1.bin"),2);
                assertEquals(first.get(0).getInt(4),first.get(2).getInt(4));
                assertNotEquals(first.get(0).getInt(4),first.get(1).getInt(4));
            }
        }
    }

    @Test public void streamedSourceAndDestinationStayCallerOwned() throws Exception {
        for (ExcelFormat format : ExcelFormat.values()) {
            AtomicBoolean closed = new AtomicBoolean();
            AtomicInteger read = new AtomicInteger();
            class Sink extends ByteArrayOutputStream {
                boolean ended;
                public void close() { ended=true; }
            }
            Sink out=new Sink();
            try (Stream<Integer> data=IntStream.range(0,50000).boxed().peek(n -> {
                    if (n==40000) assertTrue("output before final row",out.size()>1024);
                    read.incrementAndGet();
                }).onClose(() -> closed.set(true))) {
                WorkbookExport export=workbook(pagedSheet("S",25000,data,
                    field("Number",Integer::intValue))).format(format);
                assertEquals(0,read.get());
                ExportStats stats=export.write(out);
                assertEquals(2,stats.sheets);
                assertEquals(50002,stats.rows);
                assertEquals(50000,read.get());
                assertFalse(closed.get() || out.ended);
                assertThrows(IllegalStateException.class,export::build);
            }
            assertTrue(closed.get());
        }
        assertEquals(1,workbook(pagedSheet("Empty",2,Stream.<Integer>empty(),
            field("n",Integer::intValue))).write(new ByteArrayOutputStream()).rows);
    }

    @Test public void pagedProfileUsesLogicalThenPhysicalName() throws Exception {
        Path ini=Files.createTempFile("layout",".ini");
        try {
            Files.write(ini,Arrays.asList("[global]","A=10","[Details]","A=25,right",
                "[Details 2]","A=left","[Details 3]","A=35"));
            Map<String,byte[]> parts=unzip(workbook(pagedSheet("Details",1,Stream.of(1,2,3),
                field("A",Integer::intValue))).columnProfiles(ColumnProfile.load(ini)).build());
            for (int i=1;i<=3;i++) {
                String xml=xml(parts,"xl/worksheets/sheet"+i+".xml");
                assertTrue(xml.contains("width='"+ColumnWidths.rawForCharacters(i==3?35:25)+"'"));
            }
            assertTrue(xml(parts,"xl/styles.xml").contains("horizontal='left'"));
        } finally { Files.delete(ini); }
    }

    @Test public void styledRowsAndSingleSidesSurviveMerges() throws Exception {
        Style line=style().borderBottom("#123456");
        RowBlock block=table(row(cell("Span").span(2,2)).style(line).height(18).style(BASE),row("C"));
        Map<String,byte[]> xml=unzip(workbook(sheet("Tab",block)).build());
        String styles=xml(xml,"xl/styles.xml");
        assertTrue(styles.contains("<bottom style='thin'><color rgb='FF123456'/>"));
        assertFalse(styles.contains("<top style="));
        assertTrue(styles.contains("Arial"));
        byte[] binary=workbook(sheet("Tab",row("x").style(line,BASE))).format(ExcelFormat.XLSB).build();
        ByteBuffer b=records(unzip(binary).get("xl/styles.bin"),0x2e).get(1);
        assertEquals(0,b.getShort(1));
        assertEquals(1,b.getShort(11));
        assertEquals(0xff563412,b.getInt(17));
        assertEquals(0,b.getShort(21));
        assertEquals(0,b.getShort(31));
    }

    @Test public void cancellationDoesNotDrainAnUnboundedStream() {
        AtomicInteger reads = new AtomicInteger();
        CancellationException cancel = new CancellationException();
        try (Stream<Integer> source=Stream.generate(reads::incrementAndGet)) {
            WorkbookExport job=workbook(pagedSheet("Rows",100,source,
                field("n",Integer::intValue).styleWhen(n -> n%2==0,RED)))
                .cancellationCheck(() -> { if (reads.get()>=225) throw cancel; });
            assertSame(cancel,assertThrows(CancellationException.class,job::build));
            assertEquals(225,reads.get());
        }
    }
}
