package io.github.chrislee0.sheetweave;

import java.util.*;
import static io.github.chrislee0.sheetweave.SheetWeaveException.check;

/** Java equivalent of a sequence of template blocks. Sources are opened only on the first pull. */
public final class RowBlock {
    private final RowFlow.Plan plan;

    private RowBlock(RowFlow.Plan plan) { this.plan=plan; }

    public static RowBlock row(Object... cells) {
        return rows(Collections.singletonList(cells.clone()));
    }

    public static RowBlock rows(Iterable<Object[]> source) {
        Objects.requireNonNull(source);
        return new RowBlock((scope,lane) -> RowFlow.javaRows((data,context) -> source.iterator(),
            null,scope.context,lane));
    }

    private static RowFlow.Plan stack(RowBlock[] blocks) {
        List<RowFlow.Plan> plans=new ArrayList<>();
        for (RowBlock block : blocks) plans.add(block.plan);
        return RowFlow.sequence(plans);
    }

    public static final class Lane {
        private final int columns;
        private final RowFlow.Plan body;
        private Lane(int columns, RowBlock[] blocks) {
            check(columns>0 && columns<=TableLayout.MAX_COLUMNS,"Invalid lane columns");
            this.columns=columns;
            this.body=stack(blocks);
        }
    }

    public static Lane lane(int columns, RowBlock... blocks) { return new Lane(columns,blocks); }

    public static RowBlock horizontal(int gap, Lane... lanes) {
        check(gap>=0 && gap<=TableLayout.MAX_COLUMNS && lanes.length>0,"Invalid horizontal layout");
        List<RowFlow.Plan> plans=new ArrayList<>();
        List<Integer> widths=new ArrayList<>();
        for (Lane lane : lanes) {
            plans.add(lane.body);
            widths.add(lane.columns);
        }
        return new RowBlock(RowFlow.horizontal(plans,widths,gap));
    }

    static void write(WorkbookWriter.Sheet sheet, int first, RowBlock[] blocks) {
        RowFlow.Scope scope=new RowFlow.Scope(Collections.emptyMap(),Collections.emptyMap(),null,Collections.emptyMap());
        RowFlow.Cursor cursor=stack(blocks).open(scope,new RowFlow.Lane(sheet,0,TableLayout.MAX_COLUMNS));
        RowFlow.Line line=new RowFlow.Line();
        line.row=first;
        while (cursor.next(line)) sheet.height(line.row++,line.height);
    }
}
