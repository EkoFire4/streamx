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
    @Test public void xtreamEncodesCredentialsAndSkipsVod()throws Exception{
        String url=LiveList.xtream("https://example.org:8443/","user+a","p&=?");
        assertEquals("https://example.org:8443/get.php?username=user%2Ba&password=p%26%3D%3F&type=m3u_plus&output=m3u8",url);
        for(String bad:new String[]{"http://example.org","https://x@y.org","https://example.org?x"})
            assertThrows(IllegalArgumentException.class,()->LiveList.xtream(bad,"user","pass"));
        String body="#EXTM3U\n#EXTINF:-1,Movie\n/movie/a.mp4\n#EXTINF:-1,News\n/live/a.m3u8";
        assertEquals("News",LiveList.parse(body.getBytes(),url).get(0).name);
    }
    @Test public void guideUsesOnlyXtreamCredentials()throws Exception{
        assertEquals("https://example.org/sub/xmltv.php?username=a&password=x%26y",
            XmlGuide.automatic(LiveList.xtream("https://example.org/sub","a","x&y")));
        assertNull(XmlGuide.automatic("https://example.org/feed.m3u"));
        assertNull(XmlGuide.automatic("http://example.org/get.php?username=a&password=x"));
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
    @Test public void fallbackNames(){
        String body="#EXTM3U\n#EXTINF:-1 tvg-name=\"News, UK\", \n/live\n#EXTINF:-1 tvg-name=\"Ignore\",Sports\n/play";
        var channels=LiveList.parse(body.getBytes(),BASE);
        assertEquals("News, UK",channels.get(0).name);
        assertEquals("Sports",channels.get(1).name);
    }
    @Test public void safeImportErrors(){
        String body="#EXTM3U\n#EXTINF:-1,News\nhttp://example.org/private";
        Exception e=assertThrows(LiveList.InvalidPlaylist.class,()->LiveList.parse(body.getBytes(),BASE));
        assertTrue(LiveList.problem(e).contains("HTTP streams"));
        assertFalse(LiveList.problem(e).contains("private"));
        assertFalse(LiveList.problem(new java.net.UnknownHostException("private")).contains("private"));
        assertFalse(LiveList.problem(new IllegalArgumentException("private")).contains("private"));
    }
    private byte[] compressed(int rows)throws Exception{
        var out=new java.io.ByteArrayOutputStream();
        try(var gz=new java.util.zip.GZIPOutputStream(out)){
            gz.write("#EXTM3U\r\n".getBytes());
            byte[] comment=("#"+"x".repeat(1022)+"\n").getBytes();
            for(int i=0;i<rows;i++)gz.write(comment);
            gz.write("#EXTINF:-1,News\r/live".getBytes());
        }
        return out.toByteArray();
    }
    @Test public void largeCompressedExport()throws Exception{
        byte[] data=compressed(9000);
        assertEquals("https://example.org/live",LiveList.parse(data,BASE).get(0).url);
        data[data.length-1]^=1;
        assertThrows(IllegalArgumentException.class,()->LiveList.parse(data,BASE));
    }
    @Test public void rejectExpansionAndLongLines()throws Exception{
        assertThrows(LiveList.InvalidPlaylist.class,()->LiveList.parse(compressed(32768),BASE));
        assertThrows(LiveList.InvalidPlaylist.class,()->LiveList.parse(("#EXTM3U\n"+"x".repeat(65537)).getBytes(),BASE));
    }
    @Test public void automaticGuideDiscovery(){
        String body="#EXTM3U x-tvg-url=\"../epg.xml.gz\"\n#EXTINF:-1,News\n/live";
        assertEquals("https://example.org/epg.xml.gz",LiveList.parse(body.getBytes(),BASE).get(0).playlistGuide);
        assertEquals("https://external.org/feed",LiveList.guideLink("#EXTM3U URL-TVG='https://external.org/feed'",BASE));
        assertNull(LiveList.guideLink("#EXTM3U tvg-url=http://insecure.org/x",BASE));
        assertTrue(LiveList.sameProvider(BASE,"https://example.org:443/epg"));
        assertFalse(LiveList.sameProvider(BASE,"https://external.org/epg"));
        assertFalse(LiveList.sameProvider(BASE,"https://example.org:8443/epg"));
    }
    @Test public void compatibilityOnlyForChannelLinks()throws Exception{
        String body="#EXTM3U\n#EXTINF:-1,Test\nhttp://example.org/a.ts\n#EXTINF:-1,Skip\nfile:///tmp/skip";
        assertThrows(IllegalArgumentException.class,()->LiveList.parse(body.getBytes(),BASE));
        var rows=LiveList.read(new java.io.ByteArrayInputStream(body.getBytes()),BASE,true);
        assertEquals(1,rows.size());
        assertEquals("http://example.org/a.ts",rows.get(0).url);
        assertThrows(IllegalArgumentException.class,()->LiveList.read(new java.io.ByteArrayInputStream(body.getBytes()),"http://example.org/list",true));
        assertFalse(LiveList.playable("http://example.org@other.org/file",true));
    }
}
