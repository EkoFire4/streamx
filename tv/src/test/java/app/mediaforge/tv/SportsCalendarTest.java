package app.mediaforge.tv;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class SportsCalendarTest {
    @Test public void uniqueCalendarsAndStableFootballOrder(){
        Set<String> feeds=new HashSet<>(), names=new HashSet<>(), groups=new HashSet<>();
        for(var item:SportsCalendar.ALL){
            assertTrue(feeds.add(item.slug));assertTrue(names.add(item.name));
            assertTrue(item.slug.matches("[a-z][a-z0-9-]+"));
            assertFalse(item.name.contains("/"));
            groups.add(item.group);
        }
        assertEquals("Ligue 1",SportsCalendar.ALL[5].name);
        assertEquals(18,groups.size());
        assertTrue(feeds.size()>=75);
    }
}
