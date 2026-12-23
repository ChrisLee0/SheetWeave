package io.github.chrislee0.sheetweave;

import java.util.*;
import java.util.function.Function;
import org.w3c.dom.Element;
import static io.github.chrislee0.sheetweave.RowFlow.*;
import static io.github.chrislee0.sheetweave.SheetWeaveException.check;

/** Fixed columns for a lazy detail source. Each column owns its label, width, getter and format. */
public final class Details<T> {
    public static final int DEFAULT_PAGE_SIZE = 1_000_000;
    private final Map<String,String> headerStyle = new HashMap<>();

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
    private String borderColor;
    private Details() {}
    public static <T> Details<T> create() { return new Details<>(); }

    public Details<T> column(String title, Function<? super T,?> getter) {
        return column(Header.of(title), getter);
    }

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
    public Details<T> right() { return align("right"); }
    public Details<T> date() { return format("yyyy-mm-dd"); }
    public Details<T> dateTime() { return format("yyyy-mm-dd hh:mm:ss"); }
    public Details<T> decimal() { return format("#,##0.00"); }
    public Details<T> percent() { return format("0.00%"); }

    public Details<T> format(String code) {
        check(!code.trim().isEmpty(),"Empty Excel format code");
        current().put(Styles.FORMAT,code);
        return this;
    }

    public Details<T> heights(int headerPoints, int bodyPoints) {
        check(headerPoints>=1 && headerPoints<=409 && bodyPoints>=1 && bodyPoints<=409, "Invalid row height");
        headerHeight = headerPoints;
        rowHeight = bodyPoints;
        return this;
    }

    public Details<T> headerColors(String background, String text) {
        headerStyle.put("background-color", Colors.hex(background));
        headerStyle.put("color", Colors.hex(text));
        return this;
    }

    /** Apply a thin border to every header and body cell, including columns added later. */
    public Details<T> borders(String color) {
        borderColor = Colors.hex(Objects.requireNonNull(color, "color"));
        return this;
    }

    public Details<T> striped() { return backgrounds("#E6F3FF", "white"); }

    public Details<T> backgrounds(String odd,String even) {
        bands.set("background-color",odd,even);
        return this;
    }

    public Details<T> foregrounds(String odd,String even) {
        bands.set("color",odd,even);
        return this;
    }

    /** Create a lazy, automatically paged report. One-shot data must be rendered only once. */
    public WorkbookExport export(String name, Iterable<? extends T> rows) {
        return export(name, rows, DEFAULT_PAGE_SIZE);
    }

    public WorkbookExport export(String name, Iterable<? extends T> rows, int rowsPerSheet) {
        return SheetWeave.workbook(book -> book.details(name, this, rows, rowsPerSheet));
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
            details.columns.add(new Column<>(header,TemplateLink.column(c),th,td));
            if (c.hasAttribute("dropdown"))
                details.dropdowns.put(details.columns.size()-1,Expressions.value(c.getAttribute("dropdown")));
            if (c.hasAttribute("align")) details.align(c.getAttribute("align"));
            if (c.hasAttribute("format")) details.format(c.getAttribute("format"));
        }
        Expressions.Value data=Expressions.value(e.getAttribute("data"));
        return details.plan(scope -> TablePlan.items(data.get(scope.values)));
    }

    private Plan plan(Function<Scope,Iterable<? extends T>> source) {
        List<Column<T>> layout=new ArrayList<>(columns.size());
        for (Column<T> col : columns) {
            Map<String,String> title = new HashMap<>(col.title);
            title.putAll(headerStyle);
            Map<String,String> body = new HashMap<>(col.body);
            if (borderColor != null) {
                title.put("border-color", borderColor);
                body.put("border-color", borderColor);
            }
            layout.add(new Column<>(col.header, col.getter, title, body));
        }
        check(!layout.isEmpty() && layout.size()<=TableLayout.MAX_COLUMNS,"Invalid detail column count");
        List<Map<String,String>> odd=new ArrayList<>(), even=new ArrayList<>();
        for (Column<T> col : layout) {
            Map<String,String> style=col.body;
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
                final SheetData.Prepared[] oddStyles = SheetData.Prepared.row(odd);
                final SheetData.Prepared[] evenStyles = SheetData.Prepared.row(even);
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
                    SheetData.Prepared[] styles=first ? oddStyles : evenStyles;
                    first=!first;
                    for (int i=0;i<layout.size();i++) {
                        Object value=layout.get(i).getter.apply(item);
                        lane.sheet.preparedCell(line.row, lane.offset+i, value, styles[i]);
                    }
                    line.height(bodyPoints);
                    return true;
                }
            };
        };
    }
}
