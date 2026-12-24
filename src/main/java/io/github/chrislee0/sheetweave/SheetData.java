package io.github.chrislee0.sheetweave;

import java.math.BigDecimal;
import java.math.MathContext;
import java.time.*;
import java.util.*;
import static io.github.chrislee0.sheetweave.SheetWeaveException.check;

/** Shared normalization before format-specific serialization. */
abstract class SheetData implements AutoCloseable {
    final Map<Dropdown,DropdownLists.Rule> dropdowns=new LinkedHashMap<>();
    final List<DropdownLists.Rule> lists=new ArrayList<>();
    final List<Validation> validations=new ArrayList<>();
    final List<ConditionalFormat> formats=new ArrayList<>();
    final Set<Integer> hiddenColumns = new HashSet<>();
    boolean selectLocked=true;
    boolean waitingForHeader;
    int zoom=100;
    Range focus;
    String tabColor;
    Outline rowOutline,columnOutline;

    int validationCount() { return lists.size()+validations.size(); }

    void prepareRules() {
        check(selectLocked || protectedSheet,"Disabling locked cell selection requires sheet protection");
        for (ConditionalFormat format:formats) format.register(styles);
        for (Validation v:validations) check(v.expression!=null,"Missing validation formula");
        if (validationCount()>1) checkValidationRanges();
    }

    // Sweep rectangles by row. Active intervals are disjoint, so only one predecessor can conflict.
    private void checkValidationRanges() {
        List<Range> ranges=new ArrayList<>();
        for (Validation v:validations) ranges.add(v.range);
        for (DropdownLists.Rule rule:lists) ranges.addAll(rule.ranges);
        ranges.sort(Comparator.comparingInt(r -> r.top));
        TreeMap<Integer,Range> active=new TreeMap<>();
        PriorityQueue<Range> ends=new PriorityQueue<>(Comparator.comparingInt(r -> r.bottom));
        for (Range r:ranges) {
            while (!ends.isEmpty() && ends.peek().bottom<r.top) active.remove(ends.remove().left);
            Map.Entry<Integer,Range> prior=active.floorEntry(r.right);
            if (prior!=null && prior.getValue().right>=r.left)
                throw new SheetWeaveException("Overlapping validation ranges: "+prior.getValue().address+" and "+r.address);
            active.put(r.left,r);
            ends.add(r);
        }
    }

    Range declared, filter;
    boolean filterEnabled, protectedSheet;
    int header = -1;
    OfficePassword protection;
    int top = Integer.MAX_VALUE, left = Integer.MAX_VALUE, bottom, right;

    static String ref(int row, int col) {
        return appendRef(new StringBuilder(10), row, col).toString();
    }

    static StringBuilder appendRef(StringBuilder out, int row, int col) {
        appendColumn(out, col);
        return out.append(row + 1);
    }

    private static void appendColumn(StringBuilder out, int col) {
        if (col >= 26) appendColumn(out, col / 26 - 1);
        out.append((char) ('A' + col % 26));
    }

    final void include(int row, int col) {
        top = Math.min(top, row);
        left = Math.min(left, col);
        bottom = Math.max(bottom, row);
        right = Math.max(right, col);
    }

    final void validateRange() {
        if (filterEnabled && filter == null && top != Integer.MAX_VALUE) {
            int first = header < 0 ? top : header;
            check(first >= top && first <= bottom, "Filter header outside written rows");
            filter = Range.parse(ref(first,left)+":"+ref(bottom,right));
        }
        if (top==Integer.MAX_VALUE) top=left=0;
        check(declared==null || (declared.top==top && declared.left==left
            && declared.bottom==bottom && declared.right==right), "Declared used range differs from written cells");
    }

    NativeLinks links;
    @Override public void close() { if (links!=null) { links.close(); links=null; } }

    private final Styles styles;

    SheetData(Styles styles) { this.styles = styles; }

    abstract void start(boolean gridlines, int x, int y, Map<Integer,Double> columns);
    abstract void cell(int row, int col, Object value, Map<String,String> style, int id);
    abstract void row(int index, int height);
    abstract void merge(int top, int left, int bottom, int right);
    abstract void finish(int mergeCount, Map<String,Range> ignored);

    private static final MathContext PRECISION = new MathContext(15);
    private static final long EPOCH = LocalDate.of(1899, 12, 31).toEpochDay();
    private static final double NANOS_PER_DAY = 86_400_000_000_000d;

