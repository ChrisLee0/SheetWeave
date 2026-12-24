package io.github.chrislee0.sheetweave;

import java.io.*;
import java.util.Map;
import static io.github.chrislee0.sheetweave.SheetWeaveException.check;

/** MS-XLSB 2.1.7.62 and 2.2.1. BrtWsDim is optional, so no row count or seek is needed. */
final class XlsbSheet extends SheetData {
    private final XlsbWriter book;
    private Biff12 out = new Biff12();
    private final Biff12 cells = new Biff12();
    private final Biff12 merges = new Biff12();
    private final int[] first = new int[16], last = new int[16];
    private int spans;
    private OutputStream destination;
    private DeferredRows deferred;

    XlsbSheet(XlsbWriter book, Styles styles) {
        super(styles);
        this.book = book;
    }

    @Override void start(boolean gridlines, int x, int y, Map<Integer,Double> columns) {
        Biff12 titles=out.size()==0 ? null : out;
        if (titles!=null) out=new Biff12();
        out.empty(0x85); // BrtBeginWsViews
        int flags = 0x398 | (gridlines ? 4 : 0) | (book.currentSelected() ? 64 : 0);
        out.header(0x89,30).u16(flags).u32(0).u32(0).u32(0).u32(64)
            .u16(zoom).u16(0).u16(0).u16(0).u32(0);
        if (x+y>0) {
            int pane = x==0 ? 2 : y==0 ? 1 : 0;
            out.header(0x97,29).real(x).real(y).u32(y).u32(x).u32(pane).u8(2); // BrtPane
        }
        out.empty(0x8a);
        out.empty(0x86);
        if (!columns.isEmpty()) {
            out.empty(0x186); // BrtBeginColInfos
            columns.forEach((i,w) -> out.header(0x3c,18).u32(i-1).u32(i-1)
                .u32(w==0 ? 2340 : (int)Math.ceil(w*256)).u32(0)
                .u16((w==0 ? 0 : 2) | (hiddenColumns.contains(i) ? 1 : 0)));
            out.empty(0x187);
        }
        out.empty(0x91); // BrtBeginSheetData
        if (titles!=null) out.take(titles);
    }

    // MS-XLSB BrtSheetProtection flags allow actions when set, unlike SpreadsheetML.
    private Biff12 permissions(Biff12 body) {
        body.u32(1); // locked
        for (int i=0; i<10; i++) body.u32(0); // objects through delete rows
        return body.u32(selectLocked ? 1 : 0).u32(0).u32(filter == null ? 0 : 1).u32(0).u32(1);
    }

    private Biff12 cellHeader(int type, int length, int col, int id) {
        // Each BrtColSpan must describe a single occupied block of 1024 columns.
        if (spans==0 || last[spans-1]/1024!=col/1024) first[spans++]=col;
        last[spans-1]=col;
        return cells.header(type,8+length).u32(col).u32(id);
    }

    @Override void cell(int row, int col, Object value, Map<String,String> style, int id) {
        if (value instanceof Formula) {
            Formula formula=(Formula)value;
            Biff12 body=BinaryFormula.encode(formula);
            int type=formula.cached instanceof String ? 8 : formula.cached instanceof Boolean ? 10 : 9;
            cellHeader(type,body.size(),col,id).take(body);
        } else if (value==null) cellHeader(1,0,col,id); // BrtCellBlank
        else if (value instanceof Boolean) {
            cellHeader(4,1,col,id).u8((Boolean)value ? 1 : 0);
        } else if (value instanceof Number) {
            double d=((Number)value).doubleValue();
            // Signed 30-bit integers fit in a compact BrtCellRk. Otherwise use BrtCellReal.
            if (d==(int)d && d>=-536870912 && d<=536870911)
                cellHeader(2,4,col,id).u32(((int)d << 2) | 2);
            else cellHeader(5,8,col,id).real(d);
        } else if (value instanceof RichText) {
            int index=book.richString((RichText)value, style);
            cellHeader(7,4,col,id).u32(index); // BrtCellIsst
        } else {
            String text=(String)value;
            Biff12.validate(text);
            cellHeader(6,4+2*text.length(),col,id).string(text); // BrtCellSt
        }
    }

    @Override void row(int index, int height) {
        check(height<=409, "XLSB row height exceeds 409 points");
        out.header(0,17+8*spans).u32(index).u32(0).u16(height==0 ? 300 : height*20)
            .u8(0).u8(height==0 ? 0 : 0x20).u8(0).u32(spans); // BrtRowHdr
        for (int i=0;i<spans;i++) out.u32(first[i]).u32(last[i]);
        spans=0;
        if (waitingForHeader) {
            check((long)out.size()+cells.size()<=2097152,"Title prefix too large for freezeHeader. Use freeze(columns,rows)");
            out.take(cells);
            return;
        }
        if (out.size()+cells.size()<32768) {
            out.take(cells);
            return;
        }
        if (destination==null) {
            if (declared!=null || book.mode==SheetWeave.Mode.STREAMING) {
                begin(false);
                destination=book.zip;
            } else {
                if (deferred!=null) throw new IllegalStateException("Failed to open XLSB row storage");
                deferred=new DeferredRows();
                destination=deferred.open(book.mode, book.tempDirectory);
            }
        }
        out.flush(destination);
        cells.flush(destination);
    }

