package io.github.chrislee0.sheetweave;

import java.lang.reflect.Array;
import java.util.*;
import java.util.function.Predicate;
import org.w3c.dom.*;
import static io.github.chrislee0.sheetweave.TemplateCell.integer;
import static io.github.chrislee0.sheetweave.TemplateCell.NS;
import static io.github.chrislee0.sheetweave.SheetWeaveException.check;

/** Prepare each sheet's static layout before consuming its data sources. */
final class TemplateRenderer {
    private final WorkbookWriter workbook;
    private final Stylesheet stylesheet;
    private final Map<String, Object> model;
    private final TableLayout layout = new TableLayout();
    private WorkbookWriter.Sheet sheet;
    private int rowIndex;

    TemplateRenderer(WorkbookWriter workbook, Stylesheet stylesheet, Map<String, Object> model) {
        this.workbook = workbook;
        this.stylesheet = stylesheet;
        this.model = model;
    }

    void render(Element root) {
        StyleNode rootStyle = StyleNode.from(root, null);
        for (Element element : children(root)) {
            if ("property".equals(element.getLocalName())) {
                workbook.property(element.getAttribute("name"), element.getAttribute("value"));
            } else {
                renderSheet(element, StyleNode.from(element, rootStyle));
            }
        }
    }

    private void renderSheet(Element element, StyleNode parent) {
        sheet = workbook.sheet(element.getAttribute("name"));
        if (element.hasAttribute("used-range")) sheet.usedRange(element.getAttribute("used-range"));
        rowIndex = 0;
        String grid = element.getAttribute("show-grid-lines").trim();
        if ("false".equals(grid) || "0".equals(grid)) sheet.hideGridLines();
        ColumnWidths.configure(element, sheet);
        sheet.freeze(integer(element, "freeze-cols", 0), integer(element, "freeze-rows", 0));

        // Both encodings require all column widths before the first row, even when a title precedes a table.
        List<Runnable> blocks = new ArrayList<>();
        for (Element block : children(element)) {
            if (!visible(block)) continue;
            switch (block.getLocalName()) {
                case "ignore-error":
                    sheet.ignoreErrors(block.getAttribute("range"), IgnoredError.parse(block.getAttribute("type")));
                    break;
                case "spacer":
                    int count = integer(block, "rows", 1);
                    blocks.add(() -> rowIndex += count);
                    break;
                case "text":
                    TemplateCell text = new TemplateCell(block, parent, stylesheet);
                    int height = integer(block, "height", 0);
                    blocks.add(() -> {
                        write(text, 0, model);
                        endRow(height);
                    });
                    break;
                case "table":
                    List<Row> rows = new ArrayList<>();
                    collectRows(block, parent, rows);
                    prepareWidths(rows);
                    blocks.add(() -> renderTable(rows));
                    break;
                default: throw new SheetWeaveException("Unsupported sheet child " + block.getLocalName());
            }
        }
        for (Runnable block : blocks) {
            block.run();
            check(rowIndex <= TableLayout.MAX_ROWS, "Excel row limit exceeded");
        }
    }

    private boolean visible(Element element) {
        return !element.hasAttributeNS(NS, "if") || Expressions.condition(element.getAttributeNS(NS, "if")).test(model);
    }

    private void collectRows(Element container, StyleNode parent, List<Row> rows) {
        StyleNode section = StyleNode.from(container, parent);
        for (Element element : children(container)) {
            if (!element.hasAttributeNS(NS, "each") && !visible(element)) continue;
            if ("tr".equals(element.getLocalName())) rows.add(new Row(element, section));
            else collectRows(element, section, rows);
        }
    }

    private void prepareWidths(List<Row> rows) {
        int last = rows.size() - 1;
        while (last >= 0 && !rows.get(last).hasWidths) last--;
        if (last < 0) return;
        layout.reset(0);
        for (int i = 0; i <= last; i++) {
            Row row = rows.get(i);
            check(row.loop == null, "Declare header widths before loop rows");
            layout.beginRow(i);
            for (TemplateCell cell : row.cells) {
                int start = layout.place(cell);
                if (cell.width != 0) {
                    for (int c = 1; c <= cell.columns; c++) sheet.headerWidth(start + c, cell.width);
                }
            }
        }
    }

    private void renderTable(List<Row> rows) {
        layout.reset(rowIndex);
        for (Row row : rows) {
            if (row.loop == null) row.write(model);
            else row.repeat();
        }
        rowIndex = Math.max(rowIndex, layout.end());
    }

    private void write(TemplateCell cell, int column, Map<String, Object> scope) {
        sheet.cell(rowIndex, column, cell.value.get(scope), cell.style, cell.rows, cell.columns);
    }

    private void endRow(int height) {
        if (height > 0) sheet.height(rowIndex, height);
        rowIndex++;
    }

    private final class Row {
        final List<TemplateCell> cells = new ArrayList<>();
        final int height;
        final String loop, alias;
        final Predicate<Map<String, Object>> filter;
        boolean hasWidths;

        Row(Element row, StyleNode parent) {
            StyleNode style = StyleNode.from(row, parent);
            height = integer(row, "height", 0);
            loop = row.hasAttributeNS(NS, "each") ? row.getAttributeNS(NS, "each") : null;
            alias = row.getAttributeNS(NS, "index");
            filter = loop != null && row.hasAttributeNS(NS, "if") ? Expressions.condition(row.getAttributeNS(NS, "if")) : null;
            for (Element element : children(row)) {
                TemplateCell cell = new TemplateCell(element, style, stylesheet);
                cells.add(cell);
                hasWidths |= cell.width != 0;
            }
        }

        void repeat() {
            int colon = loop.indexOf(':'); // Binding syntax is checked by the XSD.
            String variable = loop.substring(0, colon).trim();
            check(!alias.equals(variable), "Invalid loop index alias");
            Object data = Expressions.value(loop.substring(colon + 1)).get(model);
            check(data != null, "Loop source is null");

            // One local scope per loop. Sibling loops and the outer model never see its aliases.
            Map<String, Object> scope = new HashMap<>(model);
            Map<String, Object> state = alias.isEmpty() ? Collections.emptyMap() : new HashMap<>();
            if (!alias.isEmpty()) scope.put(alias, state);
            int index = 0;
            for (Object item : items(data)) {
                scope.put(variable, item);
                if (!alias.isEmpty()) {
                    state.put("index", index);
                    state.put("number", index + 1);
                    state.put("first", index == 0);
                    state.put("even", (index + 1) % 2 == 0);
                }
                if (filter == null || filter.test(scope)) write(scope);
                index++;
            }
        }

        void write(Map<String, Object> scope) {
            layout.beginRow(rowIndex);
            for (TemplateCell cell : cells) TemplateRenderer.this.write(cell, layout.place(cell), scope);
            endRow(height);
        }
    }

    private static Iterable<?> items(Object source) {
        if (source instanceof Iterable) return (Iterable<?>) source;
        if (source instanceof Object[]) return Arrays.asList((Object[]) source);
        if (!source.getClass().isArray()) throw new SheetWeaveException("Loop source must be Iterable or array");
        int length = Array.getLength(source);
        return new AbstractList<Object>() {
            @Override public Object get(int i) { return Array.get(source, i); }
            @Override public int size() { return length; }
        };
    }

    private static List<Element> children(Element element) {
        List<Element> result = new ArrayList<>();
        for (Node child = element.getFirstChild(); child != null; child = child.getNextSibling())
            if (child instanceof Element) result.add((Element) child);
        return result;
    }
}
