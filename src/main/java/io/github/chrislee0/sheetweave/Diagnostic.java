package io.github.chrislee0.sheetweave;

/** Immutable, synchronous diagnostic. No cell values or exception messages are included. */
public final class Diagnostic {
    public enum Kind { COLUMN, COMPONENT, UNUSED_RULE, FAILURE }
    public final Kind kind;
    public final String sheet, path, fieldId, range;
    public final String profile, section, key;
    /** One-based physical column, zero when not applicable. Width uses raw file units. */
    public final int column;
    public final double rawWidth;
    public final boolean hidden;

    private Diagnostic(Kind kind, String sheet, String path, String fieldId, String range,
                       int column, double width, boolean hidden, String profile, String section, String key) {
        this.kind=kind;
        this.sheet=sheet;
        this.path=path;
        this.fieldId=fieldId;
        this.range=range;
        this.column=column;
        rawWidth=width;
        this.hidden=hidden;
        this.profile=profile;
        this.section=section;
        this.key=key;
    }

    static Diagnostic unused(String file,String section,String key) {
        return new Diagnostic(Kind.UNUSED_RULE,null,null,null,null,0,0,false,file,section,key);
    }

    static Diagnostic at(Kind kind, RowFlow.Lane lane, String id, int col, String address) {
        Sheet sheet=lane.sheet;
        return new Diagnostic(kind,sheet.name,lane.path,id,address,col,
            sheet.resolvedWidth(col),sheet.isHidden(col),null,null,null);
    }

    @Override public String toString() {
        if (kind==Kind.UNUSED_RULE) return kind+" "+profile+" ["+section+"] "+key;
        return kind+" "+sheet+(path.isEmpty() ? "" : "/"+path)
            +(range==null ? "" : " "+range)+(column==0 ? "" : " column="+column)
            +(fieldId==null ? "" : " id="+fieldId)
            +(kind==Kind.COLUMN ? " width="+rawWidth+" hidden="+hidden : "");
    }
}
