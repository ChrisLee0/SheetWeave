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

    @Test public void combinedColumnsKeepValuesWidthsAndStylesTogether() throws Exception {
        String body="<sw:details data='rows' header-height='25' row-height='19' "
            +"odd-background='navy' even-background='white' odd-color='white' even-color='black'>"
            +"<sw:column header='Due' field='due' width='12' align='center' format='dd/mm/yyyy'/>"
            +"<sw:column header='Name' field='owner.name' width-pixels='84' class='name' header-class='label'/>"
            +"<sw:column header='Count' field='count' width-raw='14'/>"
            +"</sw:details>";
        Map<String,Object> item=new HashMap<>();
        item.put("owner",Collections.singletonMap("name","Lin"));
        item.put("due",java.time.LocalDate.of(1900,3,1));
        item.put("count",17);
        CompiledTemplate report=SheetWeave.create().template(xml(body))
            .stylesheet("thead th.label {color: red;} tbody td.name {font-style: italic;}").compile();
        byte[] file=report.render().bind("rows",Arrays.asList(item,item,item)).build();
        String s=part(file,"sheet1.xml"), styles=part(file,"styles.xml");
        for (String token:Arrays.asList("width='12.7109375'","width='12.0'","width='14.0'",
                "ht='25'","ht='19'",">Due<",">Name<",">Count<","<v>61</v>",">Lin<","<v>17</v>"))
            assertTrue(s,s.contains(token));
        for (String token:Arrays.asList("FF000080","FFFFFFFF","FFFF0000","FF000000",
                "horizontal='center'","dd/mm/yyyy","<i/>")) assertTrue(styles,styles.contains(token));
        assertEquals(style(s,"A2"),style(s,"A4"));
        assertNotEquals(style(s,"A2"),style(s,"A3"));
        String empty=sheet(report.render().bind("rows",new Object[0]));
        assertTrue(empty.contains(">Name<"));
        assertFalse(empty.contains("r='A2'"));
    }

    private static String style(String sheet,String ref) {
        java.util.regex.Matcher m=java.util.regex.Pattern.compile("r='"+ref+"' s='([0-9]+)'").matcher(sheet);
        assertTrue(sheet,m.find());
        return m.group(1);
    }

    @Test public void stripesFollowOnlyVisibleBodyRows() throws Exception {
        String body="<table odd-background='#ABDDEF' even-color='navy'>"
            +"<thead><tr><th>Title</th></tr></thead>"
            +"<tbody><tr sw:each='n : nums' sw:if='n > 0'><td sw:value='n'/></tr>"
            +"<tr><td>end</td></tr></tbody><tfoot><tr><td>Total</td></tr></tfoot></table>";
        String s=sheet(SheetWeave.create().template(xml(body)).bind("nums",new int[]{1,0,2}));
        assertEquals("0",style(s,"A1"));
        assertEquals(style(s,"A2"),style(s,"A4"));
        assertNotEquals(style(s,"A2"),style(s,"A3"));
        assertEquals("0",style(s,"A5"));
    }

    public static final class Person {
        public String getName() { return "Kim"; }
    }

    @Test public void detailsStreamBeansInLanesWithBoundedStyleCount() throws Exception {
        String block="<sw:details data='rows' odd-background='aliceblue' even-background='white'>"
            +"<sw:column field='name' header='Person'/></sw:details>";
        CompiledTemplate plan=SheetWeave.create().template(xml(pair("<sw:text>Left</sw:text>",block))).compile();
        for (ExcelFormat format: ExcelFormat.values()) {
            AtomicInteger opened=new AtomicInteger();
            Iterable<Person> data=()->{
                assertEquals(1,opened.incrementAndGet());
                return Collections.nCopies(5000,new Person()).iterator();
            };
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            plan.render().mode(SheetWeave.Mode.STREAMING).format(format).bind("rows",data).writeTo(bytes);
            assertEquals(1,opened.get());
            if (format==ExcelFormat.XLSX) {
                assertTrue(part(bytes.toByteArray(),"sheet1.xml").contains("r='D5001'"));
                assertTrue(part(bytes.toByteArray(),"styles.xml").contains("<cellXfs count='3'>"));
            }
        }
    }

    @Test public void columnsRejectBadDefinitionsBeforeCursorOpens() {
        for (String attrs:Arrays.asList("header='x'","header='x' field='class.name'",
                "header='x' field='x' width='12' width-raw='11'","header='x' field='x' align='top'")) {
            try {
                SheetWeave.create().template(xml("<sw:details data='rows'><sw:column "+attrs+"/></sw:details>")).compile();
                fail(attrs);
            } catch (SheetWeaveException expected) { assertNotNull(expected.getMessage()); }
        }
        fails(()->SheetWeave.create().template(xml("<table odd-background='invalid'/>")).compile(),"Expected");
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
