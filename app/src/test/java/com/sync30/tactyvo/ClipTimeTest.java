package com.sync30.tactyvo;
import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import static org.junit.Assert.*;
public class ClipTimeTest {
    @Test public void exactTenToTwentyIn56Seconds(){
        long a=ClipTime.parse("00:10"),b=ClipTime.parse("00:20");assertTrue(ClipTime.valid(a,b,56000));
        List<ClipPlanner.Range> out=ClipPlanner.planSelections(Arrays.asList(new ClipPlanner.Range(a,b)),Collections.emptyList(),10000,5000,56000);
        assertEquals(1,out.size());assertEquals(10000,out.get(0).start);assertEquals(20000,out.get(0).end);
    }
    @Test public void mixedManualAndAutomatic(){
        List<ClipPlanner.Range> out=ClipPlanner.planSelections(Arrays.asList(new ClipPlanner.Range(10000,20000)),Arrays.asList(45000L),10000,5000,56000);
        assertEquals(2,out.size());assertEquals(10000,out.get(0).start);assertEquals(20000,out.get(0).end);assertEquals(35000,out.get(1).start);assertEquals(50000,out.get(1).end);
    }
    @Test public void timeFormats(){assertEquals(10500,ClipTime.parse("00:10.500"));assertEquals(10500,ClipTime.parse("10,5"));assertEquals(4830000,ClipTime.parse("1:20:30"));assertEquals("00:10.5",ClipTime.display(10500));assertEquals("80:30",ClipTime.display(4830000));}
    @Test public void invalidIntervals(){assertFalse(ClipTime.valid(20000,10000,56000));assertFalse(ClipTime.valid(10000,56001,56000));assertFalse(ClipTime.valid(10000,10000,56000));}
    @Test(expected=IllegalArgumentException.class) public void rejectsUnparseable(){ClipTime.parse("00:65");}
    @Test public void shortVideo(){ClipPlanner.Range r=ClipTime.around(10,10000,5000,300);assertEquals(0,r.start);assertEquals(300,r.end);}
}
