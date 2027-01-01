package com.sync30.tactyvo;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;

final class ClipTime {
    private ClipTime(){}
    /** Plain seconds, MM:SS or HH:MM:SS with optional millisecond precision. */
    static long parse(String input){
        String value=input.trim().replace(',','.');
        if(value.isEmpty()||!value.matches("[0-9]+(?::[0-9]+){0,2}(?:\\.[0-9]{1,3})?"))throw new IllegalArgumentException("Invalid time");
        String[] parts=value.split(":");BigDecimal seconds=BigDecimal.ZERO;
        for(int i=0;i<parts.length;i++){
            BigDecimal n=new BigDecimal(parts[i]);
            if(i>0&&n.compareTo(BigDecimal.valueOf(60))>=0)throw new IllegalArgumentException("Invalid component");
            seconds=seconds.multiply(BigDecimal.valueOf(60)).add(n);
        }
        try{return seconds.multiply(BigDecimal.valueOf(1000)).setScale(0,RoundingMode.UNNECESSARY).longValueExact();}
        catch(ArithmeticException e){throw new IllegalArgumentException("Invalid time",e);}
    }
    static String display(long ms){
        ms=Math.max(0,ms);long sec=ms/1000, fraction=ms%1000;
        String t=String.format(Locale.ROOT,"%02d:%02d",sec/60,sec%60);
        return fraction==0?t:t+String.format(Locale.ROOT,".%03d",fraction).replaceFirst("0+$","");
    }
    static boolean valid(long start,long end,long duration){return duration>0&&start>=0&&end>start&&end<=duration;}
    static ClipPlanner.Range around(long position,long before,long after,long duration){
        if(duration<=0)throw new IllegalArgumentException("Invalid duration");
        long p=Math.max(0,Math.min(position,duration-1));long a=Math.max(0,p-Math.max(0,before)),b=Math.min(duration,p+Math.max(1,after));
        return new ClipPlanner.Range(a,b);
    }
}
