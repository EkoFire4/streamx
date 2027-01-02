package app.mediaforge.tv;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class LiveNowTest {
    @Test public void prioritisesCurrentProgrammeAndGroupsChannels(){
        var guide=new XmlGuide();
        var rows=new ArrayList<LiveList.Channel>();
        for(String id:new String[]{"One","Two"}){
            var c=new LiveList.Channel(id,"Sports","");c.guideId=id;rows.add(c);
            TreeMap<Long,XmlGuide.Show> shows=new TreeMap<>();
            shows.put(1L,new XmlGuide.Show(1,20,"Chelsea v Everton"));
            shows.put(20L,new XmlGuide.Show(20,30,"Later"));
            guide.listings.put(id,shows);
        }
        var future=new MatchCentre.Match(0,100,"A","B",10);
        var list=MatchCentre.nowCards(Collections.singletonList(future),guide,rows,10);
        assertEquals(1,list.size());
        assertEquals("Chelsea",list.get(0).home.name);
        assertEquals(2,list.get(0).broadcast.channels.size());
        assertEquals("airing",list.get(0).state);
    }
    @Test public void scheduleIsNeverScoredAsLive(){
        long now=10000000L;
        var recent=new MatchCentre.Match(0,now-1000,"A","B",now);
        var old=new MatchCentre.Match(0,1,"C","D",now);
        var future=new MatchCentre.Match(0,now+1000,"E","F",now);
        var list=MatchCentre.nowCards(Arrays.asList(future,old,recent),null,Collections.emptyList(),now);
        assertEquals(Arrays.asList(recent,future),list);
        assertNotEquals(0,MatchCentre.rank(recent));
    }
}