    private enum Kind {
        VALUE(null), DATE("yyyy-mm-dd"), TIME("hh:mm:ss"), DATE_TIME("yyyy-mm-dd hh:mm:ss");
        final String code;
        Kind(String code) { this.code = code; }
    }

    /** Fixed column styles are scoped to one cursor. Never cache user-owned mutable maps. */
    static final class Prepared {
        final Map<String,String> base;
        private final int[] ids = {-1, -1, -1, -1};

        Prepared(Map<String,String> base) { this.base = base; }

        static Prepared[] row(List<Map<String,String>> styles) {
            Prepared[] result = new Prepared[styles.size()];
            for (int i=0; i<result.length; i++) result[i] = new Prepared(styles.get(i));
            return result;
        }
    }

    final void append(int row, int col, Object value, Map<String,String> style) {
        append(row, col, value, style, null);
    }

    final void append(int row, int col, Object value, Map<String,String> style, Prepared prepared) {
        Kind kind = Kind.VALUE;
        if (value instanceof java.sql.Time) value = ((java.sql.Time) value).toLocalTime();
        else if (value instanceof java.sql.Date) value = ((java.sql.Date) value).toLocalDate();
        else if (value instanceof Date) {
            Instant instant = Instant.ofEpochMilli(((Date) value).getTime());
            value = LocalDateTime.ofInstant(instant, ZoneId.systemDefault());
        }

        if (value instanceof LocalTime) {
            kind = Kind.TIME;
            value = serial(0, (LocalTime) value);
        } else if (value instanceof LocalDate || value instanceof LocalDateTime) {
            boolean dateOnly = value instanceof LocalDate;
            LocalDate date = dateOnly ? (LocalDate) value : ((LocalDateTime) value).toLocalDate();
            check(date.getYear() >= 1900 && date.getYear() <= 9999, "Invalid Excel date");
            int days = (int) (date.toEpochDay() - EPOCH);
            if (days >= 60) days++; // Excel reserves serial 60 for the fictitious 1900-02-29.
            kind = dateOnly ? Kind.DATE : Kind.DATE_TIME;
            value = dateOnly ? Integer.valueOf(days) : serial(days, ((LocalDateTime) value).toLocalTime());
        }

        if (value instanceof Number) value = number((Number) value);
        else if (value != null && !(value instanceof Boolean) && !(value instanceof RichText) && !(value instanceof Formula)) {
            check(value instanceof CharSequence || value instanceof Character || value instanceof Enum,
                    "Unsupported cell value type");
            value = value.toString();
            check(((String) value).length() <= 32767, "Excel text limit exceeded");
        }
        int id = prepared == null ? -1 : prepared.ids[kind.ordinal()];
        if (id < 0) {
            if (kind != Kind.VALUE) style = defaultFormat(style, kind.code);
            id = style.isEmpty() ? 0 : styles.id(style);
            if (prepared != null) prepared.ids[kind.ordinal()] = id;
        }
        cell(row, col, value, style, id);
        include(row, col);
    }

    private static Map<String, String> defaultFormat(Map<String, String> style, String format) {
        if (style.containsKey(Styles.FORMAT)) return style;
        if (style.isEmpty()) return Collections.singletonMap(Styles.FORMAT, format);
        Map<String, String> copy = new HashMap<>(style);
        copy.put(Styles.FORMAT, format);
        return copy;
    }

    private static Number serial(int days, LocalTime time) {
        if (time.equals(LocalTime.MIDNIGHT)) return days;
        return BigDecimal.valueOf(days + time.toNanoOfDay() / NANOS_PER_DAY).round(PRECISION).stripTrailingZeros();
    }

    static Number number(Number value) {
        if (value instanceof Integer || value instanceof Short || value instanceof Byte) return value;
        if (value instanceof Long && value.longValue() > -1000000000000000L
                && value.longValue() < 1000000000000000L) return value;
        BigDecimal n;
        try { n = value instanceof BigDecimal ? (BigDecimal) value : new BigDecimal(value.toString()); }
        catch (NumberFormatException e) { throw new SheetWeaveException("Number is not finite", e); }
        check(n.stripTrailingZeros().precision() <= PRECISION.getPrecision(),
                "Excel numeric precision exceeds 15 significant digits; bind a String instead");
        double d = n.doubleValue();
        check(Double.isFinite(d) && (d != 0 || n.signum() == 0), "Number outside Excel numeric range");
        return n;
    }

}
