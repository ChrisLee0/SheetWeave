package io.github.chrislee0.sheetweave;

import java.util.*;
import java.util.function.Consumer;
import static io.github.chrislee0.sheetweave.XlsxWriter.*;

/** Inline rich text. Each append adds a run, never a shared-string entry. */
public final class RichText {
    private final List<Run> runs = new ArrayList<>();
    private int length;
    private RichText() {}
    public static RichText create() { return new RichText(); }

    public static final class Font {
        private final Map<String,String> attrs = new HashMap<>();
        private Font() {}
        public Font bold() { return attribute("font-weight","bold"); }
        public Font italic() { return attribute("font-style","italic"); }
        public Font color(String rgb) { return attribute("color",rgb); }
        public Font fontSize(int pt) { return attribute("font-size",pt+"pt"); }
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

    // Preserve spaces between runs while removing template indentation on the outside.
    void trimTemplate() {
        for (Run r:runs) {
            r.text=r.text.replaceFirst("^\\s+","");
            if (!r.text.isEmpty()) break;
        }
        for (int i=runs.size()-1;i>=0;i--) {
            Run r=runs.get(i);
            int end=r.text.length();
            while (end>0 && r.text.charAt(end-1)<=' ') end--;
            r.text=r.text.substring(0,end);
            if (end>0) break;
        }
    }

    String xml(Map<String,String> base) {
        StringBuilder xml=new StringBuilder();
        for (Run r:runs) {
            if (r.text.isEmpty()) continue;
            Map<String,String> f=new HashMap<>(base);
            f.putAll(r.attrs);
            String size=f.getOrDefault("font-size","11pt");
            String color=f.get("color");
            String weight=f.getOrDefault("font-weight","normal");
            String italic=f.getOrDefault("font-style","normal");
            check(weight.matches("bold|normal") && italic.matches("italic|normal"),"Invalid run font style");
            check(size.matches("[1-9][0-9]{0,2}pt") && Integer.parseInt(size.replace("pt",""))<=409,"Invalid run font size");
            check(color==null || color.matches("#[0-9a-fA-F]{6}"),"Color must be #RRGGBB");
            xml.append("<r><rPr><rFont val='").append(escape(f.getOrDefault("font-family","Calibri"))).append("'/>");
            xml.append("<b val='").append(weight.equals("bold")?1:0).append("'/><i val='")
                .append(italic.equals("italic")?1:0).append("'/>");
            if (color!=null) xml.append("<color rgb='FF").append(color.substring(1)).append("'/>");
            xml.append("<sz val='").append(size.replace("pt","")).append("'/></rPr><t xml:space='preserve'>")
                .append(escape(r.text)).append("</t></r>");
        }
        return xml.length()==0?"<t/>":xml.toString();
    }
}
