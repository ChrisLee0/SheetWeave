package io.github.chrislee0.sheetweave;

import java.nio.ByteBuffer;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static io.github.chrislee0.sheetweave.WorkbookParts.*;

public class RulesTest {
    private static SheetWeave template(String rules) {
        return SheetWeave.create().stylesheet(".off { color: #777777; background-color: #E7E6E6; }")
            .template("<sw:workbook xmlns:sw='urn:sheetweave'><sw:sheet name='Tasks' protect='true' "
                +"selectLockedCells='false'>"+rules+"</sw:sheet></sw:workbook>");
    }

    @Test public void reusableTemplateWritesNativeRules() throws Exception {
        CompiledTemplate plan=template("<sw:dropdown range='C2:C4' options='owners' enabledWhen='$B2=&quot;Yes&quot;'/>"
            +"<sw:validation range='D2:D4' formula='$B2=&quot;Yes&quot;' errorTitle='No' errorMessage='A &amp; B'/>"
            +"<sw:conditional-format range='C2:D4' formula='$B2=&quot;No&quot;' class='off'/>").compile();
        for (ExcelFormat format:ExcelFormat.values()) {
            for (SheetWeave.Mode mode:SheetWeave.Mode.values()) {
                Map<String,byte[]> parts=unzip(plan.render("owners",Arrays.asList("Alex","Sam"))
                    .mode(mode).format(format).build());
                for (String path:parts.keySet()) assertFalse(path.contains("vbaProject"));
                if (format==ExcelFormat.XLSX) {
                    String s=xml(parts,"xl/worksheets/sheet1.xml");
                    assertTrue(s.contains("selectLockedCells='1'"));
                    assertTrue(s.contains("sqref='C2:D4'"));
                    assertTrue(s.contains("dxfId='0' priority='1'"));
                    assertTrue(s.contains("IF($B2=&quot;Yes&quot;,_sw_list_1,_sw_list_2)"));
                    assertTrue(s.contains("type='custom' errorStyle='stop' showErrorMessage='1' allowBlank='0'"));
                    assertTrue(s.contains("error='A &amp; B'"));
                    assertTrue(xml(parts,"xl/styles.xml").contains("bgColor rgb='FFE7E6E6'"));
                    assertTrue(xml(parts,"xl/workbook.xml").contains("veryHidden"));
                    assertTrue(xml(parts,"xl/worksheets/sheet2.xml").contains("A3"));
                } else {
                    byte[] s=parts.get("xl/worksheets/sheet1.bin");
                    assertEquals(0,one(s,535).getInt(46));
                    assertEquals(2,one(parts.get("xl/styles.bin"),0x1fb).getShort(4));
                    ByteBuffer cf=one(s,0x1cf);
                    assertEquals(1,cf.getInt(12));
                    assertEquals(0x4c,cf.get(50));
                    assertEquals(0,cf.getInt(51));
                    assertEquals(0x8001,cf.getShort(55)&65535);
                    List<ByteBuffer> dv=records(s,64);
                    assertEquals(2,dv.size());
                    assertEquals(3|(1<<19),dv.get(0).getInt(0));
                    assertEquals(0x22,dv.get(0).get(dv.get(0).limit()-16));
                    assertEquals(7|(1<<19),dv.get(1).getInt(0));
                }
            }
        }
    }

    @Test public void reuseSourcesWithoutCombiningDifferentOrigins() throws Exception {
        Dropdown owners=Dropdown.fromRange("Users","A1:A2").enabledWhen("=B2=1").error("Owner","Check status");
        Map<String,byte[]> parts=unzip(SheetWeave.workbook(book -> {
            Sheet s=book.sheet("Tasks").dropdown("C2:C8",owners).dropdown("E2:E8",owners);
            s.validation("F2:F8").formula("B2>0").allowBlank(true);
            s.conditionalFormat("C2:E8").when("B2=0").color("red");
            s.conditionalFormat("F2:F8").when("B2=1").color("#FF0000");
            book.sheet("Users").row("Alex").row("Sam");
        }).build());
        String xml=xml(parts,"xl/worksheets/sheet1.xml");
        assertTrue(xml.contains("dataValidations count='3'"));
        assertTrue(xml.contains("allowBlank='1' sqref='F2:F8'"));
        assertTrue(xml.contains("dxfId='0' priority='2'"));
        assertTrue(xml(parts,"xl/styles.xml").contains("dxfs count='1'"));
        assertFalse(xml(parts,"xl/workbook.xml").contains("_sw_list_3"));
    }

    @Test public void rangesUseOffsetsWithoutCreatingRows() throws Exception {
        byte[] data=unzip(SheetWeave.workbook(b -> {
            Sheet sheet=b.sheet("Data");
            sheet.validation("D5:D1048576").formula("B4=$C$1");
            sheet.dropdown("C5:C1048576",Dropdown.of("X","Y").enabledWhen("$B5=1"));
        }).format(ExcelFormat.XLSB).build()).get("xl/worksheets/sheet1.bin");
        assertTrue(records(data,0).isEmpty());
        ByteBuffer v=records(data,64).get(1);
        assertEquals(0x4c,v.get(44));
        assertEquals(0xfffff,v.getInt(45));
        assertEquals(0xfffe,v.getShort(49)&65535);
        assertEquals(0,v.getInt(52));
        assertEquals(2,v.getShort(56));
    }

    @Test public void rejectConflictingValidationTargets() {
        assertThrows(SheetWeaveException.class,() -> SheetWeave.workbook(b -> {
            Sheet s=b.sheet("Data").dropdown("C2:C9",Dropdown.of("X","Y"));
            s.validation("B9:D10").formula("TRUE");
        }).build());
    }

    @Test public void rejectIncompleteRules() {
        for (String rule:Arrays.asList(
                "<sw:conditional-format range='A2' formula='TRUE' class='missing'/>",
                "<sw:validation range='A2' formula='='/>",
                "<sw:validation range='A2' formula='TRUE' errorTitle='Oops'/>",
                "<sw:dropdown range='A2' options='owners' enabledWhen=''/>"))
            assertThrows(SheetWeaveException.class,() -> template(rule).compile());
        assertThrows(SheetWeaveException.class,() -> SheetWeave.workbook(b -> b.sheet("A").validation("C2")).build());
        assertThrows(SheetWeaveException.class,() -> SheetWeave.workbook(b -> b.sheet("A").selectLockedCells(false)).build());
        assertThrows(SheetWeaveException.class,() -> SheetWeave.workbook(b ->
            b.sheet("A").conditionalFormat("C2").when("TRUE")).build());
    }
}
