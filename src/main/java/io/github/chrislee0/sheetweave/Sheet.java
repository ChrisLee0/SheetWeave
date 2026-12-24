package io.github.chrislee0.sheetweave;

import java.util.*;
import static io.github.chrislee0.sheetweave.SheetWeaveException.check;
import static io.github.chrislee0.sheetweave.TableLayout.*;

/** Forward-only worksheet. Opening another sheet closes this one. */
public final class Sheet {
    private static final Map<String,String> BOLD = Collections.singletonMap("font-weight","bold");
    final WorkbookWriter book;
    final String name;
    String logicalName;
    int page = 1;
    RowBlock pageHeader, pageFooter;

    Theme theme;
    final StyleCache styleCache;
    Style bodyStyle = Style.EMPTY, headerStyle = Style.EMPTY;
    final Map<Integer,Style> columnStyles = new HashMap<>();
    final Map<String,Style> idStyles = new HashMap<>();
    final Set<Integer> explicitWidths = new HashSet<>();
    final Map<String,Double> byId = new HashMap<>();
    private final Map<Integer,Boolean> visibilityByColumn = new HashMap<>();
    final Map<String,Boolean> visibilityById = new HashMap<>();
    private final Set<Integer> explicitVisibility = new HashSet<>();
    private int defaultHeight, measuredHeight;
    private boolean measureHeight, filterTable, foundHeader;

    private void beforeRows() {
        ensureOpen();
        check(index<0 && !started,"Configure the sheet before writing rows");
    }
    public Sheet zoom(int percent) {
        beforeRows();
        check(percent>=10 && percent<=400,"Zoom must be 10..400");
        data.zoom=percent;
        return this;
    }
    public Sheet tabColor(String color) {
        beforeRows();
        data.tabColor=Colors.hex(color);
        return this;
    }
    public Sheet focus(String address) {
        beforeRows();
        check(!address.contains(":"),"Expected a single focus cell");
        data.focus=Range.parse(address);
        return this;
    }
    public Sheet groupColumns(int first,int last) { return groupColumns(first,last,false); }
    public Sheet groupColumns(int first,int last,boolean collapsed) {
        beforeRows();
        if (data.columnOutline==null) data.columnOutline=new Outline();
        data.columnOutline.add(first,last,collapsed,MAX_COLUMNS);
        return this;
    }
    public Sheet groupRows(int first,int last) { return groupRows(first,last,false); }
    public Sheet groupRows(int first,int last,boolean collapsed) {
        beforeRows();
        if (data.rowOutline==null) data.rowOutline=new Outline();
        data.rowOutline.add(first,last,collapsed,MAX_ROWS);
        return this;
    }
    public Sheet autoHeight() {
        beforeRows();
        measureHeight=true;
        return this;
    }
    public Sheet freezeHeader() { return freezeHeader(0); }
    public Sheet freezeHeader(int columns) {
        beforeRows();
        check(columns>=0 && columns<MAX_COLUMNS && y==0,"Invalid or conflicting freeze");
        x=columns;
        data.waitingForHeader=true;
        return this;
    }
    public Sheet filterDetails() {
        beforeRows();
        filter(null,-1);
        filterTable=true;
        return this;
    }

    boolean detailHeader(int row) {
        if (foundHeader) return false;
        foundHeader=true;
        if (data.waitingForHeader) {
            check(row+1<MAX_ROWS,"No rows below frozen header");
            y=row+1;
            data.waitingForHeader=false;
        }
        return filterTable;
    }
    void detailRange(int header,int end,int column,int count) {
        data.filter=Range.parse(SheetData.ref(header,column)+":"+SheetData.ref(end,column+count-1));
    }

    public Sheet hideColumns(int first, int last, boolean hidden) {
        ensureOpen();
        check(!started && first>=1 && first<=last && last<=MAX_COLUMNS, "Invalid or late column range");
        for (int i=first; i<=last; i++) {
            visibilityByColumn.put(i,hidden);
            explicitVisibility.add(i);
        }
        return this;
    }

