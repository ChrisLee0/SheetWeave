package io.github.chrislee0.sheetweave;

import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.stream.IntStream;
import org.junit.Test;
import static org.junit.Assert.*;
import static io.github.chrislee0.sheetweave.SheetWeave.*;
import static io.github.chrislee0.sheetweave.WorkbookParts.*;

public class FunctionalTest {
    private static ColumnProfile profile(String content) throws Exception {
        Path file = Files.createTempFile("profile", ".ini");
        try {
            Files.write(file,content.getBytes(StandardCharsets.UTF_8));
            return ColumnProfile.load(file);
        } finally { Files.delete(file); }
    }
    private static String first(byte[] bytes) throws Exception {
        return xml(unzip(bytes),"xl/worksheets/sheet1.xml");
    }
    @Test public void profileUnitsAndOverrides() throws Exception {
        ColumnProfile profile = profile("One = 1in, font=Arial, font-size=14px\nTwo = width=20mm");
        byte[] file = workbook(sheet("Details",dataTable(Arrays.asList(7),
            field("One",(Integer i) -> i), field("Two",(Integer i) -> i).id("b").width("40mm")))
            .width("b","2in")).columnProfiles(profile).build();
        assertTrue(first(file).contains("width='13.7109375'"));
        assertTrue(first(file).contains("width='27.42578125'"));
        assertTrue(xml(unzip(file),"xl/styles.xml").contains("<name val='Arial'/><sz val='10.5'/>"));
        assertThrows(SheetWeaveException.class,() -> profile("One=10pp"));
    }

    @Test public void profilesMergeAndPreserveHeaders() throws Exception {
        ColumnProfile global = profile("\uFEFF; ignored\n[global]\nOwner Name = 35, left, wrap, bold, \"#,##0.00\"\n"
            +"Unused = 20\n[Details]\nowner name = center\n@owner = right");
        ColumnProfile local = profile("# local\nOWNER NAME = width=40\n[details]\nOwner Name = 42");
        Map<String,byte[]> parts = unzip(workbook(sheet("Details", dataTable(Arrays.asList(7,9),
            field("Other",(Integer i) -> i).width(13),
            field("Owner\n NAME",(Integer i) -> i).id("owner").wrap(false).bold(false))))
            .columnProfiles(global,local).build());
        String sheet = xml(parts,"xl/worksheets/sheet1.xml"), styles = xml(parts,"xl/styles.xml");
        assertTrue(sheet,sheet.contains("width='"+ColumnWidths.rawForCharacters(42)+"'"));
        assertTrue(sheet,sheet.contains("Owner\n NAME"));
        assertTrue(styles,styles.contains("horizontal='right'"));
        assertTrue(styles.contains("#,##0.00"));
        assertFalse(styles.contains("wrapText='1'"));
        assertFalse(styles.contains("horizontal='center'"));
        byte[] file = workbook(sheet("Details",dataTable(Arrays.asList(7),
            field("Owner Name",(Integer i) -> i).width(45).center().format("General"))))
            .columnProfiles(global,local).build();
        assertTrue(first(file).contains("width='"+ColumnWidths.rawForCharacters(45)+"'"));
        assertFalse(xml(unzip(file),"xl/styles.xml").contains("#,##0.00"));
    }

    @Test public void validationAndEscaping() throws Exception {
        for (String bad : Arrays.asList("Name=0","Name=1,2","Name=align=top","Name=wat","Name=\"open",
                "Name=1\nNaMe=2","Name=wrap,nowrap","Name=bold=yes","Name=width=NaN")) {
            SheetWeaveException ex = assertThrows(SheetWeaveException.class,() -> profile(bad));
            assertTrue(ex.getMessage(),ex.getMessage().contains(".ini:"));
        }
        ColumnProfile defaults = profile("A B= format=\"#,##0 \"\"kg\"\"\"\n");
        Map<String,String> props = new HashMap<>();
        defaults.apply("Tab","Tab"," a\tb ",null,props,new HashSet<>());
        assertEquals("#,##0 \"kg\"",props.get(Styles.FORMAT));
        assertThrows(IllegalArgumentException.class,() -> workbook(sheet("Tab",dataTable(Arrays.asList("a"),
            field(" A B ",String::length),field("a\nb",String::length))))
            .columnProfiles(defaults).build());
    }

