package io.github.chrislee0.sheetweave;

import java.io.*;
import java.nio.ByteBuffer;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static io.github.chrislee0.sheetweave.WorkbookParts.*;

public class SheetVisibilityTest {
    @Test public void openingTabAndVisibilitySurviveAllModes() throws Exception {
        WorkbookExport report = SheetWeave.workbook(book -> {
            book.sheet("Lookup").hidden();
            book.sheet("Cover").row("Cover");
            book.sheet("Data").active().freezeTopRow().dropdown("A2:A4",Dropdown.of("Blue","Red").shared()).row("Color");
            book.sheet("Internal").veryHidden();
        });
        for (ExcelFormat format : ExcelFormat.values()) {
            for (SheetWeave.Mode mode : SheetWeave.Mode.values()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                report.mode(mode).format(format).writeTo(out);
                verify(unzip(out.toByteArray()), format, 1, 2, 1,0,0,2,2);
            }
        }
    }

    @Test public void firstVisibleFallbackAndExplicitJavaSelection() throws Exception {
        for (ExcelFormat format : ExcelFormat.values()) {
            for (boolean explicit : new boolean[]{false,true}) {
                byte[] file = SheetWeave.workbook(book -> {
                    book.sheet("Catalog").veryHidden().row("X");
                    book.sheet("Other").hidden();
                    book.sheet("First").dropdown("A1", Dropdown.fromRange("Catalog","A1:A1"));
                    Sheet last = book.sheet("Last");
                    if (explicit) last.active();
                    last.row("Hello");
                }).format(format).build();
                verify(unzip(file), format, 2, explicit ? 3 : 2, 2,1,0,0);
            }
        }
    }

    private static void verify(Map<String,byte[]> parts, ExcelFormat format, int first,
                               int active, int... states) {
        if (format == ExcelFormat.XLSX) {
            String book = xml(parts,"xl/workbook.xml");
            assertTrue(book.contains("firstSheet='"+first+"' activeTab='"+active+"'"));
            String[] sheets = book.split("<sheet name=");
            assertEquals(states.length+1, sheets.length);
            for (int i=0; i<states.length; i++) {
                String tag = sheets[i+1].split("/>")[0];
                assertEquals(states[i]==1, tag.contains("state='hidden'"));
                assertEquals(states[i]==2, tag.contains("state='veryHidden'"));
                String data = xml(parts,"xl/worksheets/sheet"+(i+1)+".xml");
                if (active!=first || i!=active)
                    assertEquals(i==active, data.contains("tabSelected='1'"));
            }
        } else {
            byte[] book = parts.get("xl/workbook.bin");
            ByteBuffer view = one(book,0x9e);
            assertEquals(first,view.getInt(20));
            assertEquals(active,view.getInt(24));
            List<ByteBuffer> sheets = records(book,0x9c);
            assertEquals(states.length,sheets.size());
            for (int i=0; i<states.length; i++) {
                assertEquals(states[i],sheets.get(i).getInt(0));
                byte[] data = parts.get("xl/worksheets/sheet"+(i+1)+".bin");
                if (active!=first || i!=active)
                    assertEquals(i==active,(one(data,0x89).getShort(0)&64)!=0);
            }
        }
    }

    @Test public void invalidJavaViewsFailRegardlessOfCallOrder() {
        assertThrows(SheetWeaveException.class, () -> SheetWeave.workbook(b -> b.sheet("A").hidden()).build());
        assertThrows(SheetWeaveException.class, () -> SheetWeave.workbook(b -> b.sheet("A").hidden().active()).build());
        assertThrows(SheetWeaveException.class, () -> SheetWeave.workbook(b -> b.sheet("A").active().veryHidden()).build());
        assertThrows(SheetWeaveException.class, () -> SheetWeave.workbook(b -> {
            b.sheet("A").active();
            b.sheet("B").active();
        }).build());
        assertThrows(SheetWeaveException.class, () -> SheetWeave.workbook(b -> b.sheet("A").row("X").active()).build());
    }
}
