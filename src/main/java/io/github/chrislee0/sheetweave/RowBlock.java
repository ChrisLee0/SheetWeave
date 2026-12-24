package io.github.chrislee0.sheetweave;

import java.util.*;
import static io.github.chrislee0.sheetweave.SheetWeaveException.check;

/** Composable row sequence. Sampled tables read a bounded prefix at preparation. */
public final class RowBlock {
    private final RowFlow.Plan plan;

    private final RowFlow.Plan source;
    private final Style body, header;
    private final String role;

    RowBlock(RowFlow.Plan plan) { this(plan,Style.EMPTY,Style.EMPTY,null); }
    private RowBlock(RowFlow.Plan source, Style body, Style header, String role) {
        this.role=role;
        this.source=source;
        this.body=body;
        this.header=header;
        plan = role==null && body == Style.EMPTY && header == Style.EMPTY ? source :
            lane -> source.open(lane.styled(role==null ? body : lane.sheet.theme.style(role).derive(body),header));
    }

    RowFlow.Cursor open(RowFlow.Lane lane) { return plan.open(lane); }

    /** A named scope also identifies failures and debug ranges. */
    public RowBlock named(String name) {
        String key = Theme.name(name);
        return new RowBlock(lane -> lane.openNamed(key,source),body,header,role);
    }

    public RowBlock role(String name) {
        return new RowBlock(source,body,header,Theme.name(name));
    }

    public RowBlock style(Style... styles) { return bodyStyle(styles); }
    public RowBlock bodyStyle(Style... styles) {
        return new RowBlock(source,body.derive(styles),header,role);
    }
    public RowBlock headerStyle(Style... styles) {
        return new RowBlock(source,body,header.derive(styles),role);
    }

    public static RowBlock row(Object... cells) {
        return rows(Collections.singletonList(cells.clone()));
    }

    public static RowBlock rows(Iterable<Object[]> source) {
        Objects.requireNonNull(source);
        return new RowBlock(lane -> new RowFlow.Cursor() {
            Iterator<Object[]> rows;
            public boolean next(RowFlow.Line line) {
                if (rows == null) rows = source.iterator();
                if (!rows.hasNext()) return false;
                RowFlow.cells(line,lane,rows.next());
                return true;
            }
        });
    }

    static RowBlock table(RowBlock[] rows) {
        RowFlow.Plan body = planOf(rows);
        return new RowBlock(lane -> {
            RowFlow.Lane grid = lane.child(lane.offset,lane.columns);
            return RowFlow.drain(body.open(grid),grid);
        });
    }

    static RowBlock stack(RowBlock... children) { return new RowBlock(planOf(children)); }

    public RowBlock height(int points) {
        check(points > 0 && points <= 409, "Invalid row height");
        return new RowBlock(lane -> {
            RowFlow.Cursor cursor = source.open(lane);
            return line -> {
                if (!cursor.next(line)) return false;
                line.height(points);
                return true;
            };
        },body,header,role);
    }

    static <T> RowBlock each(Iterable<T> source, java.util.function.Function<? super T,RowBlock> mapper) {
        return new RowBlock(lane -> new RowFlow.Cursor() {
            Iterator<T> input;
            RowFlow.Cursor current = RowFlow.EMPTY;
            public boolean next(RowFlow.Line line) {
                if (input == null) input = source.iterator();
                while (!current.next(line)) {
                    lane.sheet.book.checkpoint();
                    if (!input.hasNext()) return false;
                    current = mapper.apply(input.next()).plan.open(lane);
                }
                return true;
            }
        });
    }

    private static RowFlow.Plan planOf(RowBlock[] blocks) {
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
            this.body=planOf(blocks);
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

    static void write(Sheet sheet, int first, RowBlock[] blocks) {
        RowFlow.Lane lane = new RowFlow.Lane(sheet,0,TableLayout.MAX_COLUMNS);
        ExportMetrics metrics = sheet.book.metrics;
        if (metrics!=null) metrics.start("layout");
        RowFlow.Cursor cursor = RowFlow.drain(planOf(blocks).open(lane),lane);
        if (metrics!=null) metrics.start("rows");
        RowFlow.write(sheet, first, cursor, true);
    }
}
