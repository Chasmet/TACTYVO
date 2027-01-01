package com.sync30.tactyvo;
import java.io.*;
import java.util.Random;
import org.junit.Test;
import static org.junit.Assert.*;
public class VideoExportStorageTest{
    @Test public void copiesCompleteOutputByteForByte()throws Exception{
        byte[] source=new byte[393217];new Random(27).nextBytes(source);ByteArrayOutputStream out=new ByteArrayOutputStream();
        VideoExportStorage.copyVerified(new ByteArrayInputStream(source),out,source.length);assertArrayEquals(source,out.toByteArray());
    }
    @Test(expected=IOException.class) public void rejectsTruncatedOutput()throws Exception{
        VideoExportStorage.copyVerified(new ByteArrayInputStream(new byte[8]),new ByteArrayOutputStream(),10);
    }
    @Test(expected=IOException.class) public void rejectsEmptyOutput()throws Exception{
        VideoExportStorage.copyVerified(new ByteArrayInputStream(new byte[0]),new ByteArrayOutputStream(),0);
    }
    @Test public void exactFourSecondSelection(){
        long start=ClipTime.parse("00:17"),end=ClipTime.parse("00:21");
        assertTrue(ClipTime.valid(start,end,56000));assertEquals(4000,end-start);
    }
}
