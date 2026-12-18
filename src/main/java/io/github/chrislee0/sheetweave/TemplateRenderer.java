package io.github.chrislee0.sheetweave;

import java.lang.reflect.Array;
import java.math.*;
import java.util.*;
import org.w3c.dom.*;

/** Forward-only renderer for schema-validated templates. */
final class TemplateRenderer {
    private final XlsxWriter workbook;
    private final Stylesheet stylesheet;
    private XlsxWriter.Sheet sheet;
    private int rowIndex;
    private final int[] until = new int[16384];
    private int tableEnd;
    TemplateRenderer(XlsxWriter workbook, Stylesheet stylesheet) {
        this.workbook = workbook; this.stylesheet = stylesheet;
    }
    void render(Element root, Map<String, Object> model) {
        require(root.getTagName().equals("sw:workbook"), "Root must be sw:workbook");
        StyleNode rootStyle = node(root, null);
        for (Element element : children(root)) {
            if (element.getTagName().equals("sw:property")) {
                workbook.property(element.getAttribute("name"),element.getAttribute("value"));
                continue;
            }
            require(element.getTagName().equals("sw:sheet"), "workbook only accepts sw:sheet");
            String name = element.getAttribute("name");
            require(!name.isEmpty(), "Sheet name is required");
            sheet = workbook.sheet(name); rowIndex = 0;
            String grid=element.getAttribute("show-grid-lines");
            if ("false".equals(grid) || "0".equals(grid)) sheet.hideGridLines();
            boolean configured=false;
            for (String key : Arrays.asList("widths","widths-pixels","widths-raw")) {
                if (!element.hasAttribute(key)) continue;
                require(!configured,"Specify only one width unit per sheet");
                configured=true;
                String[] widths=element.getAttribute(key).split(",",-1);
                require(widths.length<=16384,"Too many columns");
                for (String item : widths) {
                    double width=Double.parseDouble(item.trim());
                    if (key.equals("widths-pixels")) {
                        require(width==Math.rint(width),"Pixel width must be an integer");
                        sheet.widthPixels((int)width);
                    } else if (key.equals("widths-raw")) sheet.widthRaw(width);
                    else sheet.width(width);
                }
            }
            headerWidths(element,model);
            sheet.freeze(integer(element, "freeze-cols", 0, 16383), integer(element, "freeze-rows", 0, 1048575));
            StyleNode sheetStyle = node(element, rootStyle);
            for (Element block : children(element)) {
                if (!visible(block, model)) continue;
                switch (block.getTagName()) {
                    case "sw:ignore-error":
                        sheet.ignoreErrors(block.getAttribute("range"),IgnoredError.parse(block.getAttribute("type")));
                        break;
                    case "table": table(block, model, sheetStyle); break;
                    case "sw:text":
                        int span = integer(block, "span", 1, 16384);
                        writeCell(block, model, node(block, sheetStyle), rowIndex, 0, 1, span);
                        height(block, rowIndex); rowIndex++; break;
                    case "sw:spacer": rowIndex += integer(block, "rows", 1, 1048576); break;
                    default: throw error(block, "Unsupported sheet child");
                }
                require(rowIndex <= 1048576, "Excel row limit exceeded");
            }
        }
        require(workbook.getNumberOfSheets() > 0, "At least one sheet is required");
    }
    // Resolve static headers before sheetData, without iterating any bound data.
    private void headerWidths(Element root,Map<String,Object> model) {
        for (Element table:children(root)) {
            if (!table.getTagName().equals("table")) continue;
            NodeList rows=table.getElementsByTagName("tr");
            int last=-1;
            for (int i=0;i<rows.getLength();i++)
                for (Element cell:children((Element)rows.item(i)))
                    if (hasWidth(cell)) last=i;
            if (last<0 || !visible(table,model)) continue;
            Arrays.fill(until,0);
            int r=0;
            for (int i=0;i<=last;i++) {
                Element row=(Element)rows.item(i);
                Element section=(Element)row.getParentNode();
                if (section!=table && !visible(section,model)) continue;
                require(!row.hasAttribute("sw:each"),"Declare header widths before loop rows");
                if (!visible(row,model)) continue;
                int c=0;
                for (Element cell:children(row)) {
                    while (c<until.length && until[c]>r) c++;
                    int end=c+integer(cell,"colspan",1,16384);
                    require(end<=until.length,"Header exceeds Excel limits");
                    int bottom=r+integer(cell,"rowspan",1,1048576);
                    Header width=readWidth(cell);
                    for (;c<end;c++) {
                        require(until[c]<=r,"Overlapping rowspan/colspan");
                        until[c]=bottom;
                        if (width!=null) sheet.headerWidth(c+1,width.raw);
                    }
                }
                r++;
            }
        }
    }

