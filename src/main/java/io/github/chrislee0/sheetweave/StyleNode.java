package io.github.chrislee0.sheetweave;

import java.util.*;
import org.w3c.dom.Element;

/** Logical element used for selector matching; independent of Excel coordinates. */
final class StyleNode {
    final String tag;
    final String id;
    final Set<String> classes;
    final StyleNode parent;
    private Map<String,String> overrides = Collections.emptyMap();

    void applyOverrides(Map<String,String> style) {
        style.putAll(overrides);
    }

    static StyleNode from(Element element, StyleNode parent) {
        String tag = element.getLocalName();
        StyleNode node = new StyleNode(tag, element.getAttribute("id"), element.getAttribute("class"), parent);
        if ("th".equals(tag) || "td".equals(tag)) node.readAttributes(element);
        return node;
    }

    private void readAttributes(Element cell) {
        if (cell.hasAttribute("textAlign")) put("text-align", cell.getAttribute("textAlign"));
        if (cell.hasAttribute("verticalAlign")) {
            String value = cell.getAttribute("verticalAlign");
            put("vertical-align", "center".equals(value) ? "middle" : value);
        }
        if (cell.hasAttribute("backgroundColor"))
            put("background-color", Colors.hex(cell.getAttribute("backgroundColor")));
        if (cell.hasAttribute("fontSize")) {
            String size = cell.getAttribute("fontSize");
            if (!size.endsWith("pt")) size += "pt";
            Styles.fontSize(size);
            put("font-size", size);
        }
        if (cell.hasAttribute("bold")) put("font-weight", flag(cell, "bold"));
        if (cell.hasAttribute("italic")) put("font-style", flag(cell, "italic"));
        if (cell.hasAttribute("indent")) put("indent", cell.getAttribute("indent"));
    }

    private static String flag(Element cell, String name) {
        String value = cell.getAttribute(name).trim();
        return "true".equals(value) || "1".equals(value) ? name : "normal";
    }

    private void put(String property, String value) {
        if (overrides.isEmpty()) overrides = new HashMap<>();
        overrides.put(property, value);
    }

    StyleNode(String tag, String id, String classes, StyleNode parent) {
        this.tag = tag;
        this.id = id;
        this.classes = classes.trim().isEmpty() ? Collections.emptySet() : new HashSet<>(Arrays.asList(classes.trim().split("\\s+")));
        this.parent = parent;
    }
}