    void columnVisibility(int column, String id, Boolean javaValue, String profileValue) {
        Boolean value = visibilityById.getOrDefault(id,javaValue);
        if (value == null && profileValue != null) value = Boolean.valueOf(profileValue);
        if (value == null || explicitVisibility.contains(column)) return;
        check(!started,"Late column visibility");
        Boolean old = visibilityByColumn.putIfAbsent(column,value);
        if (old != null && !old.equals(value))
            throw new SheetWeaveException("Conflicting visibility for column "+column+" on sheet "+name);
    }
    boolean isHidden(int column) { return Boolean.TRUE.equals(visibilityByColumn.get(column)); }
    double resolvedWidth(int column) { return columns.getOrDefault(column,0d); }

    public Sheet header(Style style, Header... headers) {
        return header(style.values,headers);
    }


    public Sheet defaultHeight(int points) {
        check(!started && points > 0 && points <= 409, "Invalid or late default height");
        defaultHeight = points;
        return this;
    }
    void abort() {
        if (!finished) { finished = true; data.close(); }
    }
    private final SheetData data;
    private final NavigableMap<Integer,Double> columns = new TreeMap<>();
    private int widths, x, y, index=-1, height, mergeCount;
    private boolean started, finished;
    private boolean gridlines=true;
    private final Map<String,Range> ignored=new LinkedHashMap<>();

    Sheet(WorkbookWriter book, SheetData data) {
        this.book = book;
        name = book.names.get(book.names.size()-1);
        logicalName = name;
        theme = book.theme;
        styleCache = new StyleCache(book.metrics);
        this.data = data;
    }

    public enum Visibility {
        VISIBLE("visible", 0), HIDDEN("hidden", 1), VERY_HIDDEN("veryHidden", 2);

        final String xml;
        final int binary;

        Visibility(String xml, int binary) {
            this.xml = xml;
            this.binary = binary;
        }

        static Visibility parse(String value) {
            for (Visibility v : values()) if (v.xml.equals(value)) return v;
            throw new SheetWeaveException("Invalid sheet visibility: " + value);
        }
    }

    /** Choose the opening tab before writing rows. Only one visible sheet may be active. */
    public Sheet active() {
        ensureOpen();
        check(index<0, "Set the active sheet before writing rows");
        book.activateCurrent();
        return this;
    }

    /** Configure the tab before writing rows. Hiding a sheet does not encrypt its contents. */
    public Sheet visibility(Visibility visibility) {
        ensureOpen();
        check(index<0, "Set sheet visibility before writing rows");
        book.currentVisibility(Objects.requireNonNull(visibility, "visibility"));
        return this;
    }

    public Sheet hidden() { return visibility(Visibility.HIDDEN); }
    public Sheet veryHidden() { return visibility(Visibility.VERY_HIDDEN); }

    /** Declare exact used bounds before the first row for readers that require dimensions. */
    public Sheet usedRange(String address) {
        ensureOpen();
        check(index<0, "Set the used range before writing rows");
        data.declared = Range.parse(address);
        return this;
    }

    public Sheet showGridLines(boolean show) {
        ensureOpen();
        check(index<0,"Set gridlines before writing rows");
        gridlines=show;
        return this;
    }
    public Sheet hideGridLines() { return showGridLines(false); }

    /** Prevent accidental edits. Existing filters stay usable. */
    public Sheet protect() {
        ensureOpen();
        data.protectedSheet = true;
        return this;
    }

    public Sheet protect(String password) {
        ensureOpen();
        data.protection = new OfficePassword(password, false);
        return protect();
    }

    /** Use the first populated row as the header, through the last written cell. */
    public Sheet autoFilter() { return filter(null, -1); }

    /** One-based header row, with the last row determined when the sheet finishes. */
    public Sheet autoFilter(int headerRow) {
        check(headerRow >= 1 && headerRow <= MAX_ROWS, "Invalid filter header row");
        return filter(null, headerRow - 1);
    }

