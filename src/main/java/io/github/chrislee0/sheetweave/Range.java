package io.github.chrislee0.sheetweave;

import java.util.*;
import static io.github.chrislee0.sheetweave.SheetWeaveException.check;
import static io.github.chrislee0.sheetweave.TableLayout.*;

/** Validated inclusive rectangle, stored with zero-based coordinates for both encoders. */
final class Range {
    private static final java.util.regex.Pattern A1=java.util.regex.Pattern.compile(
        "[A-Z]{1,3}[1-9][0-9]{0,6}(:[A-Z]{1,3}[1-9][0-9]{0,6})?");
    final int top, bottom, left, right;
    final EnumSet<IgnoredError> checks = EnumSet.noneOf(IgnoredError.class);

    final String address;

    static Range parse(String range) {
        String key=range.toUpperCase(Locale.ROOT);
        check(A1.matcher(key).matches(),"Invalid A1 range");
        int left=1, top=1, firstRow=0, firstCol=0;
        for (String address:key.split(":")) {
            int i=0, col=0;
            while (address.charAt(i)>='A') col=col*26+address.charAt(i++)-'A'+1;
            int row=Integer.parseInt(address.substring(i));
            check(col>=left && col<=MAX_COLUMNS && row>=top && row<=MAX_ROWS,"Invalid Excel range");
            if (firstRow==0) { firstRow=row; firstCol=col; }
            left=col; top=row;
        }
        return new Range(key, firstRow-1, top-1, firstCol-1, left-1);
    }

    private Range(String address, int top, int bottom, int left, int right) {
        this.address = address;
        this.top = top;
        this.bottom = bottom;
        this.left = left;
        this.right = right;
    }
}
