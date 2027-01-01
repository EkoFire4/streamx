package app.mediaforge.tv;

import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class ProvidersTest {
    private JSONObject item(String provider,String url,long bytes)throws Exception{
        return new JSONObject().put("name","MediaForge · "+provider).put("title","1080p H264")
            .put("url",url).put("behaviorHints",new JSONObject().put("videoSize",bytes));
    }
    @Test public void debridTypesAndDownloadBoundary()throws Exception{
        String ticket=Rules.BASE+"/play/"+new String(new char[64]).replace((char)0,'a');
        JSONArray input=new JSONArray().put(item("TorBox cached",ticket,1000))
            .put(item("Real-Debrid library",ticket+"b",1000))
            .put(item("EasyDebrid cache",ticket+"c",1000));
        for(String provider:new String[]{"AllDebrid","Premiumize","Debrid-Link"})
            input.put(item(provider,"https://example.org/"+provider,1000));
        input.put(item("TorBox","http://example.org/file",1000));
        input.put(item("Unknown","https://example.org/unknown",1000));
        input.put(item("Real-Debrid","https://user@example.org/file",1000));
        input.put(item("Premiumize","https://example.org/header",1000).put("behaviorHints",new JSONObject().put("proxyHeaders",new JSONObject())));
        JSONArray rows=Api.streams(input,"tt2285752");
        assertEquals(6,rows.length());
        for(int i=0;i<rows.length();i++)assertEquals(i==0,Providers.downloadable(rows.getJSONObject(i)));
        assertEquals("Real-Debrid",rows.getJSONObject(1).getString("provider"));
    }
    @Test public void backupDiversityAndHealth()throws Exception{
        Providers.clear();
        try{
            JSONArray input=new JSONArray().put(item("TorBox","https://example.org/a",100))
                .put(item("TorBox","https://example.org/b",200))
                .put(item("Real-Debrid","https://example.org/c",300))
                .put(item("EasyDebrid","https://example.org/d",400))
                .put(item("AllDebrid","https://example.org/e",2000000000L))
                .put(item("Premiumize","https://example.org/b",200));
            JSONArray rows=Api.streams(input,"tt2285752");
            SourcePolicy policy=new SourcePolicy("1080p","1 GB");
            JSONArray choices=Providers.choose(rows,policy,"Automatic",true);
            assertEquals(4,choices.length());
            assertEquals("Real-Debrid",choices.getJSONObject(1).getString("provider"));
            assertEquals("EasyDebrid",Providers.choose(rows,policy,"EasyDebrid",true).getJSONObject(0).getString("provider"));
            Providers.playback("EasyDebrid",false);
            assertEquals("EasyDebrid",Providers.choose(rows,policy,"EasyDebrid",true).getJSONObject(3).getString("provider"));
            Providers.playback("EasyDebrid",true);
            assertFalse(Providers.degraded("EasyDebrid"));
        }finally{Providers.clear();}
    }
    @Test public void fallbackRetainsOnlySafeLastFailure(){
        Providers.clear();
        try{
            String name="Add-on 1";
            Providers.failed(name,new androidx.media3.common.PlaybackException("secret link",new Exception("secret token"),
                androidx.media3.common.PlaybackException.ERROR_CODE_DECODING_FAILED));
            Providers.playback(name,true);
            assertFalse(Providers.degraded(name));
            assertTrue(Providers.lastFailure(name).contains("Decoder"));
            assertFalse(Providers.lastFailure(name).contains("secret"));
            Providers.failed(name,null);
            assertTrue(Providers.lastFailure(name).contains("stalled"));
            assertNull(Providers.lastFailure("Add-on 2"));
            Providers.clear();
            assertNull(Providers.lastFailure(name));
        }finally{Providers.clear();}
    }
}
