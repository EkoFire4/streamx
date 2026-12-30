package app.mediaforge.tv;

import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class TitlePageTest {
    private boolean contains(android.view.View view,String text){
        if(view instanceof TextView)return ((TextView)view).getText().toString().contains(text);
        if(view instanceof android.view.ViewGroup){
            android.view.ViewGroup group=(android.view.ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++)if(contains(group.getChildAt(i),text))return true;
        }
        return false;
    }
    @Test public void longSeasonLoadsOnePage()throws Exception{
        JSONArray rows=new JSONArray();
        for(int i=1;i<=31;i++)rows.put(new JSONObject().put("season",1).put("episode",i));
        JSONObject data=new JSONObject().put("videos",rows);
        try(ActivityScenario<Home> screen=ActivityScenario.launch(Home.class)){
            screen.onActivity(h->{
                TitlePage page=new TitlePage(h,"tt1234567","series","Test");
                page.meta=data;page.index(rows);page.episodes(14);
                assertEquals("tt1234567:1:14",h.getCurrentFocus().getTag());
                assertNull(h.content.findViewWithTag("tt1234567:1:12"));
                assertNotNull(h.content.findViewWithTag("tt1234567:1:24"));
                h.content.getChildAt(h.content.getChildCount()-1).performClick();
                assertEquals("tt1234567:1:25",h.getCurrentFocus().getTag());
            });
        }
    }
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
                assertTrue(contains(h.content.findViewWithTag("tt1234567:2:1"),"Pilot"));
                android.view.View row=h.content.findViewWithTag("tt1234567:2:2");
                assertTrue(contains(row,"Back again"));
                row.performClick();
                h.onBackPressed();
                assertSame(h.content.findViewWithTag("tt1234567:2:2"),h.getCurrentFocus());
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
