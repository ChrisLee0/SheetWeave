package io.github.chrislee0.sheetweave;

import java.util.*;

/** Overlay colors once at plan construction. The first visible body row is odd. */
final class RowBands {
    private final Map<String,String> odd=new HashMap<>(), even=new HashMap<>();


    RowBands copy() {
        RowBands copy = new RowBands();
        copy.odd.putAll(odd); copy.even.putAll(even);
        return copy;
    }

    void set(String property,String first,String second) {
        odd.put(property,Colors.hex(first));
        even.put(property,Colors.hex(second));
    }

    Map<String,String> apply(Map<String,String> base, boolean first) {
        return apply(base,false,first);
    }

    Map<String,String> apply(Map<String,String> base, boolean fixedBackground, boolean first) {
        Map<String,String> overlay=first ? odd : even;
        if (overlay.isEmpty()) return base;
        Map<String,String> result=new HashMap<>(base);
        result.putAll(overlay);
        if (fixedBackground) result.put("background-color",base.get("background-color"));
        return result;
    }
}
