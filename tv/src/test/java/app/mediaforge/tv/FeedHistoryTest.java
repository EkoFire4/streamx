package app.mediaforge.tv;

import org.junit.Test;
import static org.junit.Assert.*;

public class FeedHistoryTest {
    private String id(int i){return String.format(java.util.Locale.US,"%043d=",i);}
    @Test public void roundTripExpiryAndPrivacy(){
        FeedHistory history=new FeedHistory(null,0);
        history.put(id(1),2,100);
        history.put(id(2),-3,110);
        history.put("https://private.test/channel",2,110);
        String data=history.encode();
        assertFalse(data.contains("private"));
        assertEquals(2,new FeedHistory(data,110).score(id(1)));
        assertEquals(0,new FeedHistory(data,99).score(id(1)));
        FeedHistory later=new FeedHistory(data,100+FeedHistory.TTL);
        assertEquals(0,later.score(id(1)));
        assertEquals(-3,later.score(id(2)));
    }
    @Test public void capAndNeutralReset(){
        FeedHistory history=new FeedHistory("bad,data,here",1);
        for(int i=0;i<257;i++)history.put(id(i),1,100);
        assertEquals(0,history.score(id(0)));
        assertEquals(1,history.score(id(1)));
        history.put(id(1),0,110);
        assertEquals(0,new FeedHistory(history.encode(),111).score(id(1)));
    }
}
