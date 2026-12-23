package io.github.chrislee0.sheetweave;

import java.util.*;
import java.util.function.*;
import javax.xml.validation.Schema;
import org.w3c.dom.*;
import static io.github.chrislee0.sheetweave.RowFlow.*;
import static io.github.chrislee0.sheetweave.TemplateCell.*;
import static io.github.chrislee0.sheetweave.SheetWeaveException.check;

/** Compile DOM nodes into immutable operations. No DOM or bound data is needed at execution time. */
final class TemplateRenderer {
    private final List<BiConsumer<WorkbookWriter,Scope>> actions=new ArrayList<>();

    TemplateRenderer(Element root, Stylesheet styles, Components components, Schema grammar) {
        check(NS.equals(root.getNamespaceURI()) && "workbook".equals(root.getLocalName()),"Expected sw:workbook");
        Compiler compiler=new Compiler(components,grammar);
        StyleNode parent=StyleNode.from(root,null);
        Set<String> names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        boolean hasVisible = false, hasActive = false;
        for (Element element : children(root)) {
            String name=element.getAttribute("name");
            if ("property".equals(element.getLocalName())) {
                String value=element.getAttribute("value");
                actions.add((book,scope) -> book.property(name,value));
                continue;
            }
            WorkbookWriter.validateSheetName(name);
            check(names.add(name), "Duplicate sheet name");
            Sheet.Visibility visibility = element.hasAttribute("visibility")
                ? Sheet.Visibility.parse(element.getAttribute("visibility")) : Sheet.Visibility.VISIBLE;
            String activeValue = element.getAttribute("active").trim();
            boolean active = "true".equals(activeValue) || "1".equals(activeValue);
            check(!active || visibility == Sheet.Visibility.VISIBLE, "A hidden sheet cannot be active");
            check(!active || !hasActive, "Only one sheet may be active");
            hasVisible |= visibility == Sheet.Visibility.VISIBLE;
            hasActive |= active;
            String range=element.getAttribute("used-range");
            if (!range.isEmpty()) Range.parse(range);
            String protect=element.getAttribute("protect").trim();
            String passwordKey=element.getAttribute("protect-with").trim();
            check(!element.hasAttribute("protect-with") || !passwordKey.isEmpty(), "Missing protection binding");
            check(passwordKey.isEmpty() || protect.isEmpty(), "Choose protect or protect-with");
            String filter=element.getAttribute("auto-filter").trim();
            int header=integer(element,"filter-header",0);
            check(header<=TableLayout.MAX_ROWS && (header==0 || filter.isEmpty()), "Invalid filter header");
            if (!filter.isEmpty() && !"true".equals(filter)) Range.parse(filter);
            String select=element.getAttribute("selectLockedCells").trim();
            boolean disableSelection="false".equals(select) || "0".equals(select);
            check(!disableSelection || !passwordKey.isEmpty() || "true".equals(protect) || "1".equals(protect),
                "selectLockedCells=false requires protection");
            String grid=element.getAttribute("show-grid-lines").trim();
            double[] widths=ColumnWidths.read(element,"widths");
            int x=integer(element,"freeze-cols",0), y=integer(element,"freeze-rows",0);
            Plan plan=compiler.blocks(children(element),StyleNode.from(element,parent),styles,null);
            actions.add((book,scope) -> {
                Sheet sheet=book.sheet(name).visibility(visibility).freeze(x,y);
                if (active) sheet.active();
                if (!range.isEmpty()) sheet.usedRange(range);
                if (!passwordKey.isEmpty()) {
                    Object password=scope.values.get(passwordKey);
                    check(password instanceof String, "Expected a string protection password binding");
                    sheet.protect((String)password);
                } else if ("true".equals(protect) || "1".equals(protect)) sheet.protect();
                if (disableSelection) sheet.selectLockedCells(false);
                if (header>0) sheet.autoFilter(header);
                else if ("true".equals(filter)) sheet.autoFilter();
                else if (!filter.isEmpty()) sheet.autoFilter(filter);
                if ("false".equals(grid) || "0".equals(grid)) sheet.hideGridLines();
                if (widths.length>0) sheet.widthRaw(widths);
                Cursor cursor=plan.open(scope,new Lane(sheet,0,TableLayout.MAX_COLUMNS));
                RowFlow.write(sheet, 0, cursor, false);
            });
        }
        check(hasVisible, "At least one visible sheet is required");
    }

