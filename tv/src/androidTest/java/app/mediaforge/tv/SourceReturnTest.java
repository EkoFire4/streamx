package app.mediaforge.tv;

import androidx.test.core.app.ActivityScenario;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;

public class SourceReturnTest {
    @Test public void backKeepsExactRowUntilExplicitRefresh()throws Exception{
        JSONArray rows=new JSONArray();
        for(int i=0;i<20;i++)rows.put(new JSONObject().put("label","Same label"));
        try(ActivityScenario<Home> screen=ActivityScenario.launch(Home.class)){
            screen.onActivity(h->{
                int[] searches={0};
                h.showSources("Test","Choose",rows,Collections.nCopies(20,"720p"),0,()->searches[0]++,"tt1234567");
                h.content.getChildAt(18).performClick();
                h.onBackPressed();
                assertSame(h.content.getChildAt(18),h.content.findFocus());
                assertEquals(0,searches[0]);
                h.content.getChildAt(22).performClick();
                assertEquals(1,searches[0]);
            });
        }
    }
}