    @Test public void sampledValuesAreExtractedOnce() throws Exception {
        AtomicInteger count = new AtomicInteger();
        RowBlock data = dataTable(Arrays.asList("abc","a","d","e").iterator(),
            field("X",(String x) -> { count.incrementAndGet(); return x; }).autoWidth(2,4,12));
        WorkbookExport job = workbook(sheet("One",data)).columnProfiles(profile("X = 30"));
        assertEquals(0,count.get());
        String sheet = first(job.build());
        assertTrue(sheet.contains("width='"+ColumnWidths.rawForCharacters(5)+"'"));
        assertEquals(4,count.get());
        assertThrows(IllegalStateException.class,job::build);
    }

    @Test public void fragmentsSpansAndLazyBranches() throws Exception {
        String sheet = first(workbook(sheet("One",table(
            row(cell("A").span(2,2).style(style().border("red")),"C").height(31),
            row("D")),when(false,() -> { throw new AssertionError(); }),
            each(Arrays.asList(1,2), i -> fragment(row(i),row(i+1))))).build());
        for (String key : Arrays.asList("A1:B2","r='C2'","r='A6'","ht='31'"))
            assertTrue(sheet,sheet.contains(key));
    }

    @Test public void cancellationPreservesOutputAndIdentity() throws Exception {
        Path dir=Files.createTempDirectory("cancel");
        for (String ext : Arrays.asList("xlsx","xlsb")) for (Mode mode : Mode.values()) {
            Path file=Files.write(dir.resolve("saved."+ext),new byte[]{3});
            for (int phase : new int[]{0,1,2}) {
                AtomicInteger n = new AtomicInteger();
                AtomicBoolean finalizing = new AtomicBoolean();
                UncheckedIOException stop = new UncheckedIOException(new IOException("stop"));
                WorkbookExport job = workbook(sheet("Data",each(Arrays.asList(1,2,3), i -> {
                    n.incrementAndGet(); return row(i);
                }))).mode(mode).tempDirectory(dir)
                    .progress(p -> finalizing.set(p.phase.equals("finalizing")))
                    .cancellationCheck(() -> {
                        if (phase==0 || (phase==1 && n.get()>0) || (phase==2 && finalizing.get())) throw stop;
                    });
                assertSame(stop,assertThrows(UncheckedIOException.class,() -> job.write(file)));
                assertArrayEquals(new byte[]{3},Files.readAllBytes(file));
                assertEquals(1,dir.toFile().list().length);
                if (phase == 0) assertEquals(0,n.get());
            }
            Files.delete(file);
        }
        Files.delete(dir);
    }

    @Test public void parallelCancellationIsLocal() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        AtomicBoolean stop = new AtomicBoolean();
        CountDownLatch started = new CountDownLatch(1);
        try {
            Iterable<Integer> rows = () -> IntStream.range(0,1000000).iterator();
            Future<?> job = pool.submit(() -> workbook(sheet("Test",each(rows,i -> {
                started.countDown();
                return row(i);
            }))).cancellationCheck(() -> { if (stop.get()) throw new CancellationException(); }).build());
            assertTrue(started.await(5,TimeUnit.SECONDS));
            Future<byte[]> other = pool.submit(() -> workbook(sheet("OK",row(42))).build());
            stop.set(true);
            assertTrue(assertThrows(ExecutionException.class,() -> job.get(1,TimeUnit.SECONDS))
                .getCause() instanceof CancellationException);
            assertTrue(first(other.get()).contains("<v>42</v>"));
        } finally { pool.shutdownNow(); assertTrue(pool.awaitTermination(5,TimeUnit.SECONDS)); }
    }
}