    public Sheet autoFilter(String range) { return filter(Range.parse(range), -1); }

    private Sheet filter(Range range, int header) {
        ensureOpen();
        check(!data.filterEnabled, "Only one AutoFilter is allowed per sheet");
        data.filterEnabled = true;
        data.filter = range;
        data.header = header;
        return this;
    }

    /** Controls selection of statically locked cells on a protected sheet. */
    public Sheet selectLockedCells(boolean allowed) {
        ensureOpen();
        data.selectLocked=allowed;
        return this;
    }

    public ConditionalFormat conditionalFormat(String range) {
        ensureOpen();
        ConditionalFormat rule=new ConditionalFormat(Range.parse(range));
        data.formats.add(rule);
        return rule;
    }

    public Validation validation(String range) {
        ensureOpen();
        check(data.validationCount()<65534,"Too many validation rules");
        Validation rule=new Validation(Range.parse(range));
        data.validations.add(rule);
        return rule;
    }

    /** Apply validation to a rectangle without creating any cells. */
    public Sheet dropdown(String range, Dropdown dropdown) {
        ensureOpen();
        Range parsed=Range.parse(range);
        Objects.requireNonNull(dropdown);
        // Only unconditional lists can coalesce without changing the formula origin.
        DropdownLists.Rule rule=data.dropdowns.get(dropdown);
        if (rule==null) {
            check(data.validationCount()<65534,"Too many validation rules");
            rule=book.lists.register(dropdown,book.format()==ExcelFormat.XLSB);
            data.lists.add(rule);
            if (dropdown.condition==null) data.dropdowns.put(dropdown,rule);
        }
        rule.add(parsed);
        return this;
    }

    public Sheet dropdownColumn(String column, int firstRow, Dropdown dropdown) {
        check(column.matches("[A-Za-z]{1,3}"),"Expected Excel column letters");
        return dropdown(column+firstRow+":"+column+MAX_ROWS,dropdown);
    }

    public Sheet dropdownColumn(String column, Dropdown dropdown) {
        return dropdownColumn(column,1,dropdown);
    }

    private static final String FULL_SHEET = "A1:XFD1048576";

    /** Suppress all background error checks on this sheet without changing cell values. */
    public Sheet ignoreErrors() {
        ensureOpen();
        ignored.clear();
        return ignoreErrors(FULL_SHEET, IgnoredError.values());
    }

    /** A single A1 reference or inclusive rectangle. May be called after the rows. */
    public Sheet ignoreErrors(String range, IgnoredError... checks) {
        ensureOpen();
        Range parsed=Range.parse(range);
        String key=parsed.address;
        check(checks.length>0,"Specify an error check");
        Range full = ignored.get(FULL_SHEET);
        if (full != null && full.checks.size() == IgnoredError.values().length) return this;
        ignored.putIfAbsent(key,parsed);
        ignored.get(key).checks.addAll(Arrays.asList(checks));
        return this;
    }

    private void ensureOpen() { check(!finished && book.isCurrent(this), "Sheet closed"); }

    /** Freeze the first row without changing frozen columns. */
    public Sheet freezeTopRow() { return freezeTopRow(1); }

    /** Freeze the first n rows. Zero clears the row freeze. Call before writing rows. */
    public Sheet freezeTopRow(int rows) { return freeze(x, rows); }

    public Sheet freeze(int cols, int rows) {
        ensureOpen();
        check(index<0 && cols>=0 && cols<MAX_COLUMNS && rows>=0 && rows<MAX_ROWS,"Invalid or late freeze");
        check(!data.waitingForHeader,"Conflicting freeze settings");
        x=cols; y=rows;
        return this;
    }

    /** Mixed units, for example width("12ch", "30mm", "96px"). */
    public Sheet width(String first, String... more) {
        double[] raw = new double[more.length + 1];
        raw[0] = ColumnWidths.parse(first);
        for (int i=0; i<more.length; i++) raw[i+1] = ColumnWidths.parse(more[i]);
        return widthRaw(raw);
    }

