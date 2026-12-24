package io.github.chrislee0.sheetweave;

import java.util.*;
import java.util.function.Consumer;
import static io.github.chrislee0.sheetweave.SheetWeaveException.check;
import static io.github.chrislee0.sheetweave.CellXml.escape;

/** Each append adds a run. The output encoding is selected by the workbook. */
public final class RichText {
    private final List<Run> runs = new ArrayList<>();
    private int length;
    int length() { return length; }
    private RichText() {}
    public static RichText create() { return new RichText(); }

    public static final class Font {
        private final Map<String,String> attrs = new HashMap<>();
        private Font() {}
        public Font bold() { return attribute("font-weight","bold"); }
        public Font italic() { return attribute("font-style","italic"); }
        public Font color(String rgb) { return attribute("color",rgb); }
        public Font fontSize(int pt) { return fontSize((double)pt); }
        public Font fontSize(double pt) { return fontSize(Double.toString(pt)); }
        public Font fontSize(String length) { return attribute("font-size",Styles.fontSize(length)+"pt"); }
        public Font font(String name) { return family(Styles.family(name)); }
        public Font family(String name) { return attribute("font-family",name); }
        public Font attribute(String key,String value) {
            check(Arrays.asList("font-weight","font-style","font-size","font-family","color").contains(key),
                "Unsupported run property "+key);
            attrs.put(key,Objects.requireNonNull(value));
            return this;
        }
    }

    private static final class Run {
        String text;
        final Map<String,String> attrs;
        Run(String text,Map<String,String> attrs) {
            this.text=text;
            this.attrs=new HashMap<>(attrs);
        }
    }

    public RichText append(String text) { return add(text,Collections.emptyMap()); }
    /** Use only the font properties of a reusable cell style for this run. */
    public RichText append(String text, Style style) {
        Map<String,String> font = new HashMap<>();
        for (String key : Arrays.asList("font-weight","font-style","font-size","font-family","color"))
            if (style.values.containsKey(key)) font.put(key,style.values.get(key));
        return add(text,font);
    }
    public RichText append(String text, Consumer<Font> configure) {
        Font font=new Font();
        configure.accept(font);
        return add(text,font.attrs);
    }
    RichText add(String text,Map<String,String> attrs) {
        check(text.length()<=32767-length,"Excel text limit exceeded");
        if (!text.isEmpty()) runs.add(new Run(text,attrs));
        length+=text.length();
        return this;
    }


    void forEachRun(Map<String,String> base, java.util.function.BiConsumer<String,Map<String,String>> consumer) {
        for (Run r:runs) {
            if (r.text.isEmpty()) continue;
            Map<String,String> f=new HashMap<>(base);
            f.putAll(r.attrs);
            consumer.accept(r.text, f);
        }
    }

    String xml(Map<String,String> base) {
        StringBuilder xml=new StringBuilder();
        forEachRun(base, (text, attrs) -> {
            Styles.Font f = new Styles.Font(attrs);
            xml.append("<r><rPr><rFont val='").append(escape(f.name)).append("'/>");
            xml.append("<b val='").append(f.bold ? 1 : 0).append("'/><i val='")
                .append(f.italic ? 1 : 0).append("'/>");
            if (f.color!=null) xml.append("<color rgb='FF").append(f.color.substring(1)).append("'/>");
            xml.append("<sz val='").append(f.size).append("'/></rPr><t xml:space='preserve'>")
                .append(escape(text)).append("</t></r>");
        });
        return xml.length()==0?"<t/>":xml.toString();
    }
}
