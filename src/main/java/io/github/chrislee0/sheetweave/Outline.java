package io.github.chrislee0.sheetweave;

import java.util.*;
import static io.github.chrislee0.sheetweave.SheetWeaveException.check;

/** Sparse one-based outline changes. No per-row array, even for a million rows. */
final class Outline {
    private static final class Change {
        int depth,hidden;
        boolean marker;
        String attrs;
    }
    private final TreeMap<Integer,Change> changes=new TreeMap<>();
    int maxLevel;
    private int next;
    private String attrs="";

    void add(int first,int last,boolean collapsed,int max) {
        check(first>=1 && first<=last && last<=max && (!collapsed || last<max),
            "Invalid outline range or no space for collapse marker");
        Change begin=changes.computeIfAbsent(first,k -> new Change());
        Change end=changes.computeIfAbsent(last+1,k -> new Change());
        begin.depth++;
        end.depth--;
        if (collapsed) {
            begin.hidden++;
            end.hidden--;
            end.marker=true;
            changes.computeIfAbsent(last+2,k -> new Change());
        }
    }

    void prepare() {
        int level=0, hidden=0;
        for (Change c:changes.values()) {
            level+=c.depth;
            hidden+=c.hidden;
            check(level<=7,"At most seven nested outline levels");
            maxLevel=Math.max(maxLevel,level);
            c.attrs=(level==0 ? "" : " outlineLevel='"+level+"'")
                +(hidden>0 ? " hidden='1'" : "")+(c.marker ? " collapsed='1'" : "");
        }
        next=changes.firstKey();
    }

    String at(int position) {
        if (position>=next) {
            attrs=changes.floorEntry(position).getValue().attrs;
            Integer following=changes.higherKey(position);
            next=following==null ? Integer.MAX_VALUE : following;
        }
        return attrs;
    }
}
