package app.mediaforge.tv;

import java.util.*;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class VideoSupportTest {
    @Test public void localInventory(){
        assertFalse(VideoSupport.report().isEmpty());
    }
    @Test public void missingDecodersRemainFallbacks()throws Exception{
        JSONArray rows=new JSONArray();
        for(String name:new String[]{"Film_AV1_1080p","x264","Unknown","Movie.H.265","AV10","VP9","Dolby.Vision"})
            rows.put(new JSONObject().put("file",name));
        assertSame(rows,VideoSupport.prioritize(rows,Collections.emptySet()));
        JSONArray ranked=VideoSupport.prioritize(rows,new HashSet<>(Arrays.asList("video/avc","video/hevc")));
        assertEquals(rows.length(),ranked.length());
        int[] expected={1,2,3,4,0,5,6};
        for(int i=0;i<expected.length;i++)assertSame(rows.get(expected[i]),ranked.get(i));
    }
}
