package app.mediaforge.tv;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;

public class FixtureBackupTest {
    @Test public void blockedOrEmptyFeedUsesIndependentSchedule()throws Exception{
        long now=1798891200000L;
        String stamp=new java.text.SimpleDateFormat("yyyyMMdd",Locale.US).format(new Date(now));
        JSONObject backup=new JSONObject("{events:[{status:'scheduled',date_utc:'2027-01-02',time_utc:'12:00',home_team:'Alpha',away_team:'Beta'},{status:'scheduled'}]}");
        for(int mode:new int[]{0,1,2}){
            List<String> calls=new ArrayList<>();
            var result=FixtureBackup.load(0,stamp,now,mode==2,url->{
                calls.add(url);
                if(url.startsWith("https://sporting-events.org/"))return backup;
                if(mode==0)throw Api.Failure.http(403);
                return new JSONObject("{events:[]}");
            });
            assertEquals(mode==2?1:2,calls.size());
            assertEquals(1,result.size());
            assertEquals("Alpha",result.get(0).home.name);
            assertEquals("VS",result.get(0).score());
            assertEquals("scheduled",result.get(0).state);
        }
    }
}