    void render(WorkbookWriter workbook, Map<String,?> model) {
        Map<String,Object> values = new HashMap<>(model);
        Scope root=new Scope(values,Collections.unmodifiableMap(values),null,Collections.emptyMap());
        for (BiConsumer<WorkbookWriter,Scope> action : actions) action.accept(workbook,root);
    }

    static Predicate<Map<String,Object>> condition(Element e) {
        return e.hasAttributeNS(NS,"if") ? Expressions.condition(e.getAttributeNS(NS,"if")) : m -> true;
    }

    static List<Element> children(Element element) {
        List<Element> result=new ArrayList<>();
        for (Node child=element.getFirstChild();child!=null;child=child.getNextSibling())
            if (child instanceof Element) result.add((Element)child);
        return result;
    }

    private static final class Compiler {
        final Components registry;
        final Map<String,List<Element>> bodies=new HashMap<>();
        final Map<String,Plan> plans=new HashMap<>();
        final Map<String,Set<String>> slots=new HashMap<>();
        final Set<String> path=new LinkedHashSet<>();

        Compiler(Components registry, Schema grammar) {
            this.registry=registry;
            registry.definitions.forEach((name,def) -> {
                if (def.xml!=null) bodies.put(name,children(TemplateXml.parse(def.xml,grammar)));
            });
            for (String name : bodies.keySet()) component(name);
        }

        Plan component(String name) {
            if (plans.containsKey(name)) return plans.get(name);
            check(path.add(name),"Component cycle "+path+" -> "+name);
            Set<String> declared=new HashSet<>();
            slots.put(name,declared);
            Plan plan=blocks(bodies.get(name),null,registry.definitions.get(name).styles,declared);
            plans.put(name,plan);
            path.remove(name);
            return plan;
        }

        Plan blocks(List<Element> elements, StyleNode parent, Stylesheet styles, Set<String> declared) {
            List<Plan> result=new ArrayList<>();
            for (Element e : elements) {
                if (NS.equals(e.getNamespaceURI()) && "props".equals(e.getLocalName())) continue;
                Predicate<Map<String,Object>> visible=condition(e);
                Plan plan=Components.UI.equals(e.getNamespaceURI()) ? call(e,parent,styles,declared)
                    : block(e,parent,styles,declared);
                result.add((scope,lane) -> visible.test(scope.values) ? plan.open(scope,lane) : EMPTY);
            }
            return sequence(result);
        }

        private Plan call(Element e, StyleNode parent, Stylesheet styles, Set<String> declared) {
            String name=e.getLocalName();
            Components.Definition def=registry.definitions.get(name);
            check(def!=null,"Unknown component "+name);
            Map<String,Expressions.Value> bindings=def.bindings(e);
            Component factory=def.factory;
            Plan body=factory==null ? component(name) : null;
            Map<String,Plan> fills=new HashMap<>();
            List<Element> content=new ArrayList<>();
            for (Element child : children(e)) {
                if (NS.equals(child.getNamespaceURI()) && "fill".equals(child.getLocalName())) {
                    String slot=child.getAttribute("name");
                    check(!fills.containsKey(slot),"Duplicate fill "+slot);
                    fills.put(slot,blocks(children(child),parent,styles,declared));
                } else content.add(child);
            }
            if (!content.isEmpty()) fills.put("",blocks(content,parent,styles,declared));
            if (body!=null) check(slots.get(name).containsAll(fills.keySet()),"Unknown slot on "+name);
            return (caller,lane) -> {
                Map<String,Object> values=new HashMap<>();
                bindings.forEach((key,value) -> values.put(key,value.get(caller.values)));
                if (factory!=null) return javaRows(factory,values.get("data"),caller.context,lane);
                values.put("context",caller.context);
                return body.open(new Scope(values,caller.context,caller,fills),lane);
            };
        }

