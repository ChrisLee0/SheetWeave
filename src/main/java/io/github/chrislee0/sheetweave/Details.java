package io.github.chrislee0.sheetweave;

import java.util.*;
import java.util.function.Function;

import static io.github.chrislee0.sheetweave.RowFlow.*;
import static io.github.chrislee0.sheetweave.SheetWeaveException.check;

/** Fixed columns for a lazy detail source. Each column owns its label, width, getter and format. */
public final class Details<T> {
    public static final int DEFAULT_PAGE_SIZE = 1_000_000;
    private Style bodyStyle = Style.EMPTY;
    private final Map<String,String> headerStyle = new HashMap<>();

    private static final class Column<T> {
        String id;
        Style defaults = Style.EMPTY;
        List<Function<? super T,Style>> rules = Collections.emptyList();

        SheetData.Prepared resolve(T item, SheetData.Prepared base, StyleCache cache) {
            for (int i=0; i<rules.size(); i++)
                base = cache.overlay(base,rules.get(i).apply(item));
            return base;
        }
        int sample;
        double min, max;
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
    private final Map<Integer,Dropdown> dropdowns=new LinkedHashMap<>();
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

    public Details<T> column(String title, String width, Function<? super T,?> getter) {
        return column(Header.of(title,width),getter);
    }

    public Details<T> column(Header header, Function<? super T,?> getter) {
        columns.add(new Column<>(header,getter,Collections.emptyMap(),new HashMap<>()));
        return this;
    }

