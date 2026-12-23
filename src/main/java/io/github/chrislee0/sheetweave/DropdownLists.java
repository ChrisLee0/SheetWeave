package io.github.chrislee0.sheetweave;

import java.util.*;
import static io.github.chrislee0.sheetweave.SheetWeaveException.check;
import static io.github.chrislee0.sheetweave.TableLayout.*;

/** Workbook-local names. Each sheet can reference a name before its source is written. */
final class DropdownLists {
    static final class Name {
        final int index;
        final String name;
        final Range range;
        int sheetIndex;
        Name(int index, Range range) {
            this.index=index;
            name="_sw_list_"+index;
            this.range=range;
        }
        String formula(List<String> sheets) {
            return "'"+sheets.get(sheetIndex).replace("'","''")+"'!"+absolute(range.top,range.left)
                +":"+absolute(range.bottom,range.right);
        }
        private static String absolute(int row,int col) {
            String ref=SheetData.ref(row,col);
            String number=Integer.toString(row+1);
            return "$"+ref.substring(0,ref.length()-number.length())+"$"+number;
        }
    }

    static final class Rule {
        final Dropdown dropdown;
        final Name name;
        Name blank;
        final List<Range> ranges=new ArrayList<>();
        Rule(Dropdown d, Name name) { this.dropdown=d; this.name=name; }

        void add(Range range) {
            if (!ranges.isEmpty()) {
                int last=ranges.size()-1;
                Range prior=ranges.get(last);
                if (range.left==prior.left && range.right==prior.right && range.top>=prior.top
                        && range.top<=prior.bottom+1) {
                    if (range.bottom>prior.bottom) ranges.set(last,Range.parse(
                        SheetData.ref(prior.top,prior.left)+":"+SheetData.ref(range.bottom,range.right)));
                    return;
                }
            }
            check(ranges.size()<1024,"Too many separate dropdown ranges, use a rectangle");
            ranges.add(range);
        }
    }

    final Map<Dropdown.Source,Name> names=new LinkedHashMap<>();
    private static final Dropdown.Source BLANK=new Dropdown.Source();
    private int nextRow, column;

    Rule register(Dropdown d, boolean binary) {
        if (!binary && !d.shared && d.source.inline!=null) return new Rule(d,null);
        Rule rule=new Rule(d,registerName(d.source));
        if (d.condition!=null) rule.blank=registerName(BLANK);
        return rule;
    }

    private Name registerName(Dropdown.Source key) {
        return names.computeIfAbsent(key, source -> {
            Range range;
            if (source.items==null) range=Range.parse(source.address);
            else {
                int count=source.items.size();
                if (nextRow+count>MAX_ROWS) { column++; nextRow=0; }
                check(column<MAX_COLUMNS,"Too many dropdown sources");
                range=Range.parse(SheetData.ref(nextRow,column)+":"+SheetData.ref(nextRow+count-1,column));
                nextRow+=count;
            }
            return new Name(names.size()+1,range);
        });
    }

    void finish(WorkbookWriter book) {
        if (names.isEmpty()) return;
        List<List<List<String>>> columns=new ArrayList<>();
        int rows=0;
        for (Map.Entry<Dropdown.Source,Name> entry:names.entrySet()) {
            Dropdown.Source source=entry.getKey();
            Name name=entry.getValue();
            if (source.items==null) {
                name.sheetIndex=book.sheetIndex(source.sheet);
                check(name.sheetIndex>=0,"Missing dropdown source sheet: "+source.sheet);
            } else {
                name.sheetIndex=book.names.size();
                if (columns.size()==name.range.left) columns.add(new ArrayList<>());
                columns.get(name.range.left).add(source.items);
                rows=Math.max(rows,name.range.bottom+1);
            }
        }
        if (columns.isEmpty()) return;
        String helper="_sw_lists";
        for (int i=2;book.sheetIndex(helper)>=0;i++) helper="_sw_lists_"+i;
        Sheet sheet=book.sheet(helper).veryHidden();
        // Keep the immutable source lists in place, even when packing many lists into a column.
        int[] listIndex=new int[columns.size()], offset=new int[columns.size()];
        sheet.usedRange("A1:"+SheetData.ref(rows-1,columns.size()-1));
        for (int row=0;row<rows;row++) {
            for (int col=0;col<columns.size();col++) {
                if (listIndex[col]>=columns.get(col).size()) continue;
                List<String> values=columns.get(col).get(listIndex[col]);
                sheet.cell(row,col,values.get(offset[col]++),Collections.emptyMap(),1,1);
                if (offset[col]==values.size()) {
                    listIndex[col]++;
                    offset[col]=0;
                }
            }
        }
        sheet.finish();
    }
}
