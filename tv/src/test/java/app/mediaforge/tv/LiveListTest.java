package app.mediaforge.tv;

import org.junit.Test;
import static org.junit.Assert.*;
import java.nio.charset.StandardCharsets;

public class LiveListTest {
    private static final String BASE="https://example.org/list/index.m3u";
    @Test public void namesGroupsAndRelativeLinks(){
        String body="\ufeff#EXTM3U\r\n#EXTINF:-1 group-title=\"US, UK\",News, live\n#comment\nfeed.m3u8\n"+
            "#EXTINF:-1,Duplicate\nfeed.m3u8\n#EXTINF:-1,Skip\nhttp://example.org/insecure\n"+
            "#EXTINF:0,Local\nfile:///etc/passwd\n#EXTINF:-1,Next\nhttps://example.org/b";
        var rows=LiveList.parse(body.getBytes(StandardCharsets.UTF_8),BASE);
        assertEquals(2,rows.size());
        assertEquals("US, UK",rows.get(0).group);
        assertEquals("News, live",rows.get(0).name);
        assertEquals("https://example.org/list/feed.m3u8",rows.get(0).url);
        assertEquals("",rows.get(1).group);
    }
    @Test public void hlsIsOneChannel(){
        for(String tag:new String[]{"#EXT-X-TARGETDURATION:6","#EXT-X-STREAM-INF:BANDWIDTH=500000"})
            assertEquals(BASE,LiveList.parse(("#EXTM3U\n"+tag+"\npart.ts").getBytes(),BASE).get(0).url);
    }
    @Test public void rejectUnsafeOrEmpty(){
        assertFalse(LiveList.secure("https://user@example.org/list"));
        assertFalse(LiveList.secure("https://example.org/list#token"));
        for(String body:new String[]{"html","#EXTM3U","#EXTM3U\n#EXTINF:-1,Bad\ncontent://app/file"})
            assertThrows(IllegalArgumentException.class,()->LiveList.parse(body.getBytes(),BASE));
    }
}
