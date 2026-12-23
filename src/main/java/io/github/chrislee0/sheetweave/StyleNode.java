package io.github.chrislee0.sheetweave;

import java.util.*;
import org.w3c.dom.Element;

/** Logical element used for selector matching; independent of Excel coordinates. */
final class StyleNode {
    final String tag;
    final String id;
    final Set<String> classes;
    final StyleNode parent;
    static StyleNode from(Element element, StyleNode parent) {
        return new StyleNode(element.getLocalName(), element.getAttribute("id"), element.getAttribute("class"), parent);
    }

    StyleNode(String tag, String id, String classes, StyleNode parent) {
        this.tag = tag;
        this.id = id;
        this.classes = classes.trim().isEmpty() ? Collections.emptySet() : new HashSet<>(Arrays.asList(classes.trim().split("\\s+")));
        this.parent = parent;
    }
}
