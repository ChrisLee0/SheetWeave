package io.github.chrislee0.sheetweave;

import java.lang.reflect.Array;
import java.util.*;
import java.util.function.Predicate;
import org.w3c.dom.Element;
import static io.github.chrislee0.sheetweave.TemplateCell.*;
import static io.github.chrislee0.sheetweave.TemplateRenderer.*;
import static io.github.chrislee0.sheetweave.RowFlow.*;
import static io.github.chrislee0.sheetweave.SheetWeaveException.check;

/** Immutable table instructions. Loop aliases, placement and partial rowspans belong to a single cursor. */
final class TablePlan implements Plan {
    private final List<Row> rows=new ArrayList<>();

    TablePlan(Element table, StyleNode parent, Stylesheet styles) {
        collect(table,parent,styles,m -> true,RowBands.read(table));
    }

    private void collect(Element container, StyleNode parent, Stylesheet styles, Predicate<Map<String,Object>> visible, RowBands bands) {
        StyleNode section=StyleNode.from(container,parent);
        boolean body="tbody".equals(container.getLocalName()) || "table".equals(container.getLocalName());
        for (Element child : children(container)) {
            if ("tr".equals(child.getLocalName())) rows.add(new Row(child,section,styles,visible,body ? bands : null));
            else collect(child,section,styles,visible.and(condition(child)),bands);
        }
    }

    private static final class Row {
        final List<TemplateCell> cells=new ArrayList<>();
        final Predicate<Map<String,Object>> visible, filter;
        final String alias, variable;
        final Expressions.Value source;
        final int height;
        boolean widths, body;
        final List<Map<String,String>> odd=new ArrayList<>(), even=new ArrayList<>();

        Row(Element row, StyleNode parent, Stylesheet styles, Predicate<Map<String,Object>> section, RowBands bands) {
            StyleNode node=StyleNode.from(row,parent);
            height=integer(row,"height",0);
            alias=row.getAttributeNS(NS,"index");
            filter=condition(row);
            if (row.hasAttributeNS(NS,"each")) {
                String loop=row.getAttributeNS(NS,"each");
                int colon=loop.indexOf(':');
                variable=loop.substring(0,colon).trim();
                check(!variable.equals(alias),"Invalid loop index alias");
                source=Expressions.value(loop.substring(colon+1));
                visible=section;
            } else {
                variable=null;
                source=null;
                visible=section.and(filter);
            }
            for (Element element : children(row)) {
                TemplateCell cell=new TemplateCell(element,node,styles);
                cells.add(cell);
                widths|=cell.width!=0;
                boolean stripe=bands!=null && "td".equals(element.getLocalName());
                body|=stripe;
                boolean fixedBackground=element.hasAttribute("backgroundColor");
                odd.add(stripe ? bands.apply(cell.style,fixedBackground,true) : cell.style);
                even.add(stripe ? bands.apply(cell.style,fixedBackground,false) : cell.style);
            }
        }
    }

    public Cursor open(Scope scope, Lane lane) {
        List<Row> selected=new ArrayList<>();
        int last=-1;
        for (Row row : rows) {
            if (!row.visible.test(scope.values)) continue;
            if (row.widths) last=selected.size();
            selected.add(row);
        }
        TableLayout layout=new TableLayout();
        for (int i=0;i<=last;i++) {
            Row row=selected.get(i);
            check(row.source==null,"Declare header widths before loop rows");
            layout.beginRow(i);
            for (TemplateCell cell : row.cells) {
                int col=layout.place(cell);
                lane.fit(col+cell.columns);
                if (cell.width!=0) for (int c=1;c<=cell.columns;c++)
                    lane.sheet.headerWidth(lane.offset+col+c,cell.width);
            }
        }
        layout.reset(0);
        return new Cursor() {
            int position, physical, index, emitted;
            Iterator<?> iterator;
            SheetData.Prepared[] oddStyles, evenStyles;
            Map<String,Object> local, state;

            public boolean next(Line line) {
                while (position<selected.size()) {
                    Row row=selected.get(position);
                    if (row.source==null) {
                        position++;
                        return write(line,row,scope.values);
                    }
                    if (iterator==null) {
                        Object data=row.source.get(scope.values);
                        iterator=items(data).iterator();
                        oddStyles=SheetData.Prepared.row(row.odd);
                        evenStyles=SheetData.Prepared.row(row.even);
                        local=new HashMap<>(scope.values);
                        index=0;
                        if (!row.alias.isEmpty()) {
                            state=new HashMap<>();
                            local.put(row.alias,state);
                        }
                    }
                    while (iterator.hasNext()) {
                        local.put(row.variable,iterator.next());
                        if (state!=null) {
                            state.put("index",index);
                            state.put("number",index+1);
                            state.put("first",index==0);
                            state.put("even",(index+1)%2==0);
                        }
                        index++;
                        if (row.filter.test(local)) return write(line,row,local);
                    }
                    iterator=null;
                    oddStyles=evenStyles=null;
                    local=state=null;
                    position++;
                }
                if (physical>=layout.end()) return false;
                physical++;
                return true;
            }

            private boolean write(Line line, Row row, Map<String,Object> values) {
                layout.beginRow(physical++);
                boolean even = row.body && (emitted++ & 1)!=0;
                List<Map<String,String>> styles = even ? row.even : row.odd;
                SheetData.Prepared[] prepared = even ? evenStyles : oddStyles;
                for (int i=0;i<row.cells.size();i++) {
                    TemplateCell cell=row.cells.get(i);
                    int column=layout.place(cell);
                    if (prepared!=null && cell.rows==1 && cell.columns==1) {
                        lane.fit(column+1);
                        lane.sheet.preparedCell(line.row, lane.offset+column, cell.value.get(values), prepared[i]);
                    } else lane.write(line,column,cell,cell.columns,values,styles.get(i));
                }
                line.height(row.height);
                return true;
            }
        };
    }

    static Iterable<?> items(Object source) {
        check(source!=null,"Loop source is null");
        if (source instanceof Iterable) return (Iterable<?>) source;
        if (source instanceof Object[]) return Arrays.asList((Object[]) source);
        if (!source.getClass().isArray()) throw new SheetWeaveException("Loop source must be Iterable or array");
        int length = Array.getLength(source);
        return new AbstractList<Object>() {
            @Override public Object get(int i) { return Array.get(source, i); }
            @Override public int size() { return length; }
        };
    }
}
