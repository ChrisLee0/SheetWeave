package io.github.chrislee0.sheetweave;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static io.github.chrislee0.sheetweave.WorkbookParts.*;
import static org.junit.Assert.*;

public class TemplateFeaturesTest {
    @Rule public TemporaryFolder folder = new TemporaryFolder();

    private static String table(String cells) {
        return "<sw:workbook xmlns:sw='urn:sheetweave'><sw:sheet name='Report'>"
            + "<table odd-background='red'><tbody><tr>" + cells
            + "</tr></tbody></table></sw:sheet></sw:workbook>";
    }

    @Test public void attributesOverrideRulesAndBandsInBothFormats() throws Exception {
        CompiledTemplate plan = SheetWeave.create().template(table(
            "<th textAlign='center' verticalAlign='center' fontSize='15pt' bold='true'>A</th>"
          + "<td textAlign='right' indent='2' backgroundColor='#123456' fontSize='12' "
          + "bold='false' italic='true' format='0.00' sw:value='amount'/>"))
            .stylesheet("th, td {text-align:left; vertical-align:top; font-weight:bold; color:navy;}")
            .compile();
        String styles = xml(unzip(plan.render("amount", 42).build()), "xl/styles.xml");
        assertTrue(styles.contains("horizontal='center' vertical='center'"));
        assertTrue(styles.contains("indent='2' horizontal='right'"));
        assertTrue(styles.contains("FF123456"));
        assertTrue(styles.contains("FF000080"));
        assertTrue(styles.contains("<b/><sz val='15'"));
        assertTrue(styles.contains("<i/><sz val='12'"));
        assertTrue(styles.contains("0.00"));
        byte[] binary = unzip(plan.render("amount", 42).format(ExcelFormat.XLSB).build()).get("xl/styles.bin");
        List<ByteBuffer> xfs = records(binary, 0x2f);
        ByteBuffer header = xfs.get(xfs.size()-2), body = xfs.get(xfs.size()-1);
        assertEquals(2 | (1<<3), header.get(12) & 63);
        assertEquals(2, body.get(11) & 255);
        assertEquals(3, body.get(12) & 7);
    }

    @Test public void spansInheritCellFontAndCanOverrideIt() throws Exception {
        byte[] file = SheetWeave.create().template(table(
            "<td bold='true' fontSize='17'><span>Alpha</span><span class='plain'>Beta</span></td>"))
            .stylesheet(".plain {font-weight:normal;}").build();
        String sheet = xml(unzip(file), "xl/worksheets/sheet1.xml");
        assertEquals(1, sheet.split("<b val='1'/>").length-1);
        assertEquals(2, sheet.split("val='17'").length-1);
    }

    @Test public void invalidAttributesFailAtCompileTime() {
        for (String attr : Arrays.asList("textAlign='bad'", "verticalAlign='right'", "indent='251'",
            "indent='-1'", "fontSize='410'", "fontSize='0'", "bold='yes'", "backgroundColor='???'",
            "style='font-size:10pt'")) {
            assertThrows(attr, SheetWeaveException.class,
                () -> SheetWeave.create().template(table("<td "+attr+">X</td>")).compile());
        }
    }

    @Test public void debugReadsBothFilesAndNeverResurrectsAnOldPlan() throws Exception {
        Path xml = folder.getRoot().toPath().resolve("report.xml");
        Path css = xml.resolveSibling("report.scss");
        Files.write(xml, table("<th>Before</th>").getBytes(StandardCharsets.UTF_8));
        Files.write(css, "th {color:red;}".getBytes(StandardCharsets.UTF_8));
        TemplateCache cache = TemplateCache.files(xml, css);
        CompiledTemplate original = cache.get();
        Files.delete(css);
        assertSame(original, cache.get());
        cache.clear();
        assertThrows(IOException.class, cache::get);
        Files.write(css, "th {color:blue;}".getBytes(StandardCharsets.UTF_8));
        assertNotSame(original, cache.get());
        cache.debug(true);
        assertTrue(xml(unzip(cache.render().build()), "xl/styles.xml").contains("FF0000FF"));
        Files.write(xml, table("<th>After</th>").getBytes(StandardCharsets.UTF_8));
        Files.write(css, "th {color:green;}".getBytes(StandardCharsets.UTF_8));
        Map<String,byte[]> updated = unzip(cache.render().build());
        assertTrue(xml(updated, "xl/styles.xml").contains("FF008000"));
        assertTrue(xml(updated, "xl/worksheets/sheet1.xml").contains("After"));
        cache.debug(false);
        assertSame(cache.get(), cache.get());
        assertTrue(xml(unzip(cache.render().build()), "xl/worksheets/sheet1.xml").contains("After"));
        assertTrue(xml(unzip(original.render().build()), "xl/worksheets/sheet1.xml").contains("Before"));
    }

    @Test public void classpathCacheLoadsOnceUntilCleared() throws Exception {
        TemplateCache cache = TemplateCache.resources("sales.sw.xml", "sales.scss");
        CompiledTemplate first = cache.get();
        assertSame(first, cache.get());
        cache.clear();
        assertNotSame(first, cache.get());
    }

    @Test public void concurrentFirstUseSharesPlanButNotBindings() throws Exception {
        AtomicInteger loads = new AtomicInteger();
        TemplateCache cache = new TemplateCache(() -> {
            loads.incrementAndGet();
            return SheetWeave.create().template(table("<td sw:value='id'/>")).compile();
        });
        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            List<Future<String>> results = new ArrayList<>();
            for (int i=0; i<12; i++) {
                String value = "value-" + i + "!";
                results.add(pool.submit(() -> xml(unzip(cache.render().bind("id",value).build()),
                    "xl/worksheets/sheet1.xml")));
            }
            for (int i=0; i<results.size(); i++)
                assertTrue(results.get(i).get(10, TimeUnit.SECONDS).contains("value-" + i + "!"));
            assertEquals(1, loads.get());
        } finally {
            pool.shutdownNow();
        }
    }
}
