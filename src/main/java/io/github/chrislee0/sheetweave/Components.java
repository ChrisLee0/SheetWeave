package io.github.chrislee0.sheetweave;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import org.w3c.dom.*;
import static io.github.chrislee0.sheetweave.SheetWeaveException.check;
import static io.github.chrislee0.sheetweave.TemplateCell.NS;

/** The same prop declarations drive editor completion, offline validation and value conversion. */
final class Components {
    static final String UI = "urn:components";
    final Map<String,Definition> definitions = new LinkedHashMap<>();

    boolean empty() { return definitions.isEmpty(); }

    void add(String name, String xml, String css, Component java) {
        check(name.matches("[A-Za-z_][A-Za-z0-9_]*"), "Invalid component name");
        check(!definitions.containsKey(name), "Duplicate component "+name);
        definitions.put(name, new Definition(xml, Stylesheet.parse(css), java));
    }

    static final class Definition {
        final String xml;
        final Stylesheet styles;
        final Component factory;
        final Map<String,Prop> props = new LinkedHashMap<>();

        Definition(String xml, Stylesheet styles, Component factory) {
            this.xml = xml;
            this.styles = styles;
            this.factory = factory;
            if (factory != null) {
                props.put("data", new Prop("data", "Object", false, null));
                return;
            }
            // Read metadata before building the combined schema. Compile validates the full document.
            Element root = TemplateXml.parse(xml, null);
            check(NS.equals(root.getNamespaceURI()) && "component".equals(root.getLocalName()),
                "Expected sw:component");
            NodeList declarations = root.getElementsByTagNameNS(NS,"prop");
            for (int i=0;i<declarations.getLength();i++) {
                Element p = (Element)declarations.item(i);
                String name = p.getAttribute("name");
                check(name.matches("[A-Za-z_][A-Za-z0-9_]*") && !name.equals("context")
                    && !name.equals("xmlns") && !name.equals("class") && !name.equals("classLoader")
                    && !name.equals("true") && !name.equals("false") && !name.equals("null"), "Invalid prop "+name);
                String type = p.hasAttribute("type") ? p.getAttribute("type") : "String";
                boolean required = Arrays.asList("true","1").contains(p.getAttribute("required").trim());
                check(!required || !p.hasAttribute("default"),"Required prop has a default: "+name);
                check(!props.containsKey(name),"Duplicate prop "+name);
                props.put(name,new Prop(name,type,required,p.hasAttribute("default") ? p.getAttribute("default") : null));
            }
        }

        Map<String,Expressions.Value> bindings(Element call) {
            Map<String,Expressions.Value> result = new LinkedHashMap<>();
            for (Prop prop : props.values()) {
                String name = prop.name;
                if (!call.hasAttribute(name)) {
                    result.put(name, model -> prop.fallback);
                    continue;
                }
                String raw = call.getAttribute(name);
                if (raw.startsWith("{") && raw.endsWith("}")) {
                    String expression = raw.substring(1,raw.length()-1).trim();
                    check(!expression.isEmpty(),"Empty binding for "+name);
                    Expressions.Value value = Expressions.value(expression);
                    result.put(name, model -> prop.convert(value.get(model),false));
                } else {
                    Object literal = prop.convert(raw,true);
                    result.put(name, model -> literal);
                }
            }
            return result;
        }
    }

    static final class Prop {
        final String name, type;
        final boolean required;
        final Object fallback;
        Prop(String name, String type, boolean required, String value) {
            check(Arrays.asList("Integer","String","LocalDate","Object","Boolean","Iterable").contains(type),
                "Invalid prop type "+type);
            this.name=name;
            this.type=type;
            this.required=required;
            fallback=value==null ? null : convert(value,true);
        }

        Object convert(Object value, boolean literal) {
            if (value==null) {
                check(!required,"Missing required prop "+name);
                return null;
            }
            try {
                switch (type) {
                    case "Object": return value;
                    case "String": if (value instanceof String) return value; break;
                    case "Integer":
                        if (literal || value instanceof Number) return new BigDecimal(value.toString()).intValueExact();
                        break;
                    case "Boolean":
                        if (value instanceof Boolean) return value;
                        if (literal && ("true".equals(value) || "1".equals(value))) return true;
                        if (literal && ("false".equals(value) || "0".equals(value))) return false;
                        break;
                    case "LocalDate":
                        if (value instanceof LocalDate) return value;
                        if (literal) return LocalDate.parse((String)value);
                        break;
                    case "Iterable":
                        if (value instanceof Iterable || value.getClass().isArray()) return value;
                        break;
                }
            } catch (ArithmeticException | NumberFormatException | java.time.DateTimeException e) {
                throw new SheetWeaveException("Expected "+type+" for prop "+name,e);
            }
            throw new SheetWeaveException("Expected "+type+" for prop "+name);
        }
    }

    String schema(boolean editor) {
        StringBuilder x = new StringBuilder("<xs:schema xmlns:xs='http://www.w3.org/2001/XMLSchema' "
            +"xmlns:sw='"+NS+"' xmlns:ui='"+UI+"' targetNamespace='"+UI+"'>\n<xs:import namespace='"+NS+"'"
            +(editor ? " schemaLocation='sheetweave.xsd'" : "")+"/>\n");
        x.append("<xs:simpleType name='Binding'><xs:restriction base='xs:string'>"
            +"<xs:pattern value='\\{.+\\}'/></xs:restriction></xs:simpleType>\n");
        definitions.forEach((name,def) -> {
            x.append("<xs:element name='").append(name).append("'><xs:complexType>\n");
            if (def.factory==null) x.append("<xs:choice minOccurs='0' maxOccurs='unbounded'>"
                +"<xs:group ref='sw:Block'/><xs:element ref='sw:fill'/></xs:choice>\n");
            x.append("<xs:attribute ref='sw:if'/>\n");
            for (Prop p : def.props.values()) {
                x.append("<xs:attribute name='").append(p.name).append("'")
                    .append(p.required ? " use='required'" : "").append("><xs:annotation><xs:documentation>")
                    .append(p.type).append(" or {expression}</xs:documentation></xs:annotation>");
                String literal;
                switch (p.type) {
                    case "Integer": literal="xs:int "; break;
                    case "LocalDate": literal="xs:date "; break;
                    case "Boolean": literal="xs:boolean "; break;
                    case "Iterable": literal=""; break;
                    default: literal="xs:string ";
                }
                x.append("<xs:simpleType><xs:union memberTypes='").append(literal)
                    .append("ui:Binding'/></xs:simpleType></xs:attribute>\n");
            }
            x.append("</xs:complexType></xs:element>\n");
        });
        return x.append("</xs:schema>").toString();
    }
}
