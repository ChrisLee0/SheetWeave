package io.github.chrislee0.sheetweave;

import java.util.*;
import static io.github.chrislee0.sheetweave.SheetWeaveException.check;

/** Immutable list validation. Reuse one instance across ranges, sheets and workbooks. */
public final class Dropdown {
    final Source source;
    final String title, message;
    final boolean allowBlank, shared;

    static final class Source {
        final List<String> items;
        final String sheet, address;
        final String inline;
        private final int hash;

        Source(Iterable<?> options) {
            List<String> copy=new ArrayList<>();
            boolean simple=true;
            long length=0;
            for (Object item:options) {
                check(item instanceof String,"Dropdown options must be strings");
                String s=(String)item;
                check(!s.isEmpty() && s.length()<=32767,"Invalid dropdown option length");
                check(copy.size()<32767,"Too many dropdown options");
                CellXml.escape(s);
                length+=s.length()+(copy.isEmpty() ? 0 : 1);
                simple &= length<=255 && s.equals(s.trim()) && s.indexOf(',')<0 && s.indexOf(';')<0
                    && s.indexOf('"')<0 && s.indexOf('\r')<0 && s.indexOf('\n')<0 && s.indexOf('\t')<0;
                copy.add(s);
            }
            check(!copy.isEmpty(),"Dropdown options must not be empty");
            items=Collections.unmodifiableList(copy);
            sheet=address=null;
            inline=simple ? "\""+String.join(",",items)+"\"" : null;
            hash=items.hashCode();
        }

        Source(String sheet,String address) {
            WorkbookWriter.Range range=WorkbookWriter.Range.parse(address);
            check(!sheet.isEmpty() && (range.top==range.bottom || range.left==range.right),
                "Dropdown source must be one row or one column");
            check(Math.max(range.bottom-range.top,range.right-range.left)<32767,"Too many dropdown options");
            this.sheet=sheet;
            this.address=range.address;
            items=null;
            inline=null;
            hash=Objects.hash(sheet,this.address);
        }

        @Override public int hashCode() { return hash; }
        @Override public boolean equals(Object other) {
            if (this==other) return true;
            if (!(other instanceof Source)) return false;
            Source s=(Source)other;
            return Objects.equals(items,s.items) && Objects.equals(sheet,s.sheet) && Objects.equals(address,s.address);
        }
    }

    private Dropdown(Source source, String title, String message, boolean allowBlank, boolean shared) {
        this.source=source;
        this.title=title;
        this.message=message;
        this.allowBlank=allowBlank;
        this.shared=shared;
    }

    public static Dropdown of(String... options) { return of(Arrays.asList(options)); }
    public static Dropdown of(Iterable<String> options) { return new Dropdown(new Source(options),null,null,true,false); }
    public static Dropdown fromRange(String sheet,String address) {
        return new Dropdown(new Source(sheet,address),null,null,true,true);
    }
    public Dropdown shared() { return new Dropdown(source,title,message,allowBlank,true); }
    public Dropdown allowBlank(boolean value) { return new Dropdown(source,title,message,value,shared); }
    public Dropdown error(String title,String message) {
        check(title!=null && title.length()<=32 && message!=null && !message.isEmpty() && message.length()<=225,
            "Dropdown error title or message exceeds Excel limits or is missing");
        CellXml.escape(title);
        CellXml.escape(message);
        return new Dropdown(source,title,message,allowBlank,shared);
    }

    static Dropdown resolve(Object value) {
        if (value instanceof Dropdown) return (Dropdown)value;
        if (value instanceof String[]) return of((String[])value);
        check(value instanceof Iterable,"Expected a Dropdown or list of strings");
        return new Dropdown(new Source((Iterable<?>)value),null,null,true,false);
    }

    @Override public int hashCode() { return Objects.hash(source,title,message,allowBlank,shared); }
    @Override public boolean equals(Object other) {
        if (this==other) return true;
        if (!(other instanceof Dropdown)) return false;
        Dropdown d=(Dropdown)other;
        return source.equals(d.source) && Objects.equals(title,d.title) && Objects.equals(message,d.message)
            && allowBlank==d.allowBlank && shared==d.shared;
    }
}
