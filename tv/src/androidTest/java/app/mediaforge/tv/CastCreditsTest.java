package app.mediaforge.tv;

import java.util.*;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class CastCreditsTest {
    @Test public void candidateIdsAreSafeAndUnique()throws Exception{
        JSONArray rows=new JSONArray("[null,{id:tt1234567},{id:bad},{imdb_id:tt1234567},{id:tt1234568}]");
        assertEquals(Arrays.asList("tt1234567","tt1234568"),CastCredits.candidates(rows));
    }
    @Test public void titleOrPartialNameDoesNotEstablishCredit()throws Exception{
        JSONObject item=new JSONObject("{id:tt1234567,name:'Alex Lee',cast:['Alex Lee Smith']}");
        assertFalse(CastCredits.credited(item,"Alex Lee","tt1234567"));
        item.put("cast",new JSONArray().put(" ALEX LEE "));
        assertTrue(CastCredits.credited(item,"Alex Lee","tt1234567"));
        assertFalse(CastCredits.credited(item,"Alex Lee","tt1234568"));
    }
}