    /** Target Excel character count, rounded up to a representable display width. */
    public Sheet width(double... values) {
        double[] raw=new double[values.length];
        for (int i=0;i<values.length;i++) raw[i]=ColumnWidths.rawForCharacters(values[i]);
        return widthRaw(raw);
    }

    /** Total integer pixels including padding, at the reference font and DPI. */
    public Sheet widthPixels(int... values) {
        double[] raw=new double[values.length];
        for (int i=0;i<values.length;i++) raw[i]=ColumnWidths.rawForPixels(values[i]);
        return widthRaw(raw);
    }

    /** Write unmodified SpreadsheetML column widths. */
    public Sheet widthRaw(double... values) {
        ensureOpen();
        check(!started && values.length<=MAX_COLUMNS-widths,"Too many columns or late width");
        for (double w:values) ColumnWidths.raw(w);
        for (double w : values) {
            explicitWidth(widths + 1, w);
            widths++;
        }
        return this;
    }

    void explicitWidth(int column,double raw) {
        check(!started,"Late column width");
        if (explicitWidths.contains(column)) columns.put(column,raw);
        else headerWidth(column,raw);
        explicitWidths.add(column);
    }

    void headerWidth(int column,double raw) {
        check(!started && column>=1 && column<=MAX_COLUMNS,"Invalid or late header width");
        Double old=columns.putIfAbsent(column,raw);
        if (old != null && old != raw)
            throw new SheetWeaveException("Conflicting widths for column "+column+" on sheet "+name+
                " ("+old+" vs "+raw+")");
    }

    public Sheet header(String first, String... remaining) {
        Header[] headers = new Header[remaining.length + 1];
        headers[0] = Header.of(first);
        for (int i=0; i<remaining.length; i++) headers[i+1] = Header.of(remaining[i]);
        return header(headers);
    }

    public Sheet header(Header... headers) {
        return header(BOLD,headers);
    }

    /** Write a header as the first row or after a single title row. */
    public Sheet header(Map<String,String> style, Header... headers) {
        ensureOpen();
        check(!started && headers.length>0 && headers.length<=MAX_COLUMNS,"Invalid or late header");
        Object[] labels=new Object[headers.length];
        for (int i=0;i<headers.length;i++) {
            Header h=headers[i];
            if (h.raw!=0) headerWidth(i+1,h.raw);
            labels[i]=h.label;
        }
        return styledRow(style,labels);
    }

    private void start() {
        if (started) return;
        started=true;
        visibilityByColumn.forEach((column,hidden) -> {
            if (hidden) {
                data.hiddenColumns.add(column);
                // Zero marks an unspecified width when emitting visibility alone.
                columns.putIfAbsent(column,0d);
            }
        });
        if (data.columnOutline!=null) data.columnOutline.prepare();
        data.start(gridlines, x, y, columns);
        if (book.trace==null && !measureHeight) columns.clear();
    }

    // Only retain spans that still need perimeter cells in later rows.
    private final NavigableMap<Integer,Frame> frames=new TreeMap<>();
    private int nextFrame;
    private final class Frame {
        final int first,last,left,right;
        final Map<String,String> base;
        Frame(int r,int c,int rows,int cols,Map<String,String> style) {
            first=r; last=r+rows-1; left=c; right=c+cols-1;
            base=new HashMap<>(style);
        }
        Map<String,String> at(int col) {
            Map<String,String> result=new HashMap<>(base);
            result.put("@edges",(col==left?"L":"")+(col==right?"R":"")
                +(index==first?"T":"")+(index==last?"B":""));
            return result;
        }
        void blanks(int start) {
            for (int col=start;col<=right;col++) {
                if (index!=first && index!=last && col!=left && col!=right) col=right;
                data.append(index, col, null, at(col));
            }
        }
    }

    private void framesBefore(int column) {
        while (!frames.isEmpty()) {
            Map.Entry<Integer,Frame> entry=frames.ceilingEntry(nextFrame);
            if (entry==null || entry.getKey()>=column) break;
            Frame frame=entry.getValue();
            frame.blanks(frame.left);
            nextFrame=frame.right+1;
            if (index==frame.last) frames.remove(frame.left);
        }
    }

