package app.mediaforge.tv;

import android.content.Context;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.core.app.ActivityScenario;
import org.json.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class TraktTest {
    @Test public void isolatedDeviceFlowAndRotation()throws Exception{
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String before=Profiles.active;
        Profiles.active=UUID.randomUUID().toString();
        List<String> calls=new ArrayList<>();
        Trakt api=new Trakt(c,(path,data,client,token)->{
            calls.add(path);
            assertEquals("client",client);
            if(path.equals("oauth/device/code"))return "{device_code:'one-time'}";
            if(path.equals("oauth/device/token")){
                assertEquals("one-time",data.getString("code"));
                return "{access_token:'old',refresh_token:'fixture-refresh',expires_in:1}";
            }
            if(path.equals("oauth/token")){
                assertEquals("fixture-refresh",data.getString("refresh_token"));
                return "{access_token:'rotated',refresh_token:'next',expires_in:3600}";
            }
            assertEquals("rotated",token);
            return "[]";
        });
        try{
            api.finish("client","fixture-private",api.start("client").getString("device_code"));
            assertTrue(api.linked());
            assertFalse(c.getSharedPreferences("secure",0).getString(api.slot,"").contains("fixture-private"));
            api.call("sync/watchlist/movies",null);
            api.call("sync/watchlist/shows",null);
            assertEquals(1,Collections.frequency(calls,"oauth/token"));
            Profiles.active=UUID.randomUUID().toString();
            assertFalse(new Trakt(c).linked());
        }finally{Profiles.active=before;api.forget();}
        assertFalse(api.linked());
    }
    @Test public void episodeHistoryAndWatchlist()throws Exception{
        JSONObject data=Trakt.payload("tt1234567:2:5",true,1700000000000L);
        JSONObject season=data.getJSONArray("shows").getJSONObject(0).getJSONArray("seasons").getJSONObject(0);
        assertEquals(2,season.getInt("number"));
        assertEquals(5,season.getJSONArray("episodes").getJSONObject(0).getInt("number"));
        assertTrue(season.getJSONArray("episodes").getJSONObject(0).has("watched_at"));
        assertFalse(Trakt.payload("tt1234567",false,0).toString().contains("watched_at"));
        JSONArray rows=Trakt.parse("[{show:{title:'Series',ids:{imdb:'tt1234567'}},episode:{season:2,number:5}},{movie:{ids:{}}}]");
        assertEquals(1,rows.length());
        assertEquals("tt1234567:2:5",rows.getJSONObject(0).getString("id"));
    }
    @Test public void creditTieBreaksAndDuplicateSuppression()throws Exception{
        JSONObject seed=new JSONObject("{genres:[Drama],director:[Alex],cast:[Morgan]}");
        JSONArray rows=new JSONArray("[{id:tt1234567,genres:[Drama]},{id:tt1234568,genres:[Drama],cast:[MORGAN]},{id:tt1234569,genres:[Drama],director:alex},{id:tt1234569,genres:[Drama]}]");
        JSONArray result=ForYou.rank(seed,rows,Collections.emptySet());
        assertEquals(3,result.length());
        assertEquals("tt1234569",result.getJSONObject(0).getString("id"));
        assertEquals("tt1234568",result.getJSONObject(1).getString("id"));
    }
    @Test public void sharedGenresAndExclusions()throws Exception{
        JSONArray list=new JSONArray("[{id:'tt1234567',genres:['Drama']},{id:'tt1234568',genres:['Drama','Crime']},{id:'tt1234569',genres:['Crime']}]");
        JSONArray picks=ForYou.rank(new JSONObject("{genres:['Crime','Drama']}"),list,Collections.singleton("tt1234569"));
        assertEquals(2,picks.length());
        assertEquals("tt1234568",picks.getJSONObject(0).getString("id"));
    }
    @Test public void maskedSetup(){
        try(ActivityScenario<Home> screen=ActivityScenario.launch(Home.class)){
            screen.onActivity(h->{
                new TraktPage(h).show();
                for(int i=2;i<4;i++){
                    android.widget.EditText input=(android.widget.EditText)h.content.getChildAt(i);
                    assertFalse(input.isSaveEnabled());
                    assertTrue(input.getTransformationMethod() instanceof android.text.method.PasswordTransformationMethod);
                }
            });
        }
    }
}
