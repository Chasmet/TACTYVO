package com.sync30.tactyvo;

import org.junit.Test;
import static org.junit.Assert.*;

public class MatchEventPolicyTest {
    @Test public void videoTagUsesVideoTimestampEvenWithoutKickoff(){
        assertEquals(41000,MatchEventPolicy.matchTime(true,41000,-1,0));
    }
    @Test public void calibratedTagUsesKickoffOffset(){
        assertEquals(31000,MatchEventPolicy.matchTime(true,41000,10000,0));
    }
    @Test public void liveTagUsesClock(){
        assertEquals(54000,MatchEventPolicy.matchTime(false,-1,-1,54000));
    }
    @Test public void duplicateTapWithinQuarterSecond(){assertTrue(MatchEventPolicy.sameMoment(16000,16100));assertFalse(MatchEventPolicy.sameMoment(16000,16600));assertFalse(MatchEventPolicy.sameMoment(-1,0));}
    @Test public void exportAllIncludesTeamAndPlayers(){
        assertTrue(MatchEventPolicy.includes(MatchEventPolicy.ALL,MatchEventPolicy.TEAM));
        assertTrue(MatchEventPolicy.includes(MatchEventPolicy.ALL,"player-1"));
        assertFalse(MatchEventPolicy.includes("player-1",MatchEventPolicy.TEAM));
    }
}

