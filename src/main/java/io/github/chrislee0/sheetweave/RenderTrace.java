package io.github.chrislee0.sheetweave;

import java.util.*;
import java.util.function.Consumer;

/** Per-job trace. Bounds live only while a named cursor is active. */
final class RenderTrace {
    final Consumer<Diagnostic> sink;
    final Set<Map<String,String>> used = Collections.newSetFromMap(new IdentityHashMap<>());
    private Throwable last;

    RenderTrace(Consumer<Diagnostic> sink) { this.sink=sink; }

    void failure(RuntimeException error, Diagnostic event) {
        if (last == error) return;
        last = error;
        try { sink.accept(event); }
        catch (RuntimeException observer) {
            if (error != observer) error.addSuppressed(observer);
        }
    }

    static final class Bounds {
        final Bounds parent;
        int left=Integer.MAX_VALUE, top=Integer.MAX_VALUE, right=-1, bottom=-1;
        Bounds(Bounds parent) { this.parent=parent; }

        void include(int row,int column,int rows,int columns) {
            left=Math.min(left,column);
            top=Math.min(top,row);
            right=Math.max(right,column+columns-1);
            bottom=Math.max(bottom,row+rows-1);
            if (parent!=null) parent.include(row,column,rows,columns);
        }

        String range() {
            if (right < 0) return null;
            String start=SheetData.ref(top,left);
            return top==bottom && left==right ? start : start+":"+SheetData.ref(bottom,right);
        }
    }
}
