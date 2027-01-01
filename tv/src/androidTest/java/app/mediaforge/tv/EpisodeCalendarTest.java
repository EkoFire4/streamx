package app.mediaforge.tv;

import java.util.*;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class EpisodeCalendarTest {
    @Test public void uniqueSavedSeriesOnly()throws Exception{
        Map<String,String> shows=new LinkedHashMap<>();
        JSONArray items=new JSONArray("[{type:movie,key:tt1234567},{type:series,key:tt1234568,title:Example},{type:series,key:invalid}]");
        EpisodeCalendar.collect(shows,items);
        EpisodeCalendar.collect(shows,items);
        assertEquals(Collections.singletonMap("tt1234568","Example"),shows);
    }
    @Test public void releaseWindowAndDuplicates()throws Exception{
        JSONArray rows=new JSONArray("[{season:1,episode:1,released:'2028-02-28'},"
            +"{season:1,number:2,released:'2028-02-29T00:00:00Z'},"
            +"{season:1,episode:2,released:'2028-02-29'},"
            +"{season:1,episode:3,released:'2028-02-30'},"
            +"{season:0,episode:1,released:'2028-03-01'},"
            +"{season:1,episode:4},{season:1,episode:5,released:'2028-03-30'}]");
        List<EpisodeCalendar.Episode> events=EpisodeCalendar.upcoming("tt1234567",rows,"2028-02-29","2028-03-30");
        assertEquals(1,events.size());
        assertEquals("tt1234567:1:2",events.get(0).key());
    }
}
