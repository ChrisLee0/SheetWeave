package io.github.chrislee0.sheetweave;

import static io.github.chrislee0.sheetweave.SheetWeaveException.check;

final class ColumnWidths {
    // Normal font Calibri 11 at 96 dpi. Width in the file includes five pixels of padding.
    private static final int DIGIT = 7;
    private static final int PADDING = 5;

    static final class Sample {
        final int rows;
        final double min, max;

        Sample(int rows, double min, double max) {
            check(rows>=1 && rows<=10000 && min>0 && min<=max, "Invalid auto width bounds");
            rawForCharacters(max);
            this.rows=rows;
            this.min=min;
            this.max=max;
        }

        static Sample parse(String value) {
            if ("auto".equals(value)) return new Sample(100,8,60);
            check(value.startsWith("auto(") && value.endsWith(")"),"Expected auto(rows,min,max)");
            String[] args = value.substring(5,value.length()-1).split(",",-1);
            check(args.length==3,"Expected auto(rows,min,max)");
            return new Sample(Integer.parseInt(args[0].trim()),number(args[1]),number(args[2]));
        }

        double width(double longest) { return rawForCharacters(Math.max(min,Math.min(max,longest+2))); }
    }

    static double parse(String width) {
        String s = width.trim().toLowerCase(java.util.Locale.ROOT);
        if (s.endsWith("raw")) return raw(number(s.substring(0,s.length()-3)));
        if (s.endsWith("ch")) return rawForCharacters(number(s.substring(0,s.length()-2)));
        if (!s.isEmpty() && !Character.isLetter(s.charAt(s.length()-1)))
            return rawForCharacters(number(s));
        double pixels = Lengths.points(s) / 0.75;
        check(pixels > 0 && pixels <= 255 * DIGIT, "Width outside Excel range");
        return rawForPixels((int)Math.round(pixels));
    }

    private static double number(String text) {
        String value = text.trim();
        if (!value.matches("(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)"))
            throw new IllegalArgumentException("Invalid column width: " + text);
        return Double.parseDouble(value);
    }

    static double rawForCharacters(double characters) {
        return rawForPixels(pixelsForCharacters(characters));
    }

    static double raw(double width) {
        check(width > 0 && width <= 255, "Raw width must be > 0 and <= 255");
        return width;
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
