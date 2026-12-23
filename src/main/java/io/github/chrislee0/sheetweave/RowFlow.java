package io.github.chrislee0.sheetweave;

import java.util.*;
import static io.github.chrislee0.sheetweave.SheetWeaveException.check;

/** A plan prepares widths without opening iterators. A cursor advances one physical row at a time. */
final class RowFlow {
    interface Plan { Cursor open(Scope scope, Lane lane); }
    interface Cursor { boolean next(Line line); }
    static final Cursor EMPTY = line -> false;

    static final class Scope {
        final Map<String,Object> values, context;
        final Scope caller;
        final Map<String,Plan> fills;
        Scope(Map<String,Object> values, Map<String,Object> context, Scope caller, Map<String,Plan> fills) {
            this.values=values;
            this.context=context;
            this.caller=caller;
            this.fills=fills;
        }
    }

    static final class Line {
        int row, height;
        void height(int points) { height=Math.max(height,points); }
    }

    static void write(Sheet sheet, int first, Cursor cursor, boolean preserveEmptyRows) {
        Line line = new Line();
        line.row = first;
        while (cursor.next(line)) {
            check(line.row < TableLayout.MAX_ROWS, "Excel row limit exceeded");
            if (preserveEmptyRows || line.height > 0) sheet.height(line.row, line.height);
            line.height = 0;
            line.row++;
        }
    }

    static final class Lane {
        final Sheet sheet;
        final int offset, columns;
        Lane(Sheet sheet, int offset, int columns) {
            this.sheet=sheet;
            this.offset=offset;
            this.columns=columns;
        }

        void fit(int end) { check(end<=columns,"Content exceeds lane columns"); }

        void write(Line line, int col, TemplateCell cell, int span, Map<String,Object> values, Map<String,String> style) {
            fit(col+span);
            check(line.row<=TableLayout.MAX_ROWS-cell.rows,"Cell exceeds Excel limits");
            sheet.cell(line.row,offset+col,cell.value.get(values),style,cell.rows,span);
        }
    }

    static Plan sequence(List<Plan> plans) {
        return (scope,lane) -> {
            List<Cursor> cursors=new ArrayList<>();
            for (Plan plan : plans) cursors.add(plan.open(scope,lane));
            return new Cursor() {
                int index;
                public boolean next(Line line) {
                    while (index<cursors.size()) {
                        if (cursors.get(index).next(line)) return true;
                        index++;
                    }
                    return false;
                }
            };
        };
    }

    static Plan horizontal(List<Plan> plans, List<Integer> widths, int gap) {
        long total=(long)gap*(plans.size()-1);
        for (int width : widths) total+=width;
        check(total<=TableLayout.MAX_COLUMNS,"Horizontal layout exceeds Excel columns");
        int columns=(int)total;
        return (scope,lane) -> {
            lane.fit(columns);
            List<Cursor> active=new ArrayList<>();
            int start=lane.offset;
            for (int i=0;i<plans.size();i++) {
                int width=widths.get(i);
                active.add(plans.get(i).open(scope,new Lane(lane.sheet,start,width)));
                start+=width+gap;
            }
            return line -> {
                for (int i=0;i<active.size();) {
                    if (active.get(i).next(line)) i++;
                    else active.remove(i);
                }
                return !active.isEmpty();
            };
        };
    }

    static Cursor javaRows(Component factory, Object data, Map<String,Object> context, Lane lane) {
        return new Cursor() {
            Iterator<Object[]> rows;
            public boolean next(Line line) {
                if (rows==null) rows=Objects.requireNonNull(factory.rows(data,context),"Component iterator");
                if (!rows.hasNext()) return false;
                Object[] cells=Objects.requireNonNull(rows.next(),"Component row");
                lane.fit(cells.length);
                for (int i=0;i<cells.length;i++)
                    lane.sheet.cell(line.row,lane.offset+i,cells[i],Collections.emptyMap(),1,1);
                return true;
            }
        };
    }
}
