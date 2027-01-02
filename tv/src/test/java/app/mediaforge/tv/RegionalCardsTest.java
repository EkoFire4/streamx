package app.mediaforge.tv;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class RegionalCardsTest {
    @Test public void teamsKeepColoursAcrossSides(){
        Set<Integer> colors=new HashSet<>();
        for(String club:new String[]{"Manchester City","Tottenham Hotspur","Chelsea","Newcastle United","Leeds United","Everton","Liverpool","Coventry City"}){
            var home=new MatchCentre.Match(0,1,club,"Opponent",0).home;
            var away=new MatchCentre.Match(0,1,"Opponent",club,0).away;
            assertEquals(home.color,away.color);
            assertTrue(colors.add(home.color));
            assertTrue(home.badge.startsWith("https://a.espncdn.com/"));
        }
    }
    @Test public void fillMissingZiggoWithoutReplacingProvider(){
        XmlGuide primary=new XmlGuide(),part=new XmlGuide();
        part.aliases.put("#world","");
        List<LiveList.Channel> rows=new ArrayList<>();
        for(int i=1;i<=6;i++){
            var row=new LiveList.Channel("UCL | ZIGGO SPORT "+i+" HD [NL]","UCL | CHAMPIONS LEAGUE","");
            row.guideId="provider"+i;
            rows.add(row);
            assertEquals("NL",WorldGuide.region(row));
            assertEquals("ziggo sport "+i,WorldGuide.clean(row.name,"NL"));
            part.aliases.put(WorldGuide.key(row),"NL:"+i);
            part.listings.computeIfAbsent("NL:"+i,k->new TreeMap<>()).put(1L,new XmlGuide.Show(1,50,"Regional "+i));
        }
        primary.listings.computeIfAbsent("provider1",k->new TreeMap<>()).put(1L,new XmlGuide.Show(1,50,"Private"));
        assertEquals(5,primary.supplement(part,rows,10));
        assertEquals("Private",primary.at(primary.resolve(rows.get(0)),10,false).title);
        assertEquals("Regional 6",primary.at(primary.resolve(rows.get(5)),10,false).title);
        assertEquals(0,primary.supplement(part,rows,10));
    }
}
