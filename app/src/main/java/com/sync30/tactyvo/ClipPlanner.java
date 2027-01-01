package com.sync30.tactyvo;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class ClipPlanner {
    private ClipPlanner() {}
    public static final class Range {
        public final long start, end;
        public Range(long start,long end){this.start=start;this.end=end;}
    }
    public static List<Range> plan(List<Long> moments, long before, long after, long duration){
        return planSelections(new ArrayList<>(),moments,before,after,duration);
    }
    /** Explicit intervals are used unchanged; only legacy timestamp markers use padding. */
    public static List<Range> planSelections(List<Range> selections,List<Long> moments,long before,long after,long duration){
        if(before<0||after<0||duration<=0) throw new IllegalArgumentException("Invalid time");
        List<Range> raw=new ArrayList<>();
        for(Range range:selections){
            long a=Math.max(0,range.start),b=Math.min(range.end,duration);
            if(a<b)raw.add(new Range(a,b));
        }
        for(long t:moments){
            if(t<0||t>=duration) continue;
            long a=Math.max(0,t-before),b=Math.min(duration,t+after);
            if(a<b)raw.add(new Range(a,b));
        }
        raw.sort(Comparator.comparingLong(r->r.start));
        List<Range> merged=new ArrayList<>();
        for(Range next:raw){
            if(!merged.isEmpty()&&next.start<=merged.get(merged.size()-1).end){
                Range prev=merged.remove(merged.size()-1);
                merged.add(new Range(prev.start,Math.max(prev.end,next.end)));
            } else merged.add(next);
        }
        return merged;
    }
    public static long videoTime(long eventMs,long kickoffMs){return kickoffMs<0?-1:kickoffMs+eventMs;}
}
