package io.github.chrislee0.sheetweave;

import java.util.*;
import static io.github.chrislee0.sheetweave.SheetWeaveException.check;

/** Style IDs are assigned on first use. Both formats serialize the same registry after all sheets. */
final class Styles {
    static final String FORMAT = "-excel-number-format";

    static String canonicalKey(String key) {
        return "-excel-date-format".equals(key) ? FORMAT : key;
    }

    static String family(String name) {
        String family = name.trim();
        check(!family.isEmpty() && family.length() <= 31, "Excel font name must be 1..31 characters");
        return family;
    }

    static String fontSize(String size) {
        if ("11pt".equals(size)) return "11";
        double points = Lengths.points(size);
        check(points >= 1 && points <= 409, "Font size must be 1..409 pt");
        // Use the same twip precision in both encoders, including rich text runs.
        long twips = Math.round(points * 20);
        if (twips % 20 == 0) return Long.toString(twips / 20);
        return Double.toString(twips / 20d);
    }

    static boolean enabled(String value, String option) {
        check(option.equals(value) || "normal".equals(value), "Invalid font style");
        return option.equals(value);
    }

    private final Map<Map<String,String>,Integer> ids = new HashMap<>();
    final Map<List<String>,Integer> differentials=new LinkedHashMap<>();
    final Map<Font,Integer> fonts = new LinkedHashMap<>();
    final Map<String,Integer> fills = new LinkedHashMap<>();
    final Map<String,Integer> formats = new LinkedHashMap<>();
    final Map<Border,Integer> borders = new LinkedHashMap<>();
    final List<Xf> records = new ArrayList<>();

    Styles() {
        fills.put("none",0);
        fills.put("gray125",1);
        borders.put(new Border("none",Collections.emptyMap()),0);
        id(Collections.emptyMap());
    }

    static final class Font {
        final String name, size, color;
        final boolean bold, italic;

        Font(Map<String,String> style) {
            name = style.getOrDefault("font-family","Calibri");
            size = fontSize(style.getOrDefault("font-size","11pt"));
            color = style.containsKey("color") ? Colors.hex(style.get("color")) : null;
            bold = enabled(style.getOrDefault("font-weight","normal"),"bold");
            italic = enabled(style.getOrDefault("font-style","normal"),"italic");
        }

        @Override public int hashCode() { return Objects.hash(name, size, color, bold, italic); }
        @Override public boolean equals(Object obj) {
            if (!(obj instanceof Font)) return false;
            Font f=(Font)obj;
            return name.equals(f.name) && size.equals(f.size) && Objects.equals(color, f.color)
                && bold==f.bold && italic==f.italic;
        }
    }

    static final class Border {
        final String line;
        final String[] colors = new String[4];
        static final String SIDES = "LRTB";
        static final String[] KEYS = {"border-left-color","border-right-color","border-top-color","border-bottom-color"};

        Border(String line, Map<String,String> style) {
            this.line = line;
            String edges = style.getOrDefault("@edges",SIDES);
            String common = style.getOrDefault("border-color",style.containsKey("border-style") ? "black" : null);
            for (int i=0;i<4;i++) {
                String color = style.getOrDefault(KEYS[i],common);
                if (color != null && edges.indexOf(SIDES.charAt(i)) >= 0) colors[i] = Colors.hex(color);
            }
        }
        String color(char side) { return colors[SIDES.indexOf(side)]; }
        @Override public int hashCode() { return 31*line.hashCode()+Arrays.hashCode(colors); }
        @Override public boolean equals(Object obj) {
            if (!(obj instanceof Border)) return false;
            Border b=(Border)obj;
            return line.equals(b.line) && Arrays.equals(colors,b.colors);
        }
    }

    static boolean hasBorder(Map<String,String> style) {
        if (style.containsKey("border-color") || style.containsKey("border-style")) return true;
        for (String key : Border.KEYS) if (style.containsKey(key)) return true;
        return false;
    }

    static final class Xf {
        int font, fill, border, format, indent;
        String horizontal, vertical, wrap;
        boolean unlocked;
    }

    private static String option(String s,String options) {
        check(s.matches(options),"Invalid style value "+s);
        return s;
    }

    int font(Map<String,String> style) {
        Font font = new Font(style);
        CellXml.escape(font.name);
        return fonts.computeIfAbsent(font, f -> {
            check(fonts.size()<512, "Too many fonts");
            return fonts.size();
        });
    }

    private int border(Map<String,String> style) {
        if (!hasBorder(style)) return 0;
        String line=option(style.getOrDefault("border-style","thin"),
            "none|thin|medium|thick|dashed|dotted|double");
        if ("none".equals(line)) return 0;
        Border border = new Border(line,style);
        return borders.computeIfAbsent(border,k->borders.size());
    }

    int id(Map<String,String> style) {
        Integer existing=ids.get(style);
        if (existing!=null) return existing;
        check(ids.size()<10000,"Too many styles");
        Xf xf = new Xf();
        for (Map.Entry<String,String> e:style.entrySet()) {
            String v=e.getValue();
            switch(e.getKey()) {
                case "font-family": case "font-size": case "font-weight": case "font-style": case "color":
                case "border-top-color": case "border-bottom-color": case "border-left-color": case "border-right-color":
                case "@edges": case "border-style": case "border-color": break;
                case "background-color":
                    xf.fill=fills.computeIfAbsent(Colors.hex(v),k->fills.size()); break;
                case "indent":
                    check(v.matches("[0-9]{1,3}") && Integer.parseInt(v)<=250, "Invalid indentation");
                    xf.indent=Integer.parseInt(v);
                    break;
                case "text-align": xf.horizontal=option(v,"left|center|right"); break;
                case "vertical-align": xf.vertical=option(v,"top|middle|bottom"); break;
                case "-excel-locked": xf.unlocked="false".equals(option(v,"true|false")); break;
                case "-excel-wrap-text": xf.wrap=option(v,"true|false"); break;
                case FORMAT:
                    check(!v.trim().isEmpty(), "Empty Excel format code");
                    xf.format=formats.computeIfAbsent(v,k->{
                        check(formats.size()<200, "Too many number formats");
                        return 164+formats.size();
                    });
                    break;
                default: throw new SheetWeaveException("Unsupported property "+e.getKey());
            }
        }
        xf.font=font(style);
        xf.border=border(style);
        int id=records.size();
        records.add(xf);
        ids.put(new HashMap<>(style),id);
        return id;
    }
}
