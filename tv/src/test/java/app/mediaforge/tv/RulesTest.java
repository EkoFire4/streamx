package app.mediaforge.tv;
import org.junit.Test;
import static org.junit.Assert.*;
public class RulesTest {
    @Test public void identity(){
        String token="a".repeat(64);
        assertEquals(token,Rules.account(Rules.BASE+"/u-"+token+"/manifest.json"));
        assertTrue(Rules.ticket(Rules.BASE+"/play/"+token));
        assertFalse(Rules.ticket(Rules.BASE+".example/play/"+token));
        assertThrows(IllegalArgumentException.class,()->Rules.account("https://evil.test/u-"+token+"/manifest.json"));
        assertTrue(Rules.id("tt1234567:2:4"));assertFalse(Rules.id("tt1234567:1"));
    }
    @Test public void exactRanges() throws Exception{
        Rules.validate(206,3,10,"bytes 3-9/10","7");
        assertThrows(java.io.IOException.class,()->Rules.validate(200,3,10,null,"10"));
        assertThrows(java.io.IOException.class,()->Rules.validate(206,3,10,"bytes 2-9/10","8"));
    }
}
