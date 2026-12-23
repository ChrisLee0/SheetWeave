package io.github.chrislee0.sheetweave;

import java.util.*;
import static io.github.chrislee0.sheetweave.SheetWeaveException.check;
import static io.github.chrislee0.sheetweave.TableLayout.*;

/** Workbook-local names. Each sheet can reference a name before its source is written. */
final class DropdownLists {
    static final class Name {
        final int index;
        final String name;
        final WorkbookWriter.Range range;
        int sheetIndex;
        Name(int index, WorkbookWriter.Range range) {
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
        final List<WorkbookWriter.Range> ranges=new ArrayList<>();
        Rule(Dropdown d, Name name) { this.dropdown=d; this.name=name; }

        void add(WorkbookWriter.Range range) {
            if (!ranges.isEmpty()) {
                int last=ranges.size()-1;
                WorkbookWriter.Range prior=ranges.get(last);
                if (range.left==prior.left && range.right==prior.right && range.top>=prior.top
                        && range.top<=prior.bottom+1) {
                    if (range.bottom>prior.bottom) ranges.set(last,WorkbookWriter.Range.parse(
                        SheetData.ref(prior.top,prior.left)+":"+SheetData.ref(range.bottom,range.right)));
                    return;
                }
            }
            check(ranges.size()<1024,"Too many separate dropdown ranges, use a rectangle");
            ranges.add(range);
        }
    }

    final Map<Dropdown.Source,Name> names=new LinkedHashMap<>();
    private int nextRow, column;
    int hidden=-1;

    Rule register(Dropdown d, boolean binary) {
        if (!binary && !d.shared && d.source.inline!=null) return new Rule(d,null);
        Name name=names.computeIfAbsent(d.source, source -> {
            WorkbookWriter.Range range;
            if (source.items==null) range=WorkbookWriter.Range.parse(source.address);
            else {
                int count=source.items.size();
                if (nextRow+count>MAX_ROWS) { column++; nextRow=0; }
                check(column<MAX_COLUMNS,"Too many dropdown sources");
                range=WorkbookWriter.Range.parse(SheetData.ref(nextRow,column)+":"+SheetData.ref(nextRow+count-1,column));
                nextRow+=count;
            }
            return new Name(names.size()+1,range);
        });
        return new Rule(d,name);
    }

    void finish(WorkbookWriter book) {
        if (names.isEmpty()) return;
        List<List<List<String>>> columns=new ArrayList<>();
        int rows=0;
        for (Map.Entry<Dropdown.Source,Name> entry:names.entrySet()) {
            Dropdown.Source source=entry.getKey();
            Name name=entry.getValue();
            if (source.items==null) {
                int i=0;
                while (i<book.names.size() && !book.names.get(i).equalsIgnoreCase(source.sheet)) i++;
                check(i<book.names.size(),"Missing dropdown source sheet: "+source.sheet);
                name.sheetIndex=i;
            } else {
                name.sheetIndex=book.names.size();
                if (columns.size()==name.range.left) columns.add(new ArrayList<>());
                columns.get(name.range.left).add(source.items);
                rows=Math.max(rows,name.range.bottom+1);
            }
        }
        if (columns.isEmpty()) return;
        Set<String> taken=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        taken.addAll(book.names);
        String helper="_sw_lists";
        for (int i=2;taken.contains(helper);i++) helper="_sw_lists_"+i;
        hidden=book.names.size();
        WorkbookWriter.Sheet sheet=book.sheet(helper);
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
    }
}
