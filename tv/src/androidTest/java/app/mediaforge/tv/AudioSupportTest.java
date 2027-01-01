package app.mediaforge.tv;

import java.util.*;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class AudioSupportTest {
    @Test public void distinguishSurroundCodecs(){
        Set<String> types=new HashSet<>(Arrays.asList("audio/ac3","audio/mp4a-latm","audio/vnd.dts"));
        for(String label:new String[]{"E-AC-3","DDP5.1","DD+","TrueHD.7.1","DTS-HD MA","EAC3"})
            assertTrue(label,AudioSupport.missing(label,types));
        for(String label:new String[]{"AAC2.0","AC-3","DD5.1","TrueHD + AAC","Atmos","DTS","unknown"})
            assertFalse(label,AudioSupport.missing(label,types));
        assertFalse(AudioSupport.report().isEmpty());
    }
    @Test public void preserveEnglishAndBackups()throws Exception{
        JSONArray rows=new JSONArray();
        for(String label:new String[]{"English audio DTS","English audio AAC","AAC","TrueHD"})
            rows.put(new JSONObject().put("label",label));
        assertSame(rows,AudioSupport.prioritize(rows,Collections.emptySet(),true));
        Set<String> types=Collections.singleton("audio/mp4a-latm");
        JSONArray result=AudioSupport.prioritize(rows,types,true);
        assertEquals(4,result.length());
        int[] expected={1,0,2,3};
        for(int i=0;i<4;i++)assertSame(rows.get(expected[i]),result.get(i));
        assertSame(rows.get(2),AudioSupport.prioritize(rows,types,false).get(1));
    }
}
