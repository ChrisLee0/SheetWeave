package io.github.chrislee0.sheetweave;

import java.math.BigDecimal;
import java.math.MathContext;
import java.time.*;
import java.util.*;
import static io.github.chrislee0.sheetweave.SheetWeaveException.check;

/** SpreadsheetML value encoding, shared by template cells and direct Java rows. */
final class CellXml {
    private static final MathContext PRECISION = new MathContext(15);
    private static final long EPOCH = LocalDate.of(1899, 12, 31).toEpochDay();
    private static final double NANOS_PER_DAY = 86_400_000_000_000d;

    static void append(StringBuilder row, String address, Object value, Map<String, String> style, Styles styles) {
        if (value instanceof java.sql.Time) value = ((java.sql.Time) value).toLocalTime();
        else if (value instanceof java.sql.Date) value = ((java.sql.Date) value).toLocalDate();
        else if (value instanceof Date) {
            Instant instant = Instant.ofEpochMilli(((Date) value).getTime());
            value = LocalDateTime.ofInstant(instant, ZoneId.systemDefault());
        }

        if (value instanceof LocalTime) {
            style = defaultFormat(style, "hh:mm:ss");
            value = serial(0, (LocalTime) value);
        } else if (value instanceof LocalDate || value instanceof LocalDateTime) {
            boolean dateOnly = value instanceof LocalDate;
            LocalDateTime dt = dateOnly ? ((LocalDate) value).atStartOfDay() : (LocalDateTime) value;
            check(dt.getYear() >= 1900 && dt.getYear() <= 9999, "Invalid Excel date");
            long days = dt.toLocalDate().toEpochDay() - EPOCH;
            if (days >= 60) days++; // Excel reserves serial 60 for the fictitious 1900-02-29.
            style = defaultFormat(style, dateOnly ? "yyyy-mm-dd" : "yyyy-mm-dd hh:mm:ss");
            value = serial(days, dt.toLocalTime());
        }

        int id = styles.id(style);
        int start = row.length();
        try {
            appendValue(row, address, value, style, id);
        } catch (RuntimeException failure) {
            // Keep the row well-formed if a direct caller handles a bad value and continues.
            row.setLength(start);
            throw failure;
        }
    }

    private static void appendValue(StringBuilder row, String address, Object value, Map<String, String> style, int id) {
        row.append("<c r='").append(address).append("' s='").append(id).append("'");
        if (value == null) {
            row.append("/>");
        } else if (value instanceof Boolean) {
            row.append(" t='b'><v>").append((Boolean) value ? 1 : 0).append("</v></c>");
        } else if (value instanceof Number) {
            row.append("><v>").append(number((Number) value)).append("</v></c>");
        } else if (value instanceof RichText) {
            row.append(" t='inlineStr'><is>").append(((RichText) value).xml(style)).append("</is></c>");
        } else {
            check(value instanceof CharSequence || value instanceof Character || value instanceof Enum,
                    "Unsupported cell value type");
            String text = value.toString();
            check(text.length() <= 32767, "Excel text limit exceeded");
            row.append(" t='inlineStr'><is><t xml:space='preserve'>").append(escape(text)).append("</t></is></c>");
        }
    }

    private static Map<String, String> defaultFormat(Map<String, String> style, String format) {
        if (style.containsKey(Styles.FORMAT)) return style;
        if (style.isEmpty()) return Collections.singletonMap(Styles.FORMAT, format);
        Map<String, String> copy = new HashMap<>(style);
        copy.put(Styles.FORMAT, format);
        return copy;
    }

    private static BigDecimal serial(long days, LocalTime time) {
        if (time.equals(LocalTime.MIDNIGHT)) return BigDecimal.valueOf(days).stripTrailingZeros();
        return BigDecimal.valueOf(days + time.toNanoOfDay() / NANOS_PER_DAY).round(PRECISION).stripTrailingZeros();
    }

    private static String number(Number value) {
        if (value instanceof Integer || value instanceof Short || value instanceof Byte) return value.toString();
        BigDecimal n;
        try { n = value instanceof BigDecimal ? (BigDecimal) value : new BigDecimal(value.toString()); }
        catch (NumberFormatException e) { throw new SheetWeaveException("Number is not finite", e); }
        check(n.stripTrailingZeros().precision() <= PRECISION.getPrecision(),
                "Excel numeric precision exceeds 15 significant digits; bind a String instead");
        double d = n.doubleValue();
        check(Double.isFinite(d) && (d != 0 || n.signum() == 0), "Number outside Excel numeric range");
        return n.toString();
    }

    /** Escape XML metacharacters and literal Excel _xHHHH_ sequences in a single pass. */
    static String escape(String s) {
        StringBuilder result = null;
        int start = 0;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            String replacement;
            switch (ch) {
                case '&': replacement = "&amp;"; break;
                case '<': replacement = "&lt;"; break;
                case '>': replacement = "&gt;"; break;
                case '\'': replacement = "&apos;"; break;
                case '"': replacement = "&quot;"; break;
                case '\r': replacement = "&#13;"; break;
                case '_':
                    if (!excelEscape(s, i)) continue;
                    replacement = "_x005F_";
                    break;
                default:
                    if (Character.isHighSurrogate(ch) && i + 1 < s.length() && Character.isLowSurrogate(s.charAt(i+1))) {
                        i++;
                        continue;
                    }
                    check((ch >= 32 || ch == '\t' || ch == '\n') && !Character.isSurrogate(ch) && ch < 0xfffe,
                            "Invalid XML character");
                    continue;
            }
            if (result == null) result = new StringBuilder(s.length() + 16);
            result.append(s, start, i).append(replacement);
            start = i + 1;
        }
        return result == null ? s : result.append(s, start, s.length()).toString();
    }

    private static boolean excelEscape(String s, int i) {
        if (i + 6 >= s.length() || s.charAt(i + 1) != 'x' || s.charAt(i + 6) != '_') return false;
        for (int j = i + 2; j < i + 6; j++) {
            if (s.charAt(j) > 127 || Character.digit(s.charAt(j), 16) < 0) return false;
        }
        return true;
    }
}