    void add(Field<T> field, FieldGroup<T> group) {
        Style heading = group == null ? field.headerStyle : group.header.derive(field.headerStyle);
        Object title = heading.values.isEmpty() ? field.title : Cell.of(field.title).style(heading);
        column(Header.of(title),field.getter);
        Column<T> c = columns.get(columns.size()-1);
        c.id = field.id;
        c.min = field.min;
        c.max = field.max;
        c.sample = field.sample;
        c.rules = field.rules();
        if (group != null) c.defaults = group.body;
        c.body.putAll(field.style.values);
        double width = field.width;
        if (width == 0 && field.sample == 0 && group != null) width = group.width;
        if (width > 0) c.body.put("width",Double.toString(width));
        if (field.dropdown != null) dropdown(field.dropdown);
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
        dropdowns.put(columns.size()-1, rule);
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

    /** Body of the most recently declared column. */
    public Details<T> style(Style style) {
        current().putAll(style.values);
        return this;
    }

    public Details<T> style(Style... styles) { return style(Style.compose(styles)); }
    public Details<T> bodyStyle(Style... styles) { bodyStyle = bodyStyle.derive(styles); return this; }
    public Details<T> headerStyle(Style... styles) { return headerStyle(Style.compose(styles)); }
    public Details<T> headerStyle(Style style) {
        headerStyle.putAll(style.values);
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
        return new RowBlock(plan(source));
    }

    private Plan plan(Iterable<? extends T> source) {
        Set<String> ids = new HashSet<>();
        List<Column<T>> layout = new ArrayList<>();
        int n = 0;
        boolean hasRules = false;
        for (Column<T> c : columns) {
            if (c.id != null && !ids.add(c.id))
                throw new SheetWeaveException("Duplicate field ID " + c.id + " at column " + (layout.size()+1));
            Map<String,String> title = new HashMap<>(c.title);
            title.putAll(headerStyle);
            Map<String,String> body = new HashMap<>(c.body);
            if (borderColor != null) {
                title.put("border-color", borderColor);
                body.put("border-color", borderColor);
            }
            Column<T> copy = new Column<>(c.header, c.getter, title, body);
            copy.id = c.id;
            copy.defaults = bodyStyle.derive(c.defaults);
            copy.rules = c.rules;
            hasRules |= !copy.rules.isEmpty();
            copy.min = c.min;
            copy.max = c.max;
            copy.sample = c.sample;
            n = Math.max(n,c.sample);
            layout.add(copy);
        }
        check(!layout.isEmpty() && layout.size() <= TableLayout.MAX_COLUMNS,"Invalid detail column count");
        check((long)n * layout.size() <= 250000, "Width sample exceeds 250000 cells");
        boolean dynamic = hasRules;
        RowBands palette = bands.copy();
        Map<Integer,Dropdown> rules = new LinkedHashMap<>(dropdowns);
        int titlePoints = headerHeight, bodyPoints = rowHeight, samples = n;
        return lane -> {
            lane.fit(layout.size());
            Sheet sheet = lane.sheet;
            WorkbookWriter book = sheet.book;
            Map<ColumnProfile, Set<String>> matches = new IdentityHashMap<>();
            List<Map<String,String>> odd = new ArrayList<>(), even = new ArrayList<>();
            List<Map<String,String>> titles = new ArrayList<>();
            double[] widths = new double[layout.size()];
            for (int i = 0; i < layout.size(); i++) {
                book.checkpoint();
                Column<T> col = layout.get(i);
                Map<String,String> heading = new HashMap<>();
                heading.put("font-weight","bold");
                heading.putAll(lane.header.values);
                heading.putAll(col.title);
                titles.add(heading);
                Object label = col.header.label;
                String text = String.valueOf(label instanceof Cell ? ((Cell)label).value : label);
                Map<String,String> style = new HashMap<>();
                for (ColumnProfile profile : book.profiles)
                    profile.apply(sheet.logicalName,sheet.name,text,col.id,style,matches.computeIfAbsent(profile,k -> new HashSet<>()));
                style.putAll(book.theme.values);
                style.putAll(lane.body.values);
                style.putAll(col.defaults.values);
                Style range = sheet.columnStyles.get(lane.offset+i+1);
                if (range != null) style.putAll(range.values);
                Style named = sheet.idStyles.get(col.id);
                if (named != null) style.putAll(named.values);
                style.putAll(col.body);
                String raw = style.remove("width");
                if (col.sample > 0) widths[i] = display(text);
                else {
                    double w = col.header.raw;
                    if (w == 0 && raw != null && (col.body.containsKey("width") || !sheet.explicitWidths.contains(lane.offset+i+1)))
                        w = Double.parseDouble(raw);
                    if (col.id != null && sheet.byId.containsKey(col.id)) w = sheet.byId.get(col.id);
                    if (w != 0) sheet.headerWidth(lane.offset+i+1,w);
                }
                odd.add(palette.apply(style,true));
                even.add(palette.apply(style,false));
            }
            return new Cursor() {
                final SheetData.Prepared[] oddStyles = SheetData.Prepared.row(odd);
                final SheetData.Prepared[] evenStyles = SheetData.Prepared.row(even);
                final Deque<Object[]> buffer = new ArrayDeque<>();
                final Deque<SheetData.Prepared[]> sampledStyles = dynamic && samples > 0 ? new ArrayDeque<>() : null;
                int firstBody;
                boolean header = true, first = true;
                Iterator<? extends T> iterator;

                private void sample() {
                    iterator = source.iterator();
                    for (int j = 0; j < samples && iterator.hasNext(); j++) {
                        book.checkpoint();
                        T item = iterator.next();
                        Object[] row = new Object[layout.size()];
                        SheetData.Prepared[] selected = null;
                        if (dynamic) {
                            selected = (j%2 == 0 ? oddStyles : evenStyles).clone();
                            sampledStyles.add(selected);
                        }
                        for (int i = 0; i < row.length; i++) {
                            if ((i & 63) == 0) book.checkpoint();
                            Column<T> c = layout.get(i);
                            row[i] = c.getter.apply(item);
                            if (dynamic) selected[i] = c.resolve(item, selected[i], sheet.styleCache);
                            if (j < c.sample) widths[i] = Math.max(widths[i],display(row[i]));
                        }
                        buffer.add(row);
                    }
                    for (int i = 0; i < layout.size(); i++) {
                        Column<T> c = layout.get(i);
                        if (c.sample == 0) continue;
                        double chars = Math.max(c.min,Math.min(c.max,widths[i]+2));
                        sheet.headerWidth(lane.offset+i+1, sheet.byId.getOrDefault(c.id,ColumnWidths.rawForCharacters(chars)));
                    }
                }

                public boolean next(Line line) {
                    if (header) {
                        check(line.row >= lane.grid.end(), "Table overlaps preceding rowspan");
                        for (int i=0;i<layout.size();i++) {
                            Column<T> col=layout.get(i);
                            sheet.cell(line.row,lane.offset+i,col.header.label,titles.get(i),1,1);
                        }
                        firstBody=line.row+1;
                        header=false;
                        line.height(titlePoints);
                        return true;
                    }
                    Object[] cached = buffer.poll();
                    if (iterator == null) iterator = source.iterator();
                    if (cached == null && !iterator.hasNext()) {
                        if (line.row>firstBody) rules.forEach((col,rule) -> sheet.dropdown(
                            SheetData.ref(firstBody,lane.offset+col)+":"+SheetData.ref(line.row-1,lane.offset+col),rule));
                        return false;
                    }
                    T item = cached == null ? iterator.next() : null;
                    SheetData.Prepared[] styles = cached != null && dynamic
                        ? sampledStyles.remove() : (first ? oddStyles : evenStyles);
                    first=!first;
                    for (int i=0;i<layout.size();i++) {
                        if ((i & 63) == 0) book.checkpoint();
                        Column<T> column = layout.get(i);
                        Object value = cached == null ? column.getter.apply(item) : cached[i];
                        SheetData.Prepared selected = styles[i];
                        if (dynamic && cached == null) selected = column.resolve(item,selected,sheet.styleCache);
                        sheet.preparedCell(line.row, lane.offset+i, value, selected);
                    }
                    line.height(bodyPoints);
                    return true;
                }
                { if (samples > 0) sample(); }
            };
        };
    }

    private static int display(Object value) {
        if (value instanceof Cell) value = ((Cell)value).value;
        if (value == null) return 0;
        String text = value.toString();
        int longest = 0, current = 0;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch == 10 || ch == 13) current = 0;
            else current += ch < 256 ? 1 : 2;
            longest = Math.max(longest,current);
        }
        return longest;
    }
}
