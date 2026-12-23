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
    private static final String NS=" xmlns:sw='urn:sheetweave' xmlns:ui='urn:components'";
    private static String xml(String body) {
        return "<sw:workbook"+NS+"><sw:sheet name='Report'>"+body+"</sw:sheet></sw:workbook>";
    }
    private static String def(String body) {
        return "<sw:component"+NS+">"+body+"</sw:component>";
    }
    private static final String LIST=def("<sw:props><sw:prop name='data' type='Iterable' required='true'/>"
        +"<sw:prop name='label' default='ID'/></sw:props><table><tr><th width='12' sw:value='label'/></tr>"
        +"<tr sw:each='n : data'><td sw:value='n'/></tr></table>");
    private static String pair(String a,String b) {
        return "<sw:horizontal gap='1'><sw:lane columns='2'>"+a+"</sw:lane><sw:lane columns='1'>"
            +b+"</sw:lane></sw:horizontal>";
    }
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
    private static String sheet(SheetWeave report) throws IOException {
        return part(report.build(),"sheet1.xml");
    }
    private static void fails(Runnable action,String message) {
        try { action.run(); fail("Expected "+message); }
        catch (SheetWeaveException e) { assertTrue(e.getMessage(),e.getMessage().contains(message)); }
    }

    @Test public void unequalLanesAdvanceInLockstepThenContinueBelowLongest() throws Exception {
        String body=pair("<ui:List data='{a}'/>","<ui:List data='{b}' label='Right'/>")+"<sw:text>End</sw:text>";
        CompiledTemplate plan=SheetWeave.create().component("List",LIST).template(xml(body)).compile();
        for (ExcelFormat format:ExcelFormat.values()) for (SheetWeave.Mode mode:SheetWeave.Mode.values()) {
            List<String> log=new ArrayList<>();
            Iterable<Integer> a=()->IntStream.range(0,2).peek(n->log.add("a"+n)).iterator();
            Iterable<Integer> b=()->IntStream.range(0,4).peek(n->log.add("b"+n)).iterator();
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            plan.render().format(format).mode(mode).bind("a",a).bind("b",b).writeTo(out);
            assertEquals(Arrays.asList("a0","b0","a1","b1","b2","b3"),log);
            if (format==ExcelFormat.XLSB) {
                assertFalse(part(out.toByteArray(),"sheet1.bin").isEmpty());
                continue;
            }
            String s=part(out.toByteArray(),"sheet1.xml");
            for (String token:Arrays.asList("min='4'","r='A3'","r='D5'","r='A6'",">ID<",">Right<",">End<"))
                assertTrue(s,s.contains(token));
            assertFalse(s.contains("r='A4'"));
        }
    }

    @Test public void scopedSlotsDefaultsSpansAndStyles() throws Exception {
        String box=def("<sw:props><sw:prop name='count' type='Integer' default='3'/>"
            +"<sw:prop name='label' default='inner'/></sw:props>"
            +"<sw:text class='title' sw:span='count' sw:value='label'/><sw:slot/>"
            +"<sw:slot name='foot'/><sw:text sw:value='context.label'/>");
        String outer=def("<ui:Box><sw:text class='title'>nested</sw:text></ui:Box>");
        byte[] book=SheetWeave.create().component("Box",box,".title {color:red;}")
            .component("Outer",outer,".title {color:blue;}")
            .template(xml("<ui:Outer/><ui:Box count='2'><sw:fill name='foot'><sw:text sw:value='label'/>"
                +"</sw:fill><sw:text>body</sw:text></ui:Box>")).bind("label","caller").build();
        String s=part(book,"sheet1.xml");
        assertTrue(s,s.contains("A1:C1") && s.contains("A4:B4") && s.contains("r='A7'"));
        assertTrue(s,s.indexOf(">body<")<s.lastIndexOf(">caller<"));
        assertTrue(s,s.contains(">inner<") && s.contains(">nested<"));
        String styles=part(book,"styles.xml");
        assertTrue(styles.contains("FFFF0000") && styles.contains("FF0000FF"));
    }

    @Test public void nestedLanesRespectMergesHeightAndTrailingRows() throws Exception {
        String left="<table><tr height='22'><td rowspan='3' colspan='2'>Box</td></tr></table><sw:text>X</sw:text>";
        String inside=pair(left,"<sw:text height='31'>Top</sw:text>");
        String s=sheet(SheetWeave.create().stylesheet("td {border-color: red;}")
            .template(xml("<sw:horizontal><sw:lane columns='4'>"+inside+"</sw:lane>"
                +"<sw:lane columns='1'><sw:spacer rows='2'/><sw:text>Y</sw:text></sw:lane>"
                +"</sw:horizontal><sw:text>Footer</sw:text>")));
        for (String key : Arrays.asList("A1:B3","ht='31'","r='B3'","r='D1'","r='E3'","r='A4'","r='A5'"))
            assertTrue(s,s.contains(key));
    }

    @Test public void javaRowsLazyAndHidden() throws Exception {
        AtomicInteger opens=new AtomicInteger();
        Component rows=(data,context)->{
            opens.incrementAndGet();
            return Arrays.asList(new Object[]{data},new Object[]{Cell.of(context.get("end"))}).iterator();
        };
        String s=sheet(SheetWeave.create().component("Code",rows).template(xml(pair(
            "<ui:Code sw:if='false' data='{missing}'/>","<ui:Code data='{title}'/>")))
            .bind("title","First").bind("end","Last"));
        assertEquals(1,opens.get());
        assertTrue(s.contains("r='D2'") && s.contains(">First<") && s.contains(">Last<"));
    }

    @Test public void validateOfflineAndRejectBadComposition() {
        for (String call : Arrays.asList("<ui:List/>","<ui:List typo='X' data='{x}'/>","<ui:Missing/>"))
            fails(()->SheetWeave.create().component("List",LIST).template(xml(call)).compile(),"Invalid XML");
        fails(()->SheetWeave.create().component("List",LIST).template(xml("<ui:List data='x'/>")).compile(),"Invalid XML");
        fails(()->SheetWeave.create().component("A",def("<ui:B/>")).component("B",def("<ui:A/>"))
            .template(xml("<ui:A/>")).compile(),"cycle");
        fails(()->SheetWeave.create().component("Box",def("<sw:slot/>"))
            .template(xml("<ui:Box><sw:fill name='x'/></ui:Box>")).compile(),"Unknown slot");
        fails(()->SheetWeave.create().template(xml(pair("","<sw:text span='2'>X</sw:text>"))).build(),"lane columns");
        fails(()->SheetWeave.create().template(xml(pair("","<table><tr><td/><td/></tr></table>"))).build(),"lane columns");
        fails(()->SheetWeave.create().component("A",def("<sw:slot/>")).template(xml("<sw:slot/>")).compile(),"outside");
    }

    @Test public void compiledTemplateIsConcurrentAndDoesNotCaptureData() throws Exception {
        CompiledTemplate plan=SheetWeave.create().component("List",LIST)
            .template(xml("<ui:List data='{data}'/>")).bind("data",new int[]{999}).compile();
        ExecutorService pool=Executors.newFixedThreadPool(4);
        try {
            List<Future<String>> results=new ArrayList<>();
            for (int i=0;i<20;i++) {
                int id=i;
                results.add(pool.submit(()->sheet(plan.render().bind("data",new int[]{id}))));
            }
            for (int i=0;i<20;i++) assertTrue(results.get(i).get().contains("<v>"+i+"</v>"));
        } finally { pool.shutdownNow(); }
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

    @Test public void conflictBeforeCursorOpensAndNoAppendedRowsOnEmptyLanes() throws Exception {
        Iterable<Integer> unused=()->{ throw new AssertionError("cursor opened"); };
        fails(()->SheetWeave.create().component("List",LIST)
            .template(xml("<ui:List data='{data}'/><table><tr><th width='9'/></tr></table>"))
            .bind("data",unused).build(),"Conflicting widths");
        String result=sheet(SheetWeave.create().template(xml(pair("","")+"<sw:text>Only</sw:text>")));
        assertTrue(result,result.contains("r='A1'"));
    }

    @Test public void verticalCursorsOpenInOrderAndFailureStopsRightLane() {
        List<String> events=new ArrayList<>();
        Component code=(value,ctx)->{
            events.add("open "+value);
            return Collections.singletonList(new Object[]{value}).stream().peek(x->events.add("read "+value)).iterator();
        };
        SheetWeave.create().component("Code",code)
            .template(xml("<ui:Code data='a'/><ui:Code data='b'/>")).build();
        assertEquals(Arrays.asList("open a","read a","open b","read b"),events);
        events.clear();
        fails(()->SheetWeave.create().component("Code",code)
            .component("Bad",(data,ctx)->Collections.singletonList(new Object[]{1,2,3}).iterator())
            .template(xml(pair("<ui:Bad/>","<ui:Code data='never'/>"))).build(),"lane columns");
        assertTrue(events.isEmpty());
    }

    @Test public void schemaTypesAndContextIsolation() throws Exception {
        String title=def("<sw:props><sw:prop name='n' type='Integer' required='true'/></sw:props>"
            +"<sw:text sw:span='n' sw:value='context.name'/>");
        SheetWeave builder=SheetWeave.create().component("Title",title);
        assertTrue(builder.componentSchema().contains("xs:int ui:Binding"));
        fails(()->builder.template(xml("<ui:Title n='abc'/>")).compile(),"Invalid XML");
        CompiledTemplate template=builder.template(xml("<ui:Title n='{width}'/>")).compile();
        fails(()->template.render().bind("width",2.5).build(),"Integer");
        String s=sheet(template.render().bind("width",3).bind("name","report"));
        assertTrue(s.contains("A1:C1") && s.contains(">report<"));
    }
}
