package io.github.chrislee0.sheetweave;

import java.util.*;
import java.util.function.*;

/** Immutable typed table. Row selectors are evaluated once per source record. */
public final class DataTable<T> extends RowBlock {
    interface Factory<T> {
        RowFlow.Plan plan(RowBands bands, List<Function<? super T,Style>> selectors);
    }
    private final Factory<T> factory;
    private final RowBands bands;
    private final List<Function<? super T,Style>> selectors;

    DataTable(Factory<T> factory, RowBands bands, List<Function<? super T,Style>> selectors) {
        super(factory.plan(bands,selectors));
        this.factory=factory;
        this.bands=bands;
        this.selectors=selectors;
    }

    public DataTable<T> rowStyleWhen(Predicate<? super T> condition, Style... styles) {
        Objects.requireNonNull(condition);
        Style style=Style.compose(styles);
        return rowStyleBy(item -> condition.test(item) ? style : null);
    }

    public DataTable<T> rowStyleBy(Function<? super T,Style> select) {
        List<Function<? super T,Style>> copy=new ArrayList<>(selectors);
        copy.add(Objects.requireNonNull(select));
        return new DataTable<>(factory,bands,copy);
    }

    public DataTable<T> striped() { return striped("#E6F3FF","white"); }
    public DataTable<T> striped(String odd,String even) {
        RowBands palette=bands.copy();
        palette.set("background-color",odd,even);
        return new DataTable<>(factory,palette,selectors);
    }
}
