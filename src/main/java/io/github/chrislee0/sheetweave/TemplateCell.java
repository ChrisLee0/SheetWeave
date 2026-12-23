package io.github.chrislee0.sheetweave;

import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import org.w3c.dom.*;

/** Static geometry, style and value reader for one template cell, reused by every loop iteration. */
final class TemplateCell {
    static final String NS = "urn:sheetweave";
    final int rows, columns;
    final double width;
    final Map<String, String> style;
    final Expressions.Value value;

    TemplateCell(Element cell, StyleNode parent, Stylesheet stylesheet) {
        StyleNode node = StyleNode.from(cell, parent);
        rows = integer(cell, "rowspan", 1);
        columns = integer(cell, cell.hasAttribute("span") ? "span" : "colspan", 1);
        width = ColumnWidths.header(cell);
        style = stylesheet.resolve(node);
        if (cell.hasAttribute("format")) style.put(Styles.FORMAT, cell.getAttribute("format"));
        Element anchor=(Element)cell.getElementsByTagName("a").item(0);
        if (anchor!=null) value=TemplateLink.anchor(cell,anchor,node,stylesheet,style);
        else if (cell.hasAttributeNS(NS, "value")) {
            if (!cell.getTextContent().trim().isEmpty() || cell.getElementsByTagName("*").getLength() != 0) {
                value = model -> { throw new SheetWeaveException("sw:value cannot be combined with cell content"); };
            } else value = Expressions.value(cell.getAttributeNS(NS, "value"));
        } else value=content(cell,node,stylesheet,style);
    }

    static Expressions.Value content(Element cell,StyleNode node,Stylesheet stylesheet,Map<String,String> style) {
        if (cell.getElementsByTagName("*").getLength()==0) {
            String literal=cell.getTextContent().trim();
            return model -> literal;
        }
        Inline content=inline(cell,node,stylesheet,style);
        return cell.getElementsByTagName("span").getLength()==0 ? content::text : content::richText;
    }

    // The schema already enforces the numeric ranges of these attributes.
    static int integer(Element element, String attribute, int fallback) {
        return element.hasAttribute(attribute) ? Integer.parseInt(element.getAttribute(attribute).trim()) : fallback;
    }

    private interface Inline {
        void append(Map<String, Object> model, BiConsumer<String, Map<String, String>> output);

        default String text(Map<String, Object> model) {
            StringBuilder result = new StringBuilder();
            append(model, (text, style) -> result.append(text));
            return result.toString().trim();
        }

        default RichText richText(Map<String, Object> model) {
            RichText result = RichText.create();
            append(model, result::add);
            result.trimTemplate();
            return result;
        }
    }

    private static Inline inline(Element element, StyleNode node, Stylesheet stylesheet, Map<String, String> style) {
        List<Inline> parts = new ArrayList<>();
        for (Node child = element.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (child instanceof Text) {
                String literal = child.getNodeValue();
                parts.add((model, out) -> out.accept(literal, style));
            } else if (child instanceof Element) {
                Element part = (Element) child;
                switch (part.getLocalName()) {
                    case "out":
                        Expressions.Value reader = Expressions.value(part.getAttribute("value"));
                        parts.add((model, out) -> {
                            Object v = reader.get(model);
                            if (v != null) out.accept(v.toString(), style);
                        });
                        break;
                    case "span":
                        StyleNode span = StyleNode.from(part, node);
                        parts.add(inline(part, span, stylesheet, stylesheet.resolve(span)));
                        break;
                    case "choose":
                        parts.add(choice(part, node, stylesheet, style));
                        break;
                    default: throw new SheetWeaveException("Unsupported inline element " + part.getLocalName());
                }
            }
        }
        return (model, out) -> {
            for (Inline part : parts) part.append(model, out);
        };
    }

    private static Inline choice(Element choose, StyleNode node, Stylesheet stylesheet, Map<String, String> style) {
        // Build an if/else chain in reverse, evaluating only the selected branch at runtime.
        Inline chain = (model, out) -> {};
        for (Node child = choose.getLastChild(); child != null; child = child.getPreviousSibling()) {
            if (!(child instanceof Element)) continue;
            Element branch = (Element) child;
            Inline body = inline(branch, node, stylesheet, style);
            if (branch.hasAttribute("test")) {
                Predicate<Map<String, Object>> test = Expressions.condition(branch.getAttribute("test"));
                Inline fallback = chain;
                chain = (model, out) -> (test.test(model) ? body : fallback).append(model, out);
            } else chain = body;
        }
        return chain;
    }
}
