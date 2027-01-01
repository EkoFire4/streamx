package app.mediaforge.tv;

import android.content.Context;
import androidx.test.platform.app.InstrumentationRegistry;
import java.util.*;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class TraktProgressTest {
    @Test public void importFiltersAndScales()throws Exception{
        String episode="{progress:25,show:{ids:{imdb:tt1234567},runtime:60},episode:{season:2,number:5,runtime:40}}";
        JSONArray rows=TraktProgress.parse("["+episode+","+episode+",{progress:99,movie:{ids:{imdb:tt1234568},runtime:100}},"
            +"{progress:50,movie:{ids:{imdb:tt1234569},runtime:100}},{progress:20,movie:{ids:{imdb:tt1234570}}}]");
        assertEquals(2,rows.length());
        JSONObject first=rows.getJSONObject(0);
        assertEquals("tt1234567:2:5",first.getString("key"));
        assertEquals(600000,first.getLong("position"));
        assertEquals(750000,TraktProgress.position(TraktProgress.percent(first),3000000));
        assertEquals(3000000,rows.getJSONObject(1).getLong("position"));
        assertFalse(TraktProgress.valid(Double.NaN));
    }
    @Test public void explicitPausePayloads()throws Exception{
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String old=Profiles.active;
        Profiles.active=UUID.randomUUID().toString();
        List<String> calls=new ArrayList<>();
        Trakt api=new Trakt(c,(path,data,client,token)->{
            if(path.equals("oauth/device/token"))return "{access_token:'fixture',refresh_token:'fixture',expires_in:3600}";
            calls.add(path);
            if(path.equals("shows/tt1234567/seasons/1/episodes/2"))return "{season:1,number:2,ids:{trakt:42}}";
            assertEquals("scrobble/pause",path);
            assertEquals(2,data.length());
            assertEquals(25,data.getDouble("progress"),0);
            if(data.has("episode"))assertEquals(42,data.getJSONObject("episode").getJSONObject("ids").getInt("trakt"));
            else assertEquals("tt1234568",data.getJSONObject("movie").getJSONObject("ids").getString("imdb"));
            return "{action:pause}";
        });
        try{
            api.finish("client","fixture","test");
            TraktProgress.send(api,"tt1234567:1:2",25);
            TraktProgress.send(api,"tt1234568",25);
            try{TraktProgress.send(api,"offline-123",25);fail();}catch(Api.Failure expected){}
            assertEquals(3,calls.size());
        }finally{Profiles.active=old;api.forget();}
    }
}