    private void flushRow() {
        if (index<0) return;
        if (data.rowOutline!=null && data.rowOutline.maxLevel==0) data.rowOutline.prepare();
        if (!data.waitingForHeader) start();
        framesBefore(MAX_COLUMNS);
        nextFrame=0;
        data.row(index, height == 0 ? Math.max(measuredHeight,defaultHeight) : height);
        measuredHeight=0;
        book.rowWritten();
        height=0;
    }

    private void advance(int r) {
        ensureOpen();
        check(r>=0 && r>=index && r<MAX_ROWS,"Excel row limit exceeded or out of order");
        if (index!=r) {
            flushRow();
            while (!frames.isEmpty() && index+1<r) { index++; flushRow(); }
            index=r;
        }
    }

    void height(int r,int points) { advance(r); height=points; }

    void pageBlocks(RowBlock body) {
        if (pageHeader==null && pageFooter==null) {
            blocks(body);
            return;
        }
        // A merged page title or totals row must not expand the inferred filter.
        RowBlock content = !filterTable && data.filterEnabled && data.filter==null ? filteredBody(body) : body;
        if (pageHeader==null) blocks(content,pageFooter);
        else if (pageFooter==null) blocks(pageHeader,content);
        else blocks(pageHeader,content,pageFooter);
    }

    private RowBlock filteredBody(RowBlock body) {
        return new RowBlock(lane -> {
            RenderTrace.Bounds area = new RenderTrace.Bounds(null);
            RowFlow.Cursor cursor = body.open(lane.measured(area));
            return line -> {
                if (cursor.next(line)) return true;
                if (area.right<0) data.filterEnabled=false;
                else {
                    int first = data.header<0 ? area.top : data.header;
                    check(first>=area.top && first<=area.bottom,"Filter header outside page body");
                    data.filter = Range.parse(SheetData.ref(first,area.left)+":"+SheetData.ref(area.bottom,area.right));
                }
                return false;
            };
        });
    }

    /** Append blocks vertically. Horizontal groups consume one row per active lane. */
    public Sheet blocks(RowBlock... blocks) {
        ensureOpen();
        RowBlock.write(this,index+1,blocks);
        return this;
    }

    /** Append to the current sheet without pagination or implicit view settings. */
    public <T> Sheet details(Details<T> layout, Iterable<? extends T> source) {
        return blocks(layout.rows(source));
    }

    public Sheet rows(Iterable<Object[]> source) { return blocks(RowBlock.rows(source)); }

    void requireEmpty() {
        ensureOpen();
        check(index < 0, "Page setup must not write rows");
    }

    public Sheet styledRow(Style style, Object... values) { return styledRow(style.values,values); }

    public Sheet row(Object... values) { return styledRow(Collections.emptyMap(),values); }

    public Sheet styledRow(Map<String,String> style,Object... values) {
        check(values.length<=MAX_COLUMNS,"Excel column limit exceeded");
        advance(index+1);
        if (style.containsKey("-excel-date-format")) {
            check(!style.containsKey(Styles.FORMAT), "Specify only one Excel format per style");
            style = new HashMap<>(style);
            style.put(Styles.FORMAT, style.remove("-excel-date-format"));
        }
        for (int i=0;i<values.length;i++) appendCell(i, values[i], style, 1, 1);
        return this;
    }

    public Sheet title(Cell text,int span) {
        check(span>0 && span<=MAX_COLUMNS,"Invalid span");
        cell(index+1,0,text,BOLD,1,span);
        return this;
    }

    public Sheet title(String text,int span) {
        return title(Cell.of(text), span);
    }

    void cell(int r,int c,Object v,Map<String,String> style,int rows,int cols) {
        advance(r);
        appendCell(c, v, style, rows, cols);
    }

