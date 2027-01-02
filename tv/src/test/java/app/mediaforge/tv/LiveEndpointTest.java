package app.mediaforge.tv;

import org.junit.Test;
import static org.junit.Assert.*;

public class LiveEndpointTest {
    @org.junit.Test public void backupNeedsSameStationAndDistinctFeed(){
        var a=new LiveList.Channel("Sports","A","https://a.test/1");
        var b=new LiveList.Channel("Sports","A","https://b.test/1");
        var rows=java.util.Arrays.asList(a,b);
        org.junit.Assert.assertNull(LiveEndpoint.backup(a,rows));
        a.guideId="sports1";b.guideId="sports2";
        org.junit.Assert.assertNull(LiveEndpoint.backup(a,rows));
        b.guideId=a.guideId;
        org.junit.Assert.assertEquals(b.url,LiveEndpoint.backup(a,rows));
    }
    @Test public void keepsRawAddress(){
        String stem="https://example.org:8443/live/a%2Bb/x%2Fy/012";
        String query="?sig=a%2Fb&next=foo.m3u8";
        assertEquals(stem+".ts"+query,LiveEndpoint.variant(stem+".m3u8"+query,false));
        assertEquals(stem+".m3u8"+query,LiveEndpoint.variant(stem+".ts"+query,true));
        assertEquals("https://example.org/a/b/12.ts",LiveEndpoint.variant("https://example.org/a/b/12",false));
    }
    @Test public void ignoresUnrelatedPaths(){
        for(String path:new String[]{"/movie/a/b/12.m3u8","/series/a/b/12.ts","/live/a/b/master.m3u8","/stream.m3u8","/live/a/b/1.mp4"}){
            String url="https://example.org"+path;
            assertEquals(url,LiveEndpoint.variant(url,false));
            assertEquals(url,LiveEndpoint.variant(url,true));
        }
    }
}
