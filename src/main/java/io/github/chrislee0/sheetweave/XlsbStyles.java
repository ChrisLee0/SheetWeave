package io.github.chrislee0.sheetweave;

import java.io.OutputStream;
import java.util.Arrays;
import java.util.List;
import static io.github.chrislee0.sheetweave.SheetWeaveException.check;

/** MS-XLSB style sheet, including the required Normal style, DXFs and TableStyles collections. */
final class XlsbStyles {
    private static final String BORDER_ORDER = "TBLR";
    private static final List<String> LINES = Arrays.asList("none","thin","medium","dashed","dotted","thick","double");
    private static final List<String> HORIZONTAL = Arrays.asList(null,"left","center","right");
    private static final List<String> VERTICAL = Arrays.asList("top","middle","bottom");

    static void write(Styles styles, OutputStream output) {
        Biff12 out = new Biff12();
        Biff12 body = new Biff12();
        out.empty(0x116); // BrtBeginStyleSheet
        if (!styles.formats.isEmpty()) {
            out.count(0x267,styles.formats.size());
            styles.formats.forEach((code,id) -> {
                check(code.length()<=255, "XLSB format code exceeds 255 characters");
                Biff12.validate(code);
                out.record(0x2c,body.u16(id).string(code));
            });
            out.empty(0x268);
        }
        out.count(0x263,styles.fonts.size());
        for (Styles.Font f : styles.fonts.keySet()) {
            check(!f.name.isEmpty() && f.name.length()<=31, "XLSB font name must be 1..31 characters");
            body.u16((int)Math.round(Double.parseDouble(f.size)*20)).u16(f.italic ? 2 : 0).u16(f.bold ? 700 : 400)
                .u16(0).u32(0);
            color(body,f.color);
            out.record(0x2b,body.u8(0).string(f.name));
        }
        out.empty(0x264);
        out.count(0x25b,styles.fills.size());
        for (String fill : styles.fills.keySet()) {
            boolean solid=fill.startsWith("#");
            body.u32(solid ? 1 : "none".equals(fill) ? 0 : 17);
            color(body,solid ? fill : null);
            color(body,null);
            // Non-gradient BrtFill still has a gradient type, five doubles and a stop count.
            for (int i=0;i<12;i++) body.u32(0);
            out.record(0x2d,body);
            if (out.size()>=32768) out.flush(output);
        }
        out.empty(0x25c);
        out.count(0x265,styles.borders.size());
        for (Styles.Border b : styles.borders.keySet()) {
            body.u8(0);
            for (int i=0;i<5;i++) { // top, bottom, left, right, diagonal
                boolean visible=i<4 && b.edges.indexOf(BORDER_ORDER.charAt(i))>=0;
                body.u16(visible ? LINES.indexOf(b.line) : 0);
                color(body,visible ? b.color : null);
            }
            out.record(0x2e,body);
            if (out.size()>=32768) out.flush(output);
        }
        out.empty(0x266);
        out.count(0x272,1); // BrtBeginCellStyleXFs
        xf(out,styles.records.get(0),true);
        out.empty(0x273);
        out.count(0x269,styles.records.size()); // BrtBeginCellXFs
        for (Styles.Xf xf : styles.records) {
            xf(out,xf,false);
            if (out.size()>=32768) out.flush(output);
        }
        out.empty(0x26a);
        out.count(0x26b,1); // BrtBeginStyles
        out.record(0x30,body.u32(0).u16(1).u8(0).u8(255).string("Normal"));
        out.empty(0x26c);
        out.count(0x1f9,styles.differentials.size()); // BrtBeginDXFs
        for (List<String> colors:styles.differentials.keySet()) {
            body.u16(0x8000).u16(0).u16(colors.contains(null) ? 1 : 2);
            if (colors.get(0)!=null) color(body.u16(2).u16(12),colors.get(0));
            if (colors.get(1)!=null) color(body.u16(5).u16(12),colors.get(1));
            out.record(0x1fb,body); // BrtDXF
        }
        out.empty(0x1fa);
        out.record(0x1fc,body.u32(0).string("TableStyleMedium2").string("PivotStyleLight16"));
        out.empty(0x1fd);
        out.empty(0x117);
        out.flush(output);
    }

    private static void color(Biff12 body, String hex) {
        if (hex==null) { body.u32(0).u32(0); return; }
        int rgb=Integer.parseInt(hex.substring(1),16);
        body.u32(5).u8(rgb>>>16).u8(rgb>>>8).u8(rgb).u8(255); // valid RGB, no tint
    }

    private static void xf(Biff12 out, Styles.Xf xf, boolean normal) {
        int horizontal=HORIZONTAL.indexOf(xf.horizontal);
        int vertical=xf.vertical==null ? 2 : VERTICAL.indexOf(xf.vertical);
        int alignment=horizontal | (vertical<<3) | (Boolean.parseBoolean(xf.wrap) ? 64 : 0);
        out.header(0x2f,16).u16(normal ? 0xffff : 0).u16(xf.format).u16(xf.font).u16(xf.fill)
            .u16(xf.border).u8(0).u8(xf.indent).u8(alignment).u8(xf.unlocked ? 0 : 0x10)
            .u16(normal ? 0 : (xf.unlocked ? 0x3f : 0x1f));
    }
}
