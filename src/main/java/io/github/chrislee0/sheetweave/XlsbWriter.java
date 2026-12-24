package io.github.chrislee0.sheetweave;

import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import static io.github.chrislee0.sheetweave.SheetWeaveException.check;

/** Forward-only Excel binary workbook. Close to finish the ZIP without closing its destination. */
public final class XlsbWriter extends WorkbookWriter {
    @Override int styleCount() { return styles.records.size(); }
    private final Styles styles = new Styles();
    private final Map<ByteBuffer,Integer> strings = new LinkedHashMap<>();
    private int references;

    final SheetWeave.Mode mode;
    final Path tempDirectory;

    public XlsbWriter(OutputStream output) { this(output, SheetWeave.Mode.STREAMING, null); }

    XlsbWriter(OutputStream output, SheetWeave.Mode mode, Path tempDirectory) {
        super(output, ExcelFormat.XLSB);
        this.mode = mode;
        this.tempDirectory = tempDirectory;
    }

    @Override public XlsbWriter property(String name, String value) {
        super.property(name, value);
        return this;
    }

    @Override String contentType(String type) {
        if ("sheet.main".equals(type)) return "application/vnd.ms-excel.sheet.binary.macroEnabled.main";
        return "application/vnd.ms-excel."+type;
    }

    @Override SheetData sheetData() {
        check(names.size()<=65535, "Too many sheets for XLSB");
        return new XlsbSheet(this, styles);
    }

    @Override void writeWorkbook() {
        Biff12 book = new Biff12();
        book.empty(0x83); // BrtBeginBook
        book.empty(0x87); // BrtBeginBookViews
        book.header(0x9e,29).u32(0).u32(0).u32(24000).u32(15000)
            .u32(600).u32(firstVisible()).u32(openingTab()).u8(0x78);
        book.empty(0x88);
        book.empty(0x8f); // BrtBeginBundleShs
        Biff12 sheet = new Biff12();
        for (int i=1; i<=names.size(); i++) {
            sheet.u32(visibility.get(i-1).binary).u32(i).string("rId"+i).string(names.get(i-1));
            book.record(0x9c, sheet);
            if (book.size()>=32768) book.flush(zip);
        }
        book.empty(0x90);
        if (!lists.names.isEmpty()) {
            // BrtSupSelf, then one Xti per local sheet in workbook order.
            book.empty(353);
            book.empty(357);
            book.header(362,4+12*names.size()).u32(names.size());
            for (int i=0;i<names.size();i++) book.u32(0).u32(i).u32(i);
            book.empty(354);
            for (DropdownLists.Name n:lists.names.values()) {
                Range r=n.range;
                sheet.u32(0).u8(0).u32(-1).string(n.name)
                    .u32(15).u8(0x3b).u16(n.sheetIndex) // PtgArea3d reference
                    .u32(r.top).u32(r.bottom).u16(r.left).u16(r.right).u32(0).u32(-1);
                book.record(39,sheet); // BrtName
                if (book.size()>=32768) book.flush(zip);
            }
        }
        book.empty(0x84);
        book.flush(zip);
    }

    @Override void writeStyles() { XlsbStyles.write(styles, zip); }

    // BrtCellSt handles ordinary text inline. Only formatted runs need the shared string table.
    int richString(RichText value, Map<String,String> base) {
        StringBuilder text = new StringBuilder();
        Biff12 runs = new Biff12();
        value.forEachRun(base, (s, font) -> {
            Biff12.validate(s);
            runs.u16(text.length()).u16(styles.font(font));
            text.append(s);
        });
        Biff12 item = new Biff12();
        item.u8(runs.size()==0 ? 0 : 1).string(text.toString());
        if (runs.size()>0) item.u32(runs.size()/4).take(runs);
        check(references<Integer.MAX_VALUE, "Too many shared string references");
        references++;
        return strings.computeIfAbsent(ByteBuffer.wrap(item.snapshot()), k -> strings.size());
    }

    @Override boolean hasStrings() { return !strings.isEmpty(); }

    @Override void writeStrings() {
        Biff12 sst = new Biff12();
        sst.header(0x9f,8).u32(references).u32(strings.size()); // BrtBeginSst
        for (ByteBuffer item : strings.keySet()) {
            sst.record(0x13, item.array()); // BrtSSTItem
            if (sst.size()>=32768) sst.flush(zip);
        }
        sst.empty(0xa0);
        sst.flush(zip);
    }
}
