package app.mediaforge.tv;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class ChannelIndexTest {
    @Test public void queryUsesNamesAndGroupsOnly(){
        var one=new LiveList.Channel("News.One","UK-North","https://example.org/secret");
        var two=new LiveList.Channel("News Two","Other","https://example.org/2");
        var all=Arrays.asList(one,two);
        assertEquals(Collections.singletonList(one),ChannelIndex.search(all," NORTH  news_one "));
        assertEquals(all,ChannelIndex.search(all,"NEWS"));
        assertTrue(ChannelIndex.search(all,"secret").isEmpty());
    }
    @Test public void recentMovesToFrontAndEvictsOldest(){
        List<String> order=new ArrayList<>();
        for(int i=0;i<25;i++)order=ChannelIndex.remember(String.join(",",order),"c"+i);
        order=ChannelIndex.remember(String.join(",",order),"c8");
        assertEquals(20,order.size());
        assertEquals(20,new HashSet<>(order).size());
        assertEquals("c8",order.get(0));
        assertEquals("c24",order.get(1));
        assertFalse(order.contains("c4"));
    }
}
