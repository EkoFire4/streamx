package app.mediaforge.tv;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class LiveSnapshotTest {
    @Test public void scopeAndExpiry(){
        var snap=new LiveTv.Snapshot("slot","url",false,true,100,Collections.emptyList());
        assertTrue(snap.valid("slot","url",false,true,101));
        assertFalse(snap.valid("other","url",false,true,101));
        assertFalse(snap.valid("slot","changed",false,true,101));
        assertFalse(snap.valid("slot","url",true,true,101));
        assertFalse(snap.valid("slot","url",false,false,101));
        assertFalse(snap.valid("slot","url",false,true,99));
        assertFalse(snap.valid("slot","url",false,true,3600100));
    }
    @Test public void confirmedFirstThenEnglishWithNoReplay(){
        var m=new MatchCentre.Match(1,10000000L,"Alpha","Beta",0);
        var rows=new ArrayList<LiveList.Channel>();
        var guide=new XmlGuide();
        for(String label:new String[]{"UCL | News","UK | UCL","NL | Arena","UK | Arena","UK | Replay"}){
            var row=new LiveList.Channel(label,"Sports",label);rows.add(row);
            if(label.contains("UCL"))continue;
            row.guideId=label;
            var show=new XmlGuide.Show(m.time,m.time+6000000L,label.contains("Replay")?"Alpha v Beta highlights":"Alpha v Beta");
            guide.listings.computeIfAbsent(label,k->new TreeMap<>()).put(m.time,show);
        }
        var picks=BroadcastFinder.find(m,rows,guide,new FeedHealth(),m.time);
        assertEquals(4,picks.size());
        assertTrue(picks.get(0).confirmed&&picks.get(0).english&&picks.get(0).airing);
        assertTrue(picks.get(1).confirmed);
        assertFalse(picks.get(2).confirmed);
        assertTrue(picks.get(2).english);
        assertFalse(picks.get(3).english);
    }
}
