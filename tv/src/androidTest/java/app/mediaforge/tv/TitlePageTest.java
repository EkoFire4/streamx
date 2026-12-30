package app.mediaforge.tv;

import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class TitlePageTest {
    @Test public void episodeNavigationAndNames()throws Exception{
        JSONArray episodes=new JSONArray("[{season:2,number:2,name:'Return',overview:'Back again'},"
            +"{season:0,episode:1,title:'Extra'},{season:2,episode:1,title:'Pilot'},{season:2}]");
        assertEquals("Return",Api.episodeName(episodes.getJSONObject(0)));
        assertTrue(NextEpisode.select("tt1234567:2:1","Series",episodes).title.endsWith("Return"));
        assertEquals("tt1234567:2:2",DownloadQueue.season("tt1234567","Series",episodes,2).get(1).getString("media"));
        JSONObject data=new JSONObject().put("videos",episodes).put("cast",new JSONArray("['A','B','C']"));
        try(ActivityScenario<Home> screen=ActivityScenario.launch(Home.class)){
            screen.onActivity(h->{
                TitlePage page=new TitlePage(h,"tt1234567","series","Test");
                page.meta=data;
                page.render(false);
                assertEquals("A, B",TitlePage.names(data,"cast",2));
                assertEquals(2,page.selected);
                assertEquals(2,page.seasons.size());
                assertEquals(2,page.seasons.get(2).size());
                h.getCurrentFocus().performClick();
                assertTrue(((TextView)h.content.getChildAt(4)).getText().toString().contains("Pilot"));
                TextView row=(TextView)h.content.getChildAt(5);
                assertTrue(row.getText().toString().contains("Back again"));
                row.performClick();
                h.onBackPressed();
                assertSame(h.content.getChildAt(5),h.getCurrentFocus());
                h.onBackPressed();
                assertTrue(((TextView)h.getCurrentFocus()).getText().toString().contains("Episodes"));
            });
        }
    }
    @Test public void sparseMovieStillHasSources(){
        try(ActivityScenario<Home> screen=ActivityScenario.launch(Home.class)){
            screen.onActivity(h->{
                TitlePage page=new TitlePage(h,"tt2285752","movie","Test");
                page.meta=new JSONObject();
                page.render(false);
                assertTrue(((TextView)h.getCurrentFocus()).getText().toString().contains("Quick Play"));
                h.content.getChildAt(3).performClick();
                assertTrue(h.status.getText().toString().contains("provider"));
            });
        }
    }
}
