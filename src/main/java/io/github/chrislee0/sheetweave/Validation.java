package io.github.chrislee0.sheetweave;

import static io.github.chrislee0.sheetweave.SheetWeaveException.check;

/** Excel custom validation. A true result permits direct entry. */
public final class Validation {
    final Range range;
    String expression, title, message;
    boolean allowBlank;

    Validation(Range range) { this.range=range; }

    public Validation formula(String value) {
        expression=new Formula(value,null).expression;
        return this;
    }

    public Validation allowBlank(boolean value) { allowBlank=value; return this; }

    public Validation error(String title,String message) {
        validateError(title,message);
        this.title=title;
        this.message=message;
        return this;
    }

    static void validateError(String title,String message) {
        check(title!=null && title.length()<=32 && message!=null && !message.isEmpty() && message.length()<=225,
            "Validation error title or message exceeds Excel limits or is missing");
        CellXml.escape(title);
        CellXml.escape(message);
    }
}
