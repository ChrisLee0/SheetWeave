package io.github.chrislee0.sheetweave;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Function;
import java.util.regex.*;
import org.w3c.dom.*;
import static io.github.chrislee0.sheetweave.SheetWeaveException.check;
import static io.github.chrislee0.sheetweave.TemplateCell.NS;

/** Compiled destinations for a cell scope or a single detail record. */
final class TemplateLink {
    private static final Pattern SLOT=Pattern.compile("\\{([A-Za-z_][A-Za-z0-9_]*(?:\\.[A-Za-z_][A-Za-z0-9_]*)*)\\}");
    private static final String HEX="0123456789ABCDEF";
    private final Function<Object,Object> destination;
    private final boolean nativeLink;

    private TemplateLink(Element e,boolean column) {
        nativeLink="native".equals(e.getAttribute("type"));
        boolean href=e.hasAttribute("href"), dynamic=e.hasAttributeNS(NS,"href");
        boolean template=e.hasAttribute("href-template");
        check((href?1:0)+(dynamic?1:0)+(template?1:0)==1,
            "Specify exactly one link destination: href, sw:href or href-template");
        if (template) destination=compileUrl(e.getAttribute("href-template"));
        else if (column || dynamic)
            destination=Expressions.field(column ? e.getAttribute("href") : e.getAttributeNS(NS,"href"));
        else {
            String address=e.getAttribute("href");
            NativeLinks.target(address);
            destination=ignored -> address;
        }
    }

    static Function<Object,Object> column(Element e) {
        Function<Object,Object> label=Expressions.field(e.getAttribute("field"));
        if (!e.hasAttribute("href") && !e.hasAttribute("href-template")) {
            check(!e.hasAttribute("type"),"Column link type requires href or href-template");
            return label;
        }
        TemplateLink link=new TemplateLink(e,true);
        return row -> link.cell(row,label.apply(row));
    }

    static Expressions.Value anchor(Element parent, Element a, StyleNode node, Stylesheet styles,
                                    Map<String,String> cellStyle) {
        check(!parent.hasAttributeNS(NS,"value"),"Cannot combine a link with cell sw:value");
        for (Node n=parent.getFirstChild();n!=null;n=n.getNextSibling())
            check(n==a || n instanceof Comment || (n instanceof Text && n.getNodeValue().trim().isEmpty()),
                "A link must occupy the whole cell");
        TemplateLink link=new TemplateLink(a,false);
        StyleNode anchor=StyleNode.from(a,node);
        Map<String,String> style=styles.resolve(anchor);
        cellStyle.putAll(style);
        Expressions.Value label;
        if (a.hasAttributeNS(NS,"value")) {
            check(a.getTextContent().trim().isEmpty() && a.getElementsByTagName("*").getLength()==0,
                "Link sw:value cannot be combined with label content");
            label=Expressions.value(a.getAttributeNS(NS,"value"));
        } else {
            check(link.nativeLink || a.getElementsByTagName("span").getLength()==0,
                "Rich link labels require type='native'");
            label=TemplateCell.content(a,anchor,styles,style);
        }
        return model -> {
            Object result=link.cell(model,label.get(model));
            if (result instanceof Cell && style.containsKey("color"))
                ((Cell)result).attribute("color",style.get("color"));
            return result;
        };
    }

    private Object cell(Object record,Object label) {
        Object target=destination.apply(record);
        if (target==null || "".equals(target)) return label==null || label instanceof RichText ? label : label.toString();
        check(target instanceof CharSequence,"Link target must be a string");
        String address=target.toString();
        if (label instanceof RichText) {
            check(nativeLink,"Rich link labels require type='native'");
            return Cell.nativeLink(address,(RichText)label);
        }
        String text=label==null || "".equals(label) ? address : label.toString();
        return nativeLink ? Cell.nativeLink(address,text) : Cell.link(address,text);
    }

    private static Function<Object,Object> compileUrl(String pattern) {
        List<String> parts=new ArrayList<>();
        List<Function<Object,Object>> fields=new ArrayList<>();
        Matcher m=SLOT.matcher(pattern);
        int start=0;
        while (m.find()) {
            parts.add(pattern.substring(start,m.start()));
            fields.add(Expressions.field(m.group(1)));
            start=m.end();
        }
        parts.add(pattern.substring(start));
        check(!fields.isEmpty(),"href-template requires a {field} placeholder");
        for (String s:parts)
            check(s.indexOf('{')<0 && s.indexOf('}')<0,"Malformed href-template placeholder");
        NativeLinks.target(String.join(pattern.startsWith("#") ? "1" : "x",parts));
        return record -> {
            StringBuilder result=new StringBuilder(parts.get(0));
            for (int i=0;i<fields.size();i++) {
                Object value=fields.get(i).apply(record);
                check(value!=null,"Missing href-template value");
                appendEncoded(result,value.toString());
                result.append(parts.get(i+1));
            }
            return result.toString();
        };
    }

    // Encode each substituted component independently. Literal URL delimiters remain intact.
    private static void appendEncoded(StringBuilder out,String value) {
        for (byte b:value.getBytes(StandardCharsets.UTF_8)) {
            int c=b&255;
            if (c>='a' && c<='z' || c>='A' && c<='Z' || c>='0' && c<='9' || "-._~".indexOf(c)>=0)
                out.append((char)c);
            else out.append('%').append(HEX.charAt(c>>>4)).append(HEX.charAt(c&15));
        }
    }
}
