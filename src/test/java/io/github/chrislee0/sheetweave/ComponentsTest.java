package io.github.chrislee0.sheetweave;

import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import java.util.zip.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class ComponentsTest {
    private static String part(byte[] bytes,String suffix) throws IOException {
        try (ZipInputStream zip=new ZipInputStream(new ByteArrayInputStream(bytes))) {
            ZipEntry entry;
            while ((entry=zip.getNextEntry())!=null) {
                if (!entry.getName().endsWith(suffix)) continue;
                ByteArrayOutputStream out=new ByteArrayOutputStream();
                byte[] buf=new byte[4096];
                for (int n;(n=zip.read(buf))!=-1;) out.write(buf,0,n);
                return out.toString("UTF-8");
            }
        }
        throw new AssertionError(suffix);
    }
    private static void fails(Runnable action,String message) {
        try { action.run(); fail("Expected "+message); }
        catch (SheetWeaveException e) { assertTrue(e.getMessage(),e.getMessage().contains(message)); }
    }

    @Test public void javaCompositionAppendsAtCurrentPosition() throws Exception {
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        Iterable<Object[]> items=()->IntStream.range(0,3).mapToObj(n->new Object[]{n}).iterator();
        try (WorkbookWriter book=new XlsxWriter(bytes)) {
            book.sheet("Blocks").row("before").blocks(
                RowBlock.row("heading"),
                RowBlock.horizontal(1,
                    RowBlock.lane(2,RowBlock.row("left", Cell.of(42))),
                    RowBlock.lane(1,RowBlock.rows(items))),
                RowBlock.row("after")).row("last");
        }
        String s=part(bytes.toByteArray(),"sheet1.xml");
        for (String token : Arrays.asList("r='A2'","r='B3'","r='D5'","r='A6'","r='A7'"))
            assertTrue(s,s.contains(token));
        assertFalse(s.contains("r='A5'"));
    }

    private static String style(String sheet,String ref) {
        java.util.regex.Matcher m=java.util.regex.Pattern.compile("r='"+ref+"' s='([0-9]+)'").matcher(sheet);
        assertTrue(sheet,m.find());
        return m.group(1);
    }

    public static final class Person {
        public String getName() { return "Kim"; }
    }

    @Test public void typedJavaColumnsUseGettersAndSnapshotStyles() throws Exception {
        Details<Person> columns=Details.<Person>create().column("Owner",18,Person::getName)
            .column(Header.pixels("Length",84),p->p.getName().length()).center().format("000")
            .backgrounds("aliceblue","white").foregrounds("black","navy");
        RowBlock block=columns.rows(Arrays.asList(new Person(),new Person()));
        columns.format("00000").column("Unused",20,Person::getName);
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try (WorkbookWriter book=new XlsxWriter(bytes)) {
            book.sheet("Typed").blocks(block);
        }
        String s=part(bytes.toByteArray(),"sheet1.xml");
        assertTrue(s.contains(">Owner<") && s.contains(">Kim<") && s.contains("<v>3</v>"));
        assertFalse(s.contains("Unused"));
        assertNotEquals(style(s,"B2"),style(s,"B3"));
        assertTrue(part(bytes.toByteArray(),"styles.xml").contains("formatCode='000'"));
    }
}
