package io.github.chrislee0.sheetweave;

import java.nio.ByteBuffer;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static io.github.chrislee0.sheetweave.SheetWeave.*;
import static io.github.chrislee0.sheetweave.WorkbookParts.*;

public class ReusableStyleTest {
    static final Style BASE = style().font("Arial").fontSize(11);
    static final Style HEADER = BASE.derive().bold().italic().center().wrap()
        .fontSize("14px").background("#17365D").color("#FFFFFF");

    @Test public void independentReportsAndBothFormats() throws Exception {
        for (ExcelFormat format : ExcelFormat.values()) {
            Map<String,byte[]> parts = unzip(workbook(sheet("Sample",
                dataTable(Arrays.asList(1,2), field("Title", (Integer n) -> n)
                    .headerStyle(HEADER).style(BASE).width("25.4mm"))))
                .format(format).build());
            if (format == ExcelFormat.XLSX) {
                String xml = xml(parts,"xl/styles.xml");
                assertTrue(xml,xml.contains("<i/><b/><sz val='10.5'/>"));
                assertTrue(xml.contains("<name val='Arial'/><sz val='11'/>"));
                assertTrue(xml.contains("FF17365D"));
                assertTrue(xml(parts,"xl/worksheets/sheet1.xml").contains("width='13.7109375'"));
            } else {
                List<ByteBuffer> fonts = records(parts.get("xl/styles.bin"),0x2b);
                assertEquals(3,fonts.size());
                assertTrue(fonts.stream().anyMatch(f -> f.getShort(0)==210 && f.getShort(2)==2
                    && f.getShort(4)==700 && text(f,21).equals("Arial")));
                assertEquals(3510,one(parts.get("xl/worksheets/sheet1.bin"),0x3c).getInt(8));
            }
        }
        assertEquals(2,BASE.values.size());
        assertEquals("normal",HEADER.derive(style().bold(false)).values.get("font-weight"));
        assertEquals("bold",HEADER.values.get("font-weight"));
    }

    @Test public void lengthsAndRuns() {
        for (String width : Arrays.asList("1in","25.4mm","2.54cm","96px","72pt","6pc"))
            assertEquals(Header.pixels("x",96).raw,Header.of("x",width).raw,0);
        assertEquals(Header.of("x",10).raw,Header.of("x","10ch").raw,0);
        assertEquals(10,Header.of("x","10raw").raw,0);
        assertEquals("10.55pt",BASE.fontSize(10.54).values.get("font-size"));
        String xml = RichText.create().append("A",HEADER)
            .append("B",f -> f.font("Georgia").fontSize("16px")).xml(BASE.values);
        assertTrue(xml.contains("Georgia") && xml.contains("Arial") && xml.contains("12'"));
        assertFalse(xml.contains("17365D"));
        for (String bad : Arrays.asList("20%","0","1em","NaN","-1mm","1786px","1e999in"))
            assertThrows(IllegalArgumentException.class,() -> Header.of("x",bad));
        assertThrows(IllegalArgumentException.class,() -> BASE.fontSize("0.5pt"));
        assertThrows(IllegalArgumentException.class,() -> BASE.fontSize("410pt"));
        assertThrows(IllegalArgumentException.class,() -> BASE.font("   "));
    }
}
