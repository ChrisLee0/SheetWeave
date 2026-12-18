package io.github.chrislee0.sheetweave;

import java.util.*;
import static io.github.chrislee0.sheetweave.SheetWeaveException.check;
import static io.github.chrislee0.sheetweave.CellXml.escape;

/** Style IDs are assigned on first use. styles.xml is written after all sheets. */
final class Styles {
    static final String FORMAT = "-excel-number-format";

    static String canonicalKey(String key) {
        return "-excel-date-format".equals(key) ? FORMAT : key;
    }

    private final Map<Map<String,String>,Integer> ids = new HashMap<>();
    private final Map<String,Integer> fonts = new LinkedHashMap<>(), fills = new LinkedHashMap<>(), formats = new LinkedHashMap<>();
    private final Map<String,Integer> borders = new LinkedHashMap<>();
    private final StringBuilder records = new StringBuilder();

    Styles() {
        fills.put("<fill><patternFill patternType='none'/></fill>",0);
        fills.put("<fill><patternFill patternType='gray125'/></fill>",1);
        borders.put("<border/>",0);
        id(Collections.emptyMap());
    }

    private static final java.util.regex.Pattern SIZE = java.util.regex.Pattern.compile("[0-9]{1,3}pt");

    static String fontSize(String size) {
        check(SIZE.matcher(size).matches(), "Invalid font size");
        String digits = size.substring(0, size.length() - 2);
        int points = Integer.parseInt(digits);
        check(points >= 1 && points <= 409, "Invalid font size");
        return digits;
    }

    static boolean enabled(String value, String option) {
        check(option.equals(value) || "normal".equals(value), "Invalid font style");
        return option.equals(value);
    }

    private String rgb(String s) {
        s=Colors.hex(s);
        return " rgb='FF"+s.substring(1)+"'/>";
    }

    private String option(String s,String options) {
        check(s.matches(options),"Invalid style value "+s);
        return s;
    }

    private int border(Map<String,String> style) {
        if (!style.containsKey("border-color") && !style.containsKey("border-style")) return 0;
        String line=option(style.getOrDefault("border-style","thin"),
            "none|thin|medium|thick|dashed|dotted|double");
        String color=rgb(style.getOrDefault("border-color","black"));
        if ("none".equals(line)) return 0;
        String edges=style.getOrDefault("@edges","LRTB");
        StringBuilder xml=new StringBuilder("<border>");
        for (String side:new String[]{"left","right","top","bottom"}) {
            if (edges.indexOf(Character.toUpperCase(side.charAt(0)))>=0)
                xml.append("<"+side+" style='"+line+"'><color"+color+"</"+side+">");
            else xml.append("<"+side+"/>");
        }
        return borders.computeIfAbsent(xml.append("</border>").toString(),k->borders.size());
    }

    int id(Map<String,String> style) {
        Integer existing=ids.get(style);
        if (existing!=null) return existing;
        check(ids.size()<10000,"Too many styles");
        String font="", align="";
        int fill=0, fmt=0;
        for (Map.Entry<String,String> e:new TreeMap<>(style).entrySet()) {
            String v=e.getValue();
            switch(e.getKey()) {
                case "font-family": case "font-size": break;
                case "font-weight": if (enabled(v,"bold")) font+="<b/>"; break;
                case "font-style": if (enabled(v,"italic")) font+="<i/>"; break;
                case "@edges": case "border-style": case "border-color": break;
                case "color": font+="<color"+rgb(v); break;
                case "background-color":
                    String xml="<fill><patternFill patternType='solid'><fgColor"+rgb(v)+"<bgColor indexed='64'/></patternFill></fill>";
                    fill=fills.computeIfAbsent(xml,k->fills.size()); break;
                case "text-align": align+=" horizontal='"+option(v,"left|center|right")+"'"; break;
                case "vertical-align": align+=" vertical='"+option(v,"top|middle|bottom").replace("middle","center")+"'"; break;
                case "-excel-wrap-text": align+=" wrapText='"+option(v,"true|false")+"'"; break;
                case FORMAT:
                    check(!v.trim().isEmpty(), "Empty Excel format code");
                    fmt=formats.computeIfAbsent(v,k->164+formats.size());
                    break;
                default: throw new SheetWeaveException("Unsupported property "+e.getKey());
            }
        }
        String def="<font><name val='"+escape(style.getOrDefault("font-family","Calibri"))+"'/>"+font
            +"<sz val='"+fontSize(style.getOrDefault("font-size","11pt"))+"'/></font>";
        int fid=fonts.computeIfAbsent(def,k->fonts.size());
        check(fonts.size()<=512 && formats.size()<=200,"Too many fonts or number formats");
        records.append("<xf xfId='0' fontId='"+fid+"' fillId='"+fill+"' borderId='"+border(style)+"' applyBorder='1' numFmtId='"+fmt
            +"' applyFont='1' applyFill='1' applyNumberFormat='1' applyAlignment='1'><alignment"+align+"/></xf>");
        int id=ids.size();
        ids.put(new HashMap<>(style),id);
        return id;
    }

    String xml() {
        StringBuilder xml=new StringBuilder("<numFmts count='"+formats.size()+"'>");
        formats.forEach((code,id)->xml.append("<numFmt numFmtId='"+id+"' formatCode='"+escape(code)+"'/>"));
        return xml+"</numFmts><fonts count='"+fonts.size()+"'>"+String.join("",fonts.keySet())
            +"</fonts><fills count='"+fills.size()+"'>"+String.join("",fills.keySet())
            +"</fills><borders count='"+borders.size()+"'>"+String.join("",borders.keySet())+"</borders>"
            +"<cellStyleXfs count='1'><xf numFmtId='0' fontId='0' fillId='0' borderId='0'/></cellStyleXfs>"
            +"<cellXfs count='"+ids.size()+"'>"+records+"</cellXfs>"
            +"<cellStyles count='1'><cellStyle name='Normal' xfId='0' builtinId='0'/></cellStyles>";
    }
}
