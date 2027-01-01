package app.mediaforge.tv;

import android.content.Context;
import androidx.test.platform.app.InstrumentationRegistry;
import java.util.*;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class NewEpisodesTest {
    @Test public void currentWindowAndOnePerSeries()throws Exception{
        JSONObject dates=new JSONObject("{tt1234567:[{season:1,episode:1,released:'2026-12-31'},"
            +"{season:1,episode:4,released:'2027-01-13'},{season:1,episode:3,released:'2027-01-13'},"
            +"{season:1,episode:5,released:'2027-01-14'},{season:1,episode:6,released:'2027-01-15'}],"
            +"tt1234568:[{season:2,episode:1,released:'2027-01-01'}]}");
        Map<String,String> shows=new LinkedHashMap<>();
        shows.put("tt1234568","B");shows.put("tt1234567","A");
        Set<String> skipped=new HashSet<>();
        skipped.add("tt1234567:1:5");
        JSONArray result=NewEpisodes.select(dates,shows,skipped,"2027-01-01","2027-01-15");
        assertEquals(2,result.length());
        assertEquals("tt1234567:1:3",result.getJSONObject(0).getString("episodeId"));
        assertEquals("S2 E1",result.getJSONObject(1).getString("badge"));
        skipped.add("tt1234567:1:3");skipped.add("tt1234567:1:4");
        shows.remove("tt1234568");
        assertEquals(0,NewEpisodes.select(dates,shows,skipped,"2027-01-01","2027-01-15").length());
    }
    @Test public void cacheIsolationAndPartialFailure()throws Exception{
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String previous=Profiles.active;
        Profiles.active=UUID.randomUUID().toString();
        String key=NewEpisodes.key();
        try{
            List<String> ids=Collections.singletonList("tt1234567");
            Set<String> saved=new HashSet<>(ids);
            NewEpisodes.update(c,saved,ids,0,Collections.singletonList(Collections.singletonList(
                new EpisodeCalendar.Episode("2027-01-02",ids.get(0),1,1))));
            NewEpisodes.update(c,saved,ids,0,Collections.singletonList(null));
            assertEquals(1,NewEpisodes.read(c).length());
            Profiles.active=UUID.randomUUID().toString();
            assertEquals(0,NewEpisodes.read(c).length());
        }finally{Profiles.active=previous;Vault.save(c,key,null);}
    }
}