    // Place dimensions before the views and rows. Never guess a cursor's final bounds.
    private void begin(boolean complete) {
        Biff12 prefix=new Biff12();
        prefix.empty(0x81); // BrtBeginSheet
        if (complete) prefix.header(0x94,16).range(top,bottom,left,right);
        else if (declared!=null)
            prefix.header(0x94,16).range(declared.top,declared.bottom,declared.left,declared.right);
        prefix.flush(book.zip);
    }

    @Override public void close() {
        try { super.close(); }
        finally { if (deferred!=null) deferred.close(); }
    }

    @Override void merge(int top, int left, int bottom, int right) {
        merges.header(0xb0,16).range(top,bottom,left,right);
    }

    private static void parsed(Biff12 body,Biff12 tokens) {
        check(tokens.size()<=16384,"Rule formula too long");
        body.u32(tokens.size());
        body.take(tokens);
        body.u32(0);
    }

    private void validation(Biff12 body,String title,String message,Biff12 tokens) {
        if (message==null) body.u32(-1).u32(-1);
        else body.string(title).string(message);
        body.u32(-1).u32(-1);
        parsed(body,tokens);
        body.u32(0).u32(0);
        out.record(64,body);
        if (out.size()>=32768) out.flush(book.zip);
    }

    @Override void finish(int mergeCount, Map<String,Range> ignored) {
        if (destination!=book.zip) {
            begin(true);
            if (deferred!=null) deferred.replay(book.zip,book);
        }
        out.empty(0x92); // BrtEndSheetData
        if (protectedSheet) {
            if (protection != null) {
                Biff12 iso = permissions(new Biff12().u32(OfficePassword.SPINS));
                for (byte[] value : new byte[][] {protection.hash, protection.salt}) {
                    iso.u32(value.length);
                    for (byte b : value) iso.u8(b);
                }
                out.record(678, iso.string("SHA-512")); // BrtSheetProtectionIso
            }
            out.record(535, permissions(new Biff12().u16(0))); // BrtSheetProtection
        }
        if (filter != null) {
            out.header(161,16).range(filter.top,filter.bottom,filter.left,filter.right);
            out.empty(162);
        }
        if (mergeCount>0) {
            out.count(0xb1,mergeCount);
            out.flush(book.zip);
            merges.flush(book.zip);
            out.empty(0xb2);
        }
        int priority=0;
        for (ConditionalFormat f:formats) {
            Range r=f.range;
            out.header(0x1cd,28).u32(1).u32(0).u32(1).range(r.top,r.bottom,r.left,r.right);
            Biff12 tokens=BinaryFormula.rule(f.expression,r);
            Biff12 body=new Biff12().u32(2).u32(1).u32(f.id).u32(++priority)
                .u32(0).u32(0).u32(0).u16(0).u32(tokens.size()).u32(0).u32(0).u32(-1);
            parsed(body,tokens);
            out.record(0x1cf,body);
            out.empty(0x1d0);
            out.empty(0x1ce);
            if (out.size()>=32768) out.flush(book.zip);
        }
        if (validationCount()>0) {
            out.header(573,18).u16(0).u32(0).u32(0).u32(0).u32(validationCount());
            Biff12 body=new Biff12();
            for (DropdownLists.Rule rule:lists) {
                Dropdown d=rule.dropdown;
                body.u32(3 | (d.allowBlank ? 1<<8 : 0) | (1<<19)).u32(rule.ranges.size());
                for (Range r:rule.ranges) body.range(r.top,r.bottom,r.left,r.right);
                Biff12 tokens=d.condition==null ? new Biff12() : BinaryFormula.rule(d.condition,rule.ranges.get(0));
                tokens.u8(0x23).u32(rule.name.index);
                // PtgName and reference-class IF return a range, not its first value.
                if (d.condition!=null) tokens.u8(0x23).u32(rule.blank.index).u8(0x22).u8(3).u16(1);
                validation(body,d.title,d.message,tokens);
            }
            for (Validation v:validations) {
                Range r=v.range;
                body.u32(7 | (v.allowBlank ? 1<<8 : 0) | (1<<19)).u32(1).range(r.top,r.bottom,r.left,r.right);
                validation(body,v.title,v.message,BinaryFormula.rule(v.expression,r));
            }
            out.empty(574);
        }
        if (links!=null) {
            Biff12 body=new Biff12();
            links.replay((row,col,id,url,location) -> {
                body.range(row,row,col,col).string(id).string(location).string("").string("");
                out.record(494,body); // BrtHLink
                if (out.size()>=32768) out.flush(book.zip);
            });
        }
        if (!ignored.isEmpty()) {
            out.empty(0x288); // BrtBeginCellIgnoreECs
            for (Range range : ignored.values()) {
                int flags=0;
                for (IgnoredError error : range.checks) flags |= error.mask;
                out.header(0x289,24).u32(flags).u32(1).range(range.top,range.bottom,range.left,range.right);
                if (out.size()>=32768) out.flush(book.zip);
            }
            out.empty(0x28a);
        }
        out.empty(0x82);
        out.flush(book.zip);
    }
}
