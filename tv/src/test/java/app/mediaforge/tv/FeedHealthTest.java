package app.mediaforge.tv;
import java.util.Arrays;
import static org.junit.Assert.*;
import org.junit.Test;

public class FeedHealthTest {
    @Test public void backupPrefersStableFeedThenAvoidsNewFailure(){
        FeedHealth health=new FeedHealth();
        var a=new LiveList.Channel("Sport","A","https://a.test/");
        var b=new LiveList.Channel("Sport","A","https://b.test/");
        var c=new LiveList.Channel("Sport","A","https://c.test/");
        a.guideId=b.guideId=c.guideId="one";
        var rows=Arrays.asList(a,b,c);
        assertEquals(b.url,LiveEndpoint.backup(a,rows,health));
        health.stable(c.url);
        assertEquals(c.url,LiveEndpoint.backup(a,rows,health));
        health.failed(c.url);
        assertEquals(b.url,LiveEndpoint.backup(a,rows,health));
        assertFalse(health.label(c).contains(c.url));
        assertEquals("Sport",new FeedHealth().label(c));
    }
}
