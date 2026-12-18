package io.github.chrislee0.sheetweave;

import org.w3c.dom.Element;
import static io.github.chrislee0.sheetweave.SheetWeaveException.check;

final class ColumnWidths {
    // Normal font Calibri 11 at 96 dpi. Width in the file includes five pixels of padding.
    private static final int DIGIT = 7;
    private static final int PADDING = 5;

    static double rawForCharacters(double characters) {
        return rawForPixels(pixelsForCharacters(characters));
    }

    static double raw(double width) {
        check(width > 0 && width <= 255, "Raw width must be > 0 and <= 255");
        return width;
    }

    static void configure(Element element, WorkbookWriter.Sheet sheet) {
        double[] widths = read(element, "widths");
        if (widths.length > 0) sheet.widthRaw(widths);
    }

    static double header(Element cell) {
        if (!"th".equals(cell.getLocalName())) return 0;
        double[] widths = read(cell, "width");
        return widths.length == 0 ? 0 : widths[0];
    }

    // Sheet lists and individual header attributes share the same unit conversion.
    private static double[] read(Element element, String name) {
        double[] result = null;
        for (String unit : new String[]{"", "-pixels", "-raw"}) {
            String key = name + unit;
            if (!element.hasAttribute(key)) continue;
            check(result == null, "Specify only one width unit per element");
            String[] items = element.getAttribute(key).split(",", -1);
            check(items.length <= TableLayout.MAX_COLUMNS, "Too many columns");
            result = new double[items.length];
            for (int i = 0; i < items.length; i++) {
                double value = Double.parseDouble(items[i]);
                switch (unit) {
                    case "-pixels": result[i] = rawForPixels((int) value); break;
                    case "-raw": result[i] = raw(value); break;
                    default: result[i] = rawForCharacters(value);
                }
            }
        }
        return result == null ? new double[0] : result;
    }

    static int displayedHundredths(int pixels) {
        int unit = pixels < DIGIT + PADDING ? DIGIT + PADDING : DIGIT;
        int content = pixels < DIGIT + PADDING ? pixels : pixels - PADDING;
        return (200 * content + unit) / (2 * unit);
    }

    // Find the smallest pixel count whose two-decimal display meets the request.
    static int pixelsForCharacters(double characters) {
        check(Double.isFinite(characters) && characters>0 && characters<=255,"Invalid character width");
        int low=1, high=255*DIGIT;
        check(displayedHundredths(high)/100.0>=characters,"Character width exceeds raw width 255");
        while (low<high) {
            int mid=(low+high)/2;
            if (displayedHundredths(mid)/100.0<characters) low=mid+1;
            else high=mid;
        }
        return low;
    }

    static double rawForPixels(int pixels) {
        check(pixels>0 && pixels<=255*DIGIT,"Pixel width must be 1..1785");
        return (pixels*256/DIGIT)/256.0;
    }

}
