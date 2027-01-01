package app.mediaforge.tv;

import androidx.test.core.app.ActivityScenario;
import java.util.*;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class HomePicksTest {
    @Test public void genreOverlapAndUniqueResults()throws Exception{
        JSONArray items=new JSONArray("[{id:tt1234567,genre:[Drama]},{id:tt1234568,genres:[crime,Drama]},"
            +"{id:tt1234567,genres:[Drama]},{id:tt1234569},{id:tt1234570,genres:[Comedy]}]");
        Set<String> choices=new HashSet<>(Arrays.asList("Crime","Drama"));
        JSONArray result=HomePicks.rank(items,choices,Collections.emptySet());
        assertEquals(2,result.length());
        assertEquals("tt1234568",result.getJSONObject(0).getString("id"));
        assertEquals(0,HomePicks.rank(items,Collections.emptySet(),Collections.emptySet()).length());
        for(int i=0;i<30;i++)items.put(new JSONObject().put("id","tt"+(2000000+i)).put("genres",new JSONArray().put("Drama")));
        assertEquals(16,HomePicks.rank(items,choices,Collections.emptySet()).length());
    }
    @Test public void profileChoicesAndHistoryExclusions(){
        try(ActivityScenario<Home> screen=ActivityScenario.launch(Home.class)){
            screen.onActivity(h->{
                String old=Profiles.active;
                String profile=UUID.randomUUID().toString();
                String[] shelves={Library.LIST,Library.WATCH,Library.DONE,Library.FAV};
                try{
                    Profiles.active=profile;
                    Vault.save(h,HomePicks.key(),"[\"Drama\"]");
                    JSONArray items=new JSONArray();
                    for(int i=0;i<shelves.length;i++){
                        String id="tt"+(1000000+i);
                        Library.update(h,shelves[i],i==1||i==2?id+":1:3":id,new JSONObject());
                        items.put(new JSONObject().put("id",id).put("genres",new JSONArray().put("Drama")));
                    }
                    assertTrue(HomePicks.genres(h).contains("Drama"));
                    assertEquals(0,HomePicks.rank(items,HomePicks.genres(h),ForYou.excluded(h,"")).length());
                    Profiles.active=UUID.randomUUID().toString();
                    assertTrue(HomePicks.genres(h).isEmpty());
                    assertEquals(4,HomePicks.rank(items,Collections.singleton("Drama"),ForYou.excluded(h,"")).length());
                }catch(Exception ex){throw new AssertionError(ex);}
                finally{
                    Profiles.active=old;
                    h.getSharedPreferences("secure",0).edit().remove(Profiles.shelf(profile,"home-genres")).apply();
                    for(String shelf:shelves)h.getSharedPreferences("secure",0).edit().remove(Profiles.shelf(profile,shelf)).apply();
                }
            });
        }
    }
}
