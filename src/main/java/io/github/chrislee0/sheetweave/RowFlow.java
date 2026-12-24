package io.github.chrislee0.sheetweave;

import java.util.*;
import static io.github.chrislee0.sheetweave.SheetWeaveException.check;

/** A plan prepares widths, sampling only when requested. A cursor advances one physical row at a time. */
final class RowFlow {
    interface Plan { Cursor open(Lane lane); }
    interface Cursor { boolean next(Line line); }
    static final Cursor EMPTY = line -> false;

    static final class Line {
        int row, height;
        void height(int points) { height=Math.max(height,points); }
    }

    static void write(Sheet sheet, int first, Cursor cursor, boolean preserveEmptyRows) {
        Line line = new Line();
        line.row = first;
        while (true) {
            sheet.book.checkpoint();
            if (!cursor.next(line)) break;
            check(line.row < TableLayout.MAX_ROWS, "Excel row limit exceeded");
            if (preserveEmptyRows || line.height > 0) sheet.height(line.row, line.height);
            line.height = 0;
            line.row++;
        }
    }

    static final class Lane {
        final TableLayout grid;
        final Style body, header;
        private Map<Integer,Style> rowColumns;
        Map<String,String> rowStyle(int column) {
            if (sheet.columnStyles.isEmpty()) return body.values;
            Style columnStyle = sheet.columnStyles.get(column);
            if (columnStyle == null) return body.values;
            if (rowColumns == null) rowColumns = new HashMap<>();
            Style style = rowColumns.get(column);
            if (style == null) {
                style = columnStyle.derive(body);
                rowColumns.put(column,style);
            }
            return style.values;
        }
        final Sheet sheet;
        final int offset, columns;
        Lane(Sheet sheet, int offset, int columns) {
            this(sheet,offset,columns,new TableLayout(),sheet.bodyStyle,sheet.headerStyle);
        }
        private Lane(Sheet sheet, int offset, int columns, TableLayout grid, Style body, Style header) {
            this.grid=grid;
            this.body=body;
            this.header=header;
            this.sheet=sheet;
            this.offset=offset;
            this.columns=columns;
        }

        Lane child(int offset, int columns) {
            return new Lane(sheet,offset,columns,new TableLayout(),body,header);
        }
        Lane styled(Style bodyStyle, Style headerStyle) {
            return new Lane(sheet,offset,columns,grid,body.derive(bodyStyle),header.derive(headerStyle));
        }

        void fit(int end) { check(end<=columns,"Content exceeds lane columns"); }

    }

    static Plan sequence(List<Plan> plans) {
        return lane -> {
            List<Cursor> cursors=new ArrayList<>();
            for (Plan plan : plans) cursors.add(plan.open(lane));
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
        return lane -> {
            lane.fit(columns);
            List<Cursor> active=new ArrayList<>();
            int start=lane.offset;
            for (int i=0;i<plans.size();i++) {
                int width=widths.get(i);
                Lane child = lane.child(start,width);
                active.add(drain(plans.get(i).open(child),child));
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

    static void cells(Line line, Lane lane, Object[] values) {
        lane.grid.beginRow(line.row);
        for (Object value : values) {
            int cols = value instanceof Cell ? ((Cell)value).columns : 1;
            int rows = value instanceof Cell ? ((Cell)value).rows : 1;
            int col = lane.grid.place(rows,cols);
            lane.fit(col+cols);
            lane.sheet.cell(line.row, lane.offset+col, value, lane.rowStyle(lane.offset+col+1), rows, cols);
        }
    }

    static Cursor drain(Cursor body, Lane lane) {
        return new Cursor() {
            boolean done;
            public boolean next(Line line) {
                if (!done && body.next(line)) return true;
                done = true;
                return line.row < lane.grid.end();
            }
        };
    }
}