    void preparedCell(int r, int c, Object value, SheetData.Prepared style) {
        if (index != r) advance(r);
        if (value instanceof Cell) {
            Cell cell = (Cell)value;
            if (cell.target() != null) {
                appendCell(c,value,style.base,1,1);
                return;
            }
            preparedCellValue(r,c,cell.value,cell.apply(style,styleCache,theme));
        } else {
            preparedCellValue(r,c,value,style);
        }
    }

    private void preparedCellValue(int r,int c,Object value,SheetData.Prepared style) {
        if (!frames.isEmpty()) framesBefore(c);
        book.cellCount++;
        if (measureHeight) measure(c,1,value,style.base);
        data.append(r,c,value,style.base,style);
    }

    // Only inspect explicitly wrapped text on sheets opting into height measurement.
    private void measure(int column,int span,Object value,Map<String,String> style) {
        if (!(value instanceof CharSequence) || !"true".equals(style.get("-excel-wrap-text"))) return;
        CharSequence text=(CharSequence)value;
        if (text.length()==0) return;
        double chars=0;
        for (int i=column+1;i<=column+span;i++) {
            if (isHidden(i)) continue;
            double raw=resolvedWidth(i);
            chars+=raw==0 ? 8.43 : Math.max(1,raw-5d/7);
        }
        if (chars==0) return;
        double size=Double.parseDouble(Styles.fontSize(style.getOrDefault("font-size","11pt")));
        int capacity=Math.max(1,(int)(chars*11/size));
        int lines=1,used=0;
        for (int i=0;i<text.length();i++) {
            char ch=text.charAt(i);
            if (ch=='\r' || ch=='\n') {
                if (ch=='\r' && i+1<text.length() && text.charAt(i+1)=='\n') i++;
                used=0;
                lines++;
            } else {
                if (Character.isHighSurrogate(ch) && i+1<text.length()
                    && Character.isLowSurrogate(text.charAt(i+1))) i++;
                int width=ch<256 ? 1 : 2;
                if (used>0 && used+width>capacity) { lines++; used=0; }
                used+=width;
            }
        }
        measuredHeight=Math.max(measuredHeight,Math.min(409,(int)Math.ceil(lines*1.4*size)));
    }

    private void appendCell(int c, Object v, Map<String,String> style, int rows, int cols) {
        if ((book.cellCount++ & 63) == 0) book.checkpoint();
        int r = index;
        String target=null;
        if (v instanceof Cell) {
            Cell cell = (Cell) v;
            style = cell.merge(style,theme);
            target=cell.target();
            if (target!=null) {
                if (data.links==null) data.links=new NativeLinks();
                data.links.checkRoom();
            }
            v = cell.value;
        }
        if (measureHeight && rows==1) measure(c,cols,v,style);
        framesBefore(c);
        if (rows == 1 && cols == 1) {
            data.append(r, c, v, style);
            if (target!=null) data.links.add(r,c,target);
            return;
        }
        check(mergeCount < 100000, "Too many merged ranges");
        boolean bordered = Styles.hasBorder(style);
        Frame frame = bordered ? new Frame(r, c, rows, cols, style) : null;
        data.append(r, c, v, frame == null ? style : frame.at(c));
        if (target!=null) data.links.add(r,c,target);
        data.include(r + rows - 1, c + cols - 1);
        data.merge(r, c, r + rows - 1, c + cols - 1);
        mergeCount++;
        if (frame != null) {
            frame.blanks(c + 1);
            if (rows > 1) frames.put(c, frame);
            nextFrame = frame.right + 1;
        }
    }

    void finish() {
        if (finished) return;
        finished = true;
        try (SheetData sink = data) {
            check(!data.waitingForHeader && (!filterTable || foundHeader),
                "freezeHeader and automatic filtering require a detail table");
            if (index < 0) start();
            else flushRow();
            while (!frames.isEmpty()) { index++; flushRow(); }
            sink.validateRange();
            sink.prepareRules();
            sink.finish(mergeCount, ignored);
            book.writeHyperlinks(sink.links);
        }
    }
}
