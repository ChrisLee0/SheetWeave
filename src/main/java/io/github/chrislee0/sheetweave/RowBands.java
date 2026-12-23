package io.github.chrislee0.sheetweave;

import java.util.*;
import org.w3c.dom.Element;

/** Overlay colors once at plan construction. The first visible body row is odd. */
final class RowBands {
    private final Map<String,String> odd=new HashMap<>(), even=new HashMap<>();

    static RowBands read(Element table) {
        RowBands bands=new RowBands();
        for (String key : new String[]{"background","color"}) {
            String property=key.equals("background") ? "background-color" : "color";
            if (table.hasAttribute("odd-"+key)) bands.odd.put(property,Colors.hex(table.getAttribute("odd-"+key)));
            if (table.hasAttribute("even-"+key)) bands.even.put(property,Colors.hex(table.getAttribute("even-"+key)));
        }
        return bands;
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
