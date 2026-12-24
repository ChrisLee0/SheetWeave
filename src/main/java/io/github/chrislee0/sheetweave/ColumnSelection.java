package io.github.chrislee0.sheetweave;

import java.util.Objects;

/** Apply consecutive operations to one selection. Call end() or start another selection. */
public final class ColumnSelection extends SheetSpec {
    private final SheetSpec owner;
    private final int first,last;
    private final String[] ids;

    ColumnSelection(SheetSpec owner,int first,int last,String[] ids) {
        super(owner);
        this.owner=owner;
        this.first=first;
        this.last=last;
        this.ids=ids;
    }

    public SheetSpec end() { return owner; }
    public ColumnSelection style(Style... styles) {
        if (ids==null) owner.columnStyle(first,last,styles);
        else owner.columnStyle(ids,styles);
        return this;
    }
    public ColumnSelection width(double chars) { return raw(ColumnWidths.rawForCharacters(chars)); }
    public ColumnSelection width(String length) { return raw(ColumnWidths.parse(length)); }
    private ColumnSelection raw(double value) {
        owner.configure(s -> {
            if (ids==null) for (int i=first;i<=last;i++) s.explicitWidth(i,value);
            else for (String id:ids) s.byId.put(id,value);
        });
        return this;
    }
    public ColumnSelection hidden(boolean value) {
        if (ids==null) owner.columnHidden(first,last,value);
        else for (String id:ids) owner.columnHidden(id,value);
        return this;
    }
    public ColumnSelection hidden() { return hidden(true); }
    public ColumnSelection visible() { return hidden(false); }
    public ColumnSelection left() { return style(Style.EMPTY.left()); }
    public ColumnSelection center() { return style(Style.EMPTY.center()); }
    public ColumnSelection right() { return style(Style.EMPTY.right()); }
    public ColumnSelection format(String format) { return style(Style.EMPTY.format(Objects.requireNonNull(format))); }
    public ColumnSelection wrap() { return style(Style.EMPTY.wrap()); }
}
