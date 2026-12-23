package io.github.chrislee0.sheetweave;

import static io.github.chrislee0.sheetweave.SheetWeaveException.check;

/** One expression evaluated relative to the top-left cell. Configure before sheet close. */
public final class ConditionalFormat {
    final Range range;
    String expression, background, color;
    int id;

    ConditionalFormat(Range range) { this.range=range; }

    public ConditionalFormat when(String formula) {
        expression=new Formula(formula,null).expression;
        return this;
    }

    public ConditionalFormat background(String value) {
        background=Colors.hex(value);
        return this;
    }

    public ConditionalFormat color(String value) {
        color=Colors.hex(value);
        return this;
    }

    void register(Styles styles) {
        check(expression!=null && (background!=null || color!=null),"Conditional format requires a formula and colors");
        id=styles.differentials.computeIfAbsent(java.util.Arrays.asList(background,color),key -> styles.differentials.size());
    }
}
