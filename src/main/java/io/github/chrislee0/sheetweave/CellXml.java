package io.github.chrislee0.sheetweave;

import java.util.Map;
import static io.github.chrislee0.sheetweave.SheetWeaveException.check;

final class CellXml {
    static void append(StringBuilder row, int index, int col, Object value, Map<String, String> style, int id) {
        int start = row.length();
        try {
            appendValue(row, index, col, value, style, id);
        } catch (RuntimeException failure) {
            // Keep the row well-formed if a direct caller handles a bad value and continues.
            row.setLength(start);
            throw failure;
        }
    }

    private static void appendValue(StringBuilder row, int index, int col, Object value, Map<String, String> style, int id) {
        SheetData.appendRef(row.append("<c r='"), index, col).append("' s='").append(id).append("'");
        if (value instanceof Formula) {
            Formula f=(Formula)value;
            Object result=f.cached;
            if (result instanceof String) row.append(" t='str'");
            if (result instanceof Boolean) row.append(" t='b'");
            row.append("><f>").append(escape(f.expression)).append("</f>");
            if (result!=null) row.append("<v>").append(result instanceof Boolean
                ? ((Boolean)result ? "1" : "0") : escape(result.toString())).append("</v>");
            row.append("</c>");
        } else if (value == null) {
            row.append("/>");
        } else if (value instanceof Boolean) {
            row.append(" t='b'><v>").append((Boolean) value ? 1 : 0).append("</v></c>");
        } else if (value instanceof Number) {
            row.append("><v>");
            if (value instanceof Integer) row.append((int) value);
            else if (value instanceof Long) row.append((long) value);
            else row.append(value);
            row.append("</v></c>");
        } else if (value instanceof RichText) {
            row.append(" t='inlineStr'><is>").append(((RichText) value).xml(style)).append("</is></c>");
        } else {
            String text = (String) value;
            row.append(" t='inlineStr'><is><t xml:space='preserve'>").append(escape(text)).append("</t></is></c>");
        }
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