    private boolean hasWidth(Element cell) {
        return cell.hasAttribute("width") || cell.hasAttribute("width-pixels") || cell.hasAttribute("width-raw");
    }

    private Header readWidth(Element cell) {
        Header result=null;
        for (String key:Arrays.asList("width","width-pixels","width-raw")) {
            if (!cell.hasAttribute(key)) continue;
            require(result==null,"Specify only one width per header");
            double value=Double.parseDouble(cell.getAttribute(key));
            if (key.equals("width")) result=Header.of(null,value);
            else if (key.equals("width-pixels")) result=Header.pixels(null,(int)value);
            else result=Header.raw(null,value);
        }
        return result;
    }

    private void table(Element table, Map<String, Object> model, StyleNode parent) {
        Arrays.fill(until, 0); tableEnd = rowIndex;
        rows(table, model, node(table, parent));
        rowIndex = Math.max(rowIndex, tableEnd);
    }
    private void rows(Element container, Map<String, Object> model, StyleNode parent) {
        for (Element element : children(container)) {
            String tag = element.getTagName();
            if (tag.equals("tr")) {
                if (element.hasAttribute("sw:each")) {
                    String[] binding = element.getAttribute("sw:each").split(":", -1);
                    require(binding.length == 2 && binding[0].trim().matches("[a-zA-Z_][\\w]*"), "Expected sw:each='item : items'");
                    Object data = Expressions.value(binding[1], model);
                    require(data != null, "Loop source is null");
                    Iterable<?> iterable;
                    if (data instanceof Iterable) iterable = (Iterable<?>) data;
                    else if (data.getClass().isArray()) {
                        List<Object> list = new ArrayList<Object>();
                        for (int i = 0; i < Array.getLength(data); i++) list.add(Array.get(data, i));
                        iterable = list;
                    } else throw error(element, "Loop source must be Iterable or array");
                    int index = 0;
                    for (Object item : iterable) {
                        Map<String, Object> local = new HashMap<String, Object>(model);
                        local.put(binding[0].trim(), item);
                        if (element.hasAttribute("sw:index")) {
                            String alias = element.getAttribute("sw:index");
                            require(alias.matches("[a-zA-Z_][\\w]*") && !alias.equals(binding[0].trim()), "Invalid loop index alias");
                            Map<String, Object> state = new HashMap<String, Object>();
                            state.put("index", index); state.put("number", index + 1);
                            state.put("first", index == 0); state.put("even", (index + 1) % 2 == 0);
                            local.put(alias, state);
                        }
                        if (visible(element, local)) row(element, local, parent);
                        index++;
                    }
                } else if (visible(element, model)) row(element, model, parent);
            } else if (tag.equals("thead") || tag.equals("tbody") || tag.equals("tfoot")) {
                require(container.getTagName().equals("table"), "Table sections cannot be nested");
                if (visible(element, model)) rows(element, model, node(element, parent));
            } else throw error(element, "Table expects tr, thead, tbody or tfoot");
        }
    }
    private void row(Element element, Map<String, Object> model, StyleNode parent) {
        require(rowIndex < 1048576, "Excel row limit exceeded");
        StyleNode rowStyle = node(element, parent);
        int column = 0;
        for (Element cell : children(element)) {
            require(cell.getTagName().equals("td") || cell.getTagName().equals("th"), "Rows only accept td/th");
            while (column < until.length && until[column] > rowIndex) column++;
            int rowSpan = integer(cell, "rowspan", 1, 1048576);
            int colSpan = integer(cell, "colspan", 1, 16384);
            require((long) rowIndex + rowSpan <= 1048576 && (long) column + colSpan <= 16384, "Cell exceeds Excel limits");
            require((long) rowSpan * colSpan <= 1000000, "Merged area exceeds safety limit of 1000000 cells");
            for (int c = column; c < column + colSpan; c++) {
                require(until[c] <= rowIndex, "Overlapping rowspan/colspan");
                until[c] = rowIndex + rowSpan;
            }
            writeCell(cell, model, node(cell, rowStyle), rowIndex, column, rowSpan, colSpan);
            column += colSpan; tableEnd = Math.max(tableEnd, rowIndex + rowSpan);
        }
        height(element, rowIndex);
        rowIndex++;
    }
    private void writeCell(Element element, Map<String, Object> model, StyleNode node, int row, int col, int rows, int cols) {
        require(row < 1048576, "Excel row limit exceeded");
        Object value;
        if (element.hasAttribute("sw:value")) {
            require(children(element).isEmpty() && element.getTextContent().trim().isEmpty(), "sw:value cannot be combined with cell content");
            value = Expressions.value(element.getAttribute("sw:value"), model);
        } else if (element.getElementsByTagName("span").getLength()>0) {
            RichText rich=RichText.create();
            content(element,model,node,rich,null);
            rich.trimTemplate();
            value=rich;
        } else {
            StringBuilder text=new StringBuilder();
            content(element,model,node,null,text);
            value=text.toString().trim();
        }
        Map<String,String> style = stylesheet.resolve(node);
        if (element.hasAttribute("format")) style.put("-excel-number-format", element.getAttribute("format"));
        sheet.cell(row, col, value, style, rows, cols);
    }
    private void content(Element element, Map<String,Object> model, StyleNode style, RichText rich, StringBuilder result) {
        NodeList nodes = element.getChildNodes();
        for (int i = 0; i < nodes.getLength(); i++) {
            Node child = nodes.item(i);
            String text=null;
            if (child.getNodeType() == Node.TEXT_NODE || child.getNodeType() == Node.CDATA_SECTION_NODE) text=child.getNodeValue();
            else if (child instanceof Element) {
                Element part = (Element) child;
                if (part.getTagName().equals("sw:out")) {
                    Object value = Expressions.value(part.getAttribute("value"), model);
                    if (value != null) text=value.toString();
                } else if (part.getTagName().equals("span")) {
                    content(part,model,node(part,style),rich,result);
                } else if (part.getTagName().equals("sw:choose")) {
                    boolean selected = false, otherwise = false;
                    for (Element branch : children(part)) {
                        String tag = branch.getTagName();
                        require(tag.equals("sw:when") || tag.equals("sw:otherwise"), "choose expects when/otherwise");
                        require(!otherwise, "otherwise must be last and unique");
                        otherwise = tag.equals("sw:otherwise");
                        if (!selected && (otherwise || Expressions.test(branch.getAttribute("test"), model))) {
                            content(branch,model,style,rich,result); selected = true;
                        }
                    }
                } else throw error(part, "Unsupported inline element");
            }
            if (text!=null) {
                if (rich==null) result.append(text);
                else rich.add(text,stylesheet.resolve(style));
            }
        }
    }
    private boolean visible(Element element, Map<String, Object> model) {
        return !element.hasAttribute("sw:if") || Expressions.test(element.getAttribute("sw:if"), model);
    }
    private void height(Element element, int row) {
        if (element.hasAttribute("height")) {
            int height = integer(element, "height", 15, 409);
            sheet.height(row, height);
        }
    }
    private static int integer(Element element, String attribute, int fallback, int max) {
        if (!element.hasAttribute(attribute)) return fallback;
        try {
            int value = Integer.parseInt(element.getAttribute(attribute));
            require(value > 0 && value <= max, "Invalid " + attribute + " on " + element.getTagName()); return value;
        } catch (NumberFormatException ex) { throw error(element, "Invalid integer: " + attribute); }
    }
    private static StyleNode node(Element element, StyleNode parent) {
        String tag = element.getTagName();
        return new StyleNode(tag.startsWith("sw:") ? tag.substring(3) : tag, element.getAttribute("id"), element.getAttribute("class"), parent);
    }
    private static List<Element> children(Element element) {
        List<Element> result = new ArrayList<Element>();
        NodeList nodes = element.getChildNodes();
        for (int i = 0; i < nodes.getLength(); i++) if (nodes.item(i) instanceof Element) result.add((Element) nodes.item(i));
        return result;
    }
    private static void require(boolean condition, String message) { if (!condition) throw new SheetWeaveException(message); }
    private static SheetWeaveException error(Element element, String message) { return new SheetWeaveException(message + " in <" + element.getTagName() + ">"); }
}
