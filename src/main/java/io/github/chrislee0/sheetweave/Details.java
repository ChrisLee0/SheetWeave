package io.github.chrislee0.sheetweave;

import java.util.*;
import java.util.function.Function;
import org.w3c.dom.Element;
import static io.github.chrislee0.sheetweave.RowFlow.*;
import static io.github.chrislee0.sheetweave.SheetWeaveException.check;

/** Fixed columns for a lazy detail source. Each column owns its label, width, getter and format. */
public final class Details<T> {
    private static final class Column<T> {
        final Header header;
        final Function<? super T,?> getter;
        final Map<String,String> title, body;
        Column(Header header, Function<? super T,?> getter, Map<String,String> title, Map<String,String> body) {
            this.header=Objects.requireNonNull(header);
            this.getter=Objects.requireNonNull(getter);
            this.title=title;
            this.body=body;
        }
    }

    private final List<Column<T>> columns=new ArrayList<>();
    private final Map<Integer,Expressions.Value> dropdowns=new LinkedHashMap<>();
    private RowBands bands=new RowBands();
    private int headerHeight, rowHeight;
    private Details() {}
    public static <T> Details<T> create() { return new Details<>(); }

    public Details<T> column(String title, double width, Function<? super T,?> getter) {
        return column(Header.of(title,width),getter);
    }

    public Details<T> column(Header header, Function<? super T,?> getter) {
        columns.add(new Column<>(header,getter,Collections.singletonMap("font-weight","bold"),new HashMap<>()));
        return this;
    }

    private Map<String,String> current() {
        check(!columns.isEmpty(),"Declare a column before setting alignment or format");
        return columns.get(columns.size()-1).body;
    }

    public Details<T> align(String alignment) {
        check(Arrays.asList("left","center","right").contains(alignment),"Invalid column alignment");
        current().put("text-align",alignment);
        return this;
    }

    /** Apply to the body of the last column, excluding the header and following blocks. */
    public Details<T> dropdown(Dropdown rule) {
        Objects.requireNonNull(rule);
        current();
        dropdowns.put(columns.size()-1, model -> rule);
        return this;
    }

    public Details<T> unlocked() {
        current().put("-excel-locked","false");
        return this;
    }

    public Details<T> center() { return align("center"); }
    public Details<T> format(String code) {
        check(!code.trim().isEmpty(),"Empty Excel format code");
        current().put(Styles.FORMAT,code);
        return this;
    }

    public Details<T> backgrounds(String odd,String even) {
        bands.set("background-color",odd,even);
        return this;
    }

    public Details<T> foregrounds(String odd,String even) {
        bands.set("color",odd,even);
        return this;
    }

    /** Snapshot the layout without opening the supplied source. */
    public RowBlock rows(Iterable<? extends T> source) {
        Objects.requireNonNull(source);
        return new RowBlock(plan(scope -> source));
    }

    static Plan compile(Element e, StyleNode parent, Stylesheet styles) {
        Details<Object> details=create();
        details.bands=RowBands.read(e);
        details.headerHeight=TemplateCell.integer(e,"header-height",0);
        details.rowHeight=TemplateCell.integer(e,"row-height",0);
        StyleNode table=new StyleNode("table",e.getAttribute("id"),e.getAttribute("class"),parent);
        StyleNode head=new StyleNode("tr","","",new StyleNode("thead","","",table));
        StyleNode body=new StyleNode("tr","","",new StyleNode("tbody","","",table));
        for (Element c : TemplateRenderer.children(e)) {
            double width=ColumnWidths.header(c);
            String label=c.getAttribute("header");
            Header header=width==0 ? Header.of(label) : Header.raw(label,width);
            Map<String,String> th=styles.resolve(new StyleNode("th","",c.getAttribute("header-class"),head));
            Map<String,String> td=styles.resolve(new StyleNode("td","",c.getAttribute("class"),body));
            details.columns.add(new Column<>(header,Expressions.field(c.getAttribute("field")),th,td));
            if (c.hasAttribute("dropdown"))
                details.dropdowns.put(details.columns.size()-1,Expressions.value(c.getAttribute("dropdown")));
            if (c.hasAttribute("align")) details.align(c.getAttribute("align"));
            if (c.hasAttribute("format")) details.format(c.getAttribute("format"));
        }
        Expressions.Value data=Expressions.value(e.getAttribute("data"));
        return details.plan(scope -> TablePlan.items(data.get(scope.values)));
    }

    private Plan plan(Function<Scope,Iterable<? extends T>> source) {
        List<Column<T>> layout=new ArrayList<>(columns);
        check(!layout.isEmpty() && layout.size()<=TableLayout.MAX_COLUMNS,"Invalid detail column count");
        List<Map<String,String>> odd=new ArrayList<>(), even=new ArrayList<>();
        for (Column<T> col : layout) {
            Map<String,String> style=new HashMap<>(col.body);
            odd.add(bands.apply(style,true));
            even.add(bands.apply(style,false));
        }
        Map<Integer,Expressions.Value> rules=new LinkedHashMap<>(dropdowns);
        int titlePoints=headerHeight, bodyPoints=rowHeight;
        return (scope,lane) -> {
            lane.fit(layout.size());
            for (int i=0;i<layout.size();i++) {
                double width=layout.get(i).header.raw;
                if (width!=0) lane.sheet.headerWidth(lane.offset+i+1,width);
            }
            Map<Integer,Dropdown> bound=new LinkedHashMap<>();
            rules.forEach((col,value) -> bound.put(lane.offset+col,Dropdown.resolve(value.get(scope.values))));
            return new Cursor() {
                int firstBody;
                boolean header=true, first=true;
                Iterator<? extends T> iterator;
                public boolean next(Line line) {
                    if (header) {
                        for (int i=0;i<layout.size();i++) {
                            Column<T> col=layout.get(i);
                            lane.sheet.cell(line.row,lane.offset+i,col.header.label,col.title,1,1);
                        }
                        firstBody=line.row+1;
                        header=false;
                        line.height(titlePoints);
                        return true;
                    }
                    if (iterator==null) iterator=source.apply(scope).iterator();
                    if (!iterator.hasNext()) {
                        if (line.row>firstBody) bound.forEach((col,rule) -> lane.sheet.dropdown(
                            SheetData.ref(firstBody,col)+":"+SheetData.ref(line.row-1,col),rule));
                        return false;
                    }
                    T item=iterator.next();
                    List<Map<String,String>> styles=first ? odd : even;
                    first=!first;
                    for (int i=0;i<layout.size();i++) {
                        Object value=layout.get(i).getter.apply(item);
                        lane.sheet.cell(line.row,lane.offset+i,value,styles.get(i),1,1);
                    }
                    line.height(bodyPoints);
                    return true;
                }
            };
        };
    }
}
