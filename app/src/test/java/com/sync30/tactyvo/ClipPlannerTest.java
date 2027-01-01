package com.sync30.tactyvo;
import org.junit.Test;
import java.util.Arrays;
import java.util.List;
import static org.junit.Assert.*;
public class ClipPlannerTest {
 @Test public void exactWindow(){List<ClipPlanner.Range> r=ClipPlanner.plan(Arrays.asList(20000L),10000,5000,90000);assertEquals(10000,r.get(0).start);assertEquals(25000,r.get(0).end);}
 @Test public void beginningAndEnd(){List<ClipPlanner.Range> r=ClipPlanner.plan(Arrays.asList(2000L,89000L),10000,5000,90000);assertEquals(0,r.get(0).start);assertEquals(90000,r.get(1).end);}
 @Test public void overlappingClipsMerged(){List<ClipPlanner.Range> r=ClipPlanner.plan(Arrays.asList(30000L,20000L),10000,5000,90000);assertEquals(1,r.size());assertEquals(10000,r.get(0).start);assertEquals(35000,r.get(0).end);}
 @Test public void skipUnsyncedAndOutOfBounds(){assertTrue(ClipPlanner.plan(Arrays.asList(-1L,100000L),10000,5000,90000).isEmpty());}
 @Test public void halftime(){assertEquals(2730000,ClipPlanner.videoTime(30000,2700000));assertEquals(-1,ClipPlanner.videoTime(30000,-1));}
}
