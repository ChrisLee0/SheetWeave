package io.github.chrislee0.sheetweave;

import static io.github.chrislee0.sheetweave.SheetWeaveException.check;

/** A trusted Excel expression and optional caller-supplied cached value. */
final class Formula {
    final String expression;
    final Object cached;

    Formula(String expression,Object cached) {
        String text=expression.trim();
        if (text.startsWith("=")) text=text.substring(1).trim();
        check(!text.isEmpty() && !text.startsWith("=") && text.length()<=8192,"Invalid formula length or prefix");
        Biff12.validate(text);
        this.expression=text;
        if (cached instanceof Number) cached=SheetData.number((Number)cached);
        else if (cached instanceof String) {
            check(((String)cached).length()<=32767,"Formula cache exceeds Excel text limit");
            Biff12.validate((String)cached);
        } else check(cached==null || cached instanceof Boolean,"Expected numeric, text or boolean formula cache");
        this.cached=cached;
    }

    static String literal(String s) {
        check(s.length()<=255,"Excel formula string exceeds 255 characters, use a cell reference or native link");
        return "\""+s.replace("\"","\"\"")+"\"";
    }
}
