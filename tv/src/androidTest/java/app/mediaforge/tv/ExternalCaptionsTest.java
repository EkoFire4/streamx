package app.mediaforge.tv;

import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
import java.io.*;
import java.util.*;

public class ExternalCaptionsTest {
    @Test public void decodeBothFormatsAndSeek()throws Exception{
        String srt="1\n00:00:01,000 --> 00:00:02,000\nFirst\n\n2\n00:00:03,000 --> 00:00:04,000\nSecond\n\n";
        for(String text:new String[]{srt,"WEBVTT\n\n"+srt.replace(',','.')}){
            var track=ExternalCaptions.parse(new ByteArrayInputStream(text.getBytes("UTF-8")));
            assertEquals("Second",track.getCues(3500000L).get(0).text.toString());
            assertTrue(track.getCues(2500000L).isEmpty());
            assertEquals("First",track.getCues(1500000L).get(0).text.toString());
        }
    }
    @Test public void secureLanguageChoices()throws Exception{
        String url="https://subs5.strem.io/en/download/sub/1";
        assertTrue(ExternalCaptions.allowed(url));
        assertFalse(ExternalCaptions.allowed(url.replace("https","http")));
        assertFalse(ExternalCaptions.allowed(url.replace("strem.io","strem.io.example.org")));
        JSONArray data=new JSONArray();
        for(String lang:new String[]{"eng","fre","fre"})
            data.put(new JSONObject().put("lang",lang).put("url",url+lang));
        List<JSONObject> choices=ExternalCaptions.options(data,"fr");
        assertEquals(2,choices.size());
        assertEquals("fre",choices.get(0).getString("lang"));
    }
    @Test public void rejectInvalid()throws Exception{
        for(byte[] bytes:new byte[][]{new byte[0],new byte[2097153]}){
            try{ExternalCaptions.parse(new ByteArrayInputStream(bytes));fail("Accepted invalid subtitles");}
            catch(IOException expected){}
        }
    }
}
