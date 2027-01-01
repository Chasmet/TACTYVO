package com.sync30.tactyvo;

/** No roster is required to record a match; video time remains useful without calibration. */
final class MatchEventPolicy {
    static final String TEAM="__team__",ALL="__all__";
    static long matchTime(boolean video,long position,long kickoff,long elapsed){
        return video?Math.max(0,kickoff>=0?position-kickoff:position):Math.max(0,elapsed);
    }
    static boolean sameMoment(long first,long second){return first>=0&&second>=0&&Math.abs(first-second)<=250L;}
    static boolean includes(String filter,String assignee){
        return ALL.equals(filter)||filter.equals(assignee);
    }
}