        private Plan block(Element e, StyleNode parent, Stylesheet styles, Set<String> declared) {
            switch (e.getLocalName()) {
                case "slot":
                    String slot=e.getAttribute("name");
                    check(declared!=null && declared.add(slot),"Duplicate slot or slot outside component: "+slot);
                    return (scope,lane) -> {
                        Plan fill=scope.fills.get(slot);
                        return fill==null ? EMPTY : fill.open(scope.caller,lane);
                    };
                case "horizontal":
                    List<Plan> lanes=new ArrayList<>();
                    List<Integer> widths=new ArrayList<>();
                    for (Element child : children(e)) {
                        widths.add(integer(child,"columns",0));
                        lanes.add(blocks(children(child),parent,styles,declared));
                    }
                    return horizontal(lanes,widths,integer(e,"gap",0));
                case "conditional-format": {
                    String range=Range.parse(e.getAttribute("range")).address;
                    String formula=new Formula(e.getAttribute("formula"),null).expression;
                    Map<String,String> colors=styles.resolve(StyleNode.from(e,null));
                    check(!e.getAttribute("class").trim().isEmpty() && !colors.isEmpty()
                        && Arrays.asList("color","background-color").containsAll(colors.keySet()),
                        "Conditional class must resolve to color and/or background-color only");
                    colors.replaceAll((key,value) -> Colors.hex(value));
                    return (scope,lane) -> {
                        ConditionalFormat format=lane.sheet.conditionalFormat(range).when(formula);
                        if (colors.containsKey("color")) format.color(colors.get("color"));
                        if (colors.containsKey("background-color")) format.background(colors.get("background-color"));
                        return EMPTY;
                    };
                }
                case "validation": {
                    String range=Range.parse(e.getAttribute("range")).address;
                    String formula=new Formula(e.getAttribute("formula"),null).expression;
                    String title=e.getAttribute("errorTitle"), message=e.getAttribute("errorMessage");
                    if (e.hasAttribute("errorTitle") || e.hasAttribute("errorMessage")) Validation.validateError(title,message);
                    String blank=e.getAttribute("allowBlank").trim();
                    return (scope,lane) -> {
                        Validation v=lane.sheet.validation(range).formula(formula)
                            .allowBlank("1".equals(blank) || "true".equals(blank));
                        if (!message.isEmpty()) v.error(title,message);
                        return EMPTY;
                    };
                }
                case "dropdown":
                    String target=e.getAttribute("range");
                    Range.parse(target);
                    String condition=e.hasAttribute("enabledWhen") ? new Formula(e.getAttribute("enabledWhen"),null).expression : null;
                    Expressions.Value options=Expressions.value(e.getAttribute("options"));
                    return (scope,lane) -> {
                        Dropdown list=Dropdown.resolve(options.get(scope.values));
                        lane.sheet.dropdown(target,condition==null ? list : list.enabledWhen(condition));
                        return EMPTY;
                    };
                case "ignore-error":
                    check(e.hasAttribute("range") == e.hasAttribute("type"),
                        "Specify both range and type on sw:ignore-error or omit both");
                    if (!e.hasAttribute("range"))
                        return (scope,lane) -> { lane.sheet.ignoreErrors(); return EMPTY; };
                    String range=e.getAttribute("range");
                    IgnoredError error=IgnoredError.parse(e.getAttribute("type"));
                    return (scope,lane) -> { lane.sheet.ignoreErrors(range,error); return EMPTY; };
                case "spacer":
                    int count=integer(e,"rows",1);
                    return (scope,lane) -> new Cursor() {
                        int remaining=count;
                        public boolean next(Line line) { return remaining-- > 0; }
                    };
                case "text": return text(e,parent,styles);
                case "details": return Details.compile(e,parent,styles);
                case "table": return new TablePlan(e,parent,styles);
                default: throw new SheetWeaveException("Unsupported block "+e.getNodeName());
            }
        }

        private static Plan text(Element e, StyleNode parent, Stylesheet styles) {
            TemplateCell cell=new TemplateCell(e,parent,styles);
            int height=integer(e,"height",0);
            check(!e.hasAttribute("span") || !e.hasAttributeNS(NS,"span"),"Specify only one span");
            Expressions.Value dynamic=e.hasAttributeNS(NS,"span") ? Expressions.value(e.getAttributeNS(NS,"span")) : null;
            return (scope,lane) -> {
                int width=dynamic==null ? cell.columns : span(dynamic.get(scope.values));
                lane.fit(width);
                return new Cursor() {
                    boolean written;
                    public boolean next(Line line) {
                        if (written) return false;
                        lane.write(line,0,cell,width,scope.values,cell.style);
                        line.height(height);
                        written=true;
                        return true;
                    }
                };
            };
        }

        private static int span(Object value) {
            try {
                int n=new java.math.BigDecimal(String.valueOf(value)).intValueExact();
                check(n>=1 && n<=TableLayout.MAX_COLUMNS,"Invalid span");
                return n;
            } catch (ArithmeticException | NumberFormatException ex) {
                throw new SheetWeaveException("Invalid span",ex);
            }
        }
    }
}
